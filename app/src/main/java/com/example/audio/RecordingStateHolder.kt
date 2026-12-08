package com.example.audio

import androidx.compose.runtime.Immutable
import com.example.data.AudioArchiveFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicReference

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    SAVING
}

@Immutable
data class LiveAudioLevel(
    val amplitude: Float = 0f,
    val lowBand: Float = 0f,
    val midBand: Float = 0f,
    val highBand: Float = 0f
)

@Immutable
data class LiveTranscriptEntry(
    val id: Long,
    val timestampMs: Long,
    val text: String
)

@Immutable
data class RecordingTelemetry(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val title: String = "",
    val elapsedMs: Long = 0L,
    val speechMs: Long = 0L,
    val currentRmsDb: Float = -65f,
    val peakRmsDb: Float = -65f,
    val isSpeechDetected: Boolean = false,
    val isClipping: Boolean = false,
    val waveformBars: List<Float> = List(56) { 0.06f },
    val liveAmplitude: Float = 0f,
    val radialBands: List<Float> = List(16) { 0.06f },
    val vadSegmentCount: Int = 0,
    val bookmarkCount: Int = 0,
    val sampleRateHz: Int = 48000,
    val aecBypassed: Boolean = true,
    val audioSourceLabel: String = "UNPROCESSED (AEC Off)",
    val audioFormat: String = AudioArchiveFormat.M4A_AAC,
    val captureNotice: String? = null,
    val liveTranscriptLines: List<LiveTranscriptEntry> = emptyList(),
    val liveDraftText: String = "",
    val liveTranscriptStatus: String? = null,
    val linkedJdId: Long? = null,
    val lastSavedMeetingId: Long? = null,
    val lastSavedMeetingTitle: String = "",
    val lastSavedDurationMs: Long = 0L,
    val errorMessage: String? = null
)

object RecordingStateHolder {
    private val _telemetry = MutableStateFlow(RecordingTelemetry())
    val telemetry: StateFlow<RecordingTelemetry> = _telemetry.asStateFlow()

    // Lock-free 20Hz hot audio meter read strictly inside the Liquid Glass orb's draw/vsync loop (0 recompositions)
    private val _liveAudioLevel = AtomicReference(LiveAudioLevel())

    fun updateAudioLevel(level: LiveAudioLevel) {
        _liveAudioLevel.set(level)
    }

    fun currentAudioLevel(): LiveAudioLevel = _liveAudioLevel.get()

    fun resetAudioLevel() {
        _liveAudioLevel.set(LiveAudioLevel())
    }

    fun update(transform: (RecordingTelemetry) -> RecordingTelemetry) {
        _telemetry.update(transform)
    }

    fun updateLiveDraft(draftText: String) {
        val normalized = draftText.trim().replace(Regex("\\s+"), " ")
        _telemetry.update { state ->
            if (normalized.isEmpty()) {
                if (state.liveDraftText.isEmpty()) state else state.copy(liveDraftText = "")
            } else {
                // Strip any leading 1-5 words already committed at the end of recent lines
                val recentCommitted = state.liveTranscriptLines.takeLast(2).joinToString(" ") { it.text }
                val deduped = stripLeadingOverlap(recentCommitted, normalized)
                if (deduped.isEmpty()) {
                    state
                } else {
                    // Prevent jarring flicker when a noisy shorter partial momentarily truncates an in-flight clause
                    val prev = state.liveDraftText
                    val prevWords = if (prev.isBlank()) emptyList() else prev.split(' ')
                    val nextWords = deduped.split(' ')
                    val looksLikeTransientShrink = prevWords.size >= 3 &&
                        nextWords.size < prevWords.size &&
                        prevWords.take(nextWords.size).map(::normalizeWordToken) ==
                        nextWords.map(::normalizeWordToken)
                    if (looksLikeTransientShrink || prev == deduped) {
                        state
                    } else {
                        state.copy(liveDraftText = deduped)
                    }
                }
            }
        }
    }

    fun commitLiveTranscript(entry: LiveTranscriptEntry) {
        val cleanedText = entry.text.trim().replace(Regex("\\s+"), " ")
        if (cleanedText.isBlank()) {
            updateLiveDraft("")
            return
        }
        _telemetry.update { state ->
            val recentCommitted = state.liveTranscriptLines.takeLast(2).joinToString(" ") { it.text }
            val deduped = stripLeadingOverlap(recentCommitted, cleanedText)
            if (deduped.isBlank()) {
                state.copy(liveDraftText = "")
            } else {
                val updatedEntry = entry.copy(text = deduped)
                state.copy(
                    liveTranscriptLines = (state.liveTranscriptLines + updatedEntry).takeLast(160),
                    liveDraftText = ""
                )
            }
        }
    }

    private fun normalizeWordToken(word: String): String =
        word.lowercase().trim('.', ',', '!', '?', ';', ':', '"', '\'', '(', ')')

    private fun stripLeadingOverlap(prevText: String, nextText: String): String {
        if (prevText.isBlank() || nextText.isBlank()) return nextText.trim()
        val prevWords = prevText.trim().split(Regex("\\s+"))
        val nextWords = nextText.trim().split(Regex("\\s+"))
        val maxOverlap = minOf(5, prevWords.size, nextWords.size)
        for (k in maxOverlap downTo 1) {
            val tail = prevWords.takeLast(k).map(::normalizeWordToken)
            val head = nextWords.take(k).map(::normalizeWordToken)
            if (tail == head && tail.any { it.isNotEmpty() }) {
                return nextWords.drop(k).joinToString(" ").trim()
            }
        }
        return nextText.trim()
    }

    fun appendLiveTranscript(entry: LiveTranscriptEntry) {
        commitLiveTranscript(entry)
    }

    fun clearLiveTranscript() {
        _telemetry.update {
            it.copy(
                liveTranscriptLines = emptyList(),
                liveDraftText = "",
                liveTranscriptStatus = null
            )
        }
    }

    fun clearCaptureNotice() {
        _telemetry.update { it.copy(captureNotice = null) }
    }

    fun clearLastSaved() {
        _telemetry.update {
            it.copy(
                lastSavedMeetingId = null,
                lastSavedMeetingTitle = "",
                lastSavedDurationMs = 0L
            )
        }
    }

    fun clearError() {
        _telemetry.update { it.copy(errorMessage = null) }
    }
}
