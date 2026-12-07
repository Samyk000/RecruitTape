package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import com.example.audio.formatDurationClock
import com.example.data.MeetingEntity
import com.example.data.MeetingProcessingState
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.EditorialMasthead
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.MeetingsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingsScreen(
    viewModel: MeetingsViewModel,
    isExpandedWidth: Boolean,
    onNavigateToRecord: () -> Unit,
    onOpenLocalModelsSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val meetings by viewModel.meetings.collectAsStateWithLifecycle()
    val summarizedIds by viewModel.summarizedMeetingIds.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedMeetingId by viewModel.selectedMeetingId.collectAsStateWithLifecycle()

    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    var pendingDelete by remember { mutableStateOf<MeetingEntity?>(null) }

    val filteredMeetings = remember(meetings, summarizedIds, filterMode) {
        when (filterMode) {
            "SUMMARIZED" -> meetings.filter { it.id in summarizedIds }
            "READY" -> meetings.filter { it.processingState == MeetingProcessingState.READY }
            "UNPROCESSED" -> meetings.filter { it.processingState != MeetingProcessingState.READY }
            else -> meetings
        }
    }

    pendingDelete?.let { target ->
        ConfirmDestructiveDialog(
            title = "Delete Recording?",
            message = "Permanently deletes \"${target.title}\", its audio, transcript, and saved summaries.",
            confirmLabel = "Delete",
            confirmTestTag = "confirm_delete_meeting_button",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                viewModel.deleteMeeting(target.id)
                pendingDelete = null
            }
        )
    }

    val smoothAnimations = RecruitTapeTokens.prefs.smoothAnimations

    val listPane: @Composable (Modifier) -> Unit = { paneMod ->
        Column(modifier = paneMod.fillMaxSize()) {
            EditorialMasthead(
                eyebrow = "Meeting archive · ${meetings.size} recordings",
                title = "Meetings"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text("Search recordings…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    shape = RoundedCornerShape(10.dp),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meetings_search_input")
                )

                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onBackground,
                    selectedLeadingIconColor = RecruitTapeTokens.colors.studioAccent,
                    containerColor = MaterialTheme.colorScheme.surface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val chipBorderSelected = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = true,
                    borderColor = RecruitTapeTokens.colors.hairline,
                    selectedBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.50f),
                    borderWidth = 1.dp,
                    selectedBorderWidth = 1.dp
                )
                val chipBorderIdle = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = false,
                    borderColor = RecruitTapeTokens.colors.hairline,
                    selectedBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.50f),
                    borderWidth = 1.dp,
                    selectedBorderWidth = 1.dp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        shape = RoundedCornerShape(8.dp),
                        colors = chipColors,
                        border = if (filterMode == "ALL") chipBorderSelected else chipBorderIdle,
                        label = { Text("All (${meetings.size})", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = filterMode == "SUMMARIZED",
                        onClick = { filterMode = "SUMMARIZED" },
                        shape = RoundedCornerShape(8.dp),
                        colors = chipColors,
                        border = if (filterMode == "SUMMARIZED") chipBorderSelected else chipBorderIdle,
                        label = { Text("Summarized", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = filterMode == "READY",
                        onClick = { filterMode = "READY" },
                        shape = RoundedCornerShape(8.dp),
                        colors = chipColors,
                        border = if (filterMode == "READY") chipBorderSelected else chipBorderIdle,
                        label = { Text("Transcribed", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = filterMode == "UNPROCESSED",
                        onClick = { filterMode = "UNPROCESSED" },
                        shape = RoundedCornerShape(8.dp),
                        colors = chipColors,
                        border = if (filterMode == "UNPROCESSED") chipBorderSelected else chipBorderIdle,
                        label = { Text("Recorded", maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (filteredMeetings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialCard {
                        if (meetings.isEmpty()) {
                            PocketCassetteEmptyIllustration(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(136.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.MicNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        Text(
                            text = if (meetings.isEmpty()) "No recordings yet" else "No matching meetings",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (meetings.isEmpty()) {
                                "Tap Record to capture your next team or hiring call. Your audio, transcripts, and structured summaries stay private on your device."
                            } else {
                                "Try clearing your search or choosing another filter."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (meetings.isEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = onNavigateToRecord,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RecruitTapeTokens.colors.studioAccent,
                                    contentColor = RecruitTapeTokens.colors.onStudioAccent
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("empty_go_record_button")
                            ) {
                                Text("Start a Recording")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredMeetings, key = { it.id }) { meeting ->
                        MeetingArchiveCard(
                            meeting = meeting,
                            hasSummary = meeting.id in summarizedIds,
                            isSelected = meeting.id == selectedMeetingId,
                            onClick = { viewModel.selectMeeting(meeting.id) },
                            onDelete = { pendingDelete = meeting },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    if (isExpandedWidth) {
        Row(modifier = modifier.fillMaxSize()) {
            listPane(Modifier.weight(0.42f))
            VerticalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
            Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                if (selectedMeetingId != null) {
                    MeetingDetailScreen(
                        viewModel = viewModel,
                        onBack = null,
                        onOpenLocalModelsSettings = onOpenLocalModelsSettings
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Select a meeting to view its transcript and summary",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    } else {
        AnimatedContent(
            targetState = selectedMeetingId,
            transitionSpec = {
                if (!smoothAnimations) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else if (targetState != null) {
                    // Opening detail: slide in gently from the right
                    (slideInHorizontally(tween(240)) { width -> width / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> -width / 10 } + fadeOut(tween(180)))
                } else {
                    // Returning to list: slide back to the right
                    (slideInHorizontally(tween(240)) { width -> -width / 10 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { width -> width / 5 } + fadeOut(tween(180)))
                }
            },
            label = "meetingsListDetailTransition",
            modifier = modifier.fillMaxSize()
        ) { activeId ->
            if (activeId != null) {
                MeetingDetailScreen(
                    viewModel = viewModel,
                    onBack = { viewModel.selectMeeting(null) },
                    onOpenLocalModelsSettings = onOpenLocalModelsSettings,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                listPane(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MeetingArchiveCard(
    meeting: MeetingEntity,
    hasSummary: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(meeting.createdAt) {
        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(meeting.createdAt))
    }

    val (statusLabel, railColor, statusFg, statusBg) = when {
        meeting.processingState == MeetingProcessingState.TRANSCRIBING ||
            meeting.processingState == MeetingProcessingState.DIARIZING -> listOf(
            "Processing",
            RecruitTapeTokens.colors.modifiedInk,
            RecruitTapeTokens.colors.modifiedInk,
            RecruitTapeTokens.colors.modifiedContainer
        )
        meeting.processingState == MeetingProcessingState.ERROR -> listOf(
            "Retry needed",
            RecruitTapeTokens.colors.removedInk,
            RecruitTapeTokens.colors.removedInk,
            RecruitTapeTokens.colors.removedContainer
        )
        hasSummary -> listOf(
            "Summarized",
            RecruitTapeTokens.colors.studioAccent,
            MaterialTheme.colorScheme.onBackground,
            RecruitTapeTokens.colors.studioAccentContainer
        )
        meeting.processingState == MeetingProcessingState.READY -> listOf(
            "Transcribed",
            RecruitTapeTokens.colors.speakerColors.first().first,
            MaterialTheme.colorScheme.onBackground,
            MaterialTheme.colorScheme.surfaceVariant
        )
        else -> listOf(
            "Recorded",
            RecruitTapeTokens.colors.hairlineStrong,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant
        )
    }

    val cardInteraction = remember { MutableInteractionSource() }
    val colors = RecruitTapeTokens.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(cardInteraction, pressedScale = 0.985f)
            .testTag("meeting_card_${meeting.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isSelected) 1.25.dp else 1.dp,
            color = if (isSelected) colors.studioAccent else colors.hairline
        ),
        shadowElevation = 0.dp,
        interactionSource = cardInteraction,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Crisp left-edge status indicator hairline rail
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background((railColor as androidx.compose.ui.graphics.Color).copy(alpha = if (isSelected) 0.95f else 0.78f))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = meeting.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete meeting",
                            tint = RecruitTapeTokens.colors.removedInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialBadge(
                        label = statusLabel as String,
                        contentColor = statusFg as androidx.compose.ui.graphics.Color,
                        containerColor = statusBg as androidx.compose.ui.graphics.Color,
                        mono = false
                    )
                    Text(
                        text = formatDurationClock(meeting.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PocketCassetteEmptyIllustration(
    modifier: Modifier = Modifier
) {
    val shellFill = MaterialTheme.colorScheme.surfaceVariant
    val windowFill = MaterialTheme.colorScheme.background
    val hairline = RecruitTapeTokens.colors.hairlineStrong
    val accent = RecruitTapeTokens.colors.studioAccent
    val labelInk = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cassetteW = minOf(w * 0.72f, 224.dp.toPx())
        val cassetteH = minOf(h * 0.86f, 116.dp.toPx())
        val left = (w - cassetteW) / 2f
        val top = (h - cassetteH) / 2f
        val radius = 12.dp.toPx()

        // Main precision shell
        drawRoundRect(
            color = shellFill,
            topLeft = Offset(left, top),
            size = Size(cassetteW, cassetteH),
            cornerRadius = CornerRadius(radius, radius)
        )
        drawRoundRect(
            color = hairline,
            topLeft = Offset(left, top),
            size = Size(cassetteW, cassetteH),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 1.dp.toPx())
        )

        // Recessed studio label strip
        val pad = 12.dp.toPx()
        val labelTop = top + pad
        val labelH = cassetteH * 0.56f
        drawRoundRect(
            color = windowFill,
            topLeft = Offset(left + pad, labelTop),
            size = Size(cassetteW - pad * 2f, labelH),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
        )
        drawRoundRect(
            color = hairline,
            topLeft = Offset(left + pad, labelTop),
            size = Size(cassetteW - pad * 2f, labelH),
            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            style = Stroke(width = 1.dp.toPx())
        )

        // Left & right machined tape reels
        val reelCenterY = labelTop + labelH * 0.54f
        val reelOffset = cassetteW * 0.21f
        val reelRadius = 11.dp.toPx()
        listOf(w / 2f - reelOffset, w / 2f + reelOffset).forEach { cx ->
            drawCircle(
                color = shellFill,
                radius = reelRadius,
                center = Offset(cx, reelCenterY)
            )
            drawCircle(
                color = hairline,
                radius = reelRadius,
                center = Offset(cx, reelCenterY),
                style = Stroke(width = 1.25.dp.toPx())
            )
            drawCircle(
                color = labelInk.copy(alpha = 0.7f),
                radius = 3.5.dp.toPx(),
                center = Offset(cx, reelCenterY)
            )
        }

        // Studio hairline tape bridge between reels
        drawLine(
            color = accent.copy(alpha = 0.85f),
            start = Offset(w / 2f - reelOffset + reelRadius, reelCenterY),
            end = Offset(w / 2f + reelOffset - reelRadius, reelCenterY),
            strokeWidth = 2.dp.toPx()
        )

        // Bottom head-housing trapezoid cutout line
        val footY = top + cassetteH - 12.dp.toPx()
        drawLine(
            color = hairline,
            start = Offset(w / 2f - cassetteW * 0.24f, footY),
            end = Offset(w / 2f + cassetteW * 0.24f, footY),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
