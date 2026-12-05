package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.audio.AndroidRecordingGateway
import com.example.audio.AudioPlaybackController
import com.example.data.AppDatabase
import com.example.data.RecruitTapeRepository
import com.example.data.SettingsRepository
import com.example.domain.AudioPlaybackGateway
import com.example.domain.HardwareProfileProvider
import com.example.domain.ProcessingNotificationGateway
import com.example.domain.RecordingServiceGateway
import com.example.domain.usecases.GenerateSummaryUseCase
import com.example.domain.usecases.ProcessMeetingUseCase
import com.example.engine.AndroidHardwareProfileProvider
import com.example.engine.ByoApiClient
import com.example.engine.LocalInferenceBridge
import com.example.engine.MeetingProcessor
import com.example.engine.MeetingSummaryEngine
import com.example.engine.ModelDownloadManager
import com.example.engine.ProcessingNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(val application: Application) {
    val database: AppDatabase = AppDatabase.getInstance(application)
    val repository: RecruitTapeRepository = RecruitTapeRepository(database)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val localBridge: LocalInferenceBridge = LocalInferenceBridge()
    val byoApiClient: ByoApiClient = ByoApiClient()
    val modelDownloadManager: ModelDownloadManager =
        ModelDownloadManager(application, repository, settingsRepository)
    val meetingProcessor: MeetingProcessor = MeetingProcessor(
        context = application,
        repository = repository,
        settingsRepository = settingsRepository,
        localBridge = localBridge,
        byoApiClient = byoApiClient,
        downloadManager = modelDownloadManager
    )
    val meetingSummaryEngine: MeetingSummaryEngine = MeetingSummaryEngine(
        context = application,
        repository = repository,
        settingsRepository = settingsRepository,
        localBridge = localBridge,
        byoApiClient = byoApiClient
    )
    val recordingGateway: RecordingServiceGateway = AndroidRecordingGateway(application)
    val hardwareProfileProvider: HardwareProfileProvider = AndroidHardwareProfileProvider(application)
    val processingNotificationGateway: ProcessingNotificationGateway = ProcessingNotificationHelper(application)
    val processMeetingUseCase: ProcessMeetingUseCase = ProcessMeetingUseCase(meetingProcessor)
    val generateSummaryUseCase: GenerateSummaryUseCase = GenerateSummaryUseCase(meetingSummaryEngine)

    fun createAudioPlaybackGateway(scope: CoroutineScope): AudioPlaybackGateway =
        AudioPlaybackController(application, scope)
}

class RecruitTapeApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureModelCatalogSeeded()
            val dismissedBuiltInIds = runCatching {
                container.settingsRepository.getCurrentSettings().dismissedBuiltInTemplateIds
            }.getOrDefault(emptySet())
            container.repository.ensureSummaryTemplatesSeeded(dismissedBuiltInIds)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::container.isInitialized) return
        @Suppress("DEPRECATION")
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                container.localBridge.trimMemory("TRIM_MEMORY_BACKGROUND($level)")
            }
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                container.localBridge.trimMemory("TRIM_MEMORY_UI_HIDDEN")
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                container.localBridge.trimMemory("TRIM_MEMORY_RUNNING_LOW($level)")
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::container.isInitialized) {
            container.localBridge.trimMemory("onLowMemory")
        }
    }
}
