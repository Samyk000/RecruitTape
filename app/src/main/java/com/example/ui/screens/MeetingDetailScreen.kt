package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.PlaybackState
import com.example.audio.formatDurationClock
import com.example.data.SpeakerEntity
import com.example.data.TranscriptSegmentEntity
import com.example.ui.components.TemplateManagerSheet
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.viewmodel.MeetingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MeetingDetailTab(val label: String) {
    TRANSCRIPT("Transcript"),
    SUMMARY("Summary")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MeetingDetailScreen(
    viewModel: MeetingsViewModel,
    onBack: (() -> Unit)?,
    onOpenLocalModelsSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val detail by viewModel.detailState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val templates by viewModel.summaryTemplates.collectAsStateWithLifecycle()
    val defaultTemplateId by viewModel.defaultTemplateId.collectAsStateWithLifecycle()
    val openSummaryTabNonce by viewModel.openSummaryTabNonce.collectAsStateWithLifecycle()
    val meeting = detail.meeting

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    LaunchedEffect(meeting?.archiveFilePath) {
        meeting?.let { viewModel.loadAudioForMeeting(it) }
    }

    var activeTab by rememberSaveable(meeting?.id) { mutableStateOf(MeetingDetailTab.TRANSCRIPT) }
    LaunchedEffect(openSummaryTabNonce) {
        if (openSummaryTabNonce > 0) {
            activeTab = MeetingDetailTab.SUMMARY
        }
    }
    var selectedTemplateId by rememberSaveable(meeting?.id) {
        mutableStateOf(detail.summary?.templateId ?: defaultTemplateId)
    }
    var hasUserPickedTemplate by rememberSaveable(meeting?.id) { mutableStateOf(false) }
    LaunchedEffect(meeting?.id, detail.summary?.templateId) {
        val summaryTplId = detail.summary?.templateId
        if (!hasUserPickedTemplate && summaryTplId != null) {
            selectedTemplateId = summaryTplId
        }
    }
    var showTemplateSheet by remember { mutableStateOf(false) }
    var copyFeedback by remember { mutableStateOf<String?>(null) }

    var editingSpeaker by remember { mutableStateOf<SpeakerEntity?>(null) }
    var reassigningSegment by remember { mutableStateOf<TranscriptSegmentEntity?>(null) }
    var editingSegmentText by remember { mutableStateOf<TranscriptSegmentEntity?>(null) }
    var renamingMeeting by remember { mutableStateOf(false) }

    if (meeting == null) {
        Box(
            modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val dateSubtitle = remember(meeting.createdAt, meeting.durationMs) {
        val d = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(meeting.createdAt))
        "$d · ${formatDurationClock(meeting.durationMs)}"
    }
    val palette = RecruitTapeTokens.colors.speakerColors

    // Dialogs
    if (renamingMeeting) {
        var titleDraft by remember(meeting.title) { mutableStateOf(meeting.title) }
        AlertDialog(
            onDismissRequest = { renamingMeeting = false },
            title = { Text("Rename Meeting") },
            text = {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Meeting title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameMeeting(meeting.id, titleDraft)
                    renamingMeeting = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingMeeting = false }) { Text("Cancel") }
            }
        )
    }

    editingSpeaker?.let { spk ->
        var nameDraft by remember(spk.id) { mutableStateOf(spk.displayName) }
        var roleDraft by remember(spk.id) { mutableStateOf(spk.roleTag) }
        AlertDialog(
            onDismissRequest = { editingSpeaker = null },
            title = { Text("Name Speaker") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Updating this label renames ${spk.displayName} across the whole transcript and future summaries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Name") },
                        placeholder = { Text("e.g. Alex, Priya, Hiring Manager") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = roleDraft,
                        onValueChange = { roleDraft = it },
                        label = { Text("Role or Note (optional)") },
                        placeholder = { Text("e.g. Hiring Manager, Tech Lead, Me") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Hiring Manager", "Me", "Team Member").forEach { quick ->
                            FilterChip(
                                selected = nameDraft == quick,
                                onClick = { nameDraft = quick },
                                label = { Text(quick) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameSpeaker(meeting.id, spk.speakerKey, nameDraft, roleDraft)
                    editingSpeaker = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSpeaker = null }) { Text("Cancel") }
            }
        )
    }

    reassigningSegment?.let { seg ->
        var newSpeakerDraft by remember(seg.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reassigningSegment = null },
            title = { Text(if (seg.speakerKey.isBlank()) "Tag Speaker (Optional)" else "Change Speaker Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "[${formatDurationClock(seg.startMs)}] \"${seg.text.take(90)}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (detail.speakers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            detail.speakers.forEach { spk ->
                                val pair = palette[spk.colorIndex % palette.size]
                                val isCurrent = seg.speakerKey == spk.speakerKey
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.reassignSegmentSpeaker(seg.id, spk.speakerKey)
                                            reassigningSegment = null
                                        },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isCurrent) pair.second else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, pair.first.copy(alpha = 0.40f))
                                ) {
                                    Text(
                                        text = "${spk.displayName}${if (spk.roleTag.isNotBlank()) " · ${spk.roleTag}" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = pair.first,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newSpeakerDraft,
                        onValueChange = { newSpeakerDraft = it },
                        label = { Text("New speaker name") },
                        placeholder = { Text("e.g. Me, Alex, Hiring Manager") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_speaker_name_input")
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Me", "Hiring Manager", "Candidate").forEach { quick ->
                            FilterChip(
                                selected = newSpeakerDraft.equals(quick, ignoreCase = true),
                                onClick = { newSpeakerDraft = quick },
                                label = { Text(quick) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newSpeakerDraft.trim().isNotEmpty(),
                    onClick = {
                        viewModel.addManualSpeakerAndAssign(
                            meetingId = meeting.id,
                            segmentId = seg.id,
                            displayName = newSpeakerDraft
                        )
                        reassigningSegment = null
                    }
                ) { Text("Tag") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (seg.speakerKey.isNotBlank()) {
                        TextButton(
                            onClick = {
                                viewModel.clearSegmentSpeaker(meeting.id, seg.id)
                                reassigningSegment = null
                            }
                        ) {
                            Text("Remove tag", color = RecruitTapeTokens.colors.removedInk)
                        }
                    }
                    TextButton(onClick = { reassigningSegment = null }) { Text("Cancel") }
                }
            }
        )
    }

    editingSegmentText?.let { seg ->
        var textDraft by remember(seg.id) { mutableStateOf(seg.text) }
        AlertDialog(
            onDismissRequest = { editingSegmentText = null },
            title = { Text("Edit Transcript Line") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Spoken text") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateSegmentText(seg.id, textDraft)
                    editingSegmentText = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSegmentText = null }) { Text("Cancel") }
            }
        )
    }

    if (showTemplateSheet) {
        TemplateManagerSheet(
            templates = templates,
            activeTemplateId = selectedTemplateId,
            onSelectTemplate = { tplId ->
                selectedTemplateId = tplId
                viewModel.selectDefaultTemplate(tplId)
            },
            onSaveCustomTemplate = { existingId, title, desc, sections ->
                viewModel.saveCustomTemplate(existingId, title, desc, sections) { savedId ->
                    selectedTemplateId = savedId
                }
            },
            onDuplicateTemplate = { source ->
                viewModel.duplicateTemplate(source) { copy ->
                    selectedTemplateId = copy.id
                }
            },
            onDeleteCustomTemplate = { tplId ->
                viewModel.deleteCustomTemplate(tplId)
            },
            onDismiss = { showTemplateSheet = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Editorial Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("meeting_detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to meetings")
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { renamingMeeting = true }
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = dateSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = meeting.title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { renamingMeeting = true }) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename meeting")
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        // Compact Audio Player Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            CompactAudioPlayerBar(
                detail = detail,
                playback = playback,
                onTogglePlay = viewModel::togglePlayPause,
                onSeek = { ms -> viewModel.seekTo(ms, autoPlay = false) },
                onCycleSpeed = viewModel::cyclePlaybackSpeed
            )
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        // Segmented Switcher: Transcript | Summary
        val detailSegColors = SegmentedButtonDefaults.colors(
            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
            activeContentColor = RecruitTapeTokens.colors.studioAccent,
            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f),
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
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                MeetingDetailTab.entries.forEachIndexed { idx, tab ->
                    val label = when (tab) {
                        MeetingDetailTab.TRANSCRIPT -> if (detail.transcript.isNotEmpty()) {
                            "Transcript (${detail.transcript.size})"
                        } else {
                            "Transcript"
                        }
                        MeetingDetailTab.SUMMARY -> if (detail.summary != null) {
                            "Summary · Ready"
                        } else {
                            "Summary"
                        }
                    }
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, MeetingDetailTab.entries.size),
                        colors = detailSegColors,
                        modifier = Modifier.testTag("meeting_tab_${tab.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)

        val smooth = RecruitTapeTokens.prefs.smoothAnimations
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (!smooth) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideDir = if (forward) 1 else -1
                    (slideInHorizontally(tween(180)) { width -> slideDir * (width / 14) } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(140)) { width -> -slideDir * (width / 16) } +
                            fadeOut(tween(130)))
                }
            },
            label = "meetingDetailTabTransition",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                MeetingDetailTab.TRANSCRIPT -> TranscriptTabContent(
                    detail = detail,
                    playback = playback,
                    onProcess = { viewModel.processMeeting(meeting.id) },
                    onCancelProcess = viewModel::cancelProcessing,
                    onSwitchToSummary = { activeTab = MeetingDetailTab.SUMMARY },
                    onEditSpeaker = { editingSpeaker = it },
                    onReassignSegment = { reassigningSegment = it },
                    onEditSegmentText = { editingSegmentText = it },
                    onSeekPlay = { ms -> viewModel.seekTo(ms, autoPlay = true) }
                )

                MeetingDetailTab.SUMMARY -> SummaryTabContent(
                    detail = detail,
                    templates = templates,
                    selectedTemplateId = selectedTemplateId,
                    copyFeedback = copyFeedback,
                    onDismissCopyFeedback = { copyFeedback = null },
                    onSelectTemplate = { tplId ->
                        hasUserPickedTemplate = true
                        selectedTemplateId = tplId
                        detail.summaries.firstOrNull { it.templateId == tplId }?.let { existingForTpl ->
                            viewModel.selectSavedSummary(existingForTpl.id)
                        }
                    },
                    onManageTemplates = { showTemplateSheet = true },
                    onApplyModelFit = { rec ->
                        viewModel.applyModelFitRecommendation(
                            recommendation = rec,
                            onOpenLocalModelsSettings = onOpenLocalModelsSettings
                        )
                    },
                    onGenerateSummary = { replacePrevious ->
                        hasUserPickedTemplate = false
                        viewModel.generateSummary(
                            meetingId = meeting.id,
                            templateId = selectedTemplateId,
                            replaceExistingSummaries = replacePrevious
                        )
                    },
                    onSelectSavedSummary = { summaryId ->
                        viewModel.selectSavedSummary(summaryId)
                        detail.summaries.firstOrNull { it.id == summaryId }?.let { picked ->
                            selectedTemplateId = picked.templateId
                        }
                    },
                    onDeleteSavedSummary = viewModel::deleteSavedSummary,
                    onCancelSummary = viewModel::cancelSummarization,
                    onDismissSummaryError = viewModel::clearSummaryError,
                    onGoTranscribeFirst = {
                        activeTab = MeetingDetailTab.TRANSCRIPT
                        if (!detail.isProcessing) viewModel.processMeeting(meeting.id)
                    },
                    onCopyNotes = {
                        val md = detail.summary?.markdownContent ?: return@SummaryTabContent
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("${meeting.title} Summary", md))
                        copyFeedback = "Copied meeting summary to clipboard."
                    },
                    onShareNotes = {
                        val exportMd = viewModel.buildExportMarkdown(detail)
                        if (exportMd.isNotBlank()) {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${meeting.title} — Meeting Notes")
                                putExtra(Intent.EXTRA_TEXT, exportMd)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Meeting Notes"))
                        }
                    },
                    onTimestampClick = { ms -> viewModel.seekTo(ms, autoPlay = true) }
                )
            }
        }
    }
}
