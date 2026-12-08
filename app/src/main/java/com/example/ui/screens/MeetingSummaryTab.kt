package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SummaryTemplateEntity
import com.example.data.SummaryTemplateSeeder
import com.example.engine.ModelFitRecommendation
import com.example.engine.ModelFitTier
import com.example.engine.SummaryPromptSupport
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.MarkdownSummaryView
import com.example.ui.components.MorphingCopyButton
import com.example.ui.components.ShimmeringSummaryProgressBar
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.MeetingDetailState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SummaryTabContent(
    detail: MeetingDetailState,
    templates: List<SummaryTemplateEntity>,
    selectedTemplateId: String,
    copyFeedback: String?,
    onDismissCopyFeedback: () -> Unit,
    onSelectTemplate: (String) -> Unit,
    onManageTemplates: () -> Unit,
    onApplyModelFit: (ModelFitRecommendation) -> Unit,
    onGenerateSummary: (replacePrevious: Boolean) -> Unit,
    onSelectSavedSummary: (Long) -> Unit,
    onDeleteSavedSummary: (Long) -> Unit,
    onCancelSummary: () -> Unit,
    onDismissSummaryError: () -> Unit,
    onGoTranscribeFirst: () -> Unit,
    onCopyNotes: () -> Unit,
    onShareNotes: () -> Unit,
    onTimestampClick: (Long) -> Unit
) {
    val isNoTemplate = selectedTemplateId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID ||
        templates.none { it.id == selectedTemplateId }
    val activeTemplate = if (isNoTemplate) null else templates.firstOrNull { it.id == selectedTemplateId }
    var showKeepOrDiscardDialog by remember { mutableStateOf(false) }

    if (showKeepOrDiscardDialog) {
        val chosenTitle = activeTemplate?.title ?: SummaryTemplateSeeder.AUTO_SMART_TITLE
        AlertDialog(
            onDismissRequest = { showKeepOrDiscardDialog = false },
            title = { Text("Keep previous summary?") },
            text = {
                Text(
                    text = if (detail.summaries.size == 1) {
                        "You already have a \"${detail.summaries.first().templateTitle}\" summary. Keep it alongside \"$chosenTitle\" or replace it?"
                    } else {
                        "You already have ${detail.summaries.size} saved summaries. Keep them alongside \"$chosenTitle\" or replace them?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showKeepOrDiscardDialog = false
                        onGenerateSummary(false)
                    }
                ) {
                    Text("Keep & Add")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showKeepOrDiscardDialog = false }) {
                        Text("Cancel")
                    }
                    OutlinedButton(
                        onClick = {
                            showKeepOrDiscardDialog = false
                            onGenerateSummary(true)
                        }
                    ) {
                        Text("Discard Old")
                    }
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!copyFeedback.isNullOrBlank()) {
            item {
                InlineStatusBanner(
                    message = copyFeedback,
                    isError = false,
                    onDismiss = onDismissCopyFeedback
                )
            }
        }

        item {
            AnimatedVisibility(
                visible = !detail.summaryNotice.isNullOrBlank(),
                enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                exit = fadeOut(tween(220)) + shrinkVertically(tween(200))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                        modifier = Modifier.testTag("summary_cancel_notice_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = detail.summaryNotice.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            var templatesExpanded by rememberSaveable { mutableStateOf(!isNoTemplate) }

            EditorialCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isNoTemplate) Icons.Default.AutoAwesome else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = activeTemplate?.title ?: "No Template",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isNoTemplate) "Natural conversation summary" else "Template active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (templatesExpanded || !isNoTemplate) {
                            RecruitTapeTokens.colors.studioAccentContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (templatesExpanded || !isNoTemplate) {
                                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.5f)
                            } else {
                                RecruitTapeTokens.colors.hairlineStrong
                            }
                        ),
                        onClick = { templatesExpanded = !templatesExpanded },
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("toggle_templates_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = if (templatesExpanded || !isNoTemplate) {
                                    RecruitTapeTokens.colors.studioAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (templatesExpanded) "Hide Templates" else "Templates",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = activeTemplate?.description
                        ?: "Summarizes the conversation naturally with no fixed template sections.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                AnimatedVisibility(
                    visible = templatesExpanded,
                    enter = fadeIn(tween(150)) + expandVertically(tween(160)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MODE OR OPTIONAL TEMPLATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onManageTemplates,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("manage_templates_button")
                            ) {
                                Text("Edit / New", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        val modeOptions = remember(templates) {
                            buildList<Pair<String, String>> {
                                add(SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID to "No Template")
                                templates.forEach { add(it.id to it.title) }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            modeOptions.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { (optionId, optionTitle) ->
                                        key(optionId) {
                                            val isSelected = optionId == selectedTemplateId ||
                                                (optionId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID && isNoTemplate)
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(42.dp)
                                                    .testTag("summary_template_chip_$optionId"),
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) {
                                                    RecruitTapeTokens.colors.studioAccentContainer
                                                } else {
                                                    MaterialTheme.colorScheme.background
                                                },
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) {
                                                        RecruitTapeTokens.colors.studioAccent
                                                    } else {
                                                        RecruitTapeTokens.colors.hairlineStrong
                                                    }
                                                ),
                                                onClick = {
                                                    if (!isSelected) {
                                                        onSelectTemplate(optionId)
                                                    }
                                                }
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                    modifier = Modifier.padding(horizontal = 8.dp)
                                                ) {
                                                    if (optionId == SummaryTemplateSeeder.AUTO_SMART_TEMPLATE_ID) {
                                                        Icon(
                                                            imageVector = Icons.Default.AutoAwesome,
                                                            contentDescription = null,
                                                            tint = if (isSelected) {
                                                                RecruitTapeTokens.colors.studioAccent
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                    }
                                                    Text(
                                                        text = optionTitle,
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                        ),
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                val modelFit = detail.modelFit
                if (modelFit != null && !detail.isSummarizing) {
                    Spacer(Modifier.height(10.dp))
                    CompactModelFitBadge(
                        recommendation = modelFit,
                        onActionClick = { onApplyModelFit(modelFit) }
                    )
                }

                Spacer(Modifier.height(14.dp))

                if (!detail.summaryError.isNullOrBlank() && !detail.isSummarizing) {
                    InlineStatusBanner(
                        message = detail.summaryError,
                        isError = true,
                        onDismiss = onDismissSummaryError
                    )
                    Spacer(Modifier.height(10.dp))
                }

                when {
                    detail.transcript.isEmpty() -> {
                        Button(
                            onClick = onGoTranscribeFirst,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Transcribe Audio First")
                        }
                    }

                    detail.isSummarizing -> {
                        val rawProgress = detail.summaryProgress.coerceIn(0.01f, 0.99f)
                        val animatedBarProgress by animateFloatAsState(
                            targetValue = rawProgress,
                            animationSpec = tween(durationMillis = 420),
                            label = "summarySyncedBarProgress"
                        )
                        val exactPercent = (animatedBarProgress * 100f).roundToInt().coerceIn(1, 99)
                        val etaLabel = detail.summaryEtaSeconds?.takeIf { it > 0 }?.let { sec ->
                            if (sec < 60) "~${sec}s left" else "~${sec / 60}m ${sec % 60}s left"
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("summary_progress_panel")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = detail.summaryStatusMessage ?: "Reading transcript…",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subMeta = buildString {
                                            if (etaLabel != null) append(etaLabel)
                                            if (detail.isLocalSummarizing) {
                                                if (isNotEmpty()) append(" · ")
                                                append("On-device AI")
                                            }
                                        }
                                        if (subMeta.isNotEmpty()) {
                                            Text(
                                                text = subMeta,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("summary_local_slowdown_notice")
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = RecruitTapeTokens.colors.studioAccentContainer,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.40f)
                                        ),
                                        modifier = Modifier.testTag("summary_progress_readout")
                                    ) {
                                        Text(
                                            text = "$exactPercent%",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = TelemetryMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                ShimmeringSummaryProgressBar(
                                    progress = animatedBarProgress,
                                    isIndeterminate = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("summary_progress_bar")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (detail.isLocalSummarizing) {
                                            "Phone may slow briefly while generating"
                                        } else {
                                            "Formatting structured notes…"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onCancelSummary,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("cancel_summary_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val hasMatchingTemplateSummary = detail.summaries.any { it.templateId == selectedTemplateId }
                        Button(
                            onClick = {
                                if (detail.summaries.isNotEmpty() && !hasMatchingTemplateSummary) {
                                    showKeepOrDiscardDialog = true
                                } else {
                                    onGenerateSummary(false)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RecruitTapeTokens.colors.studioAccent,
                                contentColor = RecruitTapeTokens.colors.onStudioAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_summary_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val btnText = when {
                                detail.summaries.isEmpty() -> "Generate Summary"
                                hasMatchingTemplateSummary -> "Regenerate Summary"
                                else -> "Summarize with Template"
                            }
                            Text(btnText)
                        }
                    }
                }
            }
        }

        item(key = "summary_content_stage") {
            val smooth = RecruitTapeTokens.prefs.smoothAnimations
            AnimatedContent(
                targetState = Triple(detail.isSummarizing, detail.summary, detail.transcript.isNotEmpty()),
                transitionSpec = {
                    if (!smooth) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(150))
                    }
                },
                label = "summaryCompleteReveal"
            ) { (isSummarizing, summary, hasTranscript) ->
                when {
                    isSummarizing -> {
                        Spacer(Modifier.height(0.dp))
                    }

                    summary != null -> {
                        EditorialCard(containerColor = MaterialTheme.colorScheme.surface) {
                            if (detail.summaries.size > 1) {
                                Text(
                                    text = "SAVED SUMMARIES (${detail.summaries.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                val summaryRows = remember(detail.summaries) {
                                    detail.summaries.chunked(3)
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    summaryRows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowItems.forEach { savedItem ->
                                                key(savedItem.id) {
                                                    val isCurrent = savedItem.id == summary.id
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (isCurrent) {
                                                            RecruitTapeTokens.colors.studioAccentContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceVariant
                                                        },
                                                        border = BorderStroke(
                                                            width = if (isCurrent) 1.3.dp else 1.dp,
                                                            color = if (isCurrent) {
                                                                RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.7f)
                                                            } else {
                                                                RecruitTapeTokens.colors.hairline
                                                            }
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 34.dp),
                                                        onClick = { onSelectSavedSummary(savedItem.id) }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = savedItem.templateTitle,
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontSize = 11.sp,
                                                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                                                                ),
                                                                color = if (isCurrent) {
                                                                    MaterialTheme.colorScheme.onBackground
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(18.dp)
                                                                    .clickable { onDeleteSavedSummary(savedItem.id) },
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Default.Close,
                                                                    contentDescription = "Remove ${savedItem.templateTitle} summary",
                                                                    tint = RecruitTapeTokens.colors.removedInk,
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                                Spacer(Modifier.height(10.dp))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val shortModel = remember(summary.modelUsed) {
                                    SummaryPromptSupport.formatShortModelName(summary.modelUsed)
                                }
                                val titleColor = MaterialTheme.colorScheme.onBackground
                                val modelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = FontWeight.Bold,
                                                color = titleColor
                                            )
                                        ) {
                                            append(summary.templateTitle)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = FontWeight.Medium,
                                                color = modelColor
                                            )
                                        ) {
                                            append(" (")
                                            append(shortModel)
                                            append(")")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = onCopyNotes,
                                        modifier = Modifier.testTag("top_copy_summary_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "Copy summary",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onShareNotes,
                                        modifier = Modifier.testTag("top_share_summary_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = "Share summary",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            val hasTimestamps = remember(summary.markdownContent) {
                                Regex("""\[\d{1,2}:\d{2}(?::\d{2})?]""").containsMatchIn(summary.markdownContent)
                            }
                            if (hasTimestamps) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = RecruitTapeTokens.colors.studioAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Tap any timestamp to jump straight to that moment",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            MarkdownSummaryView(
                                markdown = summary.markdownContent,
                                onTimestampClick = onTimestampClick
                            )

                            Spacer(Modifier.height(18.dp))
                            HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MorphingCopyButton(
                                    onCopy = onCopyNotes,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_summary_button")
                                )
                                Button(
                                    onClick = onShareNotes,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .testTag("share_summary_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share / Export")
                                }
                            }
                        }
                    }

                    hasTranscript -> {
                        EditorialCard {
                            Text(
                                text = "Ready to summarize",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap Generate Summary above to turn this transcript into clean, structured notes using your chosen template.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun CompactModelFitBadge(
    recommendation: ModelFitRecommendation,
    onActionClick: () -> Unit
) {
    val colors = RecruitTapeTokens.colors
    val isOptimal = recommendation.tier == ModelFitTier.OPTIMAL
    val tint = if (isOptimal) colors.studioAccent else colors.modifiedInk
    val container = if (isOptimal) {
        colors.studioAccentContainer.copy(alpha = 0.72f)
    } else {
        colors.modifiedContainer.copy(alpha = 0.80f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.34f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_fit_suggestion_badge")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isOptimal) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = recommendation.badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = tint
                )
                Text(
                    text = recommendation.detailMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!recommendation.actionLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = tint,
                    onClick = onActionClick,
                    modifier = Modifier.testTag("model_fit_switch_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = recommendation.actionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.surface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
