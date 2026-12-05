package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.data.ModelKind
import com.example.data.ModelStatus
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily

/**
 * Compact Quick Local Model Switcher Sheet launched from the Record Screen top-right header icon.
 * Displays ONLY downloaded on-device models (Voice STT & Summary LLM); cloud model configuration
 * lives exclusively in Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickModelSwitcherSheet(
    settings: AppSettings,
    allModels: List<LocalModelEntity>,
    onSelectLocalVoice: (LocalModelEntity) -> Unit,
    onSelectLocalLlm: (LocalModelEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors

    fun tick() {
        if (uiPrefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val downloadedVoice = remember(allModels) {
        allModels.filter {
            (it.kind == ModelKind.PARAKEET_ONNX || it.kind == ModelKind.WHISPER_GGML) &&
                (it.status == ModelStatus.READY || it.status == ModelStatus.LOADED)
        }
    }
    val downloadedLlm = remember(allModels) {
        allModels.filter {
            it.kind == ModelKind.LLM_GGUF &&
                (it.status == ModelStatus.READY || it.status == ModelStatus.LOADED)
        }
    }

    val activeLocalVoiceId = remember(settings.selectedLocalVoiceModelId, downloadedVoice) {
        downloadedVoice.firstOrNull { it.id == settings.selectedLocalVoiceModelId }?.id
            ?: downloadedVoice.firstOrNull()?.id
    }
    val activeLocalLlmId = remember(settings.selectedLocalLlmModelId, downloadedLlm) {
        downloadedLlm.firstOrNull { it.id == settings.selectedLocalLlmModelId }?.id
            ?: downloadedLlm.firstOrNull()?.id
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.hairlineStrong,
                    modifier = Modifier.matchParentSize()
                ) {}
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "DOWNLOADED LOCAL MODELS",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Quick Switch",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                TextButton(
                    onClick = {
                        tick()
                        onDismiss()
                        onOpenSettings()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("quick_switcher_open_settings")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = colors.studioAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            // Section 1: Downloaded Local Voice Models (STT)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickSectionHeader(
                    icon = Icons.Outlined.GraphicEq,
                    label = "VOICE MODELS (STT)"
                )

                if (downloadedVoice.isEmpty()) {
                    EmptyLocalModelPrompt(
                        message = "No local voice model downloaded yet.",
                        cta = "Download in Settings",
                        onClick = {
                            tick()
                            onDismiss()
                            onOpenSettings()
                        }
                    )
                } else {
                    downloadedVoice.forEach { model ->
                        val isSelected = settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE &&
                            activeLocalVoiceId == model.id
                        QuickEngineOptionRow(
                            title = model.name,
                            subtitle = "On-device · ${model.quantization}",
                            badgeText = if (isSelected) "ACTIVE" else "LOCAL",
                            icon = Icons.Outlined.PhoneAndroid,
                            selected = isSelected,
                            testTag = "quick_voice_local_${model.id}",
                            onClick = {
                                tick()
                                onSelectLocalVoice(model)
                            }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.hairline)

            // Section 2: Downloaded Local Summary Models (LLM)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickSectionHeader(
                    icon = Icons.Outlined.AutoAwesome,
                    label = "SUMMARY MODELS (LLM)"
                )

                if (downloadedLlm.isEmpty()) {
                    EmptyLocalModelPrompt(
                        message = "No local summary model downloaded yet.",
                        cta = "Download in Settings",
                        onClick = {
                            tick()
                            onDismiss()
                            onOpenSettings()
                        }
                    )
                } else {
                    downloadedLlm.forEach { model ->
                        val isSelected = settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE &&
                            activeLocalLlmId == model.id
                        QuickEngineOptionRow(
                            title = model.name,
                            subtitle = "On-device · ${model.quantization}",
                            badgeText = if (isSelected) "ACTIVE" else "LOCAL",
                            icon = Icons.Outlined.PhoneAndroid,
                            selected = isSelected,
                            testTag = "quick_llm_local_${model.id}",
                            onClick = {
                                tick()
                                onSelectLocalLlm(model)
                            }
                        )
                    }
                }
            }

            // Compact footer link to full settings (including downloads & cloud API)
            val footerInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, colors.hairline),
                interactionSource = footerInteraction,
                onClick = {
                    tick()
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(footerInteraction)
                    .testTag("quick_switcher_manage_all")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Manage local & cloud models in Settings",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun EmptyLocalModelPrompt(
    message: String,
    cta: String,
    onClick: () -> Unit
) {
    val colors = RecruitTapeTokens.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, colors.hairline),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = cta,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun QuickSectionHeader(
    icon: ImageVector,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RecruitTapeTokens.colors.studioAccent,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickEngineOptionRow(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = RecruitTapeTokens.colors
    val interaction = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.studioAccentContainer else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.studioAccent else colors.hairline
        ),
        interactionSource = interaction,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) colors.studioAccent else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (selected) Icons.Default.Check else icon,
                        contentDescription = null,
                        tint = if (selected) colors.onStudioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (selected) {
                    colors.studioAccent.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}
