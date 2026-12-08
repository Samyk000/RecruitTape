package com.example.audio

import android.content.Context
import com.example.domain.RecordingServiceGateway

class AndroidRecordingGateway(
    private val appContext: Context
) : RecordingServiceGateway {

    override fun startRecording(
        title: String,
        archiveFormat: String,
        vadThresholdDb: Float,
        liveTranscriptEnabled: Boolean
    ) {
        RecordingForegroundService.startRecording(
            context = appContext,
            title = title,
            linkedJdId = null,
            archiveFormat = archiveFormat,
            vadThresholdDb = vadThresholdDb,
            liveTranscriptEnabled = liveTranscriptEnabled
        )
    }

    override fun pauseRecording() {
        RecordingForegroundService.sendAction(appContext, RecordingForegroundService.ACTION_PAUSE)
    }

    override fun resumeRecording() {
        RecordingForegroundService.sendAction(appContext, RecordingForegroundService.ACTION_RESUME)
    }

    override fun bookmarkMoment() {
        RecordingForegroundService.sendAction(appContext, RecordingForegroundService.ACTION_BOOKMARK)
    }

    override fun cancelRecording() {
        RecordingForegroundService.sendAction(appContext, RecordingForegroundService.ACTION_CANCEL)
    }

    override fun stopRecording() {
        RecordingForegroundService.sendAction(appContext, RecordingForegroundService.ACTION_STOP)
    }

    override fun setLiveTranscriptEnabled(enabled: Boolean) {
        RecordingForegroundService.setLiveTranscriptEnabled(appContext, enabled)
    }
}
