package com.example.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.VadSegmentEntity
import com.example.ui.theme.RecruitTapeTokens
import com.example.ui.theme.TelemetryMonoFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

import androidx.compose.ui.graphics.graphicsLayer

fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && smooth) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = 480f
        ),
        label = "pressScale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Zero-recomposition, lifecycle-aware 3-bar studio equalizer rendered strictly in the Canvas draw phase.
 */
@Composable
fun LiveMiniEqualizer(
    color: Color = RecruitTapeTokens.colors.studioAccent,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerSave = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)
    }
    val smooth = RecruitTapeTokens.prefs.smoothAnimations && !powerSave
    val phaseNanos = remember { mutableLongStateOf(0L) }

    LaunchedEffect(smooth, lifecycleOwner) {
        if (!smooth) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastCommit = 0L
            while (true) {
                withFrameNanos { now ->
                    if (lastCommit == 0L || now - lastCommit >= 28_000_000L) {
                        lastCommit = now
                        phaseNanos.longValue = now
                    }
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .width(12.dp)
            .height(12.dp)
    ) {
        val t = if (smooth) (phaseNanos.longValue / 1_000_000_000f) else 0f
        val barW = 2.4.dp.toPx()
        val gap = (size.width - barW * 3f) / 2f
        val fractions = if (smooth) {
            floatArrayOf(
                0.35f + 0.65f * (0.5f + 0.5f * sin(t * 7.2f)),
                0.30f + 0.70f * (0.5f + 0.5f * sin(t * 8.6f + 1.8f)),
                0.40f + 0.60f * (0.5f + 0.5f * sin(t * 6.4f + 3.4f))
            )
        } else {
            floatArrayOf(0.55f, 0.95f, 0.65f)
        }
        val radius = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0 until 3) {
            val h = (size.height * fractions[i]).coerceAtLeast(barW)
            val x = i * (barW + gap)
            val y = (size.height - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun CircularAudioPulseVisualizer(
    amplitude: Float,
    radialBands: List<Float>,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
    buttonTestTag: String,
    modifier: Modifier = Modifier
) {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val accent = RecruitTapeTokens.colors.studioAccent
    val onAccent = RecruitTapeTokens.colors.onStudioAccent
    val pausedInk = RecruitTapeTokens.colors.modifiedInk
    val hairlineStrong = RecruitTapeTokens.colors.hairlineStrong
    val isActive = isRecording || isPaused

    val smoothedAmplitude by animateFloatAsState(
        targetValue = if (isRecording) amplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = if (smooth) {
            spring(dampingRatio = 0.72f, stiffness = 460f)
        } else {
            tween(0)
        },
        label = "circularAmp"
    )

    val ringAccentColor by animateColorAsState(
        targetValue = when {
            isRecording && isSpeechDetected -> accent
            isRecording -> accent.copy(alpha = 0.72f)
            isPaused -> pausedInk
            else -> hairlineStrong
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "ringAccentColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulseRingMotion")
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idleBreath"
    )
    val ripplePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripplePhase"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val buttonContainerColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            accent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "recordButtonBg"
    )
    val buttonIconTint by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            onAccent
        },
        animationSpec = tween(if (smooth) 220 else 0),
        label = "recordButtonTint"
    )
    val buttonBreathScale by animateFloatAsState(
        targetValue = if (isRecording) 1.0f + (smoothedAmplitude * 0.06f) else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "recordButtonLiveScale"
    )

    Box(
        modifier = modifier.size(152.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val buttonRadius = 36.dp.toPx()
            val maxOuterRadius = (size.minDimension / 2f) - 4.dp.toPx()

            if (isRecording) {
                // Soft ambient acoustic halo behind the button
                val haloRadius = buttonRadius + 10.dp.toPx() + (smoothedAmplitude * 24.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringAccentColor.copy(alpha = 0.24f + smoothedAmplitude * 0.16f),
                            ringAccentColor.copy(alpha = 0.0f)
                        ),
                        center = center,
                        radius = haloRadius.coerceAtLeast(buttonRadius + 4.dp.toPx())
                    ),
                    radius = haloRadius,
                    center = center
                )

                // Expanding concentric acoustic pulse rings
                if (smooth) {
                    val pulse1Radius = buttonRadius + 8.dp.toPx() + ripplePhase * (maxOuterRadius - buttonRadius - 8.dp.toPx())
                    val pulse1Alpha = ((1f - ripplePhase) * (0.28f + smoothedAmplitude * 0.42f)).coerceIn(0f, 0.7f)
                    drawCircle(
                        color = ringAccentColor.copy(alpha = pulse1Alpha),
                        radius = pulse1Radius,
                        center = center,
                        style = Stroke(width = (1.6f + smoothedAmplitude * 1.4f).dp.toPx())
                    )

                    val phase2 = (ripplePhase + 0.5f) % 1f
                    val pulse2Radius = buttonRadius + 8.dp.toPx() + phase2 * (maxOuterRadius - buttonRadius - 8.dp.toPx())
                    val pulse2Alpha = ((1f - phase2) * (0.22f + smoothedAmplitude * 0.34f)).coerceIn(0f, 0.55f)
                    drawCircle(
                        color = ringAccentColor.copy(alpha = pulse2Alpha),
                        radius = pulse2Radius,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                // 32 radial live microphone waveform bars around the circular button
                val barCount = 32
                val innerR = buttonRadius + 8.dp.toPx()
                val maxBarLen = (maxOuterRadius - innerR).coerceAtLeast(10.dp.toPx())
                val bands = if (radialBands.isNotEmpty()) radialBands else List(16) { smoothedAmplitude }

                for (i in 0 until barCount) {
                    val angleRad = (2.0 * PI * i / barCount) - (PI / 2.0)
                    // Mirror bands around left/right halves for balanced studio dial aesthetics
                    val bandIdx = if (i < barCount / 2) {
                        (i * bands.size) / (barCount / 2)
                    } else {
                        ((barCount - 1 - i) * bands.size) / (barCount / 2)
                    }.coerceIn(0, bands.lastIndex)

                    val rawLevel = (bands[bandIdx] * 0.78f + smoothedAmplitude * 0.38f).coerceIn(0.08f, 1f)
                    val barLen = (3.5.dp.toPx() + maxBarLen * rawLevel)
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()

                    val start = Offset(center.x + cosA * innerR, center.y + sinA * innerR)
                    val end = Offset(center.x + cosA * (innerR + barLen), center.y + sinA * (innerR + barLen))
                    val barAlpha = (0.38f + rawLevel * 0.62f).coerceIn(0.35f, 1f)

                    drawLine(
                        color = ringAccentColor.copy(alpha = barAlpha),
                        start = start,
                        end = end,
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            } else if (isPaused) {
                // Steady amber-ochre paused dial
                drawCircle(
                    color = pausedInk.copy(alpha = 0.14f),
                    radius = buttonRadius + 14.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = pausedInk.copy(alpha = 0.55f),
                    radius = buttonRadius + 14.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                // Calm idle studio dial with gentle breathing halo
                val breathFactor = if (smooth) idleBreath else 0.5f
                val outerRingR = buttonRadius + 11.dp.toPx() + breathFactor * 5.dp.toPx()
                drawCircle(
                    color = accent.copy(alpha = 0.09f + breathFactor * 0.06f),
                    radius = outerRingR,
                    center = center
                )
                drawCircle(
                    color = accent.copy(alpha = 0.22f + breathFactor * 0.12f),
                    radius = outerRingR,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = hairlineStrong.copy(alpha = 0.55f),
                    radius = buttonRadius + 24.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // Tactile Center Start / Stop Record Button
        Surface(
            modifier = Modifier
                .size(72.dp)
                .scale(buttonBreathScale)
                .pressScale(interactionSource, pressedScale = 0.93f)
                .testTag(buttonTestTag),
            shape = CircleShape,
            color = buttonContainerColor,
            shadowElevation = if (isRecording) 6.dp else 3.dp,
            enabled = !isSaving,
            interactionSource = interactionSource,
            onClick = onClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = buttonIconTint,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isActive) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isActive) "Stop recording" else "Start recording",
                        tint = buttonIconTint,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EditorialMasthead(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    isLiveDotVisible: Boolean = false,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLiveDotVisible) {
                        LiveMiniEqualizer(color = RecruitTapeTokens.colors.studioAccent)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLiveDotVisible) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = RecruitTapeTokens.colors.hairline
        )
    }
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color? = null,
    glowAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = RecruitTapeTokens.colors
    val borderStroke = when {
        glowAccent -> BorderStroke(
            width = 1.15.dp,
            color = colors.studioAccent.copy(alpha = 0.56f)
        )
        borderColor != null -> BorderStroke(1.dp, borderColor)
        else -> BorderStroke(1.dp, colors.hairline)
    }

    val resolvedContentColor = when (containerColor) {
        MaterialTheme.colorScheme.surface -> MaterialTheme.colorScheme.onSurface
        MaterialTheme.colorScheme.background -> MaterialTheme.colorScheme.onBackground
        MaterialTheme.colorScheme.surfaceVariant -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = resolvedContentColor,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StudioGroupedCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = RecruitTapeTokens.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor ?: colors.hairline),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun EditorialBadge(
    label: String,
    contentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    mono: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.16f))
    ) {
        Text(
            text = label,
            style = if (mono) {
                MaterialTheme.typography.labelSmall.copy(fontFamily = TelemetryMonoFamily)
            } else {
                MaterialTheme.typography.labelMedium
            },
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun InlineStatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RecruitTapeTokens.colors
    val bg = if (isError) colors.removedContainer else colors.studioAccentContainer
    val borderInk = if (isError) colors.removedInk else colors.studioAccent
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, borderInk.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
                contentDescription = if (isError) "Error" else "Information",
                tint = borderInk,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) colors.removedInk else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss message",
                    tint = borderInk,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun LiveAcousticWaveformCanvas(
    bars: List<Float>,
    isRecording: Boolean,
    isSpeechDetected: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = if (isSpeechDetected) {
        RecruitTapeTokens.colors.studioAccent
    } else {
        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
    }
    val mutedBarColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.32f)
    val idleColor = RecruitTapeTokens.colors.hairlineStrong
    val baselineColor = RecruitTapeTokens.colors.hairline

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = baselineColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx()
        )
        if (bars.isEmpty()) return@Canvas

        val count = bars.size
        val step = size.width / count
        val barWidth = (step * 0.56f).coerceAtLeast(2.dp.toPx())
        val maxHalfHeight = (size.height * 0.44f)

        bars.forEachIndexed { idx, rawAmp ->
            val amp = rawAmp.coerceIn(0.05f, 1f)
            val halfH = maxHalfHeight * amp
            val x = idx * step + (step - barWidth) / 2f
            val isRecent = idx >= count - 10
            val barColor = when {
                !isRecording -> idleColor
                isRecent && isSpeechDetected -> activeColor
                amp > 0.35f -> activeColor.copy(alpha = 0.85f)
                else -> mutedBarColor
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, midY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun VadPlaybackTimeline(
    durationMs: Long,
    positionMs: Long,
    vadSegments: List<VadSegmentEntity>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = RecruitTapeTokens.prefs.hapticsEnabled
    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    val vadFill = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)
    val playedFill = RecruitTapeTokens.colors.studioAccent.copy(alpha = 0.92f)
    val bookmarkColor = RecruitTapeTokens.colors.modifiedInk
    val playheadColor = MaterialTheme.colorScheme.onBackground
    val diamondPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(trackBg)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0 && size.width > 0) {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek((durationMs * ratio).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0 && size.width > 0) {
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((durationMs * ratio).toLong())
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (durationMs > 0 && size.width > 0) {
                            change.consume()
                            val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((durationMs * ratio).toLong())
                        }
                    }
                )
            }
    ) {
        val total = durationMs.coerceAtLeast(1L).toFloat()
        val progressRatio = (positionMs.toFloat() / total).coerceIn(0f, 1f)
        val playheadX = size.width * progressRatio

        // Draw non-destructive VAD speech windows + bookmark diamond pips
        vadSegments.forEach { seg ->
            val startX = (seg.startMs.toFloat() / total).coerceIn(0f, 1f) * size.width
            val endX = (seg.endMs.toFloat() / total).coerceIn(0f, 1f) * size.width
            val width = (endX - startX).coerceAtLeast(2.5.dp.toPx())
            val isPlayed = endX <= playheadX
            val color = when {
                seg.isBookmarked -> bookmarkColor.copy(alpha = 0.78f)
                isPlayed -> playedFill.copy(alpha = 0.58f)
                else -> vadFill
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(startX, size.height * 0.24f),
                size = Size(width, size.height * 0.52f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            if (seg.isBookmarked) {
                val cx = (startX + width * 0.5f).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                val cy = 7.dp.toPx()
                val r = 3.5.dp.toPx()
                diamondPath.reset()
                diamondPath.moveTo(cx, cy - r)
                diamondPath.lineTo(cx + r, cy)
                diamondPath.lineTo(cx, cy + r)
                diamondPath.lineTo(cx - r, cy)
                diamondPath.close()
                drawPath(path = diamondPath, color = bookmarkColor)
            }
        }

        // Draw luminous played gradient overlay
        if (playheadX > 1f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        playedFill.copy(alpha = 0.14f),
                        playedFill.copy(alpha = 0.28f)
                    ),
                    startX = 0f,
                    endX = playheadX
                ),
                topLeft = Offset.Zero,
                size = Size(playheadX, size.height)
            )
        }

        // Draw crisp vertical playhead with tactile handle dot
        val clampedHeadX = playheadX.coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
        drawLine(
            color = playheadColor,
            start = Offset(clampedHeadX, 6.dp.toPx()),
            end = Offset(clampedHeadX, size.height - 6.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = playedFill,
            radius = 4.dp.toPx(),
            center = Offset(clampedHeadX, size.height * 0.5f)
        )
        drawCircle(
            color = playheadColor,
            radius = 2.dp.toPx(),
            center = Offset(clampedHeadX, size.height * 0.5f)
        )
    }
}

@Composable
fun MonoMetricBlock(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.onBackground
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = TelemetryMonoFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact confirmation dialog for irreversible deletions (recordings, local models, templates).
 */
@Composable
fun ConfirmDestructiveDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    cancelLabel: String = "Cancel",
    confirmTestTag: String = "confirm_destructive_button",
    cancelTestTag: String = "cancel_destructive_button",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = RecruitTapeTokens.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, colors.hairlineStrong),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.removedContainer,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = colors.removedInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.hairlineStrong),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag(cancelTestTag)
                    ) {
                        Text(
                            text = cancelLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.removedInk,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag(confirmTestTag)
                    ) {
                        Text(
                            text = confirmLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
