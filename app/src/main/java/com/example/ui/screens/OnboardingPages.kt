package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Transcribe
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LocalModelEntity
import com.example.ui.components.AnimatedHiringQaPrivacyScene
import com.example.ui.components.AnimatedWaveToNotesScene
import com.example.ui.components.CompactModelCard
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.theme.RecruitTapeTokens

@Composable
internal fun OnboardingUseCasePage(isPageVisible: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "PURE SIGNAL · ZERO FRICTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = RecruitTapeTokens.colors.studioAccent
                )
                Text(
                    text = "Press record.\nKeep every word.",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Silent, bot-free capture that turns laptop calls and room conversations into live, searchable notes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedWaveToNotesScene(isActive = isPageVisible)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactHighlightRow(
                    icon = Icons.Outlined.GraphicEq,
                    title = "Crystal-Clear Room & Laptop Audio",
                    subtitle = "Gentle voice leveling captures soft laptop voices and room discussions without missing words."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.Transcribe,
                    title = "Live Word-by-Word Transcript",
                    subtitle = "Follow speech smoothly in real time, then polish automatically with full on-device precision."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.Groups,
                    title = "Automatic Speaker Separation",
                    subtitle = "Distinguishes multiple voices cleanly with tap-to-rename speaker badges across your notes."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "Bookmarks, Search & Flexible Storage",
                    subtitle = "Pin key moments live, archive cleanly in M4A or WAV, and search every spoken word later."
                )
            }

            OnboardingBottomPillStrip(
                labels = listOf("Zero Call Bots", "Lock-Screen Safe", "Re-Transcribe Anytime")
            )
        }
    }
}

@Composable
internal fun OnboardingAudiencePage(isPageVisible: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "PRIVATE INTELLIGENCE · ON YOUR PHONE",
                    style = MaterialTheme.typography.labelSmall,
                    color = RecruitTapeTokens.colors.studioAccent
                )
                Text(
                    text = "Raw talk in.\nClear decisions out.",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Every question, decision, and next step distilled automatically—stored privately right where you hold it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedHiringQaPrivacyScene(isActive = isPageVisible)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactHighlightRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Effortless AI Summaries",
                    subtitle = "Adapts naturally to any meeting—or switch to custom templates whenever you want structure."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.Badge,
                    title = "Tap-to-Verify Timestamps",
                    subtitle = "Every takeaway jumps straight back to the exact spoken moment for instant verification."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.Lock,
                    title = "100% Local-First Privacy",
                    subtitle = "Runs offline with on-device models, or connects optionally to your own cloud API in Settings."
                )
                CompactHighlightRow(
                    icon = Icons.Outlined.Description,
                    title = "Multi-Template Notes & Export",
                    subtitle = "Keep multiple template summaries per meeting and share clean Markdown with one tap."
                )
            }

            OnboardingBottomPillStrip(
                labels = listOf("Offline Local AI", "Optional Cloud BYO", "SHA-256 Verified")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingBottomPillStrip(labels: List<String>) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.forEach { label ->
            EditorialBadge(
                label = label.uppercase(),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                mono = true
            )
        }
    }
}

@Composable
private fun CompactHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    val colors = RecruitTapeTokens.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = colors.studioAccentContainer,
                border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.30f)),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.studioAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun OnboardingModelsPage(
    voiceModels: List<LocalModelEntity>,
    llmModels: List<LocalModelEntity>,
    hasLocalVoiceReady: Boolean,
    hasLocalLlmReady: Boolean,
    hasByoVoiceReady: Boolean,
    hasByoLlmReady: Boolean,
    bannerMessage: String?,
    isBannerError: Boolean,
    onDismissBanner: () -> Unit,
    onDownload: (LocalModelEntity) -> Unit,
    onPause: (String) -> Unit
) {
    val voiceReady = hasLocalVoiceReady || hasByoVoiceReady
    val llmReady = hasLocalLlmReady || hasByoLlmReady

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Concise top header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Set up your AI engines",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pick one Voice model and one LLM—local or cloud.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!bannerMessage.isNullOrBlank()) {
            item {
                InlineStatusBanner(
                    message = bannerMessage,
                    isError = isBannerError,
                    onDismiss = onDismissBanner
                )
            }
        }

        // Compact 2-step readiness checklist
        item {
            EditorialCard(
                containerColor = if (voiceReady && llmReady) {
                    RecruitTapeTokens.colors.studioAccentContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                borderColor = if (voiceReady && llmReady) {
                    RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.42f)
                } else {
                    RecruitTapeTokens.colors.hairline
                }
            ) {
                ChecklistStepRow(
                    done = voiceReady,
                    label = "1. Voice Model",
                    statusTag = when {
                        hasLocalVoiceReady -> "LOCAL READY"
                        hasByoVoiceReady -> "CLOUD BYO"
                        else -> "REQUIRED"
                    }
                )
                Spacer(Modifier.height(8.dp))
                ChecklistStepRow(
                    done = llmReady,
                    label = "2. Language Model (LLM)",
                    statusTag = when {
                        hasLocalLlmReady -> "LOCAL READY"
                        hasByoLlmReady -> "CLOUD BYO"
                        else -> "REQUIRED"
                    }
                )
            }
        }

        // =====================================================================
        // SECTION 1: VOICE MODELS
        // =====================================================================
        item {
            OnboardingSectionHeading(
                icon = Icons.Outlined.RecordVoiceOver,
                eyebrow = "SECTION 1 · SPEECH-TO-TEXT",
                title = "Voice Models",
                subtitle = "Downloads continue in the status bar if you minimize the app.",
                countLabel = "${voiceModels.size} MODELS",
                isDone = voiceReady
            )
        }
        items(voiceModels, key = { it.id }) { model ->
            CompactModelCard(
                model = model,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) }
            )
        }

        // =====================================================================
        // SECTION 2: LANGUAGE MODELS (LLM)
        // =====================================================================
        item {
            Spacer(Modifier.height(6.dp))
            OnboardingSectionHeading(
                icon = Icons.Outlined.Psychology,
                eyebrow = "SECTION 2 · MEETING SUMMARIES",
                title = "Language Models (LLM)",
                subtitle = "Condenses multi-speaker transcripts into clean, section-wise notes.",
                countLabel = "${llmModels.size} MODELS",
                isDone = llmReady
            )
        }
        items(llmModels, key = { it.id }) { model ->
            CompactModelCard(
                model = model,
                onDownload = { onDownload(model) },
                onPause = { onPause(model.id) }
            )
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun OnboardingSectionHeading(
    icon: ImageVector,
    eyebrow: String,
    title: String,
    subtitle: String,
    countLabel: String,
    isDone: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairlineStrong)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RecruitTapeTokens.colors.studioAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = RecruitTapeTokens.colors.studioAccent
                )
            }
            EditorialBadge(
                label = if (isDone) "READY" else countLabel,
                contentColor = if (isDone) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = if (isDone) RecruitTapeTokens.colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
                mono = true
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChecklistStepRow(
    done: Boolean,
    label: String,
    statusTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (done) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (done) "Completed" else "Pending",
                tint = if (done) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (done) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onBackground
            )
        }
        EditorialBadge(
            label = statusTag,
            contentColor = if (done) RecruitTapeTokens.colors.studioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            containerColor = if (done) RecruitTapeTokens.colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
            mono = true
        )
    }
}
