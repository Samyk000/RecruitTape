package com.example.ui.viewmodel

import android.content.Intent
import com.example.audio.RecordingPhase
import com.example.audio.RecordingStateHolder
import com.example.audio.RecordingTelemetry
import com.example.data.AppAccentColor
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.AudioArchiveFormat
import com.example.data.AudioCaptureMode
import com.example.data.InferenceEngineMode
import com.example.data.MeetingEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.ReadingTextScale
import com.example.data.SpeakerEntity
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import com.example.domain.AppSettingsStore
import com.example.domain.MeetingArchiveRepository
import com.example.domain.RecordingServiceGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecorderViewModelTest {

    private lateinit var fakeRepo: FakeArchiveRepo
    private lateinit var fakeSettings: FakeSettingsStore
    private lateinit var fakeGateway: FakeRecordingGateway
    private lateinit var viewModel: RecorderViewModel

    @Before
    fun setUp() {
        RecordingStateHolder.update { RecordingTelemetry() }
        fakeRepo = FakeArchiveRepo()
        fakeSettings = FakeSettingsStore()
        fakeGateway = FakeRecordingGateway()
        viewModel = RecorderViewModel(fakeRepo, fakeSettings, fakeGateway)
    }

    @After
    fun tearDown() {
        RecordingStateHolder.update { RecordingTelemetry() }
    }

    @Test
    fun `startRecording forwards current settings to gateway without Android Context`() {
        fakeSettings.state.value = AppSettings(
            archiveFormat = AudioArchiveFormat.WAV_PCM,
            vadThresholdDb = -38f,
            captureMode = AudioCaptureMode.APP_AUDIO_AND_MIC,
            liveTranscriptEnabled = true
        )
        val collectJob = Job()
        CoroutineScope(Dispatchers.Main + collectJob).launch {
            viewModel.settings.collect {}
        }
        shadowOf(Looper.getMainLooper()).idle()

        viewModel.startRecording()
        collectJob.cancel()

        assertEquals(AudioArchiveFormat.WAV_PCM, fakeGateway.startedArchiveFormat)
        assertEquals(AudioCaptureMode.APP_AUDIO_AND_MIC, fakeGateway.startedCaptureMode)
        assertTrue(fakeGateway.startedLiveTranscript == true)
    }

    @Test
    fun `updateSavedMeetingTitle trims whitespace and ignores blanks`() {
        viewModel.updateSavedMeetingTitle(42L, "   ")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(fakeRepo.renamedCalls.isEmpty())

        viewModel.updateSavedMeetingTitle(42L, "  Design Review  ")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(42L to "Design Review"), fakeRepo.renamedCalls)
    }

    @Test
    fun `setLiveTranscriptEnabled forwards update to gateway when actively recording`() {
        RecordingStateHolder.update { it.copy(phase = RecordingPhase.RECORDING) }
        viewModel.setLiveTranscriptEnabled(false)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(listOf(false), fakeGateway.liveTranscriptUpdates)
        assertEquals(false, fakeSettings.state.value.liveTranscriptEnabled)
    }

    @Test
    fun `discardSavedMeeting clears prompt and deletes saved meeting files`() {
        RecordingStateHolder.update { it.copy(lastSavedMeetingId = 99L, lastSavedMeetingTitle = "Test Call") }
        viewModel.discardSavedMeeting(99L)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(null, RecordingStateHolder.telemetry.value.lastSavedMeetingId)
        assertEquals(listOf(99L), fakeRepo.deletedIds)
    }

    private class FakeRecordingGateway : RecordingServiceGateway {
        var startedArchiveFormat: String? = null
        var startedCaptureMode: AudioCaptureMode? = null
        var startedLiveTranscript: Boolean? = null
        val liveTranscriptUpdates = mutableListOf<Boolean>()

        override fun startRecording(
            title: String,
            archiveFormat: String,
            vadThresholdDb: Float,
            captureMode: AudioCaptureMode,
            liveTranscriptEnabled: Boolean,
            projectionResultCode: Int,
            projectionData: Intent?
        ) {
            startedArchiveFormat = archiveFormat
            startedCaptureMode = captureMode
            startedLiveTranscript = liveTranscriptEnabled
        }

        override fun pauseRecording() = Unit
        override fun resumeRecording() = Unit
        override fun bookmarkMoment() = Unit
        override fun cancelRecording() = Unit
        override fun stopRecording() = Unit
        override fun setLiveTranscriptEnabled(enabled: Boolean) {
            liveTranscriptUpdates.add(enabled)
        }
    }

    private class FakeSettingsStore : AppSettingsStore {
        val state = MutableStateFlow(AppSettings())
        override val settingsFlow: Flow<AppSettings> = state
        override suspend fun getCurrentSettings(): AppSettings = state.value
        override suspend fun getDecryptedByoApiKey(): String = ""
        override suspend fun setArchiveFormat(format: String) = Unit
        override suspend fun setSttMode(mode: InferenceEngineMode) = Unit
        override suspend fun setLlmMode(mode: InferenceEngineMode) = Unit
        override suspend fun setSelectedLocalVoiceModelId(modelId: String) = Unit
        override suspend fun setSelectedLocalLlmModelId(modelId: String) = Unit
        override suspend fun setShowConsentChecklist(show: Boolean) = Unit
        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
        override suspend fun setDefaultSummaryTemplateId(templateId: String) = Unit
        override suspend fun setCaptureMode(mode: AudioCaptureMode) {
            state.value = state.value.copy(captureMode = mode)
        }
        override suspend fun setLiveTranscriptEnabled(enabled: Boolean) {
            state.value = state.value.copy(liveTranscriptEnabled = enabled)
        }
        override suspend fun setThemeMode(mode: AppThemeMode) = Unit
        override suspend fun setAccentColor(accent: AppAccentColor) = Unit
        override suspend fun setReadingTextScale(scale: ReadingTextScale) = Unit
        override suspend fun setHapticsEnabled(enabled: Boolean) = Unit
        override suspend fun setSmoothAnimations(enabled: Boolean) = Unit
        override suspend fun saveByoConfig(
            baseUrl: String,
            modelId: String,
            sttBaseUrl: String,
            sttModelId: String,
            rawApiKey: String?,
            applyToVoice: Boolean,
            applyToLlm: Boolean
        ) = Unit
        override suspend fun clearByoApiKey() = Unit
    }

    private class FakeArchiveRepo : MeetingArchiveRepository {
        val renamedCalls = mutableListOf<Pair<Long, String>>()
        val deletedIds = mutableListOf<Long>()
        override val meetings: Flow<List<MeetingEntity>> = flowOf(emptyList())
        override val summarizedMeetingIds: Flow<Set<Long>> = flowOf(emptySet())
        override fun searchMeetings(query: String): Flow<List<MeetingEntity>> = flowOf(emptyList())
        override fun observeMeeting(id: Long): Flow<MeetingEntity?> = flowOf(null)
        override fun observeVadSegments(meetingId: Long): Flow<List<VadSegmentEntity>> = flowOf(emptyList())
        override fun observeSpeakers(meetingId: Long): Flow<List<SpeakerEntity>> = flowOf(emptyList())
        override fun observeTranscript(meetingId: Long): Flow<List<TranscriptSegmentEntity>> = flowOf(emptyList())
        override fun observeSummaryForMeeting(meetingId: Long): Flow<MeetingSummaryEntity?> = flowOf(null)
        override fun observeSummariesForMeeting(meetingId: Long): Flow<List<MeetingSummaryEntity>> = flowOf(emptyList())
        override suspend fun deleteSummaryById(summaryId: Long) = Unit
        override suspend fun getMeetingById(id: Long): MeetingEntity? = null
        override suspend fun renameMeeting(meetingId: Long, newTitle: String) {
            renamedCalls.add(meetingId to newTitle)
        }
        override suspend fun renameSpeaker(meetingId: Long, speakerKey: String, displayName: String, roleTag: String) = Unit
        override suspend fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String) = Unit
        override suspend fun addManualSpeakerAndAssign(meetingId: Long, segmentId: Long, displayName: String, roleTag: String) = Unit
        override suspend fun clearSegmentSpeaker(meetingId: Long, segmentId: Long) = Unit
        override suspend fun updateTranscriptSegmentText(segmentId: Long, newText: String) = Unit
        override suspend fun deleteMeetingWithFiles(meetingId: Long) {
            deletedIds.add(meetingId)
        }
    }
}
