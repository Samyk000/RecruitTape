package com.example.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.formatDurationClock
import com.example.data.ModelStatus
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import com.example.ui.viewmodel.ActiveBackgroundTask
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Compact Fluid Wave Progress Track:
 * Renders a sculpted pill track filled with a living dual-harmonic liquid wave surface,
 * subtle specular top sheen, and a soft luminous meniscus riding proportionally to progress.
 */
@Composable
fun ShimmeringSummaryProgressBar(
    progress: Float?,
    isIndeterminate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val powerSave = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
    }
    val smooth = RecruitTapeTokens.prefs.smoothAnimations && !powerSave
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val colors = RecruitTapeTokens.colors
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.90f else 0.92f)
    val trackBorderColor = colors.hairlineStrong.copy(alpha = if (isDark) 0.36f else 0.50f)

    val wavePhase = if (smooth) {
        val transition = rememberInfiniteTransition(label = "fluidWavePhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveAngle"
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    val sheenShift = if (smooth) {
        val transition = rememberInfiniteTransition(label = "fluidWaveSheen")
        transition.animateFloat(
            initialValue = -0.30f,
            targetValue = 1.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isIndeterminate) 1300 else 2100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sheenX"
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }

    Canvas(
        modifier = modifier
            .height(16.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        val h = size.height
        val w = size.width
        val corner = CornerRadius(h / 2f, h / 2f)

        // Sculpted capsule track
        drawRoundRect(
            color = trackColor,
            size = size,
            cornerRadius = corner
        )

        val outerClip = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = corner
                )
            )
        }

        if (isIndeterminate || progress == null) {
            clipPath(outerClip) {
                val pillW = (w * 0.38f).coerceAtLeast(h * 3f)
                val travel = w + pillW
                val startX = ((sheenShift.value + 0.30f) / 1.60f).coerceIn(0f, 1f) * travel - pillW
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.studioAccent.copy(alpha = 0.16f),
                            colors.studioAccent,
                            colors.auroraSecondary,
                            colors.studioAccent.copy(alpha = 0.16f)
                        ),
                        startX = startX,
                        endX = startX + pillW
                    ),
                    topLeft = Offset(startX.coerceIn(0f, w), 0f),
                    size = Size(
                        ((startX + pillW).coerceIn(0f, w) - startX.coerceIn(0f, w)).coerceAtLeast(0f),
                        h
                    ),
                    cornerRadius = corner
                )
            }
            drawRoundRect(
                color = trackBorderColor,
                size = size,
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx())
            )
            return@Canvas
        }

        val clampedProgress = progress.coerceIn(0.01f, 1f)
        val fillW = (w * clampedProgress).coerceIn(h * 0.65f, w)
        val phase = wavePhase.value

        clipPath(outerClip) {
            // 1. Primary liquid fill body with gently undulating vertical meniscus along the leading edge
            val meniscusPath = Path().apply {
                moveTo(0f, 0f)
                if (clampedProgress >= 0.992f) {
                    lineTo(w, 0f)
                    lineTo(w, h)
                } else {
                    val meniscusAmp = (h * 0.18f).coerceAtMost(3.dp.toPx())
                    val steps = 16
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val y = t * h
                        val edgeWave = sin(t * PI.toFloat() * 1.6f + phase) * meniscusAmp
                        val x = (fillW + edgeWave).coerceIn(h * 0.45f, w)
                        if (i == 0) lineTo(x, y) else lineTo(x, y)
                    }
                }
                lineTo(0f, h)
                close()
            }

            drawPath(
                path = meniscusPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        colors.studioAccent,
                        colors.studioAccent.copy(alpha = 0.90f),
                        colors.auroraSecondary.copy(alpha = 0.88f)
                    ),
                    startX = 0f,
                    endX = fillW.coerceAtLeast(1f)
                )
            )

            // 2. Layered dual-harmonic fluid ribbon waves flowing across the liquid body
            clipPath(meniscusPath) {
                val waveSamples = 28
                val waveLen = (w * 0.46f).coerceAtLeast(72.dp.toPx())

                // Back harmonic wave
                val backWave = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..waveSamples) {
                        val x = (i / waveSamples.toFloat()) * (fillW + 8f)
                        val theta = (x / waveLen) * (2.0 * PI).toFloat() - phase * 1.0f
                        val y = h * 0.50f + sin(theta) * (h * 0.19f)
                        lineTo(x, y)
                    }
                    lineTo(fillW + 8f, h)
                    close()
                }
                drawPath(
                    path = backWave,
                    color = Color.White.copy(alpha = if (isDark) 0.16f else 0.24f)
                )

                // Front faster harmonic wave
                val frontWave = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..waveSamples) {
                        val x = (i / waveSamples.toFloat()) * (fillW + 8f)
                        val theta = (x / (waveLen * 0.72f)) * (2.0 * PI).toFloat() + phase * 1.45f
                        val y = h * 0.58f + sin(theta) * (h * 0.15f)
                        lineTo(x, y)
                    }
                    lineTo(fillW + 8f, h)
                    close()
                }
                drawPath(
                    path = frontWave,
                    color = colors.auroraTertiary.copy(alpha = if (isDark) 0.22f else 0.18f)
                )

                // Soft travelling specular sheen along top glass rim
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.26f else 0.40f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = h * 0.48f
                    ),
                    size = Size(fillW + 6f, h * 0.48f)
                )

                if (smooth && fillW > h) {
                    val sheenCenter = sheenShift.value * fillW
                    val sheenHalfW = (fillW * 0.30f).coerceAtLeast(28.dp.toPx())
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = if (isDark) 0.28f else 0.38f),
                                Color.Transparent
                            ),
                            startX = sheenCenter - sheenHalfW,
                            endX = sheenCenter + sheenHalfW
                        ),
                        size = Size(fillW + 6f, h)
                    )
                }

                // Luminous droplet glow riding the leading wave crest
                if (clampedProgress < 0.992f) {
                    val tipCenter = Offset((fillW - h * 0.18f).coerceAtLeast(h * 0.3f), h * 0.5f)
                    val glowR = h * 0.95f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.55f else 0.65f),
                                Color.Transparent
                            ),
                            center = tipCenter,
                            radius = glowR
                        ),
                        radius = glowR,
                        center = tipCenter
                    )
                }
            }
        }

        // Crisp hairline capsule outline
        drawRoundRect(
            color = trackBorderColor,
            size = size,
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Amicro-inspired Rolling Odometer Clock: each changing digit smoothly rolls vertically
 * while unchanged digits and colons stay rock-steady in tabular monospace.
 */
@Composable
fun RollingClockText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        text.forEachIndexed { index, ch ->
            if (!smooth || ch == ':') {
                Text(
                    text = ch.toString(),
                    style = style,
                    color = color
                )
            } else {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(tween(190)) { h -> h / 2 } + fadeIn(tween(160))) togetherWith
                            (slideOutVertically(tween(170)) { h -> -h / 2 } + fadeOut(tween(130)))
                    },
                    label = "clockDigit_$index"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        style = style,
                        color = color
                    )
                }
            }
        }
    }
}

/**
 * Native Jetpack Compose port of `@amicro/download-button` (zero idle frame animations):
 * Morphs seamlessly across Idle -> Downloading (live liquid interior progress fill + tabular %)
 * -> Paused -> Verifying -> Ready (Use This Model) -> Active (emerald checkmark celebration).
 */
@Composable
fun MorphingDownloadButton(
    modelId: String,
    status: String,
    progress: Float,
    isActiveSelected: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onUseModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val smooth = uiPrefs.smoothAnimations
    val interaction = remember { MutableInteractionSource() }

    val isReady = status == ModelStatus.READY || status == ModelStatus.LOADED
    val isDownloading = status == ModelStatus.DOWNLOADING
    val isPaused = status == ModelStatus.PAUSED
    val isVerifying = status == ModelStatus.VERIFYING
    val isFailed = status == ModelStatus.FAILED

    val animatedProgress by animateFloatAsState(
        targetValue = when {
            isVerifying -> 1f
            isDownloading || isPaused -> progress.coerceIn(0.02f, 1f)
            else -> 0f
        },
        animationSpec = if (smooth) {
            spring(dampingRatio = 0.85f, stiffness = 240f)
        } else {
            tween(0)
        },
        label = "downloadFillProgress"
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isReady && isActiveSelected -> colors.studioAccentContainer
            isReady -> colors.studioAccent
            isDownloading || isPaused || isVerifying -> MaterialTheme.colorScheme.surfaceVariant
            isFailed -> colors.removedContainer
            else -> colors.studioAccent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "dlBtnBg"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isReady && isActiveSelected -> colors.studioAccent.copy(alpha = 0.58f)
            isDownloading -> colors.studioAccent.copy(alpha = 0.72f)
            isPaused -> colors.modifiedInk.copy(alpha = 0.55f)
            isFailed -> colors.removedInk.copy(alpha = 0.55f)
            else -> colors.studioAccent.copy(alpha = 0.35f)
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "dlBtnBorder"
    )

    val buttonTestTag = when {
        status == ModelStatus.NOT_DOWNLOADED || isFailed -> "download_model_$modelId"
        isDownloading -> "pause_model_$modelId"
        isPaused -> "resume_model_$modelId"
        isReady && !isActiveSelected -> "use_model_$modelId"
        isReady && isActiveSelected -> "active_model_$modelId"
        else -> "verifying_model_$modelId"
    }

    val isClickable = !(isVerifying || (isReady && isActiveSelected))

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pressScale(interaction, pressedScale = 0.96f)
            .testTag(buttonTestTag),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor),
        interactionSource = interaction,
        enabled = isClickable,
        onClick = {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            when {
                status == ModelStatus.NOT_DOWNLOADED || isFailed || isPaused -> onDownload()
                isDownloading -> onPause()
                isReady && !isActiveSelected -> onUseModel()
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Live liquid horizontal fill sweeping smoothly inside the capsule during download/pause
            if (isDownloading || isPaused || isVerifying) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction = animatedProgress)
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isPaused) {
                                    listOf(
                                        colors.modifiedInk.copy(alpha = 0.24f),
                                        colors.modifiedInk.copy(alpha = 0.42f)
                                    )
                                } else {
                                    listOf(
                                        colors.auroraPrimary.copy(alpha = 0.28f),
                                        colors.auroraSecondary.copy(alpha = 0.42f)
                                    )
                                }
                            )
                        )
                )
            }

            // Morphing icon + label foreground
            AnimatedContent(
                targetState = Triple(status, isActiveSelected, (animatedProgress * 100).toInt()),
                transitionSpec = {
                    if (!smooth || targetState.first == initialState.first) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.94f))
                    }
                },
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
                label = "dlButtonContentMorph"
            ) { (curStatus, curActive, pct) ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        curStatus == ModelStatus.NOT_DOWNLOADED -> {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = colors.onStudioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Download Model",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onStudioAccent
                            )
                        }

                        curStatus == ModelStatus.FAILED -> {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = colors.removedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Retry Download",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.removedInk
                            )
                        }

                        curStatus == ModelStatus.DOWNLOADING -> {
                            Icon(
                                imageVector = Icons.Default.Pause,
                                contentDescription = "Pause download",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Downloading · $pct%",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        curStatus == ModelStatus.PAUSED -> {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume download",
                                tint = colors.modifiedInk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Resume · $pct%",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = TelemetryMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.modifiedInk
                            )
                        }

                        curStatus == ModelStatus.VERIFYING -> {
                            CircularProgressIndicator(
                                color = colors.studioAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Verifying & Extracting…",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        (curStatus == ModelStatus.READY || curStatus == ModelStatus.LOADED) && !curActive -> {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.onStudioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Use This Model",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onStudioAccent
                            )
                        }

                        else -> {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.studioAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Active Engine",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Amicro-inspired Morphing Copy Button: springs into an emerald checkmark + "Copied!"
 * state for 1.8 seconds upon tap so copy feedback feels tactile and alive.
 */
@Composable
fun MorphingCopyButton(
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    idleLabel: String = "Copy Notes"
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val smooth = uiPrefs.smoothAnimations
    var copied by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val bg by animateColorAsState(
        targetValue = if (copied) colors.studioAccentContainer else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyBg"
    )
    val fg by animateColorAsState(
        targetValue = if (copied) colors.studioAccent else MaterialTheme.colorScheme.onBackground,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyFg"
    )
    val border by animateColorAsState(
        targetValue = if (copied) colors.studioAccent.copy(alpha = 0.55f) else colors.hairlineStrong,
        animationSpec = tween(if (smooth) 200 else 0),
        label = "copyBorder"
    )

    Surface(
        modifier = modifier
            .height(46.dp)
            .pressScale(interaction, pressedScale = 0.95f),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        interactionSource = interaction,
        onClick = {
            if (uiPrefs.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onCopy()
            copied = true
        }
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                if (!smooth) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (scaleIn(spring(dampingRatio = 0.65f, stiffness = 480f), initialScale = 0.85f) +
                        fadeIn(tween(150))) togetherWith
                        (scaleOut(tween(110), targetScale = 0.85f) + fadeOut(tween(110)))
                }
            },
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize(),
            label = "morphCopyState"
        ) { isCopied ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isCopied) "Copied!" else idleLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Minimal Floating Top Processing Pill shown cleanly across tabs whenever transcription or
 * AI summarization runs in the background. Uses a 48dp accessible hit area wrapping a sleek
 * 38dp smoked-glass capsule with an animated mini radial progress ring and tabular %.
 */
@Composable
fun FloatingProcessingTopPill(
    task: ActiveBackgroundTask,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val isDark = uiPrefs.isDarkTheme
    val smooth = uiPrefs.smoothAnimations
    val interaction = remember { MutableInteractionSource() }

    val animatedProgress by animateFloatAsState(
        targetValue = (task.progress ?: 0.25f).coerceIn(0.02f, 0.99f),
        animationSpec = tween(durationMillis = if (smooth) 160 else 0),
        label = "topPillProgress"
    )
    val indeterminateSweepAngle = if (smooth && task.progress == null) {
        val transition = rememberInfiniteTransition(label = "topPillIndeterminate")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "topPillAngle"
        )
    } else {
        remember { mutableStateOf(-90f) }
    }

    val pctLabel = task.progress?.let { "${(it * 100f).roundToInt().coerceIn(1, 99)}%" }
    val actionWord = if (task.isSummarizing) "Summarizing" else "Transcribing"
    val pillLabel = if (pctLabel != null) "$actionWord · $pctLabel" else "$actionWord…"

    val pillHeight = if (task.isLocalProcessing) 40.dp else 34.dp
    Box(
        modifier = modifier
            .height(48.dp)
            .widthIn(max = 248.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (uiPrefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            )
            .testTag("floating_processing_top_pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, colors.studioAccent.copy(alpha = 0.35f)),
            shadowElevation = if (isDark) 8.dp else 4.dp
        ) {
            Row(
                modifier = Modifier
                    .height(pillHeight)
                    .padding(start = 11.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Crisp monochrome track + restrained single-accent radial ring
                Canvas(modifier = Modifier.size(18.dp)) {
                    val strokePx = 2.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = colors.hairlineStrong,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )
                    val startAngle = if (task.progress == null) indeterminateSweepAngle.value else -90f
                    val sweep = if (task.progress == null) 105f else (animatedProgress * 360f).coerceAtLeast(14f)
                    drawArc(
                        color = colors.studioAccent,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = colors.studioAccent,
                        radius = 2.dp.toPx(),
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }

                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = TelemetryMonoFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.isLocalProcessing) {
                        Text(
                            text = "Local AI · Phone may slow briefly",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Normal
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("floating_pill_local_slowdown_notice")
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "View active processing",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Minimal top-header recording pill displayed cleanly when navigating outside the Record page
 * during an active or paused session. Tapping returns straight to Record without losing state.
 */
@Composable
fun FloatingRecordingTopPill(
    elapsedMs: Long,
    isPaused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val isDark = uiPrefs.isDarkTheme
    val smooth = uiPrefs.smoothAnimations
    val interaction = remember { MutableInteractionSource() }

    val statusDotColor = if (isPaused) colors.modifiedInk else colors.removedInk
    val dotAlpha = if (smooth && !isPaused) {
        val pulseTransition = rememberInfiniteTransition(label = "topRecDotPulse")
        pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "topRecDotAlpha"
        ).value
    } else {
        1.0f
    }

    val labelPrefix = if (isPaused) "Paused" else "Rec"
    val timeText = formatDurationClock(elapsedMs)

    Box(
        modifier = modifier
            .height(48.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (uiPrefs.hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                }
            )
            .testTag("floating_recording_top_pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, statusDotColor.copy(alpha = 0.45f)),
            shadowElevation = if (isDark) 8.dp else 4.dp
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .padding(start = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusDotColor.copy(alpha = dotAlpha))
                )
                Text(
                    text = "$labelPrefix · $timeText",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = TelemetryMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Return to recording",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
