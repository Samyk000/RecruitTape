package com.example.domain

import android.app.Activity
import android.content.Intent
import android.net.Uri
import com.example.audio.PlaybackState
import com.example.data.AppAccentColor
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.AudioCaptureMode
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.MeetingEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.ReadingTextScale
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import com.example.engine.DeviceHardwareProfile
import com.example.engine.OpenRouterModelOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

interface MeetingArchiveRepository {
    val meetings: Flow<List<MeetingEntity>>
    val summarizedMeetingIds: Flow<Set<Long>>
    fun searchMeetings(query: String): Flow<List<MeetingEntity>>
    fun observeMeeting(id: Long): Flow<MeetingEntity?>
    fun observeVadSegments(meetingId: Long): Flow<List<VadSegmentEntity>>
    fun observeSpeakers(meetingId: Long): Flow<List<SpeakerEntity>>
    fun observeTranscript(meetingId: Long): Flow<List<TranscriptSegmentEntity>>
    fun observeSummaryForMeeting(meetingId: Long): Flow<MeetingSummaryEntity?>
    fun observeSummariesForMeeting(meetingId: Long): Flow<List<MeetingSummaryEntity>>
    suspend fun deleteSummaryById(summaryId: Long)
    suspend fun getMeetingById(id: Long): MeetingEntity?
    suspend fun renameMeeting(meetingId: Long, newTitle: String)
    suspend fun renameSpeaker(meetingId: Long, speakerKey: String, displayName: String, roleTag: String)
    suspend fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String)
    suspend fun addManualSpeakerAndAssign(
        meetingId: Long,
        segmentId: Long,
        displayName: String,
        roleTag: String = ""
    )
    suspend fun clearSegmentSpeaker(meetingId: Long, segmentId: Long)
    suspend fun updateTranscriptSegmentText(segmentId: Long, newText: String)
    suspend fun deleteMeetingWithFiles(meetingId: Long)
}

interface ModelCatalogRepository {
    val localModels: Flow<List<LocalModelEntity>>
}

interface TemplateRepository {
    val summaryTemplates: Flow<List<SummaryTemplateEntity>>
    suspend fun saveCustomTemplate(template: SummaryTemplateEntity)
    suspend fun deleteTemplate(id: String)
}

interface AppSettingsStore {
    val settingsFlow: Flow<AppSettings>
    suspend fun getCurrentSettings(): AppSettings
    suspend fun getDecryptedByoApiKey(): String
    suspend fun setArchiveFormat(format: String)
    suspend fun setSttMode(mode: InferenceEngineMode)
    suspend fun setLlmMode(mode: InferenceEngineMode)
    suspend fun setSelectedLocalVoiceModelId(modelId: String)
    suspend fun setSelectedLocalLlmModelId(modelId: String)
    suspend fun setShowConsentChecklist(show: Boolean)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setDefaultSummaryTemplateId(templateId: String)
    suspend fun markBuiltInTemplateDismissed(templateId: String) {}
    suspend fun setCaptureMode(mode: AudioCaptureMode)
    suspend fun setLiveTranscriptEnabled(enabled: Boolean)
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setAccentColor(accent: AppAccentColor)
    suspend fun setReadingTextScale(scale: ReadingTextScale)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setSmoothAnimations(enabled: Boolean)
    suspend fun setByoModelContextLength(contextLength: Int) {}
    suspend fun saveByoConfig(
        baseUrl: String,
        modelId: String,
        sttBaseUrl: String,
        sttModelId: String,
        rawApiKey: String?,
        applyToVoice: Boolean = false,
        applyToLlm: Boolean = false
    )
    suspend fun clearByoApiKey()
}

interface RecordingServiceGateway {
    fun startRecording(
        title: String,
        archiveFormat: String,
        vadThresholdDb: Float,
        captureMode: AudioCaptureMode,
        liveTranscriptEnabled: Boolean,
        projectionResultCode: Int = Activity.RESULT_CANCELED,
        projectionData: Intent? = null
    )
    fun pauseRecording()
    fun resumeRecording()
    fun bookmarkMoment()
    fun cancelRecording()
    fun stopRecording()
    fun setLiveTranscriptEnabled(enabled: Boolean)
}

interface HardwareProfileProvider {
    fun inspect(): DeviceHardwareProfile
}

interface ModelDownloadGateway {
    fun startOrResumeDownload(model: LocalModelEntity)
    fun pauseDownload(modelId: String)
    suspend fun deleteModelFile(model: LocalModelEntity)
    suspend fun importLocalModelUri(uri: Uri): Result<LocalModelEntity>
}

interface AudioPlaybackGateway {
    val state: StateFlow<PlaybackState>
    fun loadFile(filePath: String)
    fun togglePlayPause()
    fun seekTo(positionMs: Long, autoPlay: Boolean = false)
    fun cycleSpeed()
    fun release()
}

interface ProcessingNotificationGateway {
    fun showProgress(
        meetingId: Long,
        meetingTitle: String,
        taskHeadline: String,
        statusText: String,
        progressPercent: Int?,
        etaSeconds: Int? = null,
        openSummaryTab: Boolean = true,
        force: Boolean = false
    )
    fun showCompleted(
        meetingId: Long,
        meetingTitle: String,
        headline: String,
        detail: String,
        openSummaryTab: Boolean = true
    )
    fun dismissProgress()
}

interface LocalModelUnloader {
    suspend fun unloadWhisperModel()
    suspend fun unloadParakeetModel()
    suspend fun unloadLlamaModel()
}

interface ByoCatalogGateway {
    fun validateEndpointUrl(rawUrl: String): String
    suspend fun testConnection(baseUrl: String, apiKey: String): Result<String>
    suspend fun fetchOpenRouterModels(apiKey: String? = null): Result<List<OpenRouterModelOption>>
}

suspend fun TemplateRepository.saveEditedSummaryTemplate(
    settingsStore: AppSettingsStore,
    existingTemplates: List<SummaryTemplateEntity>,
    existingId: String?,
    title: String,
    description: String,
    markdownSections: String
): String? {
    val cleanTitle = title.trim()
    val cleanSections = markdownSections.trim()
    if (cleanTitle.isEmpty()) return null
    val cleanId = existingId?.takeIf { it.isNotBlank() }
    val targetId = cleanId ?: "tpl_custom_${UUID.randomUUID().toString().take(8)}"
    val existing = cleanId?.let { id -> existingTemplates.firstOrNull { it.id == id } }
    val defaultDesc = if (cleanSections.isEmpty()) {
        "Flexible general-purpose summary."
    } else {
        "Custom summary template."
    }
    saveCustomTemplate(
        SummaryTemplateEntity(
            id = targetId,
            title = cleanTitle,
            description = description.trim().ifEmpty { defaultDesc },
            markdownSections = cleanSections,
            isBuiltIn = existing?.isBuiltIn ?: false,
            updatedAt = System.currentTimeMillis()
        )
    )
    settingsStore.setDefaultSummaryTemplateId(targetId)
    return targetId
}

suspend fun TemplateRepository.deleteSummaryTemplateWithFallback(
    settingsStore: AppSettingsStore,
    existingTemplates: List<SummaryTemplateEntity>,
    currentDefaultTemplateId: String,
    templateId: String
) {
    val target = existingTemplates.firstOrNull { it.id == templateId }
    val isBuiltInId = target?.isBuiltIn == true ||
        SummaryTemplateSeeder.builtInTemplates().any { it.id == templateId }
    if (isBuiltInId) {
        settingsStore.markBuiltInTemplateDismissed(templateId)
    }
    deleteTemplate(templateId)
    if (currentDefaultTemplateId == templateId) {
        val fallbackId = existingTemplates.firstOrNull { it.id != templateId }?.id
            ?: SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID
        settingsStore.setDefaultSummaryTemplateId(fallbackId)
    }
}
