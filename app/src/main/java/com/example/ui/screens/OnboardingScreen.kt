package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Transcribe
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.audio.formatFileSize
import com.example.data.AppSettings
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.engine.OpenRouterModelOption
import com.example.ui.components.AmbientStudioBackground
import com.example.ui.components.AnimatedHiringQaPrivacyScene
import com.example.ui.components.AnimatedWaveToNotesScene
import com.example.ui.components.ByoSingleLinePresetRow
import com.example.ui.components.ByoTargetOptionRow
import com.example.ui.components.CollapsibleBaseUrlSection
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.OpenRouterModelBrowserPanel
import com.example.ui.components.isOpenRouterBaseUrl
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.ModelsViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    modelsViewModel: ModelsViewModel,
    onEnterApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    val models by modelsViewModel.models.collectAsStateWithLifecycle()
    val settings by modelsViewModel.settings.collectAsStateWithLifecycle()
    val feedback by modelsViewModel.feedback.collectAsStateWithLifecycle()
    val openRouterModels by modelsViewModel.openRouterModels.collectAsStateWithLifecycle()
    val loadingOpenRouterModels by modelsViewModel.loadingOpenRouterModels.collectAsStateWithLifecycle()
    val openRouterError by modelsViewModel.openRouterError.collectAsStateWithLifecycle()
    val hardwareProfile by modelsViewModel.hardwareProfile.collectAsStateWithLifecycle()

    var showByoSheet by remember { mutableStateOf(false) }
    var pendingDownloadModel by remember { mutableStateOf<LocalModelEntity?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        pendingDownloadModel?.let { modelsViewModel.startOrResumeDownload(it) }
        pendingDownloadModel = null
    }

    fun startDownloadWithNotificationPermission(model: LocalModelEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadModel = model
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            modelsViewModel.startOrResumeDownload(model)
        }
    }

    LaunchedEffect(Unit) {
        modelsViewModel.refreshHardwareProfile()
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

    val hasLocalVoiceReady = remember(voiceModels) {
        voiceModels.any { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }
    val hasLocalLlmReady = remember(llmModels) {
        llmModels.any { it.status == ModelStatus.READY || it.status == ModelStatus.LOADED }
    }

    // Flexible Local / Cloud mixing gate per step
    val voiceReady = hasLocalVoiceReady || settings.byoVoiceConfigured
    val llmReady = hasLocalLlmReady || settings.byoLlmConfigured
    val canEnterApp = voiceReady && llmReady

    AmbientStudioBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Editorial Masthead Step Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(RecruitTapeTokens.colors.studioAccent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "RecruitTape · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Step ${pagerState.currentPage + 1} of 3",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("onboarding_step_indicator")
                )
            }
            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

            // Manual Sliding 3-Page Pager
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_pager")
            ) { page ->
                when (page) {
                    0 -> OnboardingUseCasePage(isPageVisible = pagerState.currentPage == 0)
                    1 -> OnboardingAudiencePage(isPageVisible = pagerState.currentPage == 1)
                    2 -> OnboardingModelsPage(
                        voiceModels = voiceModels,
                        llmModels = llmModels,
                        hardware = hardwareProfile,
                        hasLocalVoiceReady = hasLocalVoiceReady,
                        hasLocalLlmReady = hasLocalLlmReady,
                        hasByoVoiceReady = settings.byoVoiceConfigured,
                        hasByoLlmReady = settings.byoLlmConfigured,
                        bannerMessage = feedback.bannerMessage,
                        isBannerError = feedback.isError,
                        onDismissBanner = modelsViewModel::clearBanner,
                        onDownload = ::startDownloadWithNotificationPermission,
                        onPause = modelsViewModel::pauseDownload
                    )
                }
            }

            // Bottom Navigation & Entry Gate Footer
            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Page indicator dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        val active = pagerState.currentPage == idx
                        val smooth = RecruitTapeTokens.prefs.smoothAnimations
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = if (smooth) {
                                spring(dampingRatio = 0.75f, stiffness = 400f)
                            } else {
                                tween(0)
                            },
                            label = "onboardingDotWidth"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        RecruitTapeTokens.colors.studioAccent
                                    } else {
                                        RecruitTapeTokens.colors.hairlineStrong
                                    }
                                )
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (pagerState.currentPage < 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pagerState.currentPage > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("onboarding_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Back")
                            }
                        } else {
                            Text(
                                text = "Swipe to explore",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("onboarding_next_button")
                        ) {
                            Text(if (pagerState.currentPage == 0) "Continue" else "Set Up AI")
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    // Slide 3: Strict Gate + Tactile Clickable BYO Config Button
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedVisibility(visible = canEnterApp) {
                            Button(
                                onClick = onEnterApp,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RecruitTapeTokens.colors.studioAccent,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("onboarding_enter_app_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Enter RecruitTape")
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (!canEnterApp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(1) }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("onboarding_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("onboarding_locked_enter_button")
                                ) {
                                    val hasDownloadingModel = voiceModels.any {
                                        it.status == ModelStatus.DOWNLOADING || it.status == ModelStatus.VERIFYING
                                    } || llmModels.any {
                                        it.status == ModelStatus.DOWNLOADING || it.status == ModelStatus.VERIFYING
                                    }
                                    val missingLabel = when {
                                        hasDownloadingModel && (!voiceReady || !llmReady) ->
                                            "Downloading in Background…"
                                        !voiceReady && !llmReady -> "Setup 1 Voice + 1 LLM to Enter"
                                        !voiceReady -> "Setup 1 Voice Model to Enter"
                                        else -> "Setup 1 LLM to Enter"
                                    }
                                    Text(missingLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        // Tactile secondary Cloud BYO setup trigger
                        OutlinedButton(
                            onClick = { showByoSheet = true },
                            border = BorderStroke(1.dp, RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("onboarding_use_byo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudQueue,
                                contentDescription = null,
                                tint = RecruitTapeTokens.colors.studioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Or configure Cloud BYO (OpenRouter / OpenAI)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showByoSheet) {
        OnboardingByoConfigSheet(
            settings = settings,
            hasLocalVoiceReady = hasLocalVoiceReady,
            hasLocalLlmReady = hasLocalLlmReady,
            isTesting = feedback.testingConnection,
            bannerMessage = feedback.bannerMessage,
            isBannerError = feedback.isError,
            openRouterModels = openRouterModels,
            loadingOpenRouterModels = loadingOpenRouterModels,
            openRouterError = openRouterError,
            onFetchOpenRouterModels = modelsViewModel::fetchOpenRouterModels,
            onDismissOpenRouterError = modelsViewModel::clearOpenRouterError,
            onDismissBanner = modelsViewModel::clearBanner,
            onTestConnection = modelsViewModel::testByoConnection,
            onSave = { baseUrl, modelId, sttUrl, sttModel, apiKey, applyVoice, applyLlm ->
                modelsViewModel.saveByoConfig(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    sttBaseUrl = sttUrl,
                    sttModelId = sttModel,
                    newApiKey = apiKey,
                    applyToVoice = applyVoice,
                    applyToLlm = applyLlm,
                    onSaved = { showByoSheet = false }
                )
            },
            onDismiss = { showByoSheet = false }
        )
    }
}
