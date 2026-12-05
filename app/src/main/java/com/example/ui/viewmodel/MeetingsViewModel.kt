package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.audio.PlaybackState
import com.example.audio.formatDurationClock
import com.example.data.InferenceEngineMode
import com.example.data.MeetingEntity
import com.example.data.MeetingSummaryEntity
import com.example.data.SpeakerEntity
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.data.TranscriptSegmentEntity
import com.example.data.VadSegmentEntity
import com.example.domain.AppSettingsStore
import com.example.domain.AudioPlaybackGateway
import com.example.domain.MeetingArchiveRepository
import com.example.domain.ModelCatalogRepository
import com.example.domain.ProcessingNotificationGateway
import com.example.domain.TemplateRepository
import com.example.domain.usecases.GenerateSummaryUseCase
import com.example.domain.usecases.ProcessMeetingUseCase
import com.example.engine.ModelFitAdvisor
import com.example.engine.ModelFitRecommendation
import com.example.engine.SummaryProgressUpdate
import com.example.engine.SummaryStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Immutable
data class MeetingDetailState(
    val meeting: MeetingEntity? = null,
    val vadSegments: List<VadSegmentEntity> = emptyList(),
    val speakers: List<SpeakerEntity> = emptyList(),
    val transcript: List<TranscriptSegmentEntity> = emptyList(),
    val summary: MeetingSummaryEntity? = null,
    val summaries: List<MeetingSummaryEntity> = emptyList(),
    val modelFit: ModelFitRecommendation? = null,
    val isProcessing: Boolean = false,
    val isLocalProcessing: Boolean = false,
    val liveStatusMessage: String? = null,
    val isSummarizing: Boolean = false,
    val isLocalSummarizing: Boolean = false,
    val summaryStage: SummaryStage? = null,
    val summaryStatusMessage: String? = null,
    val summaryElapsedSeconds: Int = 0,
    val summaryProgress: Float = 0f,
    val summaryEtaSeconds: Int? = null,
    val summaryNotice: String? = null,
    val summaryError: String? = null
)

@Immutable
data class ActiveBackgroundTask(
    val meetingId: Long,
    val meetingTitle: String,
    val isSummarizing: Boolean,
    val isLocalProcessing: Boolean,
    val statusLabel: String,
    val progress: Float?,
    val etaSeconds: Int?
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MeetingsViewModel(
    private val repository: MeetingArchiveRepository,
    private val templateRepository: TemplateRepository,
    private val modelRepository: ModelCatalogRepository,
    private val settingsRepository: AppSettingsStore,
    private val processMeetingUseCase: ProcessMeetingUseCase,
    private val generateSummaryUseCase: GenerateSummaryUseCase,
    private val notificationHelper: ProcessingNotificationGateway,
    playbackFactory: (CoroutineScope) -> AudioPlaybackGateway
) : ViewModel() {

    private val playbackController: AudioPlaybackGateway = playbackFactory(viewModelScope)
    val playbackState: StateFlow<PlaybackState> = playbackController.state

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMeetingId = MutableStateFlow<Long?>(null)
    val selectedMeetingId: StateFlow<Long?> = _selectedMeetingId.asStateFlow()

    private val _activeSummaryId = MutableStateFlow<Long?>(null)

    private val _openSummaryTabNonce = MutableStateFlow(0)
    val openSummaryTabNonce: StateFlow<Int> = _openSummaryTabNonce.asStateFlow()

    private val _processingMeetingId = MutableStateFlow<Long?>(null)
    private val _processingIsLocal = MutableStateFlow(false)
    private val _liveStatusMessage = MutableStateFlow<String?>(null)
    private val _processingProgress = MutableStateFlow<Float?>(null)
    private var processingJob: Job? = null

    private val _summarizingMeetingId = MutableStateFlow<Long?>(null)
    private val _summarizingIsLocal = MutableStateFlow(false)
    private val _summaryProgressUpdate = MutableStateFlow<SummaryProgressUpdate?>(null)
    private val _summaryNotice = MutableStateFlow<String?>(null)
    private val _summaryError = MutableStateFlow<String?>(null)
    private var summarizingJob: Job? = null
    private var noticeDismissJob: Job? = null

    val meetings: StateFlow<List<MeetingEntity>> = _searchQuery
        .debounce(150L)
        .distinctUntilChanged()
        .flatMapLatest { query -> repository.searchMeetings(query) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val summarizedMeetingIds: StateFlow<Set<Long>> = repository.summarizedMeetingIds
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    val summaryTemplates: StateFlow<List<SummaryTemplateEntity>> = templateRepository.summaryTemplates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SummaryTemplateSeeder.builtInTemplates()
        )

    val defaultTemplateId: StateFlow<String> = settingsRepository.settingsFlow
        .map { it.defaultSummaryTemplateId }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID
        )

    private val processingStateFlow = combine(
        _processingMeetingId,
        _liveStatusMessage,
        _processingIsLocal
    ) { pId, msg, isLocal ->
        Triple(pId, msg, isLocal)
    }

    private data class SummaryUiOverlay(
        val meetingId: Long?,
        val isLocal: Boolean,
        val progress: SummaryProgressUpdate?,
        val notice: String?,
        val error: String?
    )

    private val summaryProgressFlow = combine(
        _summarizingMeetingId,
        _summarizingIsLocal,
        _summaryProgressUpdate,
        _summaryNotice,
        _summaryError
    ) { sId, isLocal, update, notice, err ->
        SummaryUiOverlay(sId, isLocal, update, notice, err)
    }

    private val modelContextFlow = combine(
        settingsRepository.settingsFlow.distinctUntilChanged { old, new ->
            old.llmMode == new.llmMode &&
                old.selectedLocalLlmModelId == new.selectedLocalLlmModelId &&
                old.hasByoApiKey == new.hasByoApiKey &&
                old.byoLlmConfigured == new.byoLlmConfigured &&
                old.byoBaseUrl == new.byoBaseUrl &&
                old.byoModelId == new.byoModelId
        },
        modelRepository.localModels.distinctUntilChanged()
    ) { settings, models -> settings to models }

    /**
     * Global lightweight task state consumed by the root Floating Top Processing Pill so users
     * can see live progress cleanly across every tab when multitasking.
     */
    val activeBackgroundTask: StateFlow<ActiveBackgroundTask?> = combine(
        _summarizingMeetingId,
        _summarizingIsLocal,
        _summaryProgressUpdate,
        _processingMeetingId,
        _processingIsLocal,
        _liveStatusMessage,
        _processingProgress,
        repository.meetings
    ) { values ->
        val sumId = values[0] as Long?
        val sumIsLocal = values[1] as Boolean
        val sumUpdate = values[2] as SummaryProgressUpdate?
        val procId = values[3] as Long?
        val procIsLocal = values[4] as Boolean
        val procMsg = values[5] as String?
        val procProg = values[6] as Float?
        @Suppress("UNCHECKED_CAST")
        val allMeetings = values[7] as List<MeetingEntity>

        when {
            sumId != null -> {
                val title = allMeetings.firstOrNull { it.id == sumId }?.title ?: "Meeting"
                ActiveBackgroundTask(
                    meetingId = sumId,
                    meetingTitle = title,
                    isSummarizing = true,
                    isLocalProcessing = sumIsLocal,
                    statusLabel = sumUpdate?.phaseLabel ?: "Summarizing…",
                    progress = (sumUpdate?.progress ?: 0.02f).coerceIn(0.01f, 0.99f),
                    etaSeconds = sumUpdate?.estimatedRemainingSec
                )
            }
            procId != null -> {
                val title = allMeetings.firstOrNull { it.id == procId }?.title ?: "Meeting"
                ActiveBackgroundTask(
                    meetingId = procId,
                    meetingTitle = title,
                    isSummarizing = false,
                    isLocalProcessing = procIsLocal,
                    statusLabel = procMsg ?: "Transcribing…",
                    progress = procProg,
                    etaSeconds = null
                )
            }
            else -> null
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val detailState: StateFlow<MeetingDetailState> = _selectedMeetingId.flatMapLatest { id ->
        if (id == null) {
            flowOf(MeetingDetailState())
        } else {
            val coreFlow = combine(
                repository.observeMeeting(id),
                repository.observeVadSegments(id),
                repository.observeSpeakers(id),
                repository.observeTranscript(id),
                repository.observeSummariesForMeeting(id)
            ) { meeting, vad, speakers, transcript, summaries ->
                MeetingDetailState(
                    meeting = meeting,
                    vadSegments = vad,
                    speakers = speakers,
                    transcript = transcript,
                    summary = summaries.firstOrNull(),
                    summaries = summaries
                )
            }
            combine(
                coreFlow,
                processingStateFlow,
                summaryProgressFlow,
                modelContextFlow,
                _activeSummaryId
            ) { base, procTriple, sumOverlay, modelCtx, activeSumId ->
                val isProc = procTriple.first == id
                val isSum = sumOverlay.meetingId == id
                val update = if (isSum) sumOverlay.progress else null
                val (settings, allModels) = modelCtx
                val activeSummary = base.summaries.firstOrNull { it.id == activeSumId }
                    ?: base.summaries.firstOrNull()
                val modelFit = base.meeting?.let { mtg ->
                    ModelFitAdvisor.evaluate(
                        durationMs = mtg.durationMs,
                        transcript = base.transcript,
                        settings = settings,
                        allModels = allModels
                    )
                }
                base.copy(
                    summary = activeSummary,
                    modelFit = modelFit,
                    isProcessing = isProc,
                    isLocalProcessing = isProc && procTriple.third,
                    liveStatusMessage = if (isProc) procTriple.second else base.meeting?.processingMessage,
                    isSummarizing = isSum,
                    isLocalSummarizing = isSum && sumOverlay.isLocal,
                    summaryStage = update?.stage,
                    summaryStatusMessage = update?.phaseLabel,
                    summaryElapsedSeconds = update?.elapsedSec ?: 0,
                    summaryProgress = update?.progress ?: 0.02f,
                    summaryEtaSeconds = update?.estimatedRemainingSec,
                    summaryNotice = sumOverlay.notice,
                    summaryError = sumOverlay.error
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MeetingDetailState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectMeeting(meetingId: Long?) {
        if (_selectedMeetingId.value != meetingId) {
            playbackController.release()
            _summaryError.value = null
            _activeSummaryId.value = null
            _selectedMeetingId.value = meetingId
        }
    }

    fun selectSavedSummary(summaryId: Long) {
        _activeSummaryId.value = summaryId
    }

    fun deleteSavedSummary(summaryId: Long) {
        viewModelScope.launch {
            if (_activeSummaryId.value == summaryId) {
                _activeSummaryId.value = null
            }
            repository.deleteSummaryById(summaryId)
        }
    }

    fun openMeeting(meetingId: Long, openSummaryTab: Boolean) {
        selectMeeting(meetingId)
        if (openSummaryTab) {
            _openSummaryTabNonce.value = _openSummaryTabNonce.value + 1
        }
    }

    fun loadAudioForMeeting(meeting: MeetingEntity) {
        playbackController.loadFile(meeting.archiveFilePath)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(ms: Long, autoPlay: Boolean = false) = playbackController.seekTo(ms, autoPlay)
    fun cyclePlaybackSpeed() = playbackController.cycleSpeed()

    fun processMeeting(meetingId: Long) {
        if (_processingMeetingId.value != null) return
        _processingMeetingId.value = meetingId
        _liveStatusMessage.value = "Preparing transcription…"
        _processingProgress.value = 0.04f
        processingJob = viewModelScope.launch {
            val currentSettings = settingsRepository.getCurrentSettings()
            _processingIsLocal.value = currentSettings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val meetingTitle = runCatching { repository.getMeetingById(meetingId)?.title }.getOrNull() ?: "Meeting"
            notificationHelper.showProgress(
                meetingId = meetingId,
                meetingTitle = meetingTitle,
                taskHeadline = "Transcribing",
                statusText = "Preparing transcription…",
                progressPercent = 4,
                openSummaryTab = false,
                force = true
            )
            try {
                val result = processMeetingUseCase(meetingId) { status ->
                    _liveStatusMessage.value = status
                    val parsedProgress = parseTranscriptionProgress(status)
                    _processingProgress.value = parsedProgress
                    notificationHelper.showProgress(
                        meetingId = meetingId,
                        meetingTitle = meetingTitle,
                        taskHeadline = "Transcribing",
                        statusText = status,
                        progressPercent = parsedProgress?.let { (it * 100f).toInt().coerceIn(2, 98) },
                        openSummaryTab = false
                    )
                }
                if (result.isSuccess) {
                    notificationHelper.showCompleted(
                        meetingId = meetingId,
                        meetingTitle = meetingTitle,
                        headline = "Transcript ready",
                        detail = "Tap to review the transcript and generate a summary.",
                        openSummaryTab = false
                    )
                } else {
                    notificationHelper.dismissProgress()
                }
            } catch (ce: CancellationException) {
                notificationHelper.dismissProgress()
                throw ce
            } finally {
                _processingMeetingId.value = null
                _processingIsLocal.value = false
                _liveStatusMessage.value = null
                _processingProgress.value = null
            }
        }
    }

    fun cancelProcessing() {
        processingJob?.cancel()
        processingJob = null
        _processingIsLocal.value = false
        notificationHelper.dismissProgress()
    }

    fun generateSummary(
        meetingId: Long,
        templateId: String?,
        replaceExistingSummaries: Boolean = false
    ) {
        if (_summarizingMeetingId.value != null) return
        _summaryError.value = null
        _summaryNotice.value = null
        noticeDismissJob?.cancel()
        _summarizingMeetingId.value = meetingId
        _summaryProgressUpdate.value = SummaryProgressUpdate(
            stage = SummaryStage.LOADING_MODEL,
            phaseLabel = "Preparing transcript…",
            elapsedSec = 0,
            progress = 0.02f,
            estimatedRemainingSec = null
        )
        summarizingJob = viewModelScope.launch {
            val currentSettings = settingsRepository.getCurrentSettings()
            _summarizingIsLocal.value = currentSettings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE
            val meetingTitle = runCatching { repository.getMeetingById(meetingId)?.title }.getOrNull() ?: "Meeting"
            notificationHelper.showProgress(
                meetingId = meetingId,
                meetingTitle = meetingTitle,
                taskHeadline = "Summarizing",
                statusText = "Preparing transcript…",
                progressPercent = 2,
                openSummaryTab = true,
                force = true
            )
            try {
                val result = generateSummaryUseCase(
                    meetingId = meetingId,
                    templateId = templateId,
                    replaceExistingSummaries = replaceExistingSummaries
                ) { update ->
                    if (_summarizingMeetingId.value == meetingId) {
                        _summaryProgressUpdate.value = update
                        val pct = (update.progress * 100f).toInt().coerceIn(1, 99)
                        notificationHelper.showProgress(
                            meetingId = meetingId,
                            meetingTitle = meetingTitle,
                            taskHeadline = "Summarizing",
                            statusText = update.phaseLabel,
                            progressPercent = pct,
                            etaSeconds = update.estimatedRemainingSec,
                            openSummaryTab = true
                        )
                    }
                }
                result.onSuccess { entity ->
                    _activeSummaryId.value = entity.id
                    notificationHelper.showCompleted(
                        meetingId = meetingId,
                        meetingTitle = meetingTitle,
                        headline = "Summary ready",
                        detail = "${entity.templateTitle} notes are ready to review.",
                        openSummaryTab = true
                    )
                }.onFailure { err ->
                    notificationHelper.dismissProgress()
                    if (err !is CancellationException) {
                        _summaryError.value = err.localizedMessage ?: "Failed to generate summary."
                    }
                }
            } catch (ce: CancellationException) {
                notificationHelper.dismissProgress()
                throw ce
            } finally {
                if (_summarizingMeetingId.value == meetingId) {
                    _summarizingMeetingId.value = null
                    _summarizingIsLocal.value = false
                    _summaryProgressUpdate.value = null
                }
            }
        }
    }

    fun cancelSummarization() {
        val wasRunning = _summarizingMeetingId.value != null || summarizingJob?.isActive == true
        generateSummaryUseCase.cancelActive()
        summarizingJob?.cancel()
        summarizingJob = null
        _summarizingMeetingId.value = null
        _summarizingIsLocal.value = false
        _summaryProgressUpdate.value = null
        _summaryError.value = null
        notificationHelper.dismissProgress()
        if (wasRunning) {
            showMinimalSummaryNotice("Generation canceled")
        }
    }

    private fun parseTranscriptionProgress(status: String): Float? {
        val segMatch = Regex("""segment\s+(\d+)\s+of\s+(\d+)""", RegexOption.IGNORE_CASE).find(status)
        if (segMatch != null) {
            val idx = segMatch.groupValues[1].toIntOrNull() ?: 1
            val total = (segMatch.groupValues[2].toIntOrNull() ?: 1).coerceAtLeast(1)
            val frac = (idx - 0.5f) / total.toFloat()
            return (0.14f + frac * 0.72f).coerceIn(0.14f, 0.88f)
        }
        val lower = status.lowercase()
        return when {
            lower.contains("diarization") || lower.contains("separating speakers") -> 0.92f
            lower.contains("loading") -> 0.10f
            lower.contains("extracting") -> 0.08f
            lower.contains("preparing") -> 0.05f
            else -> null
        }
    }

    private fun showMinimalSummaryNotice(message: String) {
        noticeDismissJob?.cancel()
        _summaryNotice.value = message
        noticeDismissJob = viewModelScope.launch {
            delay(2_200L)
            if (_summaryNotice.value == message) {
                _summaryNotice.value = null
            }
        }
    }

    fun clearSummaryError() {
        _summaryError.value = null
    }

    fun applyModelFitRecommendation(
        recommendation: ModelFitRecommendation,
        onOpenLocalModelsSettings: () -> Unit
    ) {
        when {
            recommendation.switchToCloud -> {
                viewModelScope.launch {
                    settingsRepository.setLlmMode(InferenceEngineMode.BYO_ENDPOINT)
                    showMinimalSummaryNotice("Switched summary engine to Cloud BYO")
                }
            }
            !recommendation.targetLocalModelId.isNullOrBlank() -> {
                val targetId = recommendation.targetLocalModelId
                val targetName = recommendation.targetLocalModelName ?: "larger local model"
                viewModelScope.launch {
                    settingsRepository.setLlmMode(InferenceEngineMode.LOCAL_ON_DEVICE)
                    settingsRepository.setSelectedLocalLlmModelId(targetId)
                    showMinimalSummaryNotice("Switched summary model to $targetName")
                }
            }
            recommendation.openLocalModelsSettings -> {
                onOpenLocalModelsSettings()
            }
        }
    }

    fun selectDefaultTemplate(templateId: String) {
        viewModelScope.launch { settingsRepository.setDefaultSummaryTemplateId(templateId) }
    }

    fun saveCustomTemplate(
        existingId: String?,
        title: String,
        description: String,
        markdownSections: String,
        onSaved: (String) -> Unit = {}
    ) {
        val cleanTitle = title.trim()
        val cleanSections = markdownSections.trim()
        if (cleanTitle.isEmpty()) return
        val targetId = existingId?.takeIf { it.isNotBlank() }
            ?: "tpl_custom_${UUID.randomUUID().toString().take(8)}"
        val defaultDesc = if (cleanSections.isEmpty()) {
            "Flexible general-purpose summary."
        } else {
            "Custom summary template."
        }
        viewModelScope.launch {
            templateRepository.saveCustomTemplate(
                SummaryTemplateEntity(
                    id = targetId,
                    title = cleanTitle,
                    description = description.trim().ifEmpty { defaultDesc },
                    markdownSections = cleanSections,
                    isBuiltIn = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            settingsRepository.setDefaultSummaryTemplateId(targetId)
            onSaved(targetId)
        }
    }

    fun duplicateTemplate(source: SummaryTemplateEntity, onDuplicated: (SummaryTemplateEntity) -> Unit = {}) {
        val copy = SummaryTemplateEntity(
            id = "tpl_custom_${UUID.randomUUID().toString().take(8)}",
            title = "${source.title} (Custom)",
            description = source.description,
            markdownSections = source.markdownSections,
            isBuiltIn = false,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            templateRepository.saveCustomTemplate(copy)
            settingsRepository.setDefaultSummaryTemplateId(copy.id)
            onDuplicated(copy)
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            templateRepository.deleteCustomTemplate(templateId)
            if (defaultTemplateId.value == templateId) {
                settingsRepository.setDefaultSummaryTemplateId(SummaryTemplateSeeder.DEFAULT_TEMPLATE_ID)
            }
        }
    }

    fun renameMeeting(meetingId: Long, title: String) {
        viewModelScope.launch { repository.renameMeeting(meetingId, title) }
    }

    fun renameSpeaker(meetingId: Long, speakerKey: String, displayName: String, roleTag: String) {
        viewModelScope.launch {
            repository.renameSpeaker(meetingId, speakerKey, displayName, roleTag)
        }
    }

    fun reassignSegmentSpeaker(segmentId: Long, newSpeakerKey: String) {
        viewModelScope.launch {
            repository.reassignSegmentSpeaker(segmentId, newSpeakerKey)
        }
    }

    fun addManualSpeakerAndAssign(
        meetingId: Long,
        segmentId: Long,
        displayName: String,
        roleTag: String = ""
    ) {
        viewModelScope.launch {
            repository.addManualSpeakerAndAssign(meetingId, segmentId, displayName, roleTag)
        }
    }

    fun clearSegmentSpeaker(meetingId: Long, segmentId: Long) {
        viewModelScope.launch {
            repository.clearSegmentSpeaker(meetingId, segmentId)
        }
    }

    fun updateSegmentText(segmentId: Long, text: String) {
        viewModelScope.launch {
            repository.updateTranscriptSegmentText(segmentId, text)
        }
    }

    fun deleteMeeting(meetingId: Long) {
        viewModelScope.launch {
            if (_selectedMeetingId.value == meetingId) {
                playbackController.release()
                _selectedMeetingId.value = null
            }
            repository.deleteMeetingWithFiles(meetingId)
        }
    }

    fun buildExportMarkdown(detail: MeetingDetailState): String {
        val meeting = detail.meeting ?: return ""
        val dateStr = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
            .format(Date(meeting.createdAt))
        val speakerMap = detail.speakers.associateBy { it.speakerKey }

        return buildString {
            appendLine("# ${meeting.title}")
            appendLine("_Recorded $dateStr · Duration ${formatDurationClock(meeting.durationMs)}_")
            appendLine()
            detail.summary?.let { sum ->
                appendLine("_Template: ${sum.templateTitle} · Model: ${sum.modelUsed}_")
                appendLine()
                appendLine(sum.markdownContent.trim())
                appendLine()
            }
            if (detail.transcript.isNotEmpty()) {
                appendLine("---")
                appendLine()
                appendLine("## Full Transcript")
                appendLine()
                detail.transcript.forEach { seg ->
                    val spk = if (seg.speakerKey.isBlank()) {
                        null
                    } else {
                        speakerMap[seg.speakerKey]?.displayName?.takeIf { it.isNotBlank() }
                            ?: seg.speakerKey.takeIf { it.isNotBlank() }
                    }
                    if (spk != null) {
                        appendLine("- **[${formatDurationClock(seg.startMs)}] $spk:** ${seg.text}")
                    } else {
                        appendLine("- **[${formatDurationClock(seg.startMs)}]** ${seg.text}")
                    }
                }
            }
        }.trim()
    }

    override fun onCleared() {
        notificationHelper.dismissProgress()
        playbackController.release()
        super.onCleared()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MeetingsViewModel(
                        repository = container.repository,
                        templateRepository = container.repository,
                        modelRepository = container.repository,
                        settingsRepository = container.settingsRepository,
                        processMeetingUseCase = container.processMeetingUseCase,
                        generateSummaryUseCase = container.generateSummaryUseCase,
                        notificationHelper = container.processingNotificationGateway,
                        playbackFactory = container::createAudioPlaybackGateway
                    ) as T
                }
            }
    }
}
