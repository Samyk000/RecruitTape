package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.data.SummaryTemplateSeeder
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.TemplateManagerSheet
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.ModelsViewModel

private enum class SettingsTab(val label: String) {
    ACTIVE_SETUP("Setup"),
    LOCAL_MODELS("Local"),
    CLOUD_BYO("Cloud"),
    APPEARANCE("Style")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    viewModel: ModelsViewModel,
    openLocalModelsSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val models by viewModel.models.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val summaryTemplates by viewModel.summaryTemplates.collectAsStateWithLifecycle()
    val hardware by viewModel.hardwareProfile.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val openRouterModels by viewModel.openRouterModels.collectAsStateWithLifecycle()
    val loadingOpenRouterModels by viewModel.loadingOpenRouterModels.collectAsStateWithLifecycle()
    val openRouterError by viewModel.openRouterError.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.ACTIVE_SETUP) }
    LaunchedEffect(openLocalModelsSignal) {
        if (openLocalModelsSignal > 0) {
            selectedTab = SettingsTab.LOCAL_MODELS
        }
    }
    var pendingDownloadModel by remember { mutableStateOf<LocalModelEntity?>(null) }
    var showTemplatesSheet by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingDownloadModel?.let { viewModel.startOrResumeDownload(it) }
        pendingDownloadModel = null
    }

    fun startDownloadWithPermission(model: LocalModelEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadModel = model
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOrResumeDownload(model)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshHardwareProfile()
    }

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importLocalModel(uri)
    }

    val voiceModels = remember(models) {
        val orderedIds = listOf(
            "parakeet-tdt-0.6b-v3-int8",
            "whisper-base",
            "whisper-small",
            "whisper-medium"
        )
        models.filter { it.kind == ModelKind.PARAKEET_ONNX || it.kind == ModelKind.WHISPER_GGML }
            .sortedBy { m -> orderedIds.indexOf(m.id).let { if (it < 0) 99 else it } }
    }
    val llmModels = remember(models) {
        val orderedIds = listOf(
            "gemma-2-2b-q4",
            "llama-3.2-3b-q4",
            "qwen2.5-3b-q4",
            "qwen3.5-4b-q4"
        )
        models.filter { it.kind == ModelKind.LLM_GGUF }
            .sortedBy { m -> orderedIds.indexOf(m.id).let { if (it < 0) 99 else it } }
    }

    val downloadedVoiceModels = remember(voiceModels) {
        voiceModels.filter { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }
    val downloadedLlmModels = remember(llmModels) {
        llmModels.filter { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }

    val effectiveVoiceId = remember(downloadedVoiceModels, settings.selectedLocalVoiceModelId) {
        downloadedVoiceModels.firstOrNull { it.id == settings.selectedLocalVoiceModelId }?.id
            ?: downloadedVoiceModels.firstOrNull()?.id
            ?: ""
    }
    val effectiveLlmId = remember(downloadedLlmModels, settings.selectedLocalLlmModelId) {
        downloadedLlmModels.firstOrNull { it.id == settings.selectedLocalLlmModelId }?.id
            ?: downloadedLlmModels.firstOrNull()?.id
            ?: ""
    }

    Column(modifier = modifier.fillMaxSize()) {
        EditorialMasthead(
            eyebrow = "Engine & model settings · v${BuildConfig.VERSION_NAME}",
            title = "Settings",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { viewModel.setOnboardingCompleted(false) },
                        modifier = Modifier.testTag("replay_onboarding_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Slideshow,
                            contentDescription = "Replay onboarding guide"
                        )
                    }
                    IconButton(
                        onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("import_local_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = "Import local model file"
                        )
                    }
                }
            }
        )

        val haptic = LocalHapticFeedback.current
        val uiPrefs = RecruitTapeTokens.prefs
        val settingsSegColors = SegmentedButtonDefaults.colors(
            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
            activeContentColor = MaterialTheme.colorScheme.onBackground,
            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f),
            inactiveContainerColor = MaterialTheme.colorScheme.surface,
            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveBorderColor = RecruitTapeTokens.colors.hairline
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                SettingsTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                if (uiPrefs.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                selectedTab = tab
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = SettingsTab.entries.size
                        ),
                        colors = settingsSegColors,
                        icon = {},
                        modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        feedback.bannerMessage?.takeIf { it.isNotBlank() }?.let { msg ->
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                InlineStatusBanner(
                    message = msg,
                    isError = feedback.isError,
                    onDismiss = viewModel::clearBanner
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                if (!uiPrefs.smoothAnimations) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideDir = if (forward) 1 else -1
                    (slideInHorizontally(tween(220)) { width -> slideDir * (width / 8) } +
                        fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(180)) { width -> -slideDir * (width / 10) } +
                            fadeOut(tween(160)))
                }
            },
            label = "settingsTabTransition",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                SettingsTab.ACTIVE_SETUP -> ActiveSetupTab(
                    settings = settings,
                    activeTemplateTitle = if (settings.defaultSummaryTemplateId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID) {
                        SummaryTemplateSeeder.AUTO_SMART_TITLE
                    } else {
                        summaryTemplates.firstOrNull { it.id == settings.defaultSummaryTemplateId }?.title
                            ?: SummaryTemplateSeeder.AUTO_SMART_TITLE
                    },
                    templateCount = summaryTemplates.size,
                    hardware = hardware,
                    downloadedVoiceModels = downloadedVoiceModels,
                    downloadedLlmModels = downloadedLlmModels,
                    effectiveVoiceId = effectiveVoiceId,
                    effectiveLlmId = effectiveLlmId,
                    onSelectSttMode = viewModel::setSttMode,
                    onSelectLlmMode = viewModel::setLlmMode,
                    onSelectLocalModel = viewModel::selectLocalModel,
                    onManageTemplates = { showTemplatesSheet = true },
                    onSelectArchiveFormat = viewModel::setArchiveFormat,
                    onGoToLocalModels = { selectedTab = SettingsTab.LOCAL_MODELS },
                    onGoToCloudByo = { selectedTab = SettingsTab.CLOUD_BYO }
                )

                SettingsTab.LOCAL_MODELS -> LocalModelsTab(
                    voiceModels = voiceModels,
                    llmModels = llmModels,
                    settings = settings,
                    effectiveVoiceId = effectiveVoiceId,
                    effectiveLlmId = effectiveLlmId,
                    hardware = hardware,
                    onDownload = ::startDownloadWithPermission,
                    onPause = viewModel::pauseDownload,
                    onSelectModel = viewModel::selectLocalModel,
                    onDelete = viewModel::deleteModel
                )

                SettingsTab.CLOUD_BYO -> CloudByoTab(
                    settings = settings,
                    testingConnection = feedback.testingConnection,
                    openRouterModels = openRouterModels,
                    loadingOpenRouterModels = loadingOpenRouterModels,
                    openRouterError = openRouterError,
                    onFetchOpenRouterModels = viewModel::fetchOpenRouterModels,
                    onDismissOpenRouterError = viewModel::clearOpenRouterError,
                    onSaveByo = { baseUrl, modelId, sttUrl, sttModel, key ->
                        viewModel.saveByoConfig(
                            baseUrl = baseUrl,
                            modelId = modelId,
                            sttBaseUrl = sttUrl,
                            sttModelId = sttModel,
                            newApiKey = key
                        )
                    },
                    onTestConnection = viewModel::testByoConnection,
                    onClearApiKey = viewModel::clearByoApiKey
                )

                SettingsTab.APPEARANCE -> AppearanceTab(
                    settings = settings,
                    onSelectThemeMode = viewModel::setThemeMode,
                    onSelectAccentColor = viewModel::setAccentColor,
                    onSelectReadingScale = viewModel::setReadingTextScale,
                    onToggleHaptics = viewModel::setHapticsEnabled
                )
            }
        }
    }

    if (showTemplatesSheet) {
        TemplateManagerSheet(
            templates = summaryTemplates,
            activeTemplateId = settings.defaultSummaryTemplateId,
            onSelectTemplate = viewModel::setDefaultSummaryTemplateId,
            onSaveCustomTemplate = viewModel::saveCustomTemplate,
            onDeleteTemplate = viewModel::deleteTemplate,
            onDismiss = { showTemplatesSheet = false }
        )
    }
}
