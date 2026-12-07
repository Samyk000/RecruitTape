package com.example.engine

import android.content.Context
import android.util.Log
import com.example.audio.AudioDecoder
import com.example.audio.VadWindow
import com.example.audio.WavFileWriter
import com.example.data.InferenceEngineMode
import com.example.data.MeetingProcessingState
import com.example.data.ModelKind
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.TranscriptSegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "MeetingProcessor"

/**
 * Post-meeting processing orchestrator:
 * 1. Reads VAD speech segments (falling back to full-recording windows if laptop audio was soft).
 * 2. Loads active Parakeet ONNX or Whisper GGML model (or routes to Cloud BYO STT endpoint).
 * 3. Transcribes each speech window with overlap padding and word-level overlap deduplication.
 * 4. Persists clean, chronological untagged transcript blocks (optional manual speaker tagging in UI)
 *    and unloads the local voice model to reclaim RAM.
 */
class MeetingProcessor(
    private val context: Context,
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient,
    private val downloadManager: ModelDownloadManager
) {
    private data class RawTranscriptChunk(
        val startMs: Long,
        val endMs: Long,
        val text: String
    )

    suspend fun processMeeting(
        meetingId: Long,
        onStatusUpdate: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var loadedVoiceKind: String? = null
        var tempDecodedPcmFile: File? = null
        try {
            val meeting = repository.getMeetingById(meetingId)
                ?: return@withContext Result.failure(IllegalArgumentException("Meeting not found."))
            val existingPcm = meeting.pcm16kFilePath
                .takeIf { it.isNotBlank() }
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 44L }

            val pcmFile = if (existingPcm != null) {
                existingPcm
            } else {
                val archive = File(meeting.archiveFilePath)
                if (!archive.exists() || archive.length() <= 44L) {
                    return@withContext Result.failure(
                        IllegalStateException("Recording audio file is missing on disk.")
                    )
                }
                onStatusUpdate("Preparing audio for re-transcription…")
                repository.updateMeetingProcessingState(
                    meetingId,
                    MeetingProcessingState.TRANSCRIBING,
                    "Preparing audio…"
                )
                val decoded = File(context.cacheDir, "retranscribe_${meetingId}_${System.currentTimeMillis()}.wav")
                if (!AudioDecoder.decodeTo16kMonoWav(archive, decoded)) {
                    return@withContext Result.failure(
                        IllegalStateException("Unable to decode archived audio for transcription.")
                    )
                }
                tempDecodedPcmFile = decoded
                decoded
            }

            // Resolve active transcription engine before chunking so Cloud STT batches fewer, longer clips
            val settings = settingsRepository.getCurrentSettings()
            val useLocal = settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val byoKey = if (!useLocal) settingsRepository.getDecryptedByoApiKey() else ""

            repository.updateMeetingProcessingState(
                meetingId,
                MeetingProcessingState.TRANSCRIBING,
                "Preparing speech segments…"
            )
            onStatusUpdate("Preparing speech segments…")

            // Build laptop-safe speech chunks without risky acoustic speaker splitting
            val rawVad = repository.getVadSegments(meetingId)
            val speechChunks = buildTranscriptionChunks(
                vadWindows = rawVad.map { VadWindow(it.startMs, it.endMs, it.avgRmsDb, it.isBookmarked) },
                totalDurationMs = meeting.durationMs,
                maxChunkMs = if (useLocal) 14_000L else 42_000L
            )
            var activeLocalVoiceKind: String? = null

            if (useLocal) {
                val voiceModel = repository.resolveLocalVoiceModel(settings.selectedLocalVoiceModelId)
                    ?: throw IllegalStateException(
                        "No local Voice model is downloaded. Open Settings → Local Models to download Parakeet TDT 0.6B or Whisper, or switch Voice to Cloud BYO."
                    )
                var modelPath = voiceModel.localFilePath
                    ?: throw IllegalStateException("Selected Voice model (${voiceModel.name}) has no local file path.")

                if (voiceModel.kind == ModelKind.PARAKEET_ONNX) {
                    val fileOrDir = File(modelPath)
                    if (fileOrDir.isFile && fileOrDir.name.endsWith(".tar.bz2")) {
                        onStatusUpdate("Extracting ${voiceModel.name} ONNX bundle…")
                        repository.updateMeetingProcessingState(
                            meetingId,
                            MeetingProcessingState.TRANSCRIBING,
                            "Extracting ${voiceModel.name}…"
                        )
                        val extractRoot = File(File(context.filesDir, "models"), "${voiceModel.id}_onnx")
                        val extractedDir = downloadManager.extractTarBz2Bundle(fileOrDir, extractRoot)
                        modelPath = extractedDir.absolutePath
                        repository.upsertModel(voiceModel.copy(localFilePath = modelPath))
                        runCatching { fileOrDir.delete() }
                    }
                    onStatusUpdate("Loading ${voiceModel.name} into RAM…")
                    repository.updateMeetingProcessingState(
                        meetingId,
                        MeetingProcessingState.TRANSCRIBING,
                        "Loading ${voiceModel.name}…"
                    )
                    localBridge.loadParakeetModel(modelPath).getOrThrow()
                    repository.markModelLoaded(voiceModel)
                    activeLocalVoiceKind = ModelKind.PARAKEET_ONNX
                    loadedVoiceKind = ModelKind.PARAKEET_ONNX
                } else {
                    onStatusUpdate("Loading ${voiceModel.name} into RAM…")
                    repository.updateMeetingProcessingState(
                        meetingId,
                        MeetingProcessingState.TRANSCRIBING,
                        "Loading ${voiceModel.name}…"
                    )
                    localBridge.loadWhisperModel(modelPath).getOrThrow()
                    repository.markModelLoaded(voiceModel)
                    activeLocalVoiceKind = ModelKind.WHISPER_GGML
                    loadedVoiceKind = ModelKind.WHISPER_GGML
                }
            }

            val tempDir = File(context.cacheDir, "stt_slices").apply { mkdirs() }
            val rawChunks = mutableListOf<RawTranscriptChunk>()
            var rollingWhisperPrompt: String? = null

            speechChunks.forEachIndexed { index, chunk ->
                val progressLabel = "Transcribing segment ${index + 1} of ${speechChunks.size}…"
                onStatusUpdate(progressLabel)
                repository.updateMeetingProcessingState(
                    meetingId,
                    MeetingProcessingState.TRANSCRIBING,
                    progressLabel
                )

                val sliceFile = File(tempDir, "slice_${meetingId}_$index.wav")
                val paddedStartMs = (chunk.startMs - 200L).coerceAtLeast(0L)
                val paddedEndMs = (chunk.endMs + 240L).coerceAtMost(meeting.durationMs.coerceAtLeast(chunk.endMs))
                val sliced = WavFileWriter.slice16kMonoWav(
                    sourceFile = pcmFile,
                    targetFile = sliceFile,
                    startMs = paddedStartMs,
                    endMs = paddedEndMs
                )
                if (!sliced) return@forEachIndexed

                try {
                    if (!useLocal || activeLocalVoiceKind != ModelKind.PARAKEET_ONNX) {
                        // Parakeet boosts inside float reader; apply the same soft far-field leveling for Whisper & Cloud
                        WavFileWriter.normalizeQuiet16kMonoWavInPlace(sliceFile)
                    }
                    val text = if (useLocal) {
                        if (activeLocalVoiceKind == ModelKind.PARAKEET_ONNX) {
                            localBridge.transcribeWavWithParakeet(sliceFile.absolutePath).getOrThrow()
                        } else {
                            localBridge.transcribeWavFile(
                                wavPath = sliceFile.absolutePath,
                                language = "en",
                                initialPrompt = rollingWhisperPrompt
                            ).getOrThrow()
                        }
                    } else {
                        byoApiClient.transcribeWavSegment(
                            baseUrl = settings.byoSttBaseUrl,
                            modelId = settings.byoSttModelId,
                            apiKey = byoKey,
                            wavFile = sliceFile,
                            prompt = rollingWhisperPrompt
                        ).getOrThrow()
                    }

                    val cleaned = sanitizeTranscriptChunk(text)
                    if (cleaned.isNotEmpty()) {
                        rawChunks.add(
                            RawTranscriptChunk(
                                startMs = chunk.startMs,
                                endMs = chunk.endMs,
                                text = cleaned
                            )
                        )
                        // Carry last ~35 words forward so Whisper preserves names, jargon & sentence cadence
                        rollingWhisperPrompt = cleaned
                            .split(" ")
                            .takeLast(35)
                            .joinToString(" ")
                            .takeLast(220)
                    }
                } finally {
                    runCatching { sliceFile.delete() }
                }
            }

            if (rawChunks.isEmpty()) {
                throw IllegalStateException(
                    "No intelligible speech detected in this recording. Check microphone placement near laptop speakers or lower VAD threshold."
                )
            }

            val coalesced = coalesceTranscriptChunks(rawChunks)
            val segmentsToSave = coalesced.map {
                TranscriptSegmentEntity(
                    meetingId = meetingId,
                    speakerKey = "",
                    startMs = it.startMs,
                    endMs = it.endMs,
                    text = it.text
                )
            }

            repository.saveTranscriptAndSpeakers(meetingId, emptyList(), segmentsToSave)

            // Prune redundant 16kHz WAV cache once archive audio is verified present
            val archiveFile = File(meeting.archiveFilePath)
            if (archiveFile.exists() &&
                archiveFile.length() > 44L &&
                meeting.pcm16kFilePath.isNotBlank() &&
                meeting.pcm16kFilePath != meeting.archiveFilePath
            ) {
                runCatching { File(meeting.pcm16kFilePath).delete() }
                repository.clearPcm16kFilePath(meetingId)
            }

            Result.success(Unit)
        } catch (ce: CancellationException) {
            repository.updateMeetingProcessingState(
                meetingId,
                MeetingProcessingState.RECORDED,
                "Processing cancelled"
            )
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Meeting processing failed", e)
            val msg = e.localizedMessage ?: "Processing failed."
            repository.updateMeetingProcessingState(
                meetingId = meetingId,
                state = MeetingProcessingState.ERROR,
                message = null,
                error = msg
            )
            Result.failure(e)
        } finally {
            tempDecodedPcmFile?.let { runCatching { it.delete() } }
            // Unload local voice model after batch processing to keep RAM free for LLM analysis
            when (loadedVoiceKind) {
                ModelKind.PARAKEET_ONNX -> {
                    localBridge.unloadParakeetModel()
                    repository.unloadModelsOfKind(ModelKind.PARAKEET_ONNX)
                }
                ModelKind.WHISPER_GGML -> {
                    localBridge.unloadWhisperModel()
                    repository.unloadModelsOfKind(ModelKind.WHISPER_GGML)
                }
            }
        }
    }

    /**
     * Merges adjacent VAD windows separated by <= 750ms up to 14s so natural phrases never drop words,
     * while falling back to full-recording coverage if VAD missed softer laptop-speaker playback.
     */
    private fun buildTranscriptionChunks(
        vadWindows: List<VadWindow>,
        totalDurationMs: Long,
        maxChunkMs: Long = 14_000L
    ): List<VadWindow> {
        val vadCoveredMs = vadWindows.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
        val vadLikelyMissedQuietAudio = totalDurationMs >= 3_000L &&
            (vadWindows.isEmpty() || vadCoveredMs < totalDurationMs * 0.25)

        val fallbackSliceMs = if (maxChunkMs > 20_000L) 30_000L else 12_000L
        if (vadLikelyMissedQuietAudio) {
            // Full coverage fallback: transcribe the entire recording cleanly so zero laptop words are lost
            val chunks = mutableListOf<VadWindow>()
            var pos = 0L
            while (pos < totalDurationMs) {
                val end = (pos + fallbackSliceMs).coerceAtMost(totalDurationMs)
                if (end - pos >= 400L) {
                    chunks.add(VadWindow(pos, end, -34f))
                }
                pos = end
            }
            return chunks
        }

        val maxMergeGapMs = if (maxChunkMs > 20_000L) 1_100L else 750L
        val merged = mutableListOf<VadWindow>()
        var currentStart = vadWindows.first().startMs
        var currentEnd = vadWindows.first().endMs
        var currentDb = vadWindows.first().avgRmsDb

        for (i in 1 until vadWindows.size) {
            val next = vadWindows[i]
            val gap = next.startMs - currentEnd
            val combinedLen = next.endMs - currentStart
            if (gap <= maxMergeGapMs && combinedLen <= maxChunkMs) {
                currentEnd = maxOf(currentEnd, next.endMs)
            } else {
                merged.add(VadWindow(currentStart, currentEnd, currentDb))
                currentStart = next.startMs
                currentEnd = next.endMs
                currentDb = next.avgRmsDb
            }
        }
        merged.add(VadWindow(currentStart, currentEnd, currentDb))

        // Gently slice any single continuous speech block exceeding maxChunkMs
        val bounded = mutableListOf<VadWindow>()
        for (win in merged) {
            val len = win.endMs - win.startMs
            if (len <= maxChunkMs) {
                bounded.add(win)
            } else {
                var pos = win.startMs
                while (pos < win.endMs) {
                    val end = (pos + fallbackSliceMs).coerceAtMost(win.endMs)
                    if (end - pos >= 350L) {
                        bounded.add(VadWindow(pos, end, win.avgRmsDb))
                    }
                    pos = end
                }
            }
        }
        return bounded
    }

    /**
     * Coalesces consecutive transcript windows separated by short pauses into clean, readable
     * paragraphs while deduplicating any repeated boundary words from the overlap padding.
     */
    private fun coalesceTranscriptChunks(
        chunks: List<RawTranscriptChunk>
    ): List<RawTranscriptChunk> {
        if (chunks.size <= 1) return chunks
        val merged = mutableListOf(chunks.first())
        for (i in 1 until chunks.size) {
            val next = chunks[i]
            val prev = merged.last()
            val gapMs = next.startMs - prev.endMs
            val combinedTextLen = prev.text.length + next.text.length + 1
            if (gapMs <= 1_600L && combinedTextLen <= 440) {
                merged[merged.lastIndex] = prev.copy(
                    endMs = maxOf(prev.endMs, next.endMs),
                    text = joinDeduplicatingOverlap(prev.text, next.text)
                )
            } else {
                merged.add(next)
            }
        }
        return merged
    }

    private fun joinDeduplicatingOverlap(prevText: String, nextText: String): String {
        val prevWords = prevText.trim().split(Regex("\\s+"))
        val nextWords = nextText.trim().split(Regex("\\s+"))
        if (prevWords.isEmpty()) return nextText.trim()
        if (nextWords.isEmpty()) return prevText.trim()

        val maxOverlap = minOf(5, prevWords.size, nextWords.size)
        for (k in maxOverlap downTo 1) {
            val tail = prevWords.takeLast(k).map { it.lowercase().trim('.', ',', '!', '?') }
            val head = nextWords.take(k).map { it.lowercase().trim('.', ',', '!', '?') }
            if (tail == head && tail.any { it.isNotEmpty() }) {
                val remainder = nextWords.drop(k).joinToString(" ")
                return if (remainder.isBlank()) prevText.trim() else "${prevText.trim()} $remainder"
            }
        }
        return "${prevText.trim()} ${nextText.trim()}"
    }

    /**
     * Cleans common Whisper / STT silence hallucinations, bracketed audio tags, and repeated
     * phantom phrase loops while keeping legitimate spoken words completely intact.
     */
    private fun sanitizeTranscriptChunk(raw: String): String {
        var cleaned = raw.replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return ""

        // Strip standalone bracketed/parenthesized Whisper noise tokens
        cleaned = cleaned
            .replace(Regex("(?i)\\[(blank_audio|silence|music|applause|laughter|inaudible|noise)]"), "")
            .replace(Regex("(?i)\\((blank_audio|silence|music|applause|laughter|inaudible|noise)\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) return ""

        val lower = cleaned.lowercase()
        val phantomArtifacts = setOf(
            "thank you.",
            "thank you",
            "thanks for watching.",
            "thanks for watching!",
            "you",
            ".",
            "..."
        )
        if (lower in phantomArtifacts) return ""

        // Collapse 3+ consecutive identical short sentence hallucinations (e.g. "Thank you. Thank you. Thank you.")
        cleaned = cleaned.replace(
            Regex("(?i)\\b((?:[a-z']+\\s+){0,4}[a-z']+[.!?]?)(?:\\s+\\1){2,}"),
            "$1"
        ).trim()

        return cleaned
    }
}
