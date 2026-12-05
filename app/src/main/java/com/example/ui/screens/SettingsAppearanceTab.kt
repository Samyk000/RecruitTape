package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppAccentColor
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.ReadingTextScale
import com.example.ui.components.EditorialCard
import com.example.ui.components.pressScale
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.previewAccentSwatchColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppearanceTab(
    settings: AppSettings,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccentColor: (AppAccentColor) -> Unit,
    onSelectReadingScale: (ReadingTextScale) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSmoothAnimations: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs

    fun tick() {
        if (uiPrefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val appearanceSegColors = SegmentedButtonDefaults.colors(
        activeContainerColor = RecruitTapeTokens.colors.studioAccentContainer,
        activeContentColor = MaterialTheme.colorScheme.onBackground,
        activeBorderColor = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.65f),
        inactiveContainerColor = MaterialTheme.colorScheme.surface,
        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        inactiveBorderColor = RecruitTapeTokens.colors.hairline
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (uiPrefs.isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Theme", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Switch between Alabaster Paper light mode, Matte Graphite dark mode, or follow your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppThemeMode.entries.forEachIndexed { idx, mode ->
                        val icon = when (mode) {
                            AppThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                            AppThemeMode.LIGHT -> Icons.Outlined.LightMode
                            AppThemeMode.DARK -> Icons.Outlined.DarkMode
                        }
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = {
                                tick()
                                onSelectThemeMode(mode)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, AppThemeMode.entries.size),
                            colors = appearanceSegColors,
                            icon = {
                                val isModeSelected = settings.themeMode == mode
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isModeSelected) {
                                        RecruitTapeTokens.colors.studioAccent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Accent Color", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Personalizes navigation highlights, switches, filters, progress bars, and primary actions across the app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppAccentColor.entries.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { accent ->
                                val isSelected = settings.accentColor == accent
                                val swatchColor = previewAccentSwatchColor(accent, uiPrefs.isDarkTheme)
                                val borderColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        RecruitTapeTokens.colors.studioAccent
                                    } else {
                                        RecruitTapeTokens.colors.hairline
                                    },
                                    animationSpec = tween(if (uiPrefs.smoothAnimations) 200 else 0),
                                    label = "accentSwatchBorder"
                                )
                                val tileBgColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        RecruitTapeTokens.colors.studioAccentContainer
                                    } else {
                                        MaterialTheme.colorScheme.background
                                    },
                                    animationSpec = tween(if (uiPrefs.smoothAnimations) 200 else 0),
                                    label = "accentSwatchBg"
                                )
                                val interaction = remember { MutableInteractionSource() }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(70.dp)
                                        .pressScale(interaction)
                                        .testTag("accent_swatch_${accent.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = tileBgColor,
                                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                                    interactionSource = interaction,
                                    onClick = {
                                        tick()
                                        onSelectAccentColor(accent)
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(26.dp),
                                            shape = CircleShape,
                                            color = swatchColor,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (accent == AppAccentColor.TEAL_CYAN) {
                                                    RecruitTapeTokens.colors.hairlineStrong
                                                } else {
                                                    swatchColor.copy(alpha = 0.25f)
                                                }
                                            )
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = if (accent == AppAccentColor.TEAL_CYAN) {
                                                            Color(0xFF1A1815)
                                                        } else {
                                                            RecruitTapeTokens.colors.onStudioAccent
                                                        },
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = accent.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            EditorialCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.FormatSize,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Reading Text Size", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Adjusts transcript and summary readability across Meetings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReadingTextScale.entries.forEachIndexed { idx, scale ->
                        SegmentedButton(
                            selected = settings.readingTextScale == scale,
                            onClick = {
                                tick()
                                onSelectReadingScale(scale)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReadingTextScale.entries.size),
                            colors = appearanceSegColors,
                            modifier = Modifier.testTag("text_scale_${scale.name.lowercase()}")
                        ) {
                            Text(scale.label, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, RecruitTapeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hiring Manager: \"We need hands-on Kotlin architecture skills and clean API design.\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = RecruitTapeTokens.colors.studioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Interaction & Motion", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Haptic Feedback", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Subtle tactile confirmation when recording or switching views.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        modifier = Modifier.testTag("appearance_haptics_switch")
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Smooth Animations", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Fluid page transitions, live pulse rings, and press micro-interactions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.smoothAnimations,
                        onCheckedChange = onToggleSmoothAnimations,
                        modifier = Modifier.testTag("appearance_animations_switch")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
