package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.AppContainer
import com.example.audio.RecordingPhase
import com.example.data.AppSettings
import com.example.ui.components.AmbientStudioBackground
import com.example.ui.components.FloatingProcessingTopPill
import com.example.ui.components.FloatingRecordingTopPill
import com.example.ui.components.pressScale
import com.example.ui.screens.MeetingsScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RecordScreen
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.MeetingsViewModel
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.RecorderViewModel
import kotlin.math.roundToInt

enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    RECORD("record", "Record", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    MEETINGS("meetings", "Meetings", Icons.Filled.FolderCopy, Icons.Outlined.FolderCopy),
    MODELS("models", "Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
}

@Immutable
data class NotificationMeetingTarget(
    val meetingId: Long,
    val openSummaryTab: Boolean,
    val nonce: Long
)

@Composable
fun RecruitTapeShell(
    container: AppContainer,
    appSettings: AppSettings,
    notificationTarget: NotificationMeetingTarget? = null,
    onConsumeNotificationTarget: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val recorderVm: RecorderViewModel = viewModel(factory = RecorderViewModel.factory(container))
    val meetingsVm: MeetingsViewModel = viewModel(factory = MeetingsViewModel.factory(container))
    val modelsVm: ModelsViewModel = viewModel(factory = ModelsViewModel.factory(container))

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.RECORD) }
    var openLocalModelsSignal by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(notificationTarget?.nonce) {
        val target = notificationTarget ?: return@LaunchedEffect
        if (appSettings.onboardingCompleted) {
            meetingsVm.openMeeting(target.meetingId, openSummaryTab = target.openSummaryTab)
            currentDestination = AppDestination.MEETINGS
            onConsumeNotificationTarget()
        }
    }

    if (!appSettings.onboardingCompleted) {
        OnboardingScreen(
            modelsViewModel = modelsVm,
            onEnterApp = {
                currentDestination = AppDestination.RECORD
                modelsVm.setOnboardingCompleted(true)
            },
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = currentDestination != AppDestination.RECORD) {
        currentDestination = AppDestination.RECORD
    }

    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val activeBackgroundTask by meetingsVm.activeBackgroundTask.collectAsStateWithLifecycle()
    val selectedMeetingId by meetingsVm.selectedMeetingId.collectAsStateWithLifecycle()
    val recorderTelemetry by recorderVm.telemetry.collectAsStateWithLifecycle()
    val isLiveRecording = recorderTelemetry.phase == RecordingPhase.RECORDING ||
        recorderTelemetry.phase == RecordingPhase.PAUSED
    val showRecordingTopPill = isLiveRecording && currentDestination != AppDestination.RECORD
    val showFloatingTopPill = activeBackgroundTask != null &&
        !(currentDestination == AppDestination.MEETINGS && selectedMeetingId == activeBackgroundTask?.meetingId)

    fun selectDestination(dest: AppDestination) {
        if (currentDestination != dest) {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentDestination = dest
        }
    }

    // Single persistent edge-to-edge ambient backdrop eliminates top-area flash/flicker on page changes
    AmbientStudioBackground(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 720.dp
            val isExpanded = maxWidth >= 840.dp

            val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
                Box(modifier = contentMod) {
                    AnimatedContent(
                        targetState = currentDestination,
                        transitionSpec = {
                            if (!uiPrefs.smoothAnimations) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                            }
                        },
                        label = "rootDestinationTransition"
                    ) { dest ->
                    when (dest) {
                        AppDestination.RECORD -> RecordScreen(
                            viewModel = recorderVm,
                            modelsViewModel = modelsVm,
                            onProcessNow = { meetingId ->
                                meetingsVm.selectMeeting(meetingId)
                                meetingsVm.processMeeting(meetingId)
                                currentDestination = AppDestination.MEETINGS
                            },
                            onOpenArchive = {
                                currentDestination = AppDestination.MEETINGS
                            },
                            onOpenSettings = {
                                currentDestination = AppDestination.MODELS
                            }
                        )

                        AppDestination.MEETINGS -> MeetingsScreen(
                            viewModel = meetingsVm,
                            isExpandedWidth = isExpanded,
                            onNavigateToRecord = { currentDestination = AppDestination.RECORD },
                            onOpenLocalModelsSettings = {
                                openLocalModelsSignal++
                                currentDestination = AppDestination.MODELS
                            }
                        )

                        AppDestination.MODELS -> ModelsScreen(
                            viewModel = modelsVm,
                            openLocalModelsSignal = openLocalModelsSignal
                        )
                    }
                }
            }
        }

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    AppDestination.entries.forEach { dest ->
                        val selected = currentDestination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { selectDestination(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = RecruitTapeTokens.colors.studioAccent,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = RecruitTapeTokens.colors.studioAccentContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }
                VerticalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                mainContent(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    FloatingGlassNavDock(
                        currentDestination = currentDestination,
                        onSelectDestination = ::selectDestination
                    )
                }
            ) { innerPadding ->
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }

        // Minimal global Top Header Pills centered cleanly on both axes (live recording + background AI/STT)
        AnimatedVisibility(
            visible = showRecordingTopPill || showFloatingTopPill,
            enter = if (uiPrefs.smoothAnimations) {
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    initialOffsetY = { -it }
                ) + fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.90f)
            } else {
                fadeIn(tween(0))
            },
            exit = if (uiPrefs.smoothAnimations) {
                slideOutVertically(tween(150)) { -it } + fadeOut(tween(130)) + scaleOut(tween(140), targetScale = 0.92f)
            } else {
                fadeOut(tween(0))
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 44.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showRecordingTopPill) {
                    FloatingRecordingTopPill(
                        elapsedMs = recorderTelemetry.elapsedMs,
                        isPaused = recorderTelemetry.phase == RecordingPhase.PAUSED,
                        onClick = { selectDestination(AppDestination.RECORD) }
                    )
                }
                if (showFloatingTopPill) {
                    activeBackgroundTask?.let { task ->
                        FloatingProcessingTopPill(
                            task = task,
                            onClick = {
                                meetingsVm.openMeeting(
                                    meetingId = task.meetingId,
                                    openSummaryTab = task.isSummarizing
                                )
                                currentDestination = AppDestination.MEETINGS
                            },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * Sleek Floating Hairline Capsule Navigation Dock:
 * Precision 1dp monochrome hairline border, clean neutral sliding active capsule with crisp
 * border, restrained single-accent icon + subtle indicator dot, and spring-damped motion.
 */
@Composable
private fun FloatingGlassNavDock(
    currentDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val isDark = uiPrefs.isDarkTheme
    val destinations = AppDestination.entries
    val selectedIndex = currentDestination.ordinal

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (uiPrefs.smoothAnimations) {
            spring(
                dampingRatio = 0.88f,
                stiffness = 440f
            )
        } else {
            tween(0)
        },
        label = "floatingDockActiveIndex"
    )

    val dockShape = RoundedCornerShape(20.dp)
    val pillShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = dockShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, colors.hairlineStrong),
            shadowElevation = if (isDark) 6.dp else 4.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            ) {
                val slotWidthDp = maxWidth / destinations.size

                // Nested active indicator capsule aligned to 20dp - 4dp = 16dp
                Surface(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (animatedIndex * slotWidthDp.toPx()).roundToInt(),
                                y = 0
                            )
                        }
                        .width(slotWidthDp)
                        .height(52.dp),
                    shape = pillShape,
                    color = colors.studioAccentContainer,
                    border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.42f))
                ) {}

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    destinations.forEach { dest ->
                        val selected = dest == currentDestination
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.04f else 0.98f,
                            animationSpec = tween(if (uiPrefs.smoothAnimations) 160 else 0),
                            label = "dockIconScale_${dest.route}"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (selected) {
                                colors.studioAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(if (uiPrefs.smoothAnimations) 150 else 0),
                            label = "dockColor_${dest.route}"
                        )
                        val labelColor by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(if (uiPrefs.smoothAnimations) 150 else 0),
                            label = "dockLabelColor_${dest.route}"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(pillShape)
                                .pressScale(interactionSource, pressedScale = 0.97f)
                                .semantics { this.selected = selected }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelectDestination(dest) }
                                )
                                .testTag("nav_${dest.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                                tint = iconTint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = dest.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = labelColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

