package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.formatFileSize
import com.example.data.AppSettings
import com.example.data.AudioArchiveFormat
import com.example.data.InferenceEngineMode
import com.example.data.LocalModelEntity
import com.example.engine.DeviceHardwareProfile
import com.example.ui.components.EditorialBadge
import com.example.ui.components.EditorialCard
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActiveSetupTab(
    settings: AppSettings,
    activeTemplateTitle: String,
    templateCount: Int,
    hardware: DeviceHardwareProfile?,
    downloadedVoiceModels: List<LocalModelEntity>,
    downloadedLlmModels: List<LocalModelEntity>,
    effectiveVoiceId: String,
    effectiveLlmId: String,
    onSelectSttMode: (InferenceEngineMode) -> Unit,
    onSelectLlmMode: (InferenceEngineMode) -> Unit,
    onSelectLocalModel: (LocalModelEntity) -> Unit,
    onManageTemplates: () -> Unit,
    onSelectArchiveFormat: (String) -> Unit,
    onGoToLocalModels: () -> Unit,
    onGoToCloudByo: () -> Unit
) {
    val activeLocalVoice = downloadedVoiceModels.firstOrNull { it.id == effectiveVoiceId }
    val activeLocalLlm = downloadedLlmModels.firstOrNull { it.id == effectiveLlmId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            EngineSelectionCard(
                icon = Icons.Outlined.RecordVoiceOver,
                title = "Voice Transcription",
                subtitle = "Converts recorded meetings into timestamped speech segments.",
                mode = settings.sttMode,
                activeBadge = if (settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalVoice?.name ?: "No Local Model"
                } else {
                    "Cloud · ${settings.byoSttModelId}"
                },
                isConfigured = if (settings.sttMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalVoice != null
                } else {
                    settings.byoVoiceConfigured || settings.hasByoApiKey
                },
                downloadedModels = downloadedVoiceModels,
                selectedLocalId = effectiveVoiceId,
                cloudSummaryTitle = settings.byoSttModelId,
                cloudSummarySubtitle = settings.byoSttBaseUrl,
                modeTagPrefix = "stt",
                emptyLocalCta = "Download Voice Model",
                onModeSelected = onSelectSttMode,
                onSelectLocalModel = onSelectLocalModel,
                onGoToLocalModels = onGoToLocalModels,
                onGoToCloudByo = onGoToCloudByo
            )
        }

        item {
            EngineSelectionCard(
                icon = Icons.Outlined.Psychology,
                title = "Meeting Summary (LLM)",
                subtitle = "Condenses multi-speaker transcripts into structured section-wise notes.",
                mode = settings.llmMode,
                activeBadge = if (settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalLlm?.name ?: "No Local Model"
                } else {
                    "Cloud · ${settings.byoModelId}"
                },
                isConfigured = if (settings.llmMode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                    activeLocalLlm != null
                } else {
                    settings.byoLlmConfigured || settings.hasByoApiKey
                },
                downloadedModels = downloadedLlmModels,
                selectedLocalId = effectiveLlmId,
                cloudSummaryTitle = settings.byoModelId,
                cloudSummarySubtitle = settings.byoBaseUrl,
                modeTagPrefix = "llm",
                emptyLocalCta = "Download Language Model",
                onModeSelected = onSelectLlmMode,
                onSelectLocalModel = onSelectLocalModel,
                onGoToLocalModels = onGoToLocalModels,
                onGoToCloudByo = onGoToCloudByo
            )
        }

        item {
            val formatSegColors = SegmentedButtonDefaults.colors(
                activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
                activeContentColor = MaterialTheme.colorScheme.onBackground,
                activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f),
                inactiveContainerColor = MaterialTheme.colorScheme.background,
                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                inactiveBorderColor = RecruitTapeTokens.colors.hairlineStrong
            )
            EditorialCard {
                Text(
                    text = "Summary Templates & Audio",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Default Summary Template",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$activeTemplateTitle · $templateCount available",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onManageTemplates,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairlineStrong),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("settings_manage_templates_button")
                    ) {
                        Text("Manage", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Recording Storage Format",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (settings.archiveFormat == AudioArchiveFormat.M4A_AAC) {
                                "Smaller AAC files ideal for long meetings"
                            } else {
                                "Uncompressed lossless PCM audio"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                val formatOptions = listOf(
                    AudioArchiveFormat.M4A_AAC to "M4A (Compact)",
                    AudioArchiveFormat.WAV_PCM to "WAV (Lossless)"
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_format_segmented_row")
                ) {
                    formatOptions.forEachIndexed { idx, (formatCode, label) ->
                        val selected = settings.archiveFormat == formatCode
                        SegmentedButton(
                            selected = selected,
                            onClick = { onSelectArchiveFormat(formatCode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, formatOptions.size),
                            colors = formatSegColors,
                            modifier = Modifier.testTag("audio_format_${formatCode.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        hardware?.let { hw ->
            item {
                val colors = RecruitTapeTokens.colors
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, colors.hairline),
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Memory,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = hw.deviceModel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            EditorialBadge(
                                label = if (hw.supportsArm64Native) "${hw.primaryAbi.uppercase(Locale.US)} · Native" else "${hw.primaryAbi.uppercase(Locale.US)} · Cloud",
                                contentColor = MaterialTheme.colorScheme.onBackground,
                                containerColor = if (hw.supportsArm64Native) colors.studioAccentContainer else colors.modifiedContainer,
                                mono = true
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HardwareMetricTile(
                                label = "RAM (Avail/Tot)",
                                value = String.format(Locale.US, "%.1f/%.1f GB", hw.availableRamGb, hw.totalRamGb),
                                modifier = Modifier.weight(1f)
                            )
                            HardwareMetricTile(
                                label = "Free Space",
                                value = String.format(Locale.US, "%.1f GB", hw.freeStorageGb),
                                modifier = Modifier.weight(1f)
                            )
                            HardwareMetricTile(
                                label = "CPU",
                                value = "${hw.cpuCores} cores",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HardwareMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = TelemetryMonoFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EngineSelectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    mode: InferenceEngineMode,
    activeBadge: String,
    isConfigured: Boolean,
    downloadedModels: List<LocalModelEntity>,
    selectedLocalId: String,
    cloudSummaryTitle: String,
    cloudSummarySubtitle: String,
    modeTagPrefix: String,
    emptyLocalCta: String,
    onModeSelected: (InferenceEngineMode) -> Unit,
    onSelectLocalModel: (LocalModelEntity) -> Unit,
    onGoToLocalModels: () -> Unit,
    onGoToCloudByo: () -> Unit
) {
    EditorialCard(
        borderColor = if (isConfigured) RecruitTapeTokens.colors.hairline else RecruitTapeTokens.colors.modifiedInk.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            EditorialBadge(
                label = activeBadge,
                contentColor = MaterialTheme.colorScheme.onBackground,
                containerColor = if (isConfigured) RecruitTapeTokens.colors.studioAccentContainer else RecruitTapeTokens.colors.modifiedContainer,
                mono = true
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))
        val engineSegColors = SegmentedButtonDefaults.colors(
            activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
            activeContentColor = MaterialTheme.colorScheme.onBackground,
            activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f),
            inactiveContainerColor = MaterialTheme.colorScheme.surface,
            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveBorderColor = RecruitTapeTokens.colors.hairline
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == InferenceEngineMode.LOCAL_ON_DEVICE,
                onClick = { onModeSelected(InferenceEngineMode.LOCAL_ON_DEVICE) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                colors = engineSegColors,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.PhoneAndroid,
                        contentDescription = null,
                        tint = if (mode == InferenceEngineMode.LOCAL_ON_DEVICE) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("${modeTagPrefix}_mode_local")
            ) {
                Text("Local On-Device")
            }
            SegmentedButton(
                selected = mode == InferenceEngineMode.BYO_ENDPOINT,
                onClick = { onModeSelected(InferenceEngineMode.BYO_ENDPOINT) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                colors = engineSegColors,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.CloudQueue,
                        contentDescription = null,
                        tint = if (mode == InferenceEngineMode.BYO_ENDPOINT) {
                            RecruitTapeTokens.colors.studioAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("${modeTagPrefix}_mode_byo")
            ) {
                Text("Cloud BYO")
            }
        }

        Spacer(Modifier.height(12.dp))

        if (mode == InferenceEngineMode.LOCAL_ON_DEVICE) {
            if (downloadedModels.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No local model downloaded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onGoToLocalModels) {
                            Text(emptyLocalCta)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    downloadedModels.forEach { model ->
                        val isSelected = model.id == selectedLocalId
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) {
                                RecruitTapeTokens.colors.studioAccentContainer
                            } else {
                                MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.2.dp else 1.dp,
                                color = if (isSelected) {
                                    RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.55f)
                                } else {
                                    RecruitTapeTokens.colors.hairline
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLocalModel(model) }
                                .testTag("active_pick_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) {
                                            Icons.Outlined.RadioButtonChecked
                                        } else {
                                            Icons.Outlined.RadioButtonUnchecked
                                        },
                                        contentDescription = if (isSelected) "Selected" else "Not selected",
                                        tint = if (isSelected) {
                                            RecruitTapeTokens.colors.studioAccent
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = model.name,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "${model.family} · ${formatFileSize(model.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isSelected) {
                                    EditorialBadge(
                                        label = "Active",
                                        contentColor = MaterialTheme.colorScheme.onBackground,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        mono = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cloudSummaryTitle.ifBlank { "No Cloud Model Set" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cloudSummarySubtitle.ifBlank { "Configure endpoint in Cloud BYO" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onGoToCloudByo) {
                        Text("Edit")
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
