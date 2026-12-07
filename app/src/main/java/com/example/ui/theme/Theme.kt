package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.data.AppAccentColor
import com.example.data.AppThemeMode
import com.example.data.ReadingTextScale

@Immutable
data class RecruitTapeExtendedColors(
    val hairline: Color = ObsidianHairline,
    val hairlineStrong: Color = ObsidianHairlineStrong,
    val glassBorderTop: Color = ObsidianSpecularTop,
    val glassBorderBottom: Color = ObsidianSpecularBottom,
    val dockBorderTop: Color = ObsidianDockRimTop,
    val dockBorderBottom: Color = ObsidianDockRimBottom,
    val studioAccent: Color = CrimsonGlowDark,
    val studioAccentContainer: Color = CrimsonGlowDarkContainer,
    val onStudioAccent: Color = CottonWhite,
    val auroraPrimary: Color = CrimsonGlowDark,
    val auroraSecondary: Color = CrimsonAuroraB,
    val auroraTertiary: Color = CrimsonAuroraC,
    val addedInk: Color = EditorialForestNight,
    val addedContainer: Color = EditorialForestNightTint,
    val modifiedInk: Color = AmberOchreNight,
    val modifiedContainer: Color = AmberOchreNightTint,
    val removedInk: Color = CrimsonInkNight,
    val removedContainer: Color = CrimsonInkNightTint,
    val speakerColors: List<Pair<Color, Color>> = listOf(
        CobaltProofNight to CobaltProofNightTint,
        WarmTerracottaNight to WarmTerracottaNightTint,
        EditorialForestNight to EditorialForestNightTint,
        DeepPlumNight to DeepPlumNightTint,
        TealSlateNight to TealSlateNightTint,
        AmberOchreNight to AmberOchreNightTint
    )
)

@Immutable
data class AppUiPreferences(
    val isDarkTheme: Boolean = false,
    val accentColor: AppAccentColor = AppAccentColor.STUDIO_RED,
    val readingTextScale: ReadingTextScale = ReadingTextScale.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val smoothAnimations: Boolean = true
)

val LocalRecruitTapeColors = staticCompositionLocalOf { RecruitTapeExtendedColors() }
val LocalAppUiPreferences = staticCompositionLocalOf { AppUiPreferences() }

private data class AccentSpec(
    val accent: Color,
    val container: Color,
    val onAccent: Color,
    val auroraSecondary: Color,
    val auroraTertiary: Color
)

fun previewAccentSwatchColor(accentColor: AppAccentColor, isDark: Boolean): Color =
    when (accentColor) {
        AppAccentColor.TEAL_CYAN -> if (isDark) TealCyanDark else OffWhiteSwatchLight
        else -> resolveAccentSpec(accentColor, isDark).accent
    }

fun previewAccentAuroraColors(accentColor: AppAccentColor, isDark: Boolean): List<Color> {
    val spec = resolveAccentSpec(accentColor, isDark)
    return listOf(spec.accent, spec.auroraSecondary, spec.auroraTertiary)
}

private fun resolveAccentSpec(accentColor: AppAccentColor, isDark: Boolean): AccentSpec =
    when (accentColor) {
        AppAccentColor.STUDIO_RED -> if (isDark) {
            AccentSpec(CrimsonGlowDark, CrimsonGlowDarkContainer, CottonWhite, CrimsonAuroraB, CrimsonAuroraC)
        } else {
            AccentSpec(CrimsonGlowLight, CrimsonGlowLightContainer, CottonWhite, CrimsonAuroraB, CrimsonAuroraC)
        }
        AppAccentColor.LIME_GREEN -> if (isDark) {
            AccentSpec(ElectricLimeDark, ElectricLimeDarkContainer, ObsidianCanvas, LimeAuroraB, LimeAuroraC)
        } else {
            AccentSpec(ElectricLimeLight, ElectricLimeLightContainer, CottonWhite, LimeAuroraB, LimeAuroraC)
        }
        AppAccentColor.SMOKY_BLUE -> if (isDark) {
            AccentSpec(CobaltPulseDark, CobaltPulseDarkContainer, CottonWhite, CobaltAuroraB, CobaltAuroraC)
        } else {
            AccentSpec(CobaltPulseLight, CobaltPulseLightContainer, CottonWhite, CobaltAuroraB, CobaltAuroraC)
        }
        AppAccentColor.SUBTLE_ORANGE -> if (isDark) {
            AccentSpec(AmberSparkDark, AmberSparkDarkContainer, ObsidianCanvas, AmberAuroraB, AmberAuroraC)
        } else {
            AccentSpec(AmberSparkLight, AmberSparkLightContainer, CharcoalInk, AmberAuroraB, AmberAuroraC)
        }
        AppAccentColor.ROYAL_VIOLET -> if (isDark) {
            AccentSpec(RoyalVioletDark, RoyalVioletDarkContainer, CottonWhite, VioletAuroraB, VioletAuroraC)
        } else {
            AccentSpec(RoyalVioletLight, RoyalVioletLightContainer, CottonWhite, VioletAuroraB, VioletAuroraC)
        }
        AppAccentColor.TEAL_CYAN -> if (isDark) {
            AccentSpec(TealCyanDark, TealCyanDarkContainer, ObsidianCanvas, TealAuroraB, TealAuroraC)
        } else {
            AccentSpec(TealCyanLight, TealCyanLightContainer, Color(0xFFFAF8F3), TealAuroraB, TealAuroraC)
        }
    }

private val EditorialShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/** Strictly quantized 4dp layout spacing scale. */
object StudioSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val section = 32.dp
}

private fun TextStyle.scaleFont(factor: Float): TextStyle =
    if (factor == 1.0f) this else copy(
        fontSize = fontSize * factor,
        lineHeight = lineHeight * factor
    )

private fun scaledTypography(scale: ReadingTextScale): Typography {
    val f = scale.scaleFactor
    if (f == 1.0f) return RecruitTapeTypography
    // Cap compact label/headline scaling so narrow pill chips & headers stay readable without clipping
    val labelFactor = 1.0f + (f - 1.0f) * 0.5f
    val headerFactor = 1.0f + (f - 1.0f) * 0.6f
    return RecruitTapeTypography.copy(
        headlineSmall = RecruitTapeTypography.headlineSmall.scaleFont(headerFactor),
        titleLarge = RecruitTapeTypography.titleLarge.scaleFont(headerFactor),
        titleMedium = RecruitTapeTypography.titleMedium.scaleFont(f),
        titleSmall = RecruitTapeTypography.titleSmall.scaleFont(f),
        bodyLarge = RecruitTapeTypography.bodyLarge.scaleFont(f),
        bodyMedium = RecruitTapeTypography.bodyMedium.scaleFont(f),
        bodySmall = RecruitTapeTypography.bodySmall.scaleFont(f),
        labelLarge = RecruitTapeTypography.labelLarge.scaleFont(labelFactor),
        labelMedium = RecruitTapeTypography.labelMedium.scaleFont(labelFactor),
        labelSmall = RecruitTapeTypography.labelSmall.scaleFont(labelFactor)
    )
}

@Composable
fun RecruitTapeTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    accentColor: AppAccentColor = AppAccentColor.STUDIO_RED,
    readingTextScale: ReadingTextScale = ReadingTextScale.DEFAULT,
    hapticsEnabled: Boolean = true,
    smoothAnimations: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val osAnimationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
    val effectiveSmoothAnimations = smoothAnimations && osAnimationsEnabled

    val accentSpec = resolveAccentSpec(accentColor, isDark)
    val animDuration = if (effectiveSmoothAnimations) 280 else 0

    val animatedAccent by animateColorAsState(
        targetValue = accentSpec.accent,
        animationSpec = tween(animDuration),
        label = "accentColor"
    )
    val animatedAccentContainer by animateColorAsState(
        targetValue = accentSpec.container,
        animationSpec = tween(animDuration),
        label = "accentContainer"
    )
    val animatedOnAccent by animateColorAsState(
        targetValue = accentSpec.onAccent,
        animationSpec = tween(animDuration),
        label = "onAccentColor"
    )
    val animatedAuroraSecondary by animateColorAsState(
        targetValue = accentSpec.auroraSecondary,
        animationSpec = tween(animDuration),
        label = "auroraSecondary"
    )
    val animatedAuroraTertiary by animateColorAsState(
        targetValue = accentSpec.auroraTertiary,
        animationSpec = tween(animDuration),
        label = "auroraTertiary"
    )
    val animatedBackground by animateColorAsState(
        targetValue = if (isDark) ObsidianCanvas else ArchivalPaper,
        animationSpec = tween(animDuration),
        label = "bgColor"
    )
    val animatedSurface by animateColorAsState(
        targetValue = if (isDark) ObsidianSurface else CottonWhite,
        animationSpec = tween(animDuration),
        label = "surfaceColor"
    )
    val animatedSurfaceVariant by animateColorAsState(
        targetValue = if (isDark) ObsidianSurfaceVariant else SoftLinen,
        animationSpec = tween(animDuration),
        label = "surfaceVariantColor"
    )

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = animatedAccent,
            onPrimary = animatedOnAccent,
            primaryContainer = animatedAccentContainer,
            onPrimaryContainer = WarmIvoryInk,
            secondary = animatedAccent,
            onSecondary = animatedOnAccent,
            secondaryContainer = animatedAccentContainer,
            onSecondaryContainer = WarmIvoryInk,
            tertiary = EditorialForestNight,
            onTertiary = ObsidianCanvas,
            tertiaryContainer = EditorialForestNightTint,
            onTertiaryContainer = EditorialForestNight,
            background = animatedBackground,
            onBackground = WarmIvoryInk,
            surface = animatedSurface,
            onSurface = WarmIvoryInk,
            surfaceVariant = animatedSurfaceVariant,
            onSurfaceVariant = SilverGraphite,
            outline = ObsidianHairlineStrong,
            outlineVariant = ObsidianHairline,
            error = CrimsonInkNight,
            onError = ObsidianCanvas,
            errorContainer = CrimsonInkNightTint,
            onErrorContainer = CrimsonInkNight
        )
    } else {
        lightColorScheme(
            primary = animatedAccent,
            onPrimary = animatedOnAccent,
            primaryContainer = animatedAccentContainer,
            onPrimaryContainer = CharcoalInk,
            secondary = animatedAccent,
            onSecondary = animatedOnAccent,
            secondaryContainer = animatedAccentContainer,
            onSecondaryContainer = CharcoalInk,
            tertiary = EditorialForest,
            onTertiary = CottonWhite,
            tertiaryContainer = EditorialForestTint,
            onTertiaryContainer = EditorialForest,
            background = animatedBackground,
            onBackground = CharcoalInk,
            surface = animatedSurface,
            onSurface = CharcoalInk,
            surfaceVariant = animatedSurfaceVariant,
            onSurfaceVariant = SlateGraphite,
            outline = WarmStoneDark,
            outlineVariant = WarmStone,
            error = CrimsonInk,
            onError = CottonWhite,
            errorContainer = CrimsonInkTint,
            onErrorContainer = CrimsonInk
        )
    }

    val extendedColors = if (isDark) {
        RecruitTapeExtendedColors(
            hairline = ObsidianHairline,
            hairlineStrong = ObsidianHairlineStrong,
            glassBorderTop = ObsidianSpecularTop,
            glassBorderBottom = ObsidianSpecularBottom,
            dockBorderTop = ObsidianDockRimTop,
            dockBorderBottom = ObsidianDockRimBottom,
            studioAccent = animatedAccent,
            studioAccentContainer = animatedAccentContainer,
            onStudioAccent = animatedOnAccent,
            auroraPrimary = animatedAccent,
            auroraSecondary = animatedAuroraSecondary,
            auroraTertiary = animatedAuroraTertiary,
            addedInk = EditorialForestNight,
            addedContainer = EditorialForestNightTint,
            modifiedInk = AmberOchreNight,
            modifiedContainer = AmberOchreNightTint,
            removedInk = CrimsonInkNight,
            removedContainer = CrimsonInkNightTint,
            speakerColors = listOf(
                CobaltProofNight to CobaltProofNightTint,
                WarmTerracottaNight to WarmTerracottaNightTint,
                EditorialForestNight to EditorialForestNightTint,
                DeepPlumNight to DeepPlumNightTint,
                TealSlateNight to TealSlateNightTint,
                AmberOchreNight to AmberOchreNightTint
            )
        )
    } else {
        RecruitTapeExtendedColors(
            hairline = WarmStone,
            hairlineStrong = WarmStoneDark,
            glassBorderTop = LightSpecularTop,
            glassBorderBottom = LightSpecularBottom,
            dockBorderTop = LightSpecularTop.copy(alpha = 0.85f),
            dockBorderBottom = LightSpecularBottom,
            studioAccent = animatedAccent,
            studioAccentContainer = animatedAccentContainer,
            onStudioAccent = animatedOnAccent,
            auroraPrimary = animatedAccent,
            auroraSecondary = animatedAuroraSecondary,
            auroraTertiary = animatedAuroraTertiary,
            addedInk = EditorialForest,
            addedContainer = EditorialForestTint,
            modifiedInk = AmberOchre,
            modifiedContainer = AmberOchreTint,
            removedInk = CrimsonInk,
            removedContainer = CrimsonInkTint,
            speakerColors = listOf(
                CobaltProof to CobaltProofTint,
                WarmTerracotta to WarmTerracottaTint,
                EditorialForest to EditorialForestTint,
                DeepPlum to DeepPlumTint,
                TealSlate to TealSlateTint,
                AmberOchre to AmberOchreTint
            )
        )
    }

    val uiPreferences = remember(isDark, accentColor, readingTextScale, hapticsEnabled, effectiveSmoothAnimations) {
        AppUiPreferences(
            isDarkTheme = isDark,
            accentColor = accentColor,
            readingTextScale = readingTextScale,
            hapticsEnabled = hapticsEnabled,
            smoothAnimations = effectiveSmoothAnimations
        )
    }
    val typography = remember(readingTextScale) { scaledTypography(readingTextScale) }

    CompositionLocalProvider(
        LocalRecruitTapeColors provides extendedColors,
        LocalAppUiPreferences provides uiPreferences
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = EditorialShapes,
            content = content
        )
    }
}

object RecruitTapeTokens {
    val colors: RecruitTapeExtendedColors
        @Composable
        get() = LocalRecruitTapeColors.current

    val prefs: AppUiPreferences
        @Composable
        get() = LocalAppUiPreferences.current
}
