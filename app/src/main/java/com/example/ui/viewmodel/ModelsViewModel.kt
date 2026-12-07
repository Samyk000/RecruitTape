package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.AppAccentColor
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.ReadingTextScale
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.domain.AppSettingsStore
import com.example.domain.ByoCatalogGateway
import com.example.domain.HardwareProfileProvider
import com.example.domain.LocalModelUnloader
import com.example.domain.ModelCatalogRepository
import com.example.domain.ModelDownloadGateway
import com.example.domain.TemplateRepository
import com.example.domain.deleteSummaryTemplateWithFallback
import com.example.domain.saveEditedSummaryTemplate
import com.example.engine.DeviceHardwareProfile
import com.example.engine.OpenRouterModelOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ModelsUiFeedback(
    val busyModelId: String? = null,
    val testingConnection: Boolean = false,
    val bannerMessage: String? = null,
    val isError: Boolean = false
)

class ModelsViewModel(
    private val modelRepository: ModelCatalogRepository,
    private val templateRepository: TemplateRepository,
    private val settingsRepository: AppSettingsStore,
    private val downloadManager: ModelDownloadGateway,
    private val localBridge: LocalModelUnloader,
    private val byoApiClient: ByoCatalogGateway,
    private val hardwareProfileProvider: HardwareProfileProvider
) : ViewModel() {

    val models: StateFlow<List<LocalModelEntity>> = modelRepository.localModels.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val summaryTemplates: StateFlow<List<SummaryTemplateEntity>> = templateRepository.summaryTemplates.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SummaryTemplateSeeder.builtInTemplates()
    )

    private val _hardwareProfile = MutableStateFlow<DeviceHardwareProfile?>(null)
    val hardwareProfile: StateFlow<DeviceHardwareProfile?> = _hardwareProfile.asStateFlow()

    private val _feedback = MutableStateFlow(ModelsUiFeedback())
    val feedback: StateFlow<ModelsUiFeedback> = _feedback.asStateFlow()

    private val _openRouterModels = MutableStateFlow<List<OpenRouterModelOption>>(emptyList())
    val openRouterModels: StateFlow<List<OpenRouterModelOption>> = _openRouterModels.asStateFlow()

    private val _loadingOpenRouterModels = MutableStateFlow(false)
    val loadingOpenRouterModels: StateFlow<Boolean> = _loadingOpenRouterModels.asStateFlow()

    private val _openRouterError = MutableStateFlow<String?>(null)
    val openRouterError: StateFlow<String?> = _openRouterError.asStateFlow()

    fun refreshHardwareProfile() {
        _hardwareProfile.value = hardwareProfileProvider.inspect()
    }

    fun clearBanner() {
        _feedback.value = _feedback.value.copy(bannerMessage = null, isError = false)
    }

    fun startOrResumeDownload(model: LocalModelEntity) {
        clearBanner()
        downloadManager.startOrResumeDownload(model)
    }

    fun pauseDownload(modelId: String) {
        downloadManager.pauseDownload(modelId)
    }

    fun deleteModel(model: LocalModelEntity) {
        viewModelScope.launch {
            when (model.kind) {
                ModelKind.WHISPER_GGML -> localBridge.unloadWhisperModel()
                ModelKind.PARAKEET_ONNX -> localBridge.unloadParakeetModel()
                ModelKind.LLM_GGUF -> localBridge.unloadLlamaModel()
            }
            downloadManager.deleteModelFile(model)
            _feedback.value = ModelsUiFeedback(bannerMessage = "Deleted ${model.name} from device storage.")
        }
    }

    /**
     * Selects a downloaded Local model as the active Voice or LLM engine.
     * Native weights load on demand during processing and unload afterward to keep RAM free.
     */
    fun selectLocalModel(model: LocalModelEntity) {
        if (model.status != ModelStatus.READY && model.status != ModelStatus.LOADED) return
        viewModelScope.launch {
            when (model.kind) {
                ModelKind.PARAKEET_ONNX, ModelKind.WHISPER_GGML -> {
                    settingsRepository.setSelectedLocalVoiceModelId(model.id)
                    _feedback.value = ModelsUiFeedback(
                        bannerMessage = "${model.name} set as active Voice model."
                    )
                }
                ModelKind.LLM_GGUF -> {
                    settingsRepository.setSelectedLocalLlmModelId(model.id)
                    _feedback.value = ModelsUiFeedback(
                        bannerMessage = "${model.name} set as active LLM."
                    )
                }
            }
        }
    }

    /**
     * Atomically activates Local On-Device mode and selects the tapped downloaded model.
     */
    fun selectLocalModelAndActivate(model: LocalModelEntity) {
        if (model.status != ModelStatus.READY && model.status != ModelStatus.LOADED) return
        viewModelScope.launch {
            when (model.kind) {
                ModelKind.PARAKEET_ONNX, ModelKind.WHISPER_GGML -> {
                    settingsRepository.setSttMode(InferenceEngineMode.LOCAL_ON_DEVICE)
                    settingsRepository.setSelectedLocalVoiceModelId(model.id)
                }
                ModelKind.LLM_GGUF -> {
                    settingsRepository.setLlmMode(InferenceEngineMode.LOCAL_ON_DEVICE)
                    settingsRepository.setSelectedLocalLlmModelId(model.id)
                }
            }
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            settingsRepository.setOnboardingCompleted(completed)
        }
    }

    fun importLocalModel(uri: Uri) {
        viewModelScope.launch {
            _feedback.value = ModelsUiFeedback(bannerMessage = "Validating & importing local model…")
            downloadManager.importLocalModelUri(uri)
                .onSuccess { imported ->
                    _feedback.value = ModelsUiFeedback(
                        bannerMessage = "Imported ${imported.name} (${imported.quantization}) and verified header."
                    )
                }
                .onFailure { err ->
                    _feedback.value = ModelsUiFeedback(
                        bannerMessage = err.localizedMessage ?: "Failed to import model.",
                        isError = true
                    )
                }
        }
    }

    fun setSttMode(mode: InferenceEngineMode) {
        viewModelScope.launch {
            settingsRepository.setSttMode(mode)
            val label = if (mode == InferenceEngineMode.LOCAL_ON_DEVICE) "Local On-Device" else "Cloud BYO"
            _feedback.value = ModelsUiFeedback(bannerMessage = "Voice transcription set to $label.")
        }
    }

    fun setLlmMode(mode: InferenceEngineMode) {
        viewModelScope.launch {
            settingsRepository.setLlmMode(mode)
            val label = if (mode == InferenceEngineMode.LOCAL_ON_DEVICE) "Local On-Device" else "Cloud BYO"
            _feedback.value = ModelsUiFeedback(bannerMessage = "Meeting Summary (LLM) set to $label.")
        }
    }

    fun setArchiveFormat(format: String) {
        viewModelScope.launch { settingsRepository.setArchiveFormat(format) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAccentColor(accent: AppAccentColor) {
        viewModelScope.launch { settingsRepository.setAccentColor(accent) }
    }

    fun setReadingTextScale(scale: ReadingTextScale) {
        viewModelScope.launch { settingsRepository.setReadingTextScale(scale) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
    }

    fun setSmoothAnimations(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSmoothAnimations(enabled) }
    }

    fun setDefaultSummaryTemplateId(templateId: String) {
        viewModelScope.launch { settingsRepository.setDefaultSummaryTemplateId(templateId) }
    }

    fun saveCustomTemplate(
        existingId: String?,
        title: String,
        description: String,
        markdownSections: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            templateRepository.saveEditedSummaryTemplate(
                settingsStore = settingsRepository,
                existingTemplates = summaryTemplates.value,
                existingId = existingId,
                title = cleanTitle,
                description = description,
                markdownSections = markdownSections
            ) ?: return@launch
            _feedback.value = ModelsUiFeedback(bannerMessage = "Saved summary template \"$cleanTitle\".")
        }
    }

    fun deleteTemplate(templateId: String) {
        viewModelScope.launch {
            templateRepository.deleteSummaryTemplateWithFallback(
                settingsStore = settingsRepository,
                existingTemplates = summaryTemplates.value,
                currentDefaultTemplateId = settings.value.defaultSummaryTemplateId,
                templateId = templateId
            )
            _feedback.value = ModelsUiFeedback(bannerMessage = "Deleted summary template.")
        }
    }

    fun saveByoConfig(
        baseUrl: String,
        modelId: String,
        sttBaseUrl: String,
        sttModelId: String,
        newApiKey: String?,
        applyToVoice: Boolean = false,
        applyToLlm: Boolean = false,
        onSaved: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            val cleanBase = baseUrl.trim()
            val cleanModel = modelId.trim()
            val cleanSttBase = sttBaseUrl.trim()
            val cleanSttModel = sttModelId.trim()

            val isLocalLlm = cleanBase.startsWith("http://127.0.0.1") ||
                cleanBase.startsWith("http://localhost") ||
                cleanBase.startsWith("http://10.0.2.2")
            val isLocalStt = cleanSttBase.startsWith("http://127.0.0.1") ||
                cleanSttBase.startsWith("http://localhost") ||
                cleanSttBase.startsWith("http://10.0.2.2")

            val hasKeyAvailable = !newApiKey.isNullOrBlank() || settings.value.hasByoApiKey

            val validationError = runCatching {
                if (applyToLlm || cleanBase.isNotEmpty()) {
                    byoApiClient.validateEndpointUrl(cleanBase)
                    require(cleanModel.isNotEmpty()) { "Enter a Cloud LLM Model ID." }
                    if (!isLocalLlm && !hasKeyAvailable) {
                        throw IllegalArgumentException("Enter an API key for your remote LLM endpoint.")
                    }
                }
                if (applyToVoice || cleanSttBase.isNotEmpty()) {
                    byoApiClient.validateEndpointUrl(cleanSttBase)
                    if (applyToVoice) {
                        require(cleanSttModel.isNotEmpty()) { "Enter a Cloud Voice Model ID (e.g. whisper-1)." }
                        if (!isLocalStt && !hasKeyAvailable) {
                            throw IllegalArgumentException("Enter an API key for your Cloud Voice endpoint.")
                        }
                    }
                }
            }.exceptionOrNull()

            if (validationError != null) {
                _feedback.value = ModelsUiFeedback(
                    bannerMessage = validationError.localizedMessage ?: "Invalid BYO configuration.",
                    isError = true
                )
                return@launch
            }

            settingsRepository.saveByoConfig(
                baseUrl = cleanBase,
                modelId = cleanModel,
                sttBaseUrl = cleanSttBase,
                sttModelId = cleanSttModel,
                rawApiKey = newApiKey,
                applyToVoice = applyToVoice,
                applyToLlm = applyToLlm
            )
            val catalogCtx = _openRouterModels.value
                .firstOrNull { it.id.equals(cleanModel, ignoreCase = true) }
                ?.contextLength
            val inferredCtx = catalogCtx ?: inferCloudModelContextLength(cleanBase, cleanModel)
            settingsRepository.setByoModelContextLength(inferredCtx)
            _feedback.value = ModelsUiFeedback(
                bannerMessage = "Cloud BYO setup saved securely with Android Keystore."
            )
            onSaved?.invoke()
        }
    }

    private fun inferCloudModelContextLength(baseUrl: String, modelId: String): Int {
        val isLocal = baseUrl.startsWith("http://127.0.0.1") ||
            baseUrl.startsWith("http://localhost") ||
            baseUrl.startsWith("http://10.0.2.2")
        if (isLocal) return 0
        val lower = modelId.lowercase()
        return when {
            lower.contains("gemini-2") || lower.contains("gemini-1.5") -> 1_000_000
            lower.contains("claude-") ||
                lower.contains("gpt-4o") ||
                lower.contains("gpt-4.1") ||
                lower.contains("gpt-5") ||
                lower.contains("llama-3.3") ||
                lower.contains("llama-3.1") ||
                lower.contains("qwen") -> 128_000
            else -> 0
        }
    }

    fun clearByoApiKey() {
        viewModelScope.launch {
            settingsRepository.clearByoApiKey()
            _feedback.value = ModelsUiFeedback(bannerMessage = "Cleared stored Cloud BYO API key.")
        }
    }

    fun testByoConnection(baseUrl: String, typedApiKey: String) {
        viewModelScope.launch {
            _feedback.value = ModelsUiFeedback(testingConnection = true)
            val keyToUse = typedApiKey.trim().ifEmpty { settingsRepository.getDecryptedByoApiKey() }
            byoApiClient.testConnection(baseUrl, keyToUse)
                .onSuccess { msg ->
                    _feedback.value = ModelsUiFeedback(bannerMessage = msg, isError = false)
                }
                .onFailure { err ->
                    _feedback.value = ModelsUiFeedback(
                        bannerMessage = err.localizedMessage ?: "Connection test failed.",
                        isError = true
                    )
                }
        }
    }

    fun fetchOpenRouterModels(typedApiKey: String = "") {
        if (_loadingOpenRouterModels.value) return
        viewModelScope.launch {
            _loadingOpenRouterModels.value = true
            _openRouterError.value = null
            val keyToUse = typedApiKey.trim().ifEmpty { settingsRepository.getDecryptedByoApiKey() }
            byoApiClient.fetchOpenRouterModels(keyToUse)
                .onSuccess { list ->
                    _openRouterModels.value = list
                }
                .onFailure { err ->
                    _openRouterError.value = err.localizedMessage ?: "Could not load OpenRouter models."
                }
            _loadingOpenRouterModels.value = false
        }
    }

    fun clearOpenRouterError() {
        _openRouterError.value = null
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ModelsViewModel(
                        modelRepository = container.repository,
                        templateRepository = container.repository,
                        settingsRepository = container.settingsRepository,
                        downloadManager = container.modelDownloadManager,
                        localBridge = container.localBridge,
                        byoApiClient = container.byoApiClient,
                        hardwareProfileProvider = container.hardwareProfileProvider
                    ) as T
                }
            }
    }
}
