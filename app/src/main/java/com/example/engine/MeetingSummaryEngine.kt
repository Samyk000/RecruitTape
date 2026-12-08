package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.audio.formatDurationClock
import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.ModelSpeedCalibration
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp

private const val TAG = "MeetingSummaryEngine"

enum class SummaryStage {
    LOADING_MODEL,
    READING_TRANSCRIPT,
    ANALYZING_CHUNK,
    WRITING_SUMMARY,
    COMPLETE
}

/**
 * Unified, time-synced progress telemetry spanning the entire Meetily-inspired summary pipeline:
 *  - Stage 1 (LOADING_MODEL): 0% -> 12% only on cold RAM load (skipped instantly when warm).
 *  - Stage 2 (READING_TRANSCRIPT / ANALYZING_CHUNK): Smoothly fills its calibrated slice of the
 *    bar based on exact prompt token count divided by the device's self-calibrated prefill speed.
 *  - Stage 3 (WRITING_SUMMARY): Seamlessly continues from the exact prefill endpoint to 100%,
 *    driven by live generated tokens and observed tok/s.
 *  - Bar fill, percentage, and remaining seconds ALWAYS stay tightly synchronized from a single
 *    unified timeline, and the finished Markdown summary is revealed cleanly all at once.
 */
data class SummaryProgressUpdate(
    val stage: SummaryStage,
    val phaseLabel: String,
    val elapsedSec: Int,
    val progress: Float,
    val estimatedRemainingSec: Int?
)

class MeetingSummaryEngine(
    private val context: Context,
    private val repository: RecruitTapeRepository,
    private val settingsRepository: SettingsRepository,
    private val localBridge: LocalInferenceBridge,
    private val byoApiClient: ByoApiClient
) {
    private val cancelRequested = AtomicBoolean(false)

    private data class ContextBudget(
        val modelBucket: String,
        val maxContextLength: Int,
        val maxSinglePassChars: Int,
        val chunkSizeChars: Int,
        val singlePassMaxTokens: Int,
        val synthesisMaxTokens: Int,
        val estimatedColdLoadSec: Float
    )

    private data class PassResult(
        val text: String,
        val observedPrefillTokPerSec: Float?,
        val observedDecodeCharsPerSec: Float?
    )

    fun cancelActiveGeneration() {
        cancelRequested.set(true)
        localBridge.cancelLlamaGeneration()
        byoApiClient.cancelActiveCall()
    }

    private class UnifiedProgressTracker(
        private val sessionStartMs: Long,
        private val onProgress: (SummaryProgressUpdate) -> Unit
    ) {
        @Volatile
        var currentProgress: Float = 0.01f
            private set

        private var lastEmittedEtaSec: Int? = null
        private var lastStage: SummaryStage? = null

        fun elapsedSeconds(): Int =
            ((System.currentTimeMillis() - sessionStartMs).coerceAtLeast(0L) / 1000L).toInt()

        @Synchronized
        fun emit(
            stage: SummaryStage,
            phaseLabel: String,
            targetProgress: Float,
            estimatedRemainingSec: Int?
        ) {
            val clamped = if (stage == SummaryStage.COMPLETE) {
                1.0f
            } else {
                maxOf(currentProgress, targetProgress.coerceIn(0.01f, 0.99f))
            }
            currentProgress = clamped

            // Stabilize ETA so noisy 120-450ms throughput fluctuations never whip the countdown up and down.
            val floor = if (stage == SummaryStage.COMPLETE) 0 else 1
            val stabilizedEta = estimatedRemainingSec?.coerceAtLeast(floor)?.let { candidate ->
                val prev = lastEmittedEtaSec
                val sameStage = lastStage == stage
                when {
                    stage == SummaryStage.COMPLETE -> 0
                    prev == null -> candidate
                    !sameStage -> {
                        // Allow at most a gentle +/- 3s adjustment on stage transitions
                        candidate.coerceIn((prev - 3).coerceAtLeast(1), prev + 3)
                    }
                    candidate > prev -> {
                        // Never jump up sharply mid-stage; step upward by at most +1s only when clearly slower
                        if (candidate - prev >= 4) prev + 1 else prev
                    }
                    else -> candidate.coerceAtLeast((prev - 2).coerceAtLeast(1))
                }
            }
            if (stabilizedEta != null) {
                lastEmittedEtaSec = stabilizedEta
            }
            lastStage = stage

            onProgress(
                SummaryProgressUpdate(
                    stage = stage,
                    phaseLabel = phaseLabel,
                    elapsedSec = elapsedSeconds(),
                    progress = clamped,
                    estimatedRemainingSec = stabilizedEta
                )
            )
        }
    }

    suspend fun generateSummary(
        meetingId: Long,
        templateId: String?,
        replaceExistingSummaries: Boolean = false,
        onProgress: (SummaryProgressUpdate) -> Unit = {}
    ): Result<MeetingSummaryEntity> = withContext(Dispatchers.IO) {
        cancelRequested.set(false)
        val sessionStartMs = System.currentTimeMillis()
        val tracker = UnifiedProgressTracker(sessionStartMs, onProgress)

        try {
            tracker.emit(
                stage = SummaryStage.LOADING_MODEL,
                phaseLabel = "Preparing transcript…",
                targetProgress = 0.02f,
                estimatedRemainingSec = null
            )

            val meeting = repository.getMeetingById(meetingId)
                ?: return@withContext Result.failure(IllegalArgumentException("Meeting not found."))
            val transcript = repository.getTranscript(meetingId)
            if (transcript.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Transcribe this meeting first before generating a summary.")
                )
            }
            val speakers = repository.getSpeakers(meetingId)
            val vadSegments = repository.getVadSegments(meetingId)
            val settings = settingsRepository.getCurrentSettings()

            val targetTemplateId = templateId?.takeIf { it.isNotBlank() }
                ?: settings.defaultSummaryTemplateId
            val isSmartAuto = targetTemplateId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID
            val template: SummaryTemplateEntity? = if (isSmartAuto) {
                null
            } else {
                repository.getTemplateById(targetTemplateId)
            }
            val effectiveTemplateId = template?.id ?: SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID
            val effectiveTemplateTitle = template?.title ?: SummaryTemplateSeeder.AUTO_SMART_TITLE

            val formattedTranscript = SummaryPromptSupport.formatCompactSpeakerTranscript(
                segments = transcript,
                speakers = speakers,
                timestampIntervalMs = 18_000L,
                inlineTimestampWithTurn = true
            )
            val bookmarksBlock = SummaryPromptSupport.buildBookmarksContextBlock(vadSegments, transcript, speakers)
            val speakerRoster = SummaryPromptSupport.buildSpeakerRosterLine(speakers)
            val durationLabel = formatDurationClock(meeting.durationMs)
            val useLocal = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE

            val llmModel = if (useLocal) {
                repository.resolveLocalLlmModel(settings.selectedLocalLlmModelId)
                    ?: throw IllegalStateException(
                        "No local LLM is downloaded. Open Settings → Local Models to download Gemma 2, Llama 3.2, or Qwen, or switch Meeting Summary to Cloud BYO."
                    )
            } else {
                null
            }

            val budget = resolveContextBudget(useLocal = useLocal, localModel = llmModel, settings = settings)
            val calibration = settingsRepository.getModelSpeedCalibration(budget.modelBucket)

            val systemPrompt = SummaryPromptSupport.buildSummarySystemPrompt(
                template = template,
                hasBookmarks = bookmarksBlock.isNotBlank(),
                hasSpeakers = speakers.isNotEmpty()
            )
            var needsChunking = formattedTranscript.length > budget.maxSinglePassChars
            var chunks = if (needsChunking) {
                SummaryPromptSupport.splitTranscriptBoundarySafe(formattedTranscript, budget.chunkSizeChars)
            } else {
                emptyList()
            }

            // Right-size the llama.cpp context window to the actual meeting length so short calls
            // don't waste RAM/prefill time on an oversized 4K–6K KV cache.
            val singlePassPromptPreviewChars = systemPrompt.length + formattedTranscript.length + bookmarksBlock.length + 280
            val proportionalSingleMaxTokens = SummaryPromptSupport.resolvePassOutputTokenCap(
                transcriptChars = formattedTranscript.length,
                maxBudgetTokens = budget.singlePassMaxTokens,
                hasTemplate = template != null
            )
            val requiredTokens = if (!needsChunking) {
                (singlePassPromptPreviewChars / 3.2f).toInt() + proportionalSingleMaxTokens + 256
            } else {
                ((budget.chunkSizeChars + 900) / 3.2f).toInt() + budget.synthesisMaxTokens + 256
            }
            var rightSizedContext = when {
                requiredTokens <= 1900 -> 2048
                requiredTokens <= 2900 -> 3072
                requiredTokens <= 3900 -> 4096
                requiredTokens <= 5800 -> 6144
                else -> budget.maxContextLength
            }.coerceAtMost(budget.maxContextLength)

            val modelLabel: String
            val byoKey: String
            val postLoadProgressStart: Float

            // Pre-compute overall run time estimate for synchronized initial countdown
            val estimatedWorkSecAfterLoad = estimateTotalWorkSeconds(
                needsChunking = needsChunking,
                promptChars = singlePassPromptPreviewChars,
                chunks = chunks,
                template = template,
                transcriptChars = formattedTranscript.length,
                calibration = calibration
            )

            if (useLocal) {
                val model = checkNotNull(llmModel) {
                    "Local LLM model should be resolved when local mode is active."
                }
                val path = model.localFilePath
                    ?: throw IllegalStateException("Selected LLM (${model.name}) has no local file path.")
                val alreadyWarm = localBridge.isLlamaModelWarm(path, rightSizedContext)
                if (!alreadyWarm) {
                    val loadSliceEnd = 0.12f
                    val estLoadSec = budget.estimatedColdLoadSec
                    val loadStartMs = System.currentTimeMillis()
                    val loadPhaseLabel = "Loading ${model.name}…"
                    tracker.emit(
                        stage = SummaryStage.LOADING_MODEL,
                        phaseLabel = loadPhaseLabel,
                        targetProgress = 0.03f,
                        estimatedRemainingSec = ceil(estLoadSec + estimatedWorkSecAfterLoad).toInt()
                    )
                    coroutineScope {
                        val loadTicker = launch {
                            while (isActive && !cancelRequested.get()) {
                                delay(420L)
                                val loadElapsed = (System.currentTimeMillis() - loadStartMs) / 1000f
                                val rawRatio = loadElapsed / estLoadSec.coerceAtLeast(1.2f)
                                val smoothRatio = (1f - exp(-rawRatio * 1.35f)).coerceIn(0.02f, 0.96f)
                                val p = 0.03f + smoothRatio * (loadSliceEnd - 0.03f)
                                val remLoad = (estLoadSec - loadElapsed).coerceAtLeast(1f)
                                tracker.emit(
                                    stage = SummaryStage.LOADING_MODEL,
                                    phaseLabel = loadPhaseLabel,
                                    targetProgress = p,
                                    estimatedRemainingSec = ceil(remLoad + estimatedWorkSecAfterLoad).toInt()
                                )
                            }
                        }
                        try {
                            localBridge.loadLlamaModel(path, rightSizedContext).getOrThrow()
                        } finally {
                            loadTicker.cancel()
                        }
                    }
                    repository.markModelLoaded(model)
                    postLoadProgressStart = loadSliceEnd
                } else {
                    postLoadProgressStart = 0.04f
                }
                // Re-sync chunking cleanly against the actual loaded context window (handles 2048 RAM fallback)
                val effectiveCtx = localBridge.activeLlamaContextLength().coerceIn(2048, rightSizedContext)
                rightSizedContext = effectiveCtx
                if (effectiveCtx < 3072 && formattedTranscript.length > 3_200) {
                    needsChunking = true
                    chunks = SummaryPromptSupport.splitTranscriptBoundarySafe(formattedTranscript, 2_800)
                }
                modelLabel = model.name
                byoKey = ""
            } else {
                byoKey = settingsRepository.getDecryptedByoApiKey()
                val isLocalLoopback = settings.byoBaseUrl.startsWith("http://127.0.0.1") ||
                    settings.byoBaseUrl.startsWith("http://localhost") ||
                    settings.byoBaseUrl.startsWith("http://10.0.2.2")
                if (byoKey.isBlank() && !isLocalLoopback) {
                    throw IllegalStateException(
                        "Cloud BYO API key is missing. Add your API key in Settings → Cloud BYO or switch Meeting Summary to Local On-Device."
                    )
                }
                modelLabel = "Cloud · ${settings.byoModelId}"
                postLoadProgressStart = 0.04f
            }

            val observedPrefillSamples = mutableListOf<Float>()
            val observedDecodeSamples = mutableListOf<Float>()

            val finalMarkdown = if (!needsChunking) {
                val passMaxTokens = if (useLocal) proportionalSingleMaxTokens else budget.singlePassMaxTokens
                val targetChars = minOf(
                    SummaryPromptSupport.estimateTargetSummaryChars(formattedTranscript.length, template).toFloat(),
                    passMaxTokens * 3.1f
                ).coerceAtLeast(240f)
                val userPrompt = SummaryPromptSupport.buildSinglePassUserPrompt(
                    meetingTitle = meeting.title,
                    durationLabel = durationLabel,
                    speakerRoster = speakerRoster,
                    bookmarksBlock = bookmarksBlock,
                    template = template,
                    formattedTranscript = formattedTranscript
                )
                val promptTokens = ((systemPrompt.length + userPrompt.length) / 3.8f).coerceAtLeast(64f)
                val estPrefillSec = (promptTokens / calibration.prefillTokensPerSec).coerceAtLeast(0.6f)
                val estDecodeSec = (targetChars / calibration.decodeCharsPerSec).coerceAtLeast(1.2f)
                val prefillWeight = (estPrefillSec / (estPrefillSec + estDecodeSec)).coerceIn(0.24f, 0.56f)
                val readEndProgress = postLoadProgressStart + (0.98f - postLoadProgressStart) * prefillWeight

                val passResult = runTimedPass(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = passMaxTokens,
                    contextLength = rightSizedContext,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    readStage = SummaryStage.READING_TRANSCRIPT,
                    readLabel = "Reading transcript…",
                    writeStage = SummaryStage.WRITING_SUMMARY,
                    writeLabel = "Writing summary…",
                    passStartProgress = postLoadProgressStart,
                    readEndProgress = readEndProgress,
                    passEndProgress = 0.988f,
                    expectedOutputChars = targetChars,
                    remainingWorkAfterPassSec = 0f,
                    calibration = calibration,
                    tracker = tracker
                )
                passResult.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                passResult.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                passResult.text
            } else {
                // Meetily-inspired gap-free Map-Reduce for long 30–90+ minute recordings
                val mapStart = postLoadProgressStart
                val mapEnd = 0.72f
                val slicePerChunk = (mapEnd - mapStart) / chunks.size.coerceAtLeast(1)
                val perChunkTargetChars = 760f
                val synthTargetChars = SummaryPromptSupport.estimateTargetSummaryChars(formattedTranscript.length, template).toFloat()
                val partialNotes = mutableListOf<String>()

                val estSynthSec = ((chunks.size * perChunkTargetChars + 900f) / 3.8f) / calibration.prefillTokensPerSec +
                    (synthTargetChars / calibration.decodeCharsPerSec)

                chunks.forEachIndexed { idx, chunkText ->
                    val chunkSystem = SummaryPromptSupport.buildChunkSystemPrompt(
                        template = template,
                        hasSpeakers = speakers.isNotEmpty()
                    )
                    val chunkUser = "Recording: ${meeting.title} ($durationLabel · Part ${idx + 1}/${chunks.size})\n$speakerRoster\n\n$chunkText"

                    val chunkStartP = mapStart + idx * slicePerChunk
                    val chunkEndP = mapStart + (idx + 1) * slicePerChunk
                    val chunkReadEndP = chunkStartP + slicePerChunk * 0.48f

                    val remainingChunksAfter = (chunks.size - 1 - idx).coerceAtLeast(0)
                    val estOneChunkSec = ((chunkText.length + 350) / 3.8f) / calibration.prefillTokensPerSec +
                        (perChunkTargetChars / calibration.decodeCharsPerSec)
                    val trailingSec = remainingChunksAfter * estOneChunkSec + estSynthSec

                    val chunkRes = runTimedPass(
                        useLocal = useLocal,
                        systemPrompt = chunkSystem,
                        userPrompt = chunkUser,
                        maxTokens = if (useLocal) 560 else 760,
                        contextLength = rightSizedContext,
                        byoBaseUrl = settings.byoBaseUrl,
                        byoModelId = settings.byoModelId,
                        byoApiKey = byoKey,
                        readStage = SummaryStage.READING_TRANSCRIPT,
                        readLabel = "Reading part ${idx + 1} of ${chunks.size}…",
                        writeStage = SummaryStage.ANALYZING_CHUNK,
                        writeLabel = "Extracting part ${idx + 1} of ${chunks.size}…",
                        passStartProgress = chunkStartP,
                        readEndProgress = chunkReadEndP,
                        passEndProgress = chunkEndP,
                        expectedOutputChars = perChunkTargetChars,
                        remainingWorkAfterPassSec = trailingSec,
                        calibration = calibration,
                        tracker = tracker
                    )
                    chunkRes.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                    chunkRes.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                    partialNotes.add("### Part ${idx + 1}\n${SummaryPromptSupport.sanitizeMarkdownOutput(chunkRes.text)}")
                }

                val combinedNotes = partialNotes.joinToString("\n\n")
                val synthesisPrompt = SummaryPromptSupport.buildSynthesisUserPrompt(
                    meetingTitle = meeting.title,
                    durationLabel = durationLabel,
                    speakerRoster = speakerRoster,
                    bookmarksBlock = bookmarksBlock,
                    template = template,
                    combinedNotes = combinedNotes
                )

                val synthRes = runTimedPass(
                    useLocal = useLocal,
                    systemPrompt = systemPrompt,
                    userPrompt = synthesisPrompt,
                    maxTokens = budget.synthesisMaxTokens,
                    contextLength = rightSizedContext,
                    byoBaseUrl = settings.byoBaseUrl,
                    byoModelId = settings.byoModelId,
                    byoApiKey = byoKey,
                    readStage = SummaryStage.ANALYZING_CHUNK,
                    readLabel = "Combining all ${chunks.size} parts…",
                    writeStage = SummaryStage.WRITING_SUMMARY,
                    writeLabel = "Writing final summary…",
                    passStartProgress = mapEnd,
                    readEndProgress = 0.80f,
                    passEndProgress = 0.988f,
                    expectedOutputChars = synthTargetChars,
                    remainingWorkAfterPassSec = 0f,
                    calibration = calibration,
                    tracker = tracker
                )
                synthRes.observedPrefillTokPerSec?.let { observedPrefillSamples.add(it) }
                synthRes.observedDecodeCharsPerSec?.let { observedDecodeSamples.add(it) }
                synthRes.text
            }

            if (cancelRequested.get()) {
                throw CancellationException("Summary generation canceled by user")
            }
            ensureActive()

            // Persist real measured hardware speed so future Reading Transcript & ETA predictions
            // automatically tighten to this exact phone & model.
            val avgPrefill = observedPrefillSamples.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val avgDecode = observedDecodeSamples.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            if (avgPrefill != null || avgDecode != null) {
                runCatching {
                    settingsRepository.recordModelSpeedSample(
                        modelBucket = budget.modelBucket,
                        observedPrefillTokensPerSec = avgPrefill,
                        observedDecodeCharsPerSec = avgDecode
                    )
                }
            }

            val sanitizedMarkdown = SummaryPromptSupport.sanitizeMarkdownOutput(finalMarkdown)
            if (sanitizedMarkdown.isBlank()) {
                throw IllegalStateException("The language model returned an empty summary. Try regenerating or switching models.")
            }
            val cleanedMarkdown = SummaryPromptSupport.groundAndVerifyTimestamps(
                markdown = sanitizedMarkdown,
                segments = transcript,
                durationMs = meeting.durationMs
            )

            val existingForTemplate = if (replaceExistingSummaries) {
                null
            } else {
                repository.getSummaryForMeetingAndTemplate(meetingId, effectiveTemplateId)
            }
            val entity = MeetingSummaryEntity(
                id = existingForTemplate?.id ?: 0L,
                meetingId = meetingId,
                templateId = effectiveTemplateId,
                templateTitle = effectiveTemplateTitle,
                markdownContent = cleanedMarkdown,
                modelUsed = modelLabel,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveSummary(entity, replaceExistingForMeeting = replaceExistingSummaries)
            settingsRepository.setDefaultSummaryTemplateId(effectiveTemplateId)
            tracker.emit(
                stage = SummaryStage.COMPLETE,
                phaseLabel = "Summary ready",
                targetProgress = 1.0f,
                estimatedRemainingSec = 0
            )
            Result.success(entity)
        } catch (ce: CancellationException) {
            localBridge.cancelLlamaGeneration()
            byoApiClient.cancelActiveCall()
            throw ce
        } catch (e: Exception) {
            if (cancelRequested.get()) {
                throw CancellationException("Summary generation canceled by user", e)
            }
            Log.e(TAG, "Meeting summarization failed", e)
            Result.failure(e)
        }
    }

    /**
     * Executes one prompt pass (prefill + token decode) with a continuously fluid, non-stalling
     * progress timeline:
     *  - A unified 120ms ticker runs across BOTH reading and writing so the bar, %, and countdown
     *    timer NEVER freeze even during long prompt prefills or slower local 4B decode bursts.
     *  - Live token deltas smoothly re-anchor progress & speed telemetry without abrupt leaps or
     *    stalling at a ceiling before completion.
     */
    private suspend fun runTimedPass(
        useLocal: Boolean,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        contextLength: Int,
        byoBaseUrl: String,
        byoModelId: String,
        byoApiKey: String,
        readStage: SummaryStage,
        readLabel: String,
        writeStage: SummaryStage,
        writeLabel: String,
        passStartProgress: Float,
        readEndProgress: Float,
        passEndProgress: Float,
        expectedOutputChars: Float,
        remainingWorkAfterPassSec: Float,
        calibration: ModelSpeedCalibration,
        tracker: UnifiedProgressTracker
    ): PassResult = coroutineScope {
        val passStartMs = System.currentTimeMillis()
        val promptTokens = ((systemPrompt.length + userPrompt.length) / 3.8f).coerceAtLeast(48f)
        val estPrefillSec = (promptTokens / calibration.prefillTokensPerSec).coerceAtLeast(0.6f)
        val initialDecodeSec = (expectedOutputChars / calibration.decodeCharsPerSec).coerceAtLeast(1.4f)

        val acc = StringBuilder()
        val stateLock = Any()
        var firstTokenAtMs = 0L
        var writeStartProgress = readEndProgress
        var observedPrefillRate: Float? = null
        var smoothedDecodeRate = calibration.decodeCharsPerSec
        var adaptiveExpectedChars = expectedOutputChars.coerceAtLeast(280f)
        var lastTokenAnchorProgress = passStartProgress
        var smoothedEtaSec = estPrefillSec + initialDecodeSec + remainingWorkAfterPassSec

        // Emit immediate start of Reading Transcript stage
        tracker.emit(
            stage = readStage,
            phaseLabel = readLabel,
            targetProgress = passStartProgress,
            estimatedRemainingSec = ceil(smoothedEtaSec).toInt()
        )

        // Unified continuous 420ms fluid ticker spanning BOTH prefill AND token decode without saturating UI
        val fluidTickerJob = launch {
            val readOverflowCeiling = (readEndProgress + (passEndProgress - readEndProgress) * 0.28f)
                .coerceAtMost(passEndProgress - 0.08f)

            while (isActive && !cancelRequested.get()) {
                delay(420L)
                val now = System.currentTimeMillis()
                val currentP = tracker.currentProgress

                val (stageToEmit, labelToEmit, nextProgress, nextEta) = synchronized(stateLock) {
                    if (firstTokenAtMs == 0L) {
                        // Reading / Prefill phase: linear climb through expected duration, then smooth
                        // asymptotic glide toward readOverflowCeiling so it NEVER hard-freezes.
                        val prefillElapsed = (now - passStartMs) / 1000f
                        val targetP = if (prefillElapsed <= estPrefillSec * 0.90f) {
                            val ratio = (prefillElapsed / estPrefillSec).coerceIn(0f, 0.90f)
                            passStartProgress + ratio * (readEndProgress - passStartProgress)
                        } else {
                            val over = (prefillElapsed - estPrefillSec * 0.90f).coerceAtLeast(0f)
                            val base = passStartProgress + 0.90f * (readEndProgress - passStartProgress)
                            val tau = (estPrefillSec * 1.45f).coerceAtLeast(2.4f)
                            val ease = 1f - exp(-over / tau)
                            base + ease * (readOverflowCeiling - base)
                        }
                        // Guarantee gentle visible creep if gap remains
                        val minFluidStep = ((readOverflowCeiling - currentP) * 0.045f).coerceAtLeast(0.001f)
                        val steppedP = maxOf(targetP, currentP + minFluidStep).coerceAtMost(readOverflowCeiling)

                        // Keep prefill tail floor proportional so countdown does not drop to 1s then spike up on token #1
                        val remPrefill = if (prefillElapsed < estPrefillSec) {
                            (estPrefillSec - prefillElapsed).coerceAtLeast(1.2f)
                        } else {
                            (estPrefillSec * 0.40f / (1f + (prefillElapsed - estPrefillSec) / estPrefillSec.coerceAtLeast(2f)))
                                .coerceAtLeast(maxOf(1.5f, estPrefillSec * 0.16f))
                        }
                        val rawEta = remPrefill + initialDecodeSec + remainingWorkAfterPassSec
                        smoothedEtaSec = smoothedEtaSec * 0.78f + rawEta * 0.22f

                        Quad(readStage, readLabel, steppedP, ceil(smoothedEtaSec).toInt())
                    } else {
                        // Writing / Decode phase: blend real token anchor with continuous gentle glide
                        val decodeElapsed = ((now - firstTokenAtMs) / 1000f).coerceAtLeast(0.12f)
                        val generated = acc.length.toFloat()

                        if (decodeElapsed >= 0.45f && generated >= 18f) {
                            val liveRate = (generated / decodeElapsed).coerceIn(5f, 1000f)
                            smoothedDecodeRate = smoothedDecodeRate * 0.80f + liveRate * 0.20f
                        }

                        // Softly expand expected chars only when output nears estimate, leaving breathing room
                        if (generated > adaptiveExpectedChars * 0.86f) {
                            adaptiveExpectedChars = maxOf(adaptiveExpectedChars, generated * 1.16f)
                        }

                        val writeSpan = (passEndProgress - writeStartProgress).coerceAtLeast(0.04f)
                        val tokenFraction = (generated / adaptiveExpectedChars).coerceIn(0.01f, 0.96f)
                        val tokenAnchoredP = writeStartProgress + tokenFraction * writeSpan
                        lastTokenAnchorProgress = maxOf(lastTokenAnchorProgress, tokenAnchoredP)

                        // Always creep forward gently toward passEndProgress if waiting on a slow token burst
                        val remainingGap = (passEndProgress - currentP).coerceAtLeast(0f)
                        val gentleCreep = (remainingGap * 0.022f).coerceIn(0.0004f, 0.0045f)
                        val desiredP = maxOf(lastTokenAnchorProgress, currentP + gentleCreep)
                            .coerceAtMost(passEndProgress)
                        // Cap per-tick jump so progress glides silky-smooth without sudden lurches
                        val steppedP = (currentP + (desiredP - currentP).coerceAtMost(0.024f))
                            .coerceAtMost(passEndProgress)

                        // Sync countdown timer smoothly from live decode pace + remaining gap
                        val remainingChars = (adaptiveExpectedChars - generated).coerceAtLeast(18f)
                        val rawDecodeRem = remainingChars / smoothedDecodeRate.coerceAtLeast(4f)
                        val rawEta = (rawDecodeRem + remainingWorkAfterPassSec).coerceAtLeast(1f)
                        smoothedEtaSec = smoothedEtaSec * 0.76f + rawEta * 0.24f

                        Quad(writeStage, writeLabel, steppedP, ceil(smoothedEtaSec).toInt())
                    }
                }

                tracker.emit(
                    stage = stageToEmit,
                    phaseLabel = labelToEmit,
                    targetProgress = nextProgress,
                    estimatedRemainingSec = nextEta
                )
            }
        }

        val handleDelta: (String) -> Unit = { delta ->
            val now = System.currentTimeMillis()
            synchronized(stateLock) {
                if (firstTokenAtMs == 0L) {
                    firstTokenAtMs = now
                    val actualPrefillSec = ((now - passStartMs) / 1000f).coerceAtLeast(0.15f)
                    observedPrefillRate = (promptTokens / actualPrefillSec).coerceIn(4f, 1200f)
                    writeStartProgress = maxOf(tracker.currentProgress, readEndProgress)
                        .coerceAtMost(passEndProgress - 0.06f)
                }
                acc.append(delta)
            }
        }

        val generatedText = try {
            if (useLocal) {
                localBridge.generateLlamaChatStream(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    contextLength = contextLength,
                    onToken = handleDelta
                ).getOrThrow()
            } else {
                byoApiClient.generateChatCompletionStream(
                    baseUrl = byoBaseUrl,
                    modelId = byoModelId,
                    apiKey = byoApiKey,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    onToken = handleDelta
                ).getOrThrow()
            }
        } finally {
            fluidTickerJob.cancel()
        }

        val finalDecodeRate = synchronized(stateLock) {
            if (firstTokenAtMs > 0L && acc.length >= 40) {
                val totalDecodeSec = ((System.currentTimeMillis() - firstTokenAtMs) / 1000f).coerceAtLeast(0.2f)
                (acc.length.toFloat() / totalDecodeSec).coerceIn(6f, 1000f)
            } else {
                null
            }
        }

        PassResult(
            text = generatedText,
            observedPrefillTokPerSec = observedPrefillRate,
            observedDecodeCharsPerSec = finalDecodeRate
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun estimateTotalWorkSeconds(
        needsChunking: Boolean,
        promptChars: Int,
        chunks: List<String>,
        template: SummaryTemplateEntity?,
        transcriptChars: Int,
        calibration: ModelSpeedCalibration
    ): Float {
        val finalChars = SummaryPromptSupport.estimateTargetSummaryChars(transcriptChars, template).toFloat()
        return if (!needsChunking) {
            val prefillSec = (promptChars / 3.8f) / calibration.prefillTokensPerSec
            val decodeSec = finalChars / calibration.decodeCharsPerSec
            (prefillSec + decodeSec).coerceAtLeast(2f)
        } else {
            val perChunkPrefill = chunks.sumOf { ((it.length + 350) / 3.8).toInt() } / calibration.prefillTokensPerSec
            val perChunkDecode = (chunks.size * 760f) / calibration.decodeCharsPerSec
            val synthPrefill = ((chunks.size * 760f + 900f) / 3.8f) / calibration.prefillTokensPerSec
            val synthDecode = finalChars / calibration.decodeCharsPerSec
            (perChunkPrefill + perChunkDecode + synthPrefill + synthDecode).coerceAtLeast(4f)
        }
    }

    private fun resolveContextBudget(
        useLocal: Boolean,
        localModel: LocalModelEntity?,
        settings: AppSettings
    ): ContextBudget {
        if (!useLocal) {
            val ctx = settings.byoModelContextLength
            return when {
                ctx >= 64_000 -> ContextBudget(
                    modelBucket = "cloud",
                    maxContextLength = ctx,
                    maxSinglePassChars = 96_000,
                    chunkSizeChars = 48_000,
                    singlePassMaxTokens = 1600,
                    synthesisMaxTokens = 1800,
                    estimatedColdLoadSec = 0f
                )
                ctx >= 24_000 -> ContextBudget(
                    modelBucket = "cloud",
                    maxContextLength = ctx,
                    maxSinglePassChars = 48_000,
                    chunkSizeChars = 28_000,
                    singlePassMaxTokens = 1400,
                    synthesisMaxTokens = 1600,
                    estimatedColdLoadSec = 0f
                )
                else -> ContextBudget(
                    modelBucket = "cloud",
                    maxContextLength = 8192,
                    maxSinglePassChars = 36_000,
                    chunkSizeChars = 24_000,
                    singlePassMaxTokens = 1280,
                    synthesisMaxTokens = 1440,
                    estimatedColdLoadSec = 0f
                )
            }
        }

        val totalRamGb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        }.getOrDefault(6.0)

        val descriptor = "${localModel?.id.orEmpty()} ${localModel?.name.orEmpty()}".lowercase()
        val isLargeLocal = descriptor.contains("4b") || descriptor.contains("7b") || descriptor.contains("8b")
        val isSmallLocal = descriptor.contains("1.5b") || descriptor.contains("1b") || descriptor.contains("2b")

        return when {
            isLargeLocal && totalRamGb >= 7.2 -> ContextBudget(
                modelBucket = "large_4b",
                maxContextLength = 8192,
                maxSinglePassChars = 20_000,
                chunkSizeChars = 11_000,
                singlePassMaxTokens = 1024,
                synthesisMaxTokens = 1080,
                estimatedColdLoadSec = 4.2f
            )
            isLargeLocal -> ContextBudget(
                modelBucket = "large_4b",
                maxContextLength = 4096,
                maxSinglePassChars = 10_400,
                chunkSizeChars = 7_400,
                singlePassMaxTokens = 880,
                synthesisMaxTokens = 940,
                estimatedColdLoadSec = 4.2f
            )
            isSmallLocal -> ContextBudget(
                modelBucket = "small_2b",
                maxContextLength = 4096,
                maxSinglePassChars = 8_800,
                chunkSizeChars = 5_800,
                singlePassMaxTokens = 620,
                synthesisMaxTokens = 680,
                estimatedColdLoadSec = 2.0f
            )
            totalRamGb >= 7.2 -> ContextBudget(
                modelBucket = "mid_3b",
                maxContextLength = 6144,
                maxSinglePassChars = 15_000,
                chunkSizeChars = 8_600,
                singlePassMaxTokens = 940,
                synthesisMaxTokens = 980,
                estimatedColdLoadSec = 3.0f
            )
            else -> ContextBudget(
                modelBucket = "mid_3b",
                maxContextLength = 4096,
                maxSinglePassChars = 9_600,
                chunkSizeChars = 6_800,
                singlePassMaxTokens = 820,
                synthesisMaxTokens = 880,
                estimatedColdLoadSec = 3.0f
            )
        }
    }
}
