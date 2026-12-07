package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Videocam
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.data.AudioCaptureMode
import com.example.data.InferenceEngineMode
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

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            permissionDeniedNote = null
            archivedToastMessage = null
            viewModel.startRecording(
                projectionResultCode = result.resultCode,
                projectionData = result.data
            )
        } else {
            // User declined internal app audio prompt — stay cleanly in Idle with a friendly note
            permissionDeniedNote = "App audio share was canceled. Switch to Speakerphone / Room or allow audio capture to record Zoom & Teams."
        }
    }

    fun launchCaptureFlow() {
        permissionDeniedNote = null
        archivedToastMessage = null
        triggerHaptic(HapticFeedbackType.LongPress)
        if (settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            val mpm = context.getSystemService(MediaProjectionManager::class.java)
            if (mpm != null) {
                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                return
            }
        }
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
                    RecordingPhase.RECORDING -> if (telemetry.internalAudioActive) "App audio + mic live" else "Recording in progress"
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
                        // Two-Way Mobile Call & Meeting Capture Mode Switcher
                        val modeColors = SegmentedButtonDefaults.colors(
                            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
                            activeContentColor = MaterialTheme.colorScheme.onBackground,
                            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f),
                            inactiveContainerColor = MaterialTheme.colorScheme.surface,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            inactiveBorderColor = RecruitTapeTokens.colors.hairline
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = settings.captureMode == AudioCaptureMode.SPEAKERPHONE_ROOM,
                                onClick = { viewModel.setCaptureMode(AudioCaptureMode.SPEAKERPHONE_ROOM) },
                                enabled = !isActive && !isSaving,
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                colors = modeColors,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PhoneInTalk,
                                        contentDescription = null,
                                        tint = if (settings.captureMode == AudioCaptureMode.SPEAKERPHONE_ROOM) {
                                            RecruitTapeTokens.colors.studioAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("capture_mode_speakerphone")
                            ) {
                                Text("Speakerphone / Room", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC,
                                onClick = { viewModel.setCaptureMode(AudioCaptureMode.APP_AUDIO_AND_MIC) },
                                enabled = !isActive && !isSaving,
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                colors = modeColors,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Videocam,
                                        contentDescription = null,
                                        tint = if (settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC) {
                                            RecruitTapeTokens.colors.studioAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("capture_mode_app_audio")
                            ) {
                                Text("Zoom / Teams + Mic", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = when {
                                isActive && telemetry.internalAudioActive ->
                                    "Capturing internal call audio + your mic together."
                                settings.captureMode == AudioCaptureMode.APP_AUDIO_AND_MIC ->
                                    "Mobile Zoom & Teams: records internal call voices + your mic (even with earbuds)."
                                else ->
                                    "Phone calls & room meetings: tap Speaker on calls so both voices record clearly."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Spacer(Modifier.height(12.dp))

                        // Collision-safe Tabular Rolling Timer + Inline Signal Readout
                        val timerFontSize = if (telemetry.elapsedMs >= 3_600_000L) 32.sp else 38.sp
                        val timerLineHeight = if (telemetry.elapsedMs >= 3_600_000L) 36.sp else 44.sp
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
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
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("recording_timer_text")
                            )
                            Spacer(Modifier.width(8.dp))
                            EditorialBadge(
                                label = when (telemetry.phase) {
                                    RecordingPhase.RECORDING -> if (telemetry.isSpeechDetected) "Speech" else "Listening"
                                    RecordingPhase.PAUSED -> "Paused"
                                    RecordingPhase.SAVING -> "Saving"
                                    RecordingPhase.IDLE -> "Ready"
                                },
                                contentColor = when (telemetry.phase) {
                                    RecordingPhase.PAUSED -> RecruitTapeTokens.colors.modifiedInk
                                    RecordingPhase.RECORDING -> MaterialTheme.colorScheme.onBackground
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                containerColor = when (telemetry.phase) {
                                    RecordingPhase.RECORDING -> RecruitTapeTokens.colors.studioAccentContainer
                                    RecordingPhase.PAUSED -> RecruitTapeTokens.colors.modifiedContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.testTag("recording_status_badge")
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        VoiceReactiveSolveOrb(
                            audioLevelProvider = RecordingStateHolder::currentAudioLevel,
                            isRecording = telemetry.phase == RecordingPhase.RECORDING,
                            isPaused = telemetry.phase == RecordingPhase.PAUSED,
                            isSpeechDetected = telemetry.isSpeechDetected,
                            orbSize = 112.dp
                        )

                        Spacer(Modifier.height(12.dp))

                        // Centered Hardware Transport Ring + Narrow-Phone Safe Side Buttons
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isActive,
                                enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 160 else 0)),
                                exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 120 else 0)),
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        triggerHaptic(HapticFeedbackType.TextHandleMove)
                                        showCancelConfirmDialog = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.removedInk.copy(alpha = 0.45f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("cancel_recording_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel recording",
                                        tint = RecruitTapeTokens.colors.removedInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Cancel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RecruitTapeTokens.colors.removedInk,
                                        maxLines = 1
                                    )
                                }
                            }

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
                                },
                                modifier = Modifier.align(Alignment.Center)
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = isActive,
                                enter = fadeIn(tween(if (uiPrefs.smoothAnimations) 160 else 0)),
                                exit = fadeOut(tween(if (uiPrefs.smoothAnimations) 120 else 0)),
                                modifier = Modifier.align(Alignment.CenterEnd)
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
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairlineStrong),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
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
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (telemetry.phase == RecordingPhase.PAUSED) "Resume" else "Pause",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1
                                    )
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
                    val expandedBodyHeight = (maxHeight - 66.dp).coerceIn(136.dp, 360.dp)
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
