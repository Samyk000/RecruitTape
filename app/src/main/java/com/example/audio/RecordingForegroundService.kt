package com.example.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.StatFs
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RecruitTapeApp
import com.example.data.AudioArchiveFormat
import com.example.data.InferenceEngineMode
import com.example.data.MeetingEntity
import com.example.data.MeetingProcessingState
import com.example.data.ModelKind
import com.example.data.VadSegmentEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt

private const val TAG = "RecordingFgService"

class RecordingForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private val isPaused = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)
    private val isCanceled = AtomicBoolean(false)
    private val liveTranscriptEnabled = AtomicBoolean(true)
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeVad: EnergyZcrVad? = null
    private var currentElapsedMs: Long = 0L
    private val liveEntryIdGen = AtomicLong(1L)
    @Volatile
    private var lastCloudPartialElapsedMs: Long = 0L
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    @Volatile
    private var pausedByInterruption: Boolean = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (captureJob?.isActive == true && !isPaused.get() && !isStopping.get()) {
                    pausedByInterruption = true
                    isPaused.set(true)
                    RecordingStateHolder.resetAudioLevel()
                    RecordingStateHolder.update {
                        it.copy(
                            phase = RecordingPhase.PAUSED,
                            isSpeechDetected = false,
                            liveDraftText = "",
                            captureNotice = "Recording paused — another call or app took audio focus. Tap Resume when ready."
                        )
                    }
                    updateNotification(
                        paused = true,
                        elapsedMs = currentElapsedMs,
                        interrupted = true
                    )
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        RecordingNotificationHelper.createNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (captureJob?.isActive != true) {
                stopSelf()
            }
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START -> {
                if (captureJob?.isActive == true) return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val linkedJdId = intent.getLongExtra(EXTRA_LINKED_JD_ID, -1L).takeIf { it > 0 }
                val archiveFormat = intent.getStringExtra(EXTRA_ARCHIVE_FORMAT) ?: AudioArchiveFormat.M4A_AAC
                val vadThresholdDb = intent.getFloatExtra(EXTRA_VAD_THRESHOLD_DB, -35f)
                val liveEnabled = intent.getBooleanExtra(EXTRA_LIVE_TRANSCRIPT_ENABLED, true)

                startRecordingSession(
                    requestedTitle = title,
                    linkedJdId = linkedJdId,
                    archiveFormat = archiveFormat,
                    vadThresholdDb = vadThresholdDb,
                    liveEnabled = liveEnabled
                )
            }
            ACTION_PAUSE -> {
                pausedByInterruption = false
                isPaused.set(true)
                RecordingStateHolder.resetAudioLevel()
                RecordingStateHolder.update {
                    it.copy(phase = RecordingPhase.PAUSED, isSpeechDetected = false, liveDraftText = "")
                }
                updateNotification(paused = true, elapsedMs = currentElapsedMs, interrupted = false)
            }
            ACTION_RESUME -> {
                pausedByInterruption = false
                requestRecordingAudioFocus()
                isPaused.set(false)
                RecordingStateHolder.update {
                    it.copy(
                        phase = RecordingPhase.RECORDING,
                        captureNotice = if (it.captureNotice?.contains("audio focus", ignoreCase = true) == true) {
                            null
                        } else {
                            it.captureNotice
                        }
                    )
                }
                updateNotification(paused = false, elapsedMs = currentElapsedMs, interrupted = false)
            }
            ACTION_BOOKMARK -> {
                activeVad?.markBookmark(currentElapsedMs)
                RecordingStateHolder.update { it.copy(bookmarkCount = it.bookmarkCount + 1) }
            }
            ACTION_SET_LIVE_TRANSCRIPT -> {
                val enabled = intent.getBooleanExtra(EXTRA_LIVE_TRANSCRIPT_ENABLED, true)
                liveTranscriptEnabled.set(enabled)
                RecordingStateHolder.update {
                    it.copy(
                        liveDraftText = if (enabled) it.liveDraftText else "",
                        liveTranscriptStatus = if (enabled) "Listening…" else "Off"
                    )
                }
            }
            ACTION_CANCEL -> {
                isCanceled.set(true)
                isStopping.set(true)
            }
            ACTION_STOP -> {
                isCanceled.set(false)
                isStopping.set(true)
            }
        }
        return START_NOT_STICKY
    }

    private fun startRecordingSession(
        requestedTitle: String,
        linkedJdId: Long?,
        archiveFormat: String,
        vadThresholdDb: Float,
        liveEnabled: Boolean
    ) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Microphone permission is required to record."
                )
            }
            stopSelf()
            return
        }

        if (!hasSufficientStorage(MIN_START_STORAGE_BYTES)) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Device storage is very low (< 80 MB free). Free up space before recording."
                )
            }
            stopSelf()
            return
        }

        val notification = buildNotification(paused = false, elapsedMs = 0L, interrupted = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        acquireWakeLock()
        requestRecordingAudioFocus()
        pausedByInterruption = false
        isPaused.set(false)
        isStopping.set(false)
        isCanceled.set(false)
        liveTranscriptEnabled.set(liveEnabled)
        currentElapsedMs = 0L

        val timestampLabel = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date())
        val meetingTitle = requestedTitle.trim().ifEmpty { "Meeting — $timestampLabel" }

        captureJob = serviceScope.launch {
            runCaptureLoop(
                meetingTitle = meetingTitle,
                linkedJdId = linkedJdId,
                archiveFormat = archiveFormat,
                vadThresholdDb = vadThresholdDb
            )
        }
    }

    private data class LiveChunk(
        val timestampMs: Long,
        val pcm16kSamples: ShortArray,
        val isFinal: Boolean
    )

    private suspend fun runCaptureLoop(
        meetingTitle: String,
        linkedJdId: Long?,
        archiveFormat: String,
        vadThresholdDb: Float
    ) {
        val setup = createOptimalAudioRecord()
        if (setup == null) {
            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Unable to initialize microphone hardware on this device."
                )
            }
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val (audioRecord, sampleRateHz, sourceLabel, minBufferBytes) = setup

        val recordingsDir = File(filesDir, "recordings").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val pcm16kFile = File(recordingsDir, "meeting_${stamp}_16k.wav")

        var effectiveFormat = archiveFormat
        val archiveFile = if (effectiveFormat == AudioArchiveFormat.M4A_AAC) {
            File(recordingsDir, "meeting_${stamp}.m4a")
        } else {
            File(recordingsDir, "meeting_${stamp}_archival.wav")
        }

        // Use sensitive room/laptop speech threshold so softer laptop speakers are never treated as silence
        val effectiveVadDb = minOf(vadThresholdDb, -42f)
        val vad = EnergyZcrVad(baseThresholdDb = effectiveVadDb)
        activeVad = vad

        val pcm16kWriter = WavFileWriter(pcm16kFile, sampleRateHz = 16000, channels = 1)
        var wavArchivalWriter: WavFileWriter? = null
        var m4aEncoder: M4aAacEncoder? = null

        if (effectiveFormat == AudioArchiveFormat.M4A_AAC) {
            m4aEncoder = runCatching {
                M4aAacEncoder(archiveFile, sampleRateHz = sampleRateHz, channels = 1)
            }.onFailure { err ->
                Log.w(TAG, "AAC encoder unavailable, falling back to lossless WAV archival", err)
                effectiveFormat = AudioArchiveFormat.WAV_PCM
            }.getOrNull()
        }
        val finalArchiveFile = if (effectiveFormat == AudioArchiveFormat.WAV_PCM && m4aEncoder == null) {
            val fallbackWav = File(recordingsDir, "meeting_${stamp}_archival.wav")
            wavArchivalWriter = WavFileWriter(fallbackWav, sampleRateHz = sampleRateHz, channels = 1)
            fallbackWav
        } else {
            archiveFile
        }

        // Launch Live Transcript worker with conflated partial stream (word-by-word) + generous final commit queue
        val livePartialChannel = Channel<LiveChunk>(capacity = Channel.CONFLATED)
        val liveFinalChannel = Channel<LiveChunk>(capacity = 16)
        val liveWorkerJob = serviceScope.launch(Dispatchers.IO) {
            runLiveTranscriptWorker(livePartialChannel, liveFinalChannel)
        }

        RecordingStateHolder.resetAudioLevel()
        RecordingStateHolder.update {
            RecordingTelemetry(
                phase = RecordingPhase.RECORDING,
                title = meetingTitle,
                sampleRateHz = sampleRateHz,
                aecBypassed = true,
                audioSourceLabel = sourceLabel,
                audioFormat = effectiveFormat,
                captureNotice = null,
                liveTranscriptLines = emptyList(),
                liveDraftText = "",
                liveTranscriptStatus = if (liveTranscriptEnabled.get()) "Listening…" else "Off",
                linkedJdId = linkedJdId
            )
        }

        val readChunkSamples = (sampleRateHz / 20).coerceAtLeast(minBufferBytes / 2) // ~50ms frame
        val micBuffer = ShortArray(readChunkSamples)
        val mixedBuffer = ShortArray(readChunkSamples)

        // Far-end soft-knee AGC envelope follower for speakerphone clarity
        var agcGain = 1.0f
        var smoothedAmplitude = 0f
        var smoothedLowBand = 0f
        var smoothedMidBand = 0f
        var smoothedHighBand = 0f
        var lastEmittedSec = -1L
        var lastEmittedSpeech = false
        var lastEmittedVadCount = -1
        var lastEmittedClipping = false

        // Rolling live transcript speech accumulator (16kHz mono) — emits live word snapshots ~every 650ms
        val liveSpeechBuf = ShortChunkAccumulator(maxSamples = 16000 * 8)
        val preRollBuf = ShortRingPreRoll(capacity = 16000 / 3) // ~330ms pre-roll
        var chunkStartMs = 0L
        var speechInChunkMs = 0L
        var trailingSilenceMs = 0L
        var lastPartialSentElapsedMs = 0L

        var recordedSamples = 0L
        var speechAccumMs = 0L
        var lastNotifUpdateMs = 0L
        var lastStorageCheckMs = 0L
        var consecutiveReadErrors = 0
        var finalNoticeAfterStop: String? = null

        try {
            audioRecord.startRecording()

            while (serviceScope.isActive && !isStopping.get()) {
                val readCount = audioRecord.read(micBuffer, 0, micBuffer.size)
                if (readCount < 0) {
                    consecutiveReadErrors++
                    Log.w(TAG, "AudioRecord.read returned error code $readCount (attempt $consecutiveReadErrors)")
                    if (consecutiveReadErrors >= 5) {
                        finalNoticeAfterStop = "Microphone disconnected — saved all audio captured so far."
                        break
                    }
                    delay(40L)
                    continue
                }
                if (readCount == 0) {
                    delay(15L)
                    continue
                }
                consecutiveReadErrors = 0

                if (isPaused.get()) {
                    continue
                }

                // Gentle far-end voice leveler for room / laptop speakers (lifts quiet far-end voices up to +8 dB)
                agcGain = applyGentleVoiceLeveler(micBuffer, mixedBuffer, readCount, agcGain)
                val activeOutputBuffer: ShortArray = mixedBuffer

                // Write intact original audio (never strip silence)
                m4aEncoder?.writeSamples(activeOutputBuffer, readCount)
                wavArchivalWriter?.writeSamples(activeOutputBuffer, readCount)

                // Resample and write 16 kHz mono WAV track for Whisper / Parakeet
                val resampled = PcmResampler.downsampleTo16k(activeOutputBuffer, readCount, sampleRateHz)
                pcm16kWriter.writeSamples(resampled, resampled.size)

                val frameDurationMs = (readCount * 1000L) / sampleRateHz
                recordedSamples += readCount
                val elapsedMs = (recordedSamples * 1000L) / sampleRateHz
                currentElapsedMs = elapsedMs

                val analysis = vad.processFrame(activeOutputBuffer, readCount, elapsedMs)
                if (analysis.isSpeech) {
                    speechAccumMs += frameDurationMs
                }

                // Feed rolling word-by-word partial snapshots + clean final commits (zero mic contention)
                if (liveTranscriptEnabled.get()) {
                    if (analysis.isSpeech) {
                        if (liveSpeechBuf.size == 0) {
                            chunkStartMs = (elapsedMs - 260L).coerceAtLeast(0L)
                            liveSpeechBuf.appendAll(preRollBuf.snapshot())
                            // Prime timestamp so first partial triggers immediately once ~300ms of speech arrives
                            lastPartialSentElapsedMs = (elapsedMs - 260L).coerceAtLeast(0L)
                        }
                        liveSpeechBuf.append(resampled)
                        speechInChunkMs += frameDurationMs
                        trailingSilenceMs = 0L
                    } else {
                        preRollBuf.push(resampled)
                        if (liveSpeechBuf.size > 0) {
                            liveSpeechBuf.append(resampled)
                            trailingSilenceMs += frameDurationMs
                        }
                    }

                    val reachedNaturalPause = speechInChunkMs >= 320L && trailingSilenceMs >= 440L
                    val reachedMaxChunk = speechInChunkMs >= 5_500L
                    if ((reachedNaturalPause || reachedMaxChunk) && liveSpeechBuf.size >= 5_600) {
                        // On mid-sentence max-chunk cut, retain 220ms overlap so words are never chopped in half
                        val pcmCopy = if (reachedMaxChunk && !reachedNaturalPause) {
                            liveSpeechBuf.toShortArrayKeepingTail(tailSamples = 3_520)
                        } else {
                            liveSpeechBuf.toShortArrayAndReset()
                        }
                        val ts = chunkStartMs
                        chunkStartMs = (elapsedMs - 220L).coerceAtLeast(0L)
                        speechInChunkMs = if (reachedMaxChunk && !reachedNaturalPause) 220L else 0L
                        trailingSilenceMs = 0L
                        lastPartialSentElapsedMs = elapsedMs
                        liveFinalChannel.trySend(
                            LiveChunk(timestampMs = ts, pcm16kSamples = pcmCopy, isFinal = true)
                        )
                    } else if (liveSpeechBuf.size >= 4_000 &&
                        speechInChunkMs >= 200L &&
                        trailingSilenceMs < 400L &&
                        elapsedMs - lastPartialSentElapsedMs >= 300L
                    ) {
                        lastPartialSentElapsedMs = elapsedMs
                        livePartialChannel.trySend(
                            LiveChunk(
                                timestampMs = chunkStartMs,
                                pcm16kSamples = liveSpeechBuf.snapshot(),
                                isFinal = false
                            )
                        )
                    } else if (liveSpeechBuf.size > 0 && trailingSilenceMs >= 1_050L && speechInChunkMs < 320L) {
                        // Drop brief ambient clicks/coughs
                        liveSpeechBuf.reset()
                        speechInChunkMs = 0L
                        trailingSilenceMs = 0L
                        RecordingStateHolder.updateLiveDraft("")
                    }
                } else if (liveSpeechBuf.size > 0) {
                    liveSpeechBuf.reset()
                    speechInChunkMs = 0L
                    trailingSilenceMs = 0L
                    RecordingStateHolder.updateLiveDraft("")
                }

                // Detect clipping (>96% full scale)
                var maxAbs = 0
                for (i in 0 until readCount step 4) {
                    val a = abs(activeOutputBuffer[i].toInt())
                    if (a > maxAbs) maxAbs = a
                }
                val clipping = maxAbs >= 31_400

                // Fast lock-free 20Hz audio envelope for the Liquid Glass orb (zero Compose recompositions!)
                val rawAmp = analysis.normalizedLevel.coerceIn(0f, 1f)
                val ampAlpha = if (rawAmp > smoothedAmplitude) 0.56f else 0.22f
                smoothedAmplitude += (rawAmp - smoothedAmplitude) * ampAlpha

                // Lightweight 3-zone temporal/energy split with zero allocations
                val third = (readCount / 3).coerceAtLeast(1)
                var sumSq0 = 0.0
                var sumSq1 = 0.0
                var sumSq2 = 0.0
                var count0 = 0
                var count1 = 0
                var count2 = 0
                var diffEnergy = 0.0
                var prevSample = 0.0
                var idx = 0
                while (idx < readCount) {
                    val s = activeOutputBuffer[idx].toDouble() / 32768.0
                    val sq = s * s
                    when {
                        idx < third -> {
                            sumSq0 += sq
                            count0++
                        }
                        idx < third * 2 -> {
                            sumSq1 += sq
                            count1++
                        }
                        else -> {
                            sumSq2 += sq
                            count2++
                        }
                    }
                    val d = s - prevSample
                    diffEnergy += d * d
                    prevSample = s
                    idx += 3
                }
                val rawLow = if (count0 > 0) (sqrt(sumSq0 / count0).toFloat() * 5.0f).coerceIn(0f, 1f) else rawAmp
                val rawMid = if (count1 > 0) (sqrt(sumSq1 / count1).toFloat() * 5.2f).coerceIn(0f, 1f) else rawAmp
                val rawHigh = if (count2 > 0) {
                    val highEstimate = sqrt(diffEnergy / (count0 + count1 + count2).coerceAtLeast(1)).toFloat() * 4.8f
                    ((sqrt(sumSq2 / count2).toFloat() * 3.0f) + highEstimate * 0.65f).coerceIn(0f, 1f)
                } else {
                    rawAmp
                }
                smoothedLowBand += (rawLow - smoothedLowBand) * (if (rawLow > smoothedLowBand) 0.55f else 0.24f)
                smoothedMidBand += (rawMid - smoothedMidBand) * (if (rawMid > smoothedMidBand) 0.55f else 0.24f)
                smoothedHighBand += (rawHigh - smoothedHighBand) * (if (rawHigh > smoothedHighBand) 0.58f else 0.24f)

                RecordingStateHolder.updateAudioLevel(
                    LiveAudioLevel(
                        amplitude = smoothedAmplitude,
                        lowBand = smoothedLowBand,
                        midBand = smoothedMidBand,
                        highBand = smoothedHighBand
                    )
                )

                // Throttle main UI StateFlow updates to ~1 Hz (on second tick) or immediate discrete transitions
                val elapsedSec = elapsedMs / 1000L
                val shouldEmitUiState = elapsedSec != lastEmittedSec ||
                    analysis.isSpeech != lastEmittedSpeech ||
                    analysis.segmentCount != lastEmittedVadCount ||
                    clipping != lastEmittedClipping

                if (shouldEmitUiState) {
                    lastEmittedSec = elapsedSec
                    lastEmittedSpeech = analysis.isSpeech
                    lastEmittedVadCount = analysis.segmentCount
                    lastEmittedClipping = clipping
                    RecordingStateHolder.update { state ->
                        state.copy(
                            elapsedMs = elapsedMs,
                            speechMs = speechAccumMs,
                            currentRmsDb = analysis.rmsDb,
                            peakRmsDb = maxOf(state.peakRmsDb, analysis.rmsDb),
                            isSpeechDetected = analysis.isSpeech,
                            isClipping = clipping,
                            liveAmplitude = smoothedAmplitude,
                            vadSegmentCount = analysis.segmentCount
                        )
                    }
                }

                if (elapsedMs - lastNotifUpdateMs >= 1000L) {
                    lastNotifUpdateMs = elapsedMs
                    updateNotification(paused = false, elapsedMs = elapsedMs, interrupted = false)
                }

                // Continuous low-storage watchdog every 15s: auto-stop & flush safely before ENOSPC
                if (elapsedMs - lastStorageCheckMs >= 15_000L) {
                    lastStorageCheckMs = elapsedMs
                    if (!hasSufficientStorage(MIN_ACTIVE_STORAGE_BYTES)) {
                        finalNoticeAfterStop = "Storage critically low (< 50 MB) — recording was safely stopped and saved."
                        isStopping.set(true)
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio capture error", e)
            RecordingStateHolder.update {
                it.copy(errorMessage = "Recording interrupted: ${e.localizedMessage ?: "Audio I/O error"}")
            }
        } finally {
            val wasCanceled = isCanceled.get()
            if (!wasCanceled) {
                RecordingStateHolder.update { it.copy(phase = RecordingPhase.SAVING) }
            }

            livePartialChannel.close()
            liveFinalChannel.close()
            liveWorkerJob.cancel()
            runCatching { audioRecord.stop() }
            runCatching { audioRecord.release() }
            runCatching { m4aEncoder?.close() }
            runCatching { wavArchivalWriter?.close() }
            runCatching { pcm16kWriter.close() }
            activeVad = null

            val totalMs = (recordedSamples * 1000L) / sampleRateHz
            val savedId = if (!wasCanceled && totalMs >= 500L) {
                val vadWindows = vad.finalizeSegments(totalMs)
                val repo = (application as RecruitTapeApp).container.repository
                val meeting = MeetingEntity(
                    title = meetingTitle,
                    createdAt = stamp,
                    durationMs = totalMs,
                    speechDurationMs = vadWindows.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) },
                    archiveFilePath = finalArchiveFile.absolutePath,
                    pcm16kFilePath = pcm16kFile.absolutePath,
                    audioFormat = effectiveFormat,
                    sampleRateHz = sampleRateHz,
                    linkedJdId = linkedJdId,
                    processingState = MeetingProcessingState.RECORDED,
                    processingMessage = "${vadWindows.size} speech segments indexed"
                )
                val entities = vadWindows.map {
                    VadSegmentEntity(
                        meetingId = 0L,
                        startMs = it.startMs,
                        endMs = it.endMs,
                        avgRmsDb = it.avgRmsDb,
                        isBookmarked = it.isBookmarked
                    )
                }
                repo.saveCompletedRecording(meeting, entities)
            } else {
                // Canceled or too short: discard temp files cleanly
                runCatching { finalArchiveFile.delete() }
                runCatching { pcm16kFile.delete() }
                null
            }

            RecordingStateHolder.resetAudioLevel()
            RecordingStateHolder.update {
                RecordingTelemetry(
                    phase = RecordingPhase.IDLE,
                    lastSavedMeetingId = savedId,
                    lastSavedMeetingTitle = if (savedId != null) meetingTitle else "",
                    lastSavedDurationMs = if (savedId != null) totalMs else 0L,
                    audioFormat = effectiveFormat,
                    captureNotice = finalNoticeAfterStop,
                    linkedJdId = linkedJdId
                )
            }
            abandonRecordingAudioFocus()
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /**
     * Background rolling live-word transcriber for the Record screen's minimal Live Transcript drawer.
     * Prioritizes finalized utterances over conflated partial snapshots so words appear continuously
     * as the user speaks without ever backlogging on slower devices.
     */
    private suspend fun runLiveTranscriptWorker(
        partialChannel: Channel<LiveChunk>,
        finalChannel: Channel<LiveChunk>
    ) {
        val container = (application as RecruitTapeApp).container

        // Wait cleanly if Live Transcript starts OFF; warms up lazily the instant the user turns it ON
        while (!liveTranscriptEnabled.get() && !isStopping.get()) {
            delay(180L)
        }
        if (isStopping.get()) return

        val settings = container.settingsRepository.getCurrentSettings()
        val useLocal = settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE
        var readyVoiceKind: String? = null
        var cloudKey = ""

        if (useLocal) {
            val voiceModel = container.repository.resolveLocalVoiceModel(settings.selectedLocalVoiceModelId)
            val modelPath = voiceModel?.localFilePath
            if (voiceModel == null || modelPath.isNullOrBlank()) {
                RecordingStateHolder.update {
                    it.copy(liveTranscriptStatus = "Download a voice model in Settings for live captions")
                }
                return
            }
            RecordingStateHolder.update {
                it.copy(liveTranscriptStatus = "Warming up ${voiceModel.name}…")
            }
            val loaded = if (voiceModel.kind == ModelKind.PARAKEET_ONNX) {
                container.localBridge.loadParakeetModel(modelPath)
            } else {
                container.localBridge.loadWhisperModel(modelPath)
            }
            if (loaded.isFailure) {
                RecordingStateHolder.update {
                    it.copy(liveTranscriptStatus = "Live captions unavailable (full transcript still runs on Stop)")
                }
                return
            }
            container.repository.markModelLoaded(voiceModel)
            readyVoiceKind = voiceModel.kind
        } else {
            cloudKey = container.settingsRepository.getDecryptedByoApiKey()
            val isLocalLoopback = settings.byoSttBaseUrl.startsWith("http://127.0.0.1") ||
                settings.byoSttBaseUrl.startsWith("http://localhost") ||
                settings.byoSttBaseUrl.startsWith("http://10.0.2.2")
            if (cloudKey.isBlank() && !isLocalLoopback) {
                RecordingStateHolder.update {
                    it.copy(liveTranscriptStatus = "Add Cloud API key in Settings for live captions")
                }
                return
            }
        }

        RecordingStateHolder.update {
            it.copy(liveTranscriptStatus = if (liveTranscriptEnabled.get()) "Listening…" else "Off")
        }

        val tempDir = File(cacheDir, "live_chunks").apply { mkdirs() }
        while (!isStopping.get()) {
            // Prioritize finalized commits over rolling partials
            val nextChunk = finalChannel.tryReceive().getOrNull() ?: try {
                select<LiveChunk?> {
                    finalChannel.onReceiveCatching { it.getOrNull() }
                    partialChannel.onReceiveCatching { it.getOrNull() }
                }
            } catch (_: Exception) {
                null
            } ?: break

            if (!liveTranscriptEnabled.get() || isStopping.get()) {
                RecordingStateHolder.updateLiveDraft("")
                continue
            }

            // Skip stale partials if a final commit is already waiting
            if (!nextChunk.isFinal && finalChannel.tryReceive().getOrNull()?.let { pendingFinal ->
                    processLiveChunk(
                        chunk = pendingFinal,
                        tempDir = tempDir,
                        useLocal = useLocal,
                        readyVoiceKind = readyVoiceKind,
                        sttBaseUrl = settings.byoSttBaseUrl,
                        sttModelId = settings.byoSttModelId,
                        cloudKey = cloudKey,
                        container = container
                    )
                    true
                } == true
            ) {
                continue
            }

            processLiveChunk(
                chunk = nextChunk,
                tempDir = tempDir,
                useLocal = useLocal,
                readyVoiceKind = readyVoiceKind,
                sttBaseUrl = settings.byoSttBaseUrl,
                sttModelId = settings.byoSttModelId,
                cloudKey = cloudKey,
                container = container
            )
        }
    }

    private suspend fun processLiveChunk(
        chunk: LiveChunk,
        tempDir: File,
        useLocal: Boolean,
        readyVoiceKind: String?,
        sttBaseUrl: String,
        sttModelId: String,
        cloudKey: String,
        container: com.example.AppContainer
    ) {
        val wavFile = File(tempDir, "live_${System.currentTimeMillis()}.wav")
        try {
            WavFileWriter(wavFile, sampleRateHz = 16000, channels = 1).use { writer ->
                writer.writeSamples(chunk.pcm16kSamples, chunk.pcm16kSamples.size)
            }
            val rawText = if (useLocal) {
                when (readyVoiceKind) {
                    ModelKind.PARAKEET_ONNX ->
                        container.localBridge.transcribeWavWithParakeet(wavFile.absolutePath).getOrNull()
                    else ->
                        container.localBridge.transcribeWavFile(wavFile.absolutePath).getOrNull()
                }
            } else {
                // For cloud STT, stream throttled partials (~1.4s cadence) once >=0.9s of speech is buffered
                if (!chunk.isFinal) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (chunk.pcm16kSamples.size < 14_400 || (now - lastCloudPartialElapsedMs) < 1_400L) {
                        return
                    }
                    lastCloudPartialElapsedMs = now
                }
                container.byoApiClient.transcribeWavSegment(
                    baseUrl = sttBaseUrl,
                    modelId = sttModelId,
                    apiKey = cloudKey,
                    wavFile = wavFile
                ).getOrNull()
            }
            val cleaned = sanitizeLiveCaptionText(rawText.orEmpty())
            if (chunk.isFinal) {
                if (cleaned.isNotBlank()) {
                    RecordingStateHolder.commitLiveTranscript(
                        LiveTranscriptEntry(
                            id = liveEntryIdGen.getAndIncrement(),
                            timestampMs = chunk.timestampMs,
                            text = cleaned
                        )
                    )
                } else {
                    RecordingStateHolder.updateLiveDraft("")
                }
            } else if (cleaned.isNotBlank()) {
                RecordingStateHolder.updateLiveDraft(cleaned)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Live caption chunk skipped", e)
        } finally {
            runCatching { wavFile.delete() }
            if (!isStopping.get()) {
                RecordingStateHolder.update {
                    it.copy(
                        liveTranscriptStatus = if (liveTranscriptEnabled.get()) "Listening…" else "Off"
                    )
                }
            }
        }
    }

    private data class AudioRecordSetup(
        val record: AudioRecord,
        val sampleRateHz: Int,
        val sourceLabel: String,
        val bufferSizeBytes: Int
    )

    /**
     * Prefers calibrated MIC (full hardware mic gain, zero VoIP echo-cancellation) with UNPROCESSED
     * as fallback, so laptop speakers and remote speakerphone voices are captured loudly and intact.
     */
    private fun createOptimalAudioRecord(): AudioRecordSetup? {
        val sources = listOf(
            MediaRecorder.AudioSource.MIC to "Room & Laptop Mic (AEC Off)",
            MediaRecorder.AudioSource.UNPROCESSED to "Speakerphone / Room (Raw)"
        )
        val rates = listOf(48000, 44100, 16000)

        for ((source, label) in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) continue
                val bufferSize = (minBuf * 4).coerceAtLeast(rate * 2 / 4)
                try {
                    val ar = AudioRecord(
                        source,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSize
                    )
                    if (ar.state == AudioRecord.STATE_INITIALIZED) {
                        return AudioRecordSetup(ar, rate, label, bufferSize)
                    } else {
                        ar.release()
                    }
                } catch (_: SecurityException) {
                    return null
                } catch (_: Exception) {
                    // Try next fallback configuration
                }
            }
        }
        return null
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RecruitTape::CaptureWakeLock").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun hasSufficientStorage(minBytes: Long): Boolean {
        return runCatching {
            val stats = StatFs(filesDir.absolutePath)
            stats.availableBytes >= minBytes
        }.getOrDefault(true)
    }

    private fun requestRecordingAudioFocus() {
        runCatching {
            val am = audioManager ?: (getSystemService(Context.AUDIO_SERVICE) as? AudioManager).also {
                audioManager = it
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        }
    }

    private fun abandonRecordingAudioFocus() {
        runCatching {
            val am = audioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        }
    }

    private fun updateNotification(
        paused: Boolean,
        elapsedMs: Long,
        interrupted: Boolean = pausedByInterruption
    ) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(paused, elapsedMs, interrupted))
    }

    private fun buildNotification(
        paused: Boolean,
        elapsedMs: Long,
        interrupted: Boolean = false
    ): Notification = RecordingNotificationHelper.buildNotification(
        context = this,
        paused = paused,
        elapsedMs = elapsedMs,
        interrupted = interrupted
    )

    override fun onDestroy() {
        abandonRecordingAudioFocus()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "recruittape_recording_channel"
        private const val NOTIFICATION_ID = 4041
        private const val MIN_START_STORAGE_BYTES = 80L * 1024L * 1024L // 80 MB
        private const val MIN_ACTIVE_STORAGE_BYTES = 50L * 1024L * 1024L // 50 MB

        const val ACTION_START = "com.example.action.START_RECORDING"
        const val ACTION_PAUSE = "com.example.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.example.action.RESUME_RECORDING"
        const val ACTION_BOOKMARK = "com.example.action.BOOKMARK_RECORDING"
        const val ACTION_SET_LIVE_TRANSCRIPT = "com.example.action.SET_LIVE_TRANSCRIPT"
        const val ACTION_CANCEL = "com.example.action.CANCEL_RECORDING"
        const val ACTION_STOP = "com.example.action.STOP_RECORDING"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_LINKED_JD_ID = "extra_linked_jd_id"
        const val EXTRA_ARCHIVE_FORMAT = "extra_archive_format"
        const val EXTRA_VAD_THRESHOLD_DB = "extra_vad_threshold_db"
        const val EXTRA_LIVE_TRANSCRIPT_ENABLED = "extra_live_transcript_enabled"

        fun startRecording(
            context: Context,
            title: String,
            linkedJdId: Long?,
            archiveFormat: String,
            vadThresholdDb: Float,
            liveTranscriptEnabled: Boolean = true
        ) {
            val intent = Intent(context, RecordingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                if (linkedJdId != null) putExtra(EXTRA_LINKED_JD_ID, linkedJdId)
                putExtra(EXTRA_ARCHIVE_FORMAT, archiveFormat)
                putExtra(EXTRA_VAD_THRESHOLD_DB, vadThresholdDb)
                putExtra(EXTRA_LIVE_TRANSCRIPT_ENABLED, liveTranscriptEnabled)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun setLiveTranscriptEnabled(context: Context, enabled: Boolean) {
            val intent = Intent(context, RecordingForegroundService::class.java).apply {
                action = ACTION_SET_LIVE_TRANSCRIPT
                putExtra(EXTRA_LIVE_TRANSCRIPT_ENABLED, enabled)
            }
            runCatching { context.startService(intent) }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, RecordingForegroundService::class.java).setAction(action)
            context.startService(intent)
        }
    }
}
