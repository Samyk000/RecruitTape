package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.formatFileSize
import com.example.data.LocalModelEntity
import com.example.data.ModelStatus
import com.example.engine.DeviceHardwareProfile
import com.example.engine.HardwareInspector
import com.example.engine.ModelCompatibility
import com.example.engine.ModelFitAdvisor
import com.example.ui.theme.RecruitTapeTokens

/**
 * Compact, height-matched horizontal model card shared across Onboarding Page 3 and Settings -> Local.
 *
 * Left side displays:
 *  - Line 1: Concise model title + (size) + single priority badge (`REC`, `ACTIVE`, `READY`, `HIGH RAM`)
 *  - Line 2: Concise capability & RAM note
 * Right side renders an action pill/button matching the combined height of both text lines.
 */
@Composable
fun CompactModelCard(
    model: LocalModelEntity,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier,
    hardware: DeviceHardwareProfile? = null,
    isActiveSelected: Boolean = false,
    onUseModel: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val isOnboardingMode = onUseModel == null
    val isReady = model.status == ModelStatus.READY || model.status == ModelStatus.LOADED
    val progress = if (model.sizeBytes > 0L) {
        (model.downloadedBytes.toFloat() / model.sizeBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val colors = RecruitTapeTokens.colors
    val compat = remember(model, hardware) { hardware?.let { HardwareInspector.evaluateModel(model, it) } }

    val badgeSpec: Triple<String, Color, Color>? = when {
        !isOnboardingMode && isActiveSelected && isReady ->
            Triple("Active", MaterialTheme.colorScheme.onBackground, colors.studioAccentContainer)
        !isOnboardingMode && isReady ->
            Triple("Ready", MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.surfaceVariant)
        compat == ModelCompatibility.HIGH_RAM_WARNING ->
            Triple("High RAM", MaterialTheme.colorScheme.onBackground, colors.modifiedContainer)
        compat == ModelCompatibility.RECOMMENDED || model.isRecommended ->
            Triple("Recommended", MaterialTheme.colorScheme.onBackground, colors.studioAccentContainer)
        else -> null
    }

    val titleLine = remember(model.id, model.name, model.sizeBytes) {
        ModelFitAdvisor.compactCatalogTitle(model)
    }
    val subtitleLine = remember(model.id, model.name, model.family, model.description, model.minRamGb) {
        ModelFitAdvisor.compactCatalogSubtitle(model)
    }

    val isHighlighted = if (isOnboardingMode) isReady else (isReady && isActiveSelected)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isHighlighted) 1.25.dp else 1.dp,
            color = if (isHighlighted) colors.studioAccent.copy(alpha = 0.56f) else colors.hairline
        ),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left 2-line hierarchy: (Provider/Name (Size) + Pill) / Concise details
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = titleLine,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        badgeSpec?.let { (label, fg, bg) ->
                            EditorialBadge(
                                label = label,
                                contentColor = fg,
                                containerColor = bg,
                                mono = false
                            )
                        }
                    }

                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right actions: optional subtle delete icon (Settings) + height-matched primary control
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onDelete != null && (isReady || model.status == ModelStatus.PAUSED || model.status == ModelStatus.FAILED)) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${model.name}",
                                tint = colors.removedInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    CompactModelActionControl(
                        model = model,
                        isOnboardingMode = isOnboardingMode,
                        isReady = isReady,
                        isActiveSelected = isActiveSelected,
                        onDownload = onDownload,
                        onPause = onPause,
                        onUseModel = onUseModel,
                        modifier = Modifier
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .widthIn(min = 78.dp)
                    )
                }
            }

            if (model.status == ModelStatus.DOWNLOADING || model.status == ModelStatus.PAUSED || model.status == ModelStatus.VERIFYING) {
                LinearProgressIndicator(
                    progress = { if (model.status == ModelStatus.VERIFYING) 1f else progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Text(
                    text = when (model.status) {
                        ModelStatus.VERIFYING -> "Verifying & preparing model files…"
                        ModelStatus.PAUSED -> "Paused · ${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)}"
                        else -> "${(progress * 100).toInt()}% · ${formatFileSize(model.downloadedBytes)} / ${formatFileSize(model.sizeBytes)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!model.errorMessage.isNullOrBlank()) {
                Text(
                    text = model.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.removedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactModelActionControl(
    model: LocalModelEntity,
    isOnboardingMode: Boolean,
    isReady: Boolean,
    isActiveSelected: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onUseModel: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = RecruitTapeTokens.colors
    val downloadTag = if (isOnboardingMode) "onboarding_download_${model.id}" else "download_model_${model.id}"
    val pauseTag = if (isOnboardingMode) "onboarding_pause_${model.id}" else "pause_model_${model.id}"
    val resumeTag = if (isOnboardingMode) "onboarding_resume_${model.id}" else "resume_model_${model.id}"

    when {
        isReady && isOnboardingMode -> {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.studioAccentContainer,
                border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.42f)),
                modifier = modifier
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Downloaded",
                            tint = colors.studioAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Ready",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        isReady && isActiveSelected -> {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.studioAccentContainer,
                border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.48f)),
                modifier = modifier.testTag("active_model_${model.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Active model",
                            tint = colors.studioAccent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        isReady && onUseModel != null -> {
            Button(
                onClick = onUseModel,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.studioAccent,
                    contentColor = colors.onStudioAccent
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = modifier.testTag("use_model_${model.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Use",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        model.status == ModelStatus.NOT_DOWNLOADED || model.status == ModelStatus.FAILED -> {
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = modifier.testTag(downloadTag)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (model.status == ModelStatus.FAILED) "Retry" else "Get",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        model.status == ModelStatus.DOWNLOADING -> {
            OutlinedButton(
                onClick = onPause,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, colors.hairlineStrong),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = modifier.testTag(pauseTag)
            ) {
                Icon(
                    imageVector = Icons.Default.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Pause",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        model.status == ModelStatus.PAUSED -> {
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = modifier.testTag(resumeTag)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Resume",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        else -> {
            OutlinedButton(
                onClick = {},
                enabled = false,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = modifier
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Verify",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
