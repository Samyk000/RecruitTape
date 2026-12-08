package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import kotlinx.coroutines.delay
import com.example.audio.LiveTranscriptEntry
import com.example.audio.RecordingPhase
import com.example.audio.RecordingStateHolder
import com.example.audio.formatDurationClock
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.MachinedTransportButton
import com.example.ui.components.QuickModelSwitcherSheet
import com.example.ui.components.RollingClockText
import com.example.ui.components.VoiceReactiveSolveOrb
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.ModelsViewModel
import com.example.ui.viewmodel.RecorderViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    viewModel: RecorderViewModel,
    modelsViewModel: ModelsViewModel,
    onProcessNow: (Long) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs

    fun triggerHaptic(type: HapticFeedbackType) {
        if (uiPrefs.hapticsEnabled) {
            haptic.performHapticFeedback(type)
        }
    }

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allModels by modelsViewModel.models.collectAsStateWithLifecycle()

    var permissionDeniedNote by remember { mutableStateOf<String?>(null) }
    var archivedToastMessage by remember { mutableStateOf<String?>(null) }
    var showCancelConfirmDialog by remember { mutableStateOf(false) }
    var showModelSwitcherSheet by remember { mutableStateOf(false) }

    fun launchCaptureFlow() {
        permissionDeniedNote = null
        archivedToastMessage = null
        triggerHaptic(HapticFeedbackType.LongPress)
        viewModel.startRecording()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            launchCaptureFlow()
        } else {
            permissionDeniedNote = "Microphone access is required to record your call or meeting."
        }
    }

    fun requestPermissionsAndStart() {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            launchCaptureFlow()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionsLauncher.launch(perms)
        }
    }

    val isActive = telemetry.phase == RecordingPhase.RECORDING || telemetry.phase == RecordingPhase.PAUSED
    val isSaving = telemetry.phase == RecordingPhase.SAVING

    // Cancel Active Recording Confirmation Dialog
    if (showCancelConfirmDialog && isActive) {
        AlertDialog(
            onDismissRequest = { showCancelConfirmDialog = false },
            title = { Text("Discard this recording?") },
            text = {
                Text(
                    text = "Canceling deletes the current audio (${formatDurationClock(telemetry.elapsedMs)}) and live transcript without saving it to Meetings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirmDialog = false
                        triggerHaptic(HapticFeedbackType.LongPress)
                        viewModel.cancelRecording()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecruitTapeTokens.colors.removedInk,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_cancel_recording_button")
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelConfirmDialog = false },
                    modifier = Modifier.testTag("keep_recording_button")
                ) {
                    Text("Keep Recording")
                }
            }
        )
    }

    // Post-Stop Action Popup: Save to Archive (Left) vs Process Now (Right) + Top Discard Icon
    val savedMeetingId = telemetry.lastSavedMeetingId
    if (savedMeetingId != null && telemetry.phase == RecordingPhase.IDLE) {
        var titleDraft by remember(savedMeetingId) {
            mutableStateOf(telemetry.lastSavedMeetingTitle)
        }
        var confirmDiscard by remember(savedMeetingId) {
            mutableStateOf(false)
        }
        val colors = RecruitTapeTokens.colors
        Dialog(onDismissRequest = { viewModel.clearSavedPrompt() }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, colors.hairlineStrong),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Recording Saved",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (telemetry.lastSavedDurationMs > 0L) {
                                EditorialBadge(
                                    label = "DURATION ${formatDurationClock(telemetry.lastSavedDurationMs)}",
                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                    containerColor = colors.studioAccentContainer,
                                    mono = true
                                )
                            }
                        }
                        IconButton(
                            onClick = { confirmDiscard = !confirmDiscard },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("post_stop_discard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Discard recording",
                                tint = colors.removedInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (confirmDiscard) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.removedContainer,
                            border = BorderStroke(1.dp, colors.removedInk.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Delete this recording permanently without saving to Meetings?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { confirmDiscard = false },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                    ) {
                                        Text(
                                            text = "Keep",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.discardSavedMeeting(savedMeetingId)
                                            archivedToastMessage = "Recording discarded."
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.removedInk,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .testTag("post_stop_confirm_discard_button")
                                    ) {
                                        Text(
                                            text = "Discard",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Transcribe and separate speakers now, or save to Meetings archive for later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            label = { Text("Meeting name (optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("post_stop_title_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.updateSavedMeetingTitle(savedMeetingId, titleDraft)
                                    viewModel.clearSavedPrompt()
                                    archivedToastMessage = "Saved to Meetings archive. You can transcribe it anytime."
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.hairlineStrong),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("post_stop_save_archive_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderCopy,
                                    contentDescription = null,
                                    tint = colors.studioAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Save to Archive",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.updateSavedMeetingTitle(savedMeetingId, titleDraft)
                                    viewModel.clearSavedPrompt()
                                    onProcessNow(savedMeetingId)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.studioAccentContainer,
                                    contentColor = MaterialTheme.colorScheme.onBackground
                                ),
                                border = BorderStroke(1.4.dp, colors.studioAccent),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("post_stop_process_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = colors.studioAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Process Now",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
            EditorialMasthead(
                eyebrow = when (telemetry.phase) {
                    RecordingPhase.RECORDING -> "Recording in progress"
                    RecordingPhase.PAUSED -> "Paused"
                    RecordingPhase.SAVING -> "Saving recording…"
                    RecordingPhase.IDLE -> "Call & meeting recorder"
                },
                title = "RecruitTape",
                isLiveDotVisible = telemetry.phase == RecordingPhase.RECORDING,
                leading = {
                    Surface(
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("record_header_app_icon"),
                        shape = CircleShape,
                        color = if (uiPrefs.isDarkTheme) Color(0xFF18191D) else Color(0xFFFAF5F2),
                        border = BorderStroke(
                            width = 1.dp,
                            color = RecruitTapeTokens.colors.hairlineStrong
                        ),
                        shadowElevation = 0.dp
                    ) {
                        Image(
                            painter = painterResource(
                                id = if (uiPrefs.isDarkTheme) {
                                    R.drawable.ic_recruittape_app_icon_dark
                                } else {
                                    R.drawable.ic_recruittape_app_icon_light
                                }
                            ),
                            contentDescription = "RecruitTape app icon",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                },
                trailing = {
                    val switcherInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale(switcherInteraction, pressedScale = 0.92f)
                            .clickable(
                                interactionSource = switcherInteraction,
                                indication = null,
                                onClick = {
                                    triggerHaptic(HapticFeedbackType.TextHandleMove)
                                    showModelSwitcherSheet = true
                                }
                            )
                            .testTag("record_quick_model_switcher"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = RecruitTapeTokens.colors.studioAccentContainer,
                            border = BorderStroke(
                                width = 1.dp,
                                color = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.42f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = "Quick switch local models",
                                    tint = RecruitTapeTokens.colors.studioAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeError = permissionDeniedNote ?: telemetry.errorMessage
                if (!activeError.isNullOrBlank()) {
                    InlineStatusBanner(
                        message = activeError,
                        isError = true,
                        onDismiss = {
                            permissionDeniedNote = null
                            viewModel.clearError()
                        }
                    )
                }

                telemetry.captureNotice?.takeIf { it.isNotBlank() }?.let { notice ->
                    InlineStatusBanner(
                        message = notice,
                        isError = false,
                        onDismiss = { viewModel.clearCaptureNotice() }
                    )
                }

                AnimatedVisibility(visible = !archivedToastMessage.isNullOrBlank() && !isActive) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RecruitTapeTokens.colors.studioAccentContainer,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = archivedToastMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                archivedToastMessage = null
                                onOpenArchive()
                            }) {
                                Text(
                                    text = "Open Meetings",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }

                // Hardware Precision Tape & VU Instrument Deck
                EditorialCard(
                    glowAccent = telemetry.phase == RecordingPhase.RECORDING
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Readout Group: Minimal animated status icon/chip paired cleanly above centered timer
                        RecordingDeckStatusChip(
                            phase = telemetry.phase,
                            isSpeechDetected = telemetry.isSpeechDetected,
                            audioLevelProvider = RecordingStateHolder::currentAudioLevel,
                            modifier = Modifier.testTag("recording_status_badge")
                        )

                        Spacer(Modifier.height(10.dp))

                        val timerFontSize = if (telemetry.elapsedMs >= 3_600_000L) 34.sp else 44.sp
                        val timerLineHeight = if (telemetry.elapsedMs >= 3_600_000L) 38.sp else 48.sp
                        RollingClockText(
                            text = formatDurationClock(telemetry.elapsedMs),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontFamily = TelemetryMonoFamily,
                                fontSize = timerFontSize,
                                lineHeight = timerLineHeight,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("recording_timer_text")
                        )

                        Spacer(Modifier.height(18.dp))

                        // Focal Constellation Orb
                        VoiceReactiveSolveOrb(
                            audioLevelProvider = RecordingStateHolder::currentAudioLevel,
                            isRecording = telemetry.phase == RecordingPhase.RECORDING,
                            isPaused = telemetry.phase == RecordingPhase.PAUSED,
                            isSpeechDetected = telemetry.isSpeechDetected,
                            orbSize = 132.dp
                        )

                        Spacer(Modifier.height(18.dp))

                        // Symmetrical Transport Cluster: Cancel & Pause flank Stop closely on exact centerline
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isActive,
                                    enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 160 else 0)),
                                    exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 120 else 0))
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            showCancelConfirmDialog = true
                                        },
                                        shape = RoundedCornerShape(22.dp),
                                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.removedInk.copy(alpha = 0.45f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .widthIn(min = 84.dp)
                                            .height(44.dp)
                                            .testTag("cancel_recording_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Cancel recording",
                                            tint = RecruitTapeTokens.colors.removedInk,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Cancel",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RecruitTapeTokens.colors.removedInk,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            MachinedTransportButton(
                                isRecording = telemetry.phase == RecordingPhase.RECORDING,
                                isPaused = telemetry.phase == RecordingPhase.PAUSED,
                                isSaving = isSaving,
                                buttonTestTag = if (isActive) "stop_recording_button" else "start_recording_button",
                                onClick = {
                                    if (isActive) {
                                        triggerHaptic(HapticFeedbackType.LongPress)
                                        viewModel.stopRecording()
                                    } else {
                                        requestPermissionsAndStart()
                                    }
                                }
                            )

                            Spacer(Modifier.width(12.dp))

                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isActive,
                                    enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 160 else 0)),
                                    exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 120 else 0))
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                                            if (telemetry.phase == RecordingPhase.PAUSED) {
                                                viewModel.resumeRecording()
                                            } else {
                                                viewModel.pauseRecording()
                                            }
                                        },
                                        shape = RoundedCornerShape(22.dp),
                                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairlineStrong),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .widthIn(min = 84.dp)
                                            .height(44.dp)
                                            .testTag("pause_resume_button")
                                    ) {
                                        Icon(
                                            imageVector = if (telemetry.phase == RecordingPhase.PAUSED) {
                                                Icons.Default.PlayArrow
                                            } else {
                                                Icons.Default.Pause
                                            },
                                            contentDescription = if (telemetry.phase == RecordingPhase.PAUSED) {
                                                "Resume recording"
                                            } else {
                                                "Pause recording"
                                            },
                                            tint = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = if (telemetry.phase == RecordingPhase.PAUSED) "Resume" else "Pause",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsible Live Transcript Studio Dropdown (measures exact space for silky open/close)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val expandedBodyHeight = (maxHeight - 56.dp).coerceIn(136.dp, 380.dp)
                    LiveTranscriptPanel(
                        entries = telemetry.liveTranscriptLines,
                        liveDraftText = telemetry.liveDraftText,
                        isRecording = telemetry.phase == RecordingPhase.RECORDING,
                        isPaused = telemetry.phase == RecordingPhase.PAUSED,
                        isSpeechDetected = telemetry.isSpeechDetected,
                        liveEnabled = settings.liveTranscriptEnabled,
                        statusNote = telemetry.liveTranscriptStatus,
                        expandedBodyHeight = expandedBodyHeight,
                        onToggleLive = { enabled ->
                            triggerHaptic(HapticFeedbackType.TextHandleMove)
                            viewModel.setLiveTranscriptEnabled(enabled)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showModelSwitcherSheet) {
        QuickModelSwitcherSheet(
            settings = settings,
            allModels = allModels,
            onSelectLocalVoice = { model -> modelsViewModel.selectLocalModelAndActivate(model) },
            onSelectLocalLlm = { model -> modelsViewModel.selectLocalModelAndActivate(model) },
            onOpenSettings = onOpenSettings,
            onDismiss = { showModelSwitcherSheet = false }
        )
    }
}

@Composable
private fun RecordingDeckStatusChip(
    phase: RecordingPhase,
    isSpeechDetected: Boolean,
    audioLevelProvider: () -> com.example.audio.LiveAudioLevel,
    modifier: Modifier = Modifier
) {
    val colors = RecruitTapeTokens.colors
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val accessibilityLabel = when (phase) {
        RecordingPhase.RECORDING -> if (isSpeechDetected) "Capturing speech" else "Listening"
        RecordingPhase.PAUSED -> "Paused"
        RecordingPhase.SAVING -> "Saving"
        RecordingPhase.IDLE -> "Ready"
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            phase == RecordingPhase.RECORDING && isSpeechDetected -> colors.studioAccentContainer
            phase == RecordingPhase.RECORDING -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
            phase == RecordingPhase.PAUSED -> colors.modifiedContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "deckStatusContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            phase == RecordingPhase.RECORDING && isSpeechDetected -> colors.studioAccent.copy(alpha = 0.34f)
            phase == RecordingPhase.PAUSED -> colors.modifiedInk.copy(alpha = 0.24f)
            else -> colors.hairline
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "deckStatusBorder"
    )

    Surface(
        modifier = modifier
            .height(28.dp)
            .semantics { contentDescription = accessibilityLabel },
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = phase == RecordingPhase.RECORDING,
                transitionSpec = {
                    val dur = if (smooth) 180 else 0
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "statusChipMode"
            ) { recordingActive ->
                if (recordingActive) {
                    SmoothAudioWaveIcon(
                        isSpeechDetected = isSpeechDetected,
                        audioLevelProvider = audioLevelProvider
                    )
                } else {
                    val labelText = when (phase) {
                        RecordingPhase.PAUSED -> "Paused"
                        RecordingPhase.SAVING -> "Saving"
                        else -> "Ready"
                    }
                    val textColor = when (phase) {
                        RecordingPhase.PAUSED -> colors.modifiedInk
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SmoothAudioWaveIcon(
    isSpeechDetected: Boolean,
    audioLevelProvider: () -> com.example.audio.LiveAudioLevel
) {
    val colors = RecruitTapeTokens.colors
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val lifecycleOwner = LocalLifecycleOwner.current
    val speechState by rememberUpdatedState(isSpeechDetected)
    val levelProviderState by rememberUpdatedState(audioLevelProvider)

    val phaseState = remember { mutableFloatStateOf(0f) }
    val energyState = remember { mutableFloatStateOf(0f) }
    val tick = remember { mutableLongStateOf(0L) }

    val waveTint by animateColorAsState(
        targetValue = if (isSpeechDetected) {
            colors.studioAccent
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "statusWaveTint"
    )

    LaunchedEffect(smooth, lifecycleOwner) {
        if (!smooth) {
            energyState.floatValue = if (speechState) 0.55f else 0.14f
            tick.longValue = tick.longValue + 1L
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastNanos == 0L) {
                        lastNanos = now
                        return@withFrameNanos
                    }
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = now

                    val rawAmp = levelProviderState().amplitude.coerceIn(0f, 1f)
                    val targetEnergy = if (speechState) {
                        maxOf(0.32f, rawAmp * 1.15f).coerceAtMost(1f)
                    } else {
                        (0.12f + rawAmp * 0.25f).coerceAtMost(0.30f)
                    }
                    val responseRate = if (targetEnergy > energyState.floatValue) 12f else 5.5f
                    energyState.floatValue += (targetEnergy - energyState.floatValue) * (dt * responseRate).coerceAtMost(1f)
                    phaseState.floatValue += dt * if (speechState) 6.2f else 2.6f
                    tick.longValue = tick.longValue + 1L
                }
            }
        }
    }

    Canvas(modifier = Modifier.size(width = 28.dp, height = 14.dp)) {
        tick.longValue
        val barCount = 5
        val envelope = floatArrayOf(0.46f, 0.82f, 1.0f, 0.82f, 0.46f)
        val strokePx = 2.1.dp.toPx()
        val spacing = (size.width - strokePx) / (barCount - 1)
        val centerY = size.height / 2f
        val energy = energyState.floatValue
        val phase = phaseState.floatValue
        val minHalf = 1.4.dp.toPx()
        val maxHalf = (size.height - strokePx) / 2f

        for (i in 0 until barCount) {
            val wave = kotlin.math.sin((phase - i * 0.85f).toDouble()).toFloat() * 0.5f + 0.5f
            val hFrac = (0.16f + energy * (0.45f + 0.55f * wave)) * envelope[i]
            val halfH = (minHalf + (maxHalf - minHalf) * hFrac).coerceIn(minHalf, maxHalf)
            val x = strokePx / 2f + i * spacing
            drawLine(
                color = waveTint,
                start = Offset(x, centerY - halfH),
                end = Offset(x, centerY + halfH),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}
