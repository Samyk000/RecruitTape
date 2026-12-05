package com.example.ui.viewmodel

import android.app.Activity
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.RecordingPhase
import com.example.audio.RecordingStateHolder
import com.example.audio.RecordingTelemetry
import com.example.data.AppSettings
import com.example.data.AudioCaptureMode
import com.example.domain.AppSettingsStore
import com.example.domain.MeetingArchiveRepository
import com.example.domain.RecordingServiceGateway
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecorderViewModel(
    private val repository: MeetingArchiveRepository,
    private val settingsRepository: AppSettingsStore,
    private val recordingGateway: RecordingServiceGateway
) : ViewModel() {

    val telemetry: StateFlow<RecordingTelemetry> = RecordingStateHolder.telemetry

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    fun setCaptureMode(mode: AudioCaptureMode) {
        viewModelScope.launch { settingsRepository.setCaptureMode(mode) }
    }

    fun setLiveTranscriptEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLiveTranscriptEnabled(enabled) }
        val phase = telemetry.value.phase
        if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
            recordingGateway.setLiveTranscriptEnabled(enabled)
        }
    }

    fun dismissConsentChecklist() {
        viewModelScope.launch { settingsRepository.setShowConsentChecklist(false) }
    }

    fun restoreConsentChecklist() {
        viewModelScope.launch { settingsRepository.setShowConsentChecklist(true) }
    }

    fun startRecording(
        projectionResultCode: Int = Activity.RESULT_CANCELED,
        projectionData: Intent? = null
    ) {
        val currentSettings = settings.value
        recordingGateway.startRecording(
            title = "",
            archiveFormat = currentSettings.archiveFormat,
            vadThresholdDb = currentSettings.vadThresholdDb,
            captureMode = currentSettings.captureMode,
            liveTranscriptEnabled = currentSettings.liveTranscriptEnabled,
            projectionResultCode = projectionResultCode,
            projectionData = projectionData
        )
    }

    fun pauseRecording() = recordingGateway.pauseRecording()

    fun resumeRecording() = recordingGateway.resumeRecording()

    fun bookmarkMoment() = recordingGateway.bookmarkMoment()

    fun cancelRecording() = recordingGateway.cancelRecording()

    fun stopRecording() = recordingGateway.stopRecording()

    fun updateSavedMeetingTitle(meetingId: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            viewModelScope.launch {
                repository.renameMeeting(meetingId, cleaned)
            }
        }
    }

    fun clearSavedPrompt() {
        RecordingStateHolder.clearLastSaved()
    }

    fun discardSavedMeeting(meetingId: Long) {
        RecordingStateHolder.clearLastSaved()
        viewModelScope.launch {
            repository.deleteMeetingWithFiles(meetingId)
        }
    }

    fun clearCaptureNotice() {
        RecordingStateHolder.clearCaptureNotice()
    }

    fun clearError() {
        RecordingStateHolder.clearError()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RecorderViewModel(
                        container.repository,
                        container.settingsRepository,
                        container.recordingGateway
                    ) as T
                }
            }
    }
}
