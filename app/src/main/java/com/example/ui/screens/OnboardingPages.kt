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
import com.example.engine.DeviceHardwareProfile
import com.example.ui.components.AnimatedHiringQaPrivacyScene
import com.example.ui.components.AnimatedWaveToNotesScene
import com.example.ui.components.CompactModelCard
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.components.InlineStatusBanner
import com.example.ui.components.StudioGroupedCard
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Live call & room capture",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Press record.\nKeep every word.",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Silent, bot-free capture turning calls and meetings into searchable live notes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedWaveToNotesScene(isActive = isPageVisible)

            StudioGroupedCard {
                CompactHighlightRow(
                    icon = Icons.Outlined.GraphicEq,
                    title = "Speakerphone & app call audio",
                    subtitle = "Switch between Speakerphone calls and Zoom/Teams + Mic cleanly."
                )
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                CompactHighlightRow(
                    icon = Icons.Outlined.Transcribe,
                    title = "Live transcript with speaker tags",
                    subtitle = "Follow speech word by word, then rename voices cleanly later."
                )
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                CompactHighlightRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "Bookmarks, full search & flexible export",
                    subtitle = "Pin moments live, archive in M4A or WAV, and search every spoken phrase."
                )
            }

            OnboardingBottomPillStrip(
                labels = listOf("Zero call bots", "Lock-screen safe", "Re-transcribe anytime")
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Private on-device intelligence",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Raw talk in.\nClear decisions out.",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Questions, decisions, and next steps distilled automatically right on your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedHiringQaPrivacyScene(isActive = isPageVisible)

            StudioGroupedCard {
                CompactHighlightRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Tailored AI meeting summaries",
                    subtitle = "Adapts automatically or follows your custom template sections."
                )
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                CompactHighlightRow(
                    icon = Icons.Outlined.Badge,
                    title = "Tap-to-verify timestamps",
                    subtitle = "Jump straight from any bullet back to the exact spoken moment."
                )
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                CompactHighlightRow(
                    icon = Icons.Outlined.Lock,
                    title = "100% local-first privacy",
                    subtitle = "Run offline on-device, or optionally connect OpenRouter, OpenAI, or Groq."
                )
            }

            OnboardingBottomPillStrip(
                labels = listOf("Offline local AI", "Optional cloud BYO", "Verified downloads")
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
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            if (idx > 0) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RecruitTapeTokens.colors.studioAccent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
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

@Composable
internal fun OnboardingModelsPage(
    voiceModels: List<LocalModelEntity>,
    llmModels: List<LocalModelEntity>,
    hardware: DeviceHardwareProfile?,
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
                        hasLocalVoiceReady -> "Local ready"
                        hasByoVoiceReady -> "Cloud BYO"
                        else -> "Required"
                    }
                )
                Spacer(Modifier.height(8.dp))
                ChecklistStepRow(
                    done = llmReady,
                    label = "2. Language Model (LLM)",
                    statusTag = when {
                        hasLocalLlmReady -> "Local ready"
                        hasByoLlmReady -> "Cloud BYO"
                        else -> "Required"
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
                eyebrow = "Step 1 · Speech-to-text",
                title = "Voice Models",
                subtitle = "Downloads continue in the status bar if you minimize the app.",
                countLabel = "${voiceModels.size} models",
                isDone = voiceReady
            )
        }
        items(voiceModels, key = { it.id }) { model ->
            CompactModelCard(
                model = model,
                hardware = hardware,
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
                eyebrow = "Step 2 · Meeting summaries",
                title = "Language Models (LLM)",
                subtitle = "Condenses multi-speaker transcripts into structured Markdown notes.",
                countLabel = "${llmModels.size} models",
                isDone = llmReady
            )
        }
        items(llmModels, key = { it.id }) { model ->
            CompactModelCard(
                model = model,
                hardware = hardware,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EditorialBadge(
                label = if (isDone) "READY" else countLabel,
                contentColor = if (isDone) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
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
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        EditorialBadge(
            label = statusTag,
            contentColor = if (done) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            containerColor = if (done) RecruitTapeTokens.colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    }
}
