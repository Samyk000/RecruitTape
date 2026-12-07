package com.example.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.theme.RecruitTapeTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// =============================================================================
// Hairline Isometric Engine (Native Compose Canvas · 30° Orthographic Solids)
// Inspired by lucasmarkes/hairline: opaque surface-fill occlusion, uniform
// crisp monochrome hairline strokes, subtle tonal face differentiation,
// restrained single-accent signals, and pager-safe spring touch parallax.
// =============================================================================

private const val ISO_COS = 0.8660254f // cos(30°)
private const val ISO_SIN = 0.5f       // sin(30°)

@Immutable
private data class HairlineIsoPalette(
    val topFill: Color,
    val leftFill: Color,
    val rightFill: Color,
    val elevatedTopFill: Color,
    val strokePrimary: Color,
    val strokeMuted: Color,
    val gridDot: Color,
    val accent: Color,
    val accentSoft: Color,
    val verifyInk: Color,
    val verifySoft: Color
)

@Composable
private fun rememberHairlineIsoPalette(): HairlineIsoPalette {
    val isDark = RecruitTapeTokens.prefs.isDarkTheme
    val colors = RecruitTapeTokens.colors
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onBackground
    val secondaryInk = MaterialTheme.colorScheme.onSurfaceVariant

    val bg = MaterialTheme.colorScheme.background
    return remember(isDark, bg, surface, surfaceVariant, ink, secondaryInk, colors) {
        if (isDark) {
            HairlineIsoPalette(
                topFill = lerp(surface, surfaceVariant, 0.35f),
                leftFill = surface,
                rightFill = bg,
                elevatedTopFill = surfaceVariant,
                strokePrimary = ink.copy(alpha = 0.84f),
                strokeMuted = secondaryInk.copy(alpha = 0.44f),
                gridDot = colors.hairlineStrong.copy(alpha = 0.65f),
                accent = colors.studioAccent,
                accentSoft = colors.studioAccentContainer,
                verifyInk = colors.studioAccent,
                verifySoft = colors.studioAccentContainer
            )
        } else {
            HairlineIsoPalette(
                topFill = surface,
                leftFill = surfaceVariant,
                rightFill = lerp(surfaceVariant, bg, 0.45f),
                elevatedTopFill = surface,
                strokePrimary = ink.copy(alpha = 0.86f),
                strokeMuted = secondaryInk.copy(alpha = 0.42f),
                gridDot = colors.hairlineStrong.copy(alpha = 0.72f),
                accent = colors.studioAccent,
                accentSoft = colors.studioAccentContainer,
                verifyInk = colors.studioAccent,
                verifySoft = colors.studioAccentContainer
            )
        }
    }
}

/**
 * Lifecycle- and Power-Saver-aware ambient phase clock for Hairline isometric figures.
 * Completely halts when off-screen, backgrounded, or when Smooth Animations is disabled.
 */
@Composable
fun rememberHairlineIsoClock(isActive: Boolean): Float {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val activeState = rememberUpdatedState(isActive)
    val timeSec = remember { mutableFloatStateOf(0.9f) }

    LaunchedEffect(smooth, isActive, lifecycleOwner) {
        if (!smooth || !isActive) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var lastCommitNanos = 0L
            val powerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
            val minStepNs = if (powerSave) 32_000_000L else 0L
            while (activeState.value) {
                withFrameNanos { frameNanos ->
                    if (minStepNs > 0L && lastCommitNanos != 0L && frameNanos - lastCommitNanos < minStepNs) {
                        return@withFrameNanos
                    }
                    val dt = if (lastNanos == 0L) 0.016f
                    else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = frameNanos
                    lastCommitNanos = frameNanos
                    timeSec.floatValue = (timeSec.floatValue + dt) % 600f
                }
            }
        }
    }
    return timeSec.floatValue
}

/**
 * Pager-safe non-consuming touch parallax state.
 * Tracks pointer position on [PointerEventPass.Initial] without consuming drags so
 * HorizontalPager swipes remain effortless while isometric layers tilt and react under your finger.
 */
private class HairlineParallaxState(
    val smoothX: Float,
    val smoothY: Float,
    val touchIntensity: Float,
    val pointerModifier: Modifier
)

@Composable
private fun rememberHairlineTouchParallax(): HairlineParallaxState {
    val smooth = RecruitTapeTokens.prefs.smoothAnimations
    var targetX by remember { mutableFloatStateOf(0f) }
    var targetY by remember { mutableFloatStateOf(0f) }
    var isTouching by remember { mutableStateOf(false) }

    val animX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = if (smooth) spring(dampingRatio = 0.62f, stiffness = 240f) else tween(0),
        label = "isoParallaxX"
    )
    val animY by animateFloatAsState(
        targetValue = targetY,
        animationSpec = if (smooth) spring(dampingRatio = 0.62f, stiffness = 240f) else tween(0),
        label = "isoParallaxY"
    )
    val animTouch by animateFloatAsState(
        targetValue = if (isTouching) 1f else 0f,
        animationSpec = if (smooth) spring(dampingRatio = 0.72f, stiffness = 280f) else tween(0),
        label = "isoTouchBlend"
    )

    val pointerMod = remember {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val activeChange = event.changes.firstOrNull { it.pressed }
                    if (activeChange != null && size.width > 0 && size.height > 0) {
                        val nx = ((activeChange.position.x / size.width.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = ((activeChange.position.y / size.height.toFloat()) * 2f - 1f).coerceIn(-1f, 1f)
                        targetX = nx
                        targetY = ny
                        isTouching = true
                    } else {
                        targetX = 0f
                        targetY = 0f
                        isTouching = false
                    }
                }
            }
        }
    }

    return HairlineParallaxState(
        smoothX = animX,
        smoothY = animY,
        touchIntensity = animTouch,
        pointerModifier = pointerMod
    )
}

/**
 * Orthographic 30° isometric projection helper with per-layer touch-reactive parallax shift.
 *
 * Coordinate axes:
 * - `+x` runs down-right at +30°
 * - `+y` runs down-left at +150°
 * - `+z` runs straight up (`-screenY`)
 */
private class IsoCamera(
    val origin: Offset,
    val unit: Float,
    val tiltX: Float,
    val tiltY: Float
) {
    fun project(x: Float, y: Float, z: Float): Offset {
        // Gentle depth-responsive touch parallax keeps the isometric illusion rock-solid
        val depthShiftX = tiltX * (0.28f * z + 0.06f * (x - y))
        val depthShiftY = tiltY * (0.22f * z + 0.05f * (x + y))
        val sx = origin.x + ((x - y) * ISO_COS + depthShiftX) * unit
        val sy = origin.y + ((x + y) * ISO_SIN - z + depthShiftY) * unit
        return Offset(sx, sy)
    }
}

/**
 * Builds a subtly corner-rounded closed polygon path (Hairline signature soft-solid geometry).
 */
private fun buildRoundedPolyPath(points: List<Offset>, cornerFraction: Float = 0.14f): Path {
    val path = Path()
    val n = points.size
    if (n < 3) return path
    val f = cornerFraction.coerceIn(0f, 0.35f)
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val curr = points[i]
        val next = points[(i + 1) % n]
        val pStart = Offset(
            curr.x + (prev.x - curr.x) * f,
            curr.y + (prev.y - curr.y) * f
        )
        val pEnd = Offset(
            curr.x + (next.x - curr.x) * f,
            curr.y + (next.y - curr.y) * f
        )
        if (i == 0) path.moveTo(pStart.x, pStart.y) else path.lineTo(pStart.x, pStart.y)
        path.quadraticTo(curr.x, curr.y, pEnd.x, pEnd.y)
    }
    path.close()
    return path
}

/**
 * Draws an opaque, back-to-front occluding Hairline isometric rounded slab/box.
 * Top, left-front, and right-front faces receive subtle tonal surface differentiation
 * and crisp uniform hairline strokes so overlapping solids mask cleanly.
 */
private fun DrawScope.drawIsoSlab(
    cam: IsoCamera,
    x0: Float,
    y0: Float,
    z0: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    topFill: Color,
    leftFill: Color,
    rightFill: Color,
    strokeColor: Color,
    strokeWidthPx: Float,
    accentRim: Color? = null,
    roundness: Float = 0.10f
) {
    val x1 = x0 + dx
    val y1 = y0 + dy
    val z1 = z0 + dz

    // 7 visible isometric vertices
    val t00 = cam.project(x0, y0, z1) // back-top
    val t10 = cam.project(x1, y0, z1) // right-top
    val t11 = cam.project(x1, y1, z1) // front-top
    val t01 = cam.project(x0, y1, z1) // left-top

    val b10 = cam.project(x1, y0, z0) // right-bottom
    val b11 = cam.project(x1, y1, z0) // front-bottom
    val b01 = cam.project(x0, y1, z0) // left-bottom

    val stroke = Stroke(
        width = strokeWidthPx,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )

    // Left-front face (y = y1)
    val leftPath = Path().apply {
        moveTo(t01.x, t01.y)
        lineTo(t11.x, t11.y)
        lineTo(b11.x, b11.y)
        lineTo(b01.x, b01.y)
        close()
    }
    drawPath(leftPath, color = leftFill)

    // Right-front face (x = x1)
    val rightPath = Path().apply {
        moveTo(t11.x, t11.y)
        lineTo(t10.x, t10.y)
        lineTo(b10.x, b10.y)
        lineTo(b11.x, b11.y)
        close()
    }
    drawPath(rightPath, color = rightFill)

    // Top face (z = z1) with subtle corner softening
    val topPath = if (roundness > 0f) {
        buildRoundedPolyPath(listOf(t00, t10, t11, t01), cornerFraction = roundness)
    } else {
        Path().apply {
            moveTo(t00.x, t00.y)
            lineTo(t10.x, t10.y)
            lineTo(t11.x, t11.y)
            lineTo(t01.x, t01.y)
            close()
        }
    }
    drawPath(topPath, color = topFill)

    // Crisp Hairline exterior silhouette & inner crease edges
    val outerSilhouette = Path().apply {
        moveTo(t00.x, t00.y)
        lineTo(t10.x, t10.y)
        lineTo(b10.x, b10.y)
        lineTo(b11.x, b11.y)
        lineTo(b01.x, b01.y)
        lineTo(t01.x, t01.y)
        close()
    }
    drawPath(outerSilhouette, color = strokeColor, style = stroke)

    // Internal isometric Y-junction creases
    val creaseColor = strokeColor.copy(alpha = strokeColor.alpha * 0.72f)
    drawLine(creaseColor, t01, t11, strokeWidth = strokeWidthPx * 0.9f, cap = StrokeCap.Round)
    drawLine(creaseColor, t11, t10, strokeWidth = strokeWidthPx * 0.9f, cap = StrokeCap.Round)
    drawLine(creaseColor, t11, b11, strokeWidth = strokeWidthPx * 0.9f, cap = StrokeCap.Round)

    if (accentRim != null) {
        drawLine(accentRim, t01, t11, strokeWidth = strokeWidthPx * 1.35f, cap = StrokeCap.Round)
        drawLine(accentRim, t11, t10, strokeWidth = strokeWidthPx * 1.35f, cap = StrokeCap.Round)
    }
}

/**
 * Draws an isometric open architectural frame (used for the central Q&A Sieve gate).
 */
private fun DrawScope.drawIsoOpenFrame(
    cam: IsoCamera,
    x0: Float,
    y0: Float,
    z: Float,
    dx: Float,
    dy: Float,
    strokeColor: Color,
    strokeWidthPx: Float,
    cornerTickColor: Color? = null
) {
    val p00 = cam.project(x0, y0, z)
    val p10 = cam.project(x0 + dx, y0, z)
    val p11 = cam.project(x0 + dx, y0 + dy, z)
    val p01 = cam.project(x0, y0 + dy, z)
    val path = buildRoundedPolyPath(listOf(p00, p10, p11, p01), cornerFraction = 0.08f)
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    if (cornerTickColor != null) {
        val r = strokeWidthPx * 1.85f
        drawCircle(cornerTickColor, radius = r, center = p11)
        drawCircle(cornerTickColor.copy(alpha = 0.55f), radius = r * 0.75f, center = p00)
    }
}

/**
 * Draws a subtle architectural isometric dot matrix floor beneath figures.
 */
private fun DrawScope.drawIsoFloorGrid(
    cam: IsoCamera,
    xRange: IntRange,
    yRange: IntRange,
    z: Float,
    step: Float,
    dotColor: Color,
    dotRadiusPx: Float
) {
    for (ix in xRange) {
        for (iy in yRange) {
            val pt = cam.project(ix * step, iy * step, z)
            drawCircle(color = dotColor, radius = dotRadiusPx, center = pt)
        }
    }
}

/**
 * Draws a crisp isometric circle / reel disc on a horizontal plane (`z = const`).
 */
private fun DrawScope.drawIsoDisc(
    cam: IsoCamera,
    cx: Float,
    cy: Float,
    z: Float,
    radius: Float,
    fillColor: Color,
    strokeColor: Color,
    strokeWidthPx: Float,
    spokeAngleRad: Float? = null,
    spokeColor: Color = strokeColor
) {
    val steps = 28
    val path = Path()
    for (i in 0..steps) {
        val a = (2.0 * PI * i / steps).toFloat()
        val pt = cam.project(cx + cos(a) * radius, cy + sin(a) * radius, z)
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    drawPath(path, color = fillColor)
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (spokeAngleRad != null) {
        val center = cam.project(cx, cy, z)
        for (s in 0 until 3) {
            val a = spokeAngleRad + s * (2f * PI.toFloat() / 3f)
            val inner = cam.project(cx + cos(a) * radius * 0.24f, cy + sin(a) * radius * 0.24f, z)
            val outer = cam.project(cx + cos(a) * radius * 0.76f, cy + sin(a) * radius * 0.76f, z)
            drawLine(spokeColor, inner, outer, strokeWidth = strokeWidthPx * 0.85f, cap = StrokeCap.Round)
        }
        drawCircle(strokeColor, radius = strokeWidthPx * 1.4f, center = center)
    }
}

// =============================================================================
// FIGURE 1 — Onboarding Slide 1: CapturePrismIsoFigure
// Acoustic bars riding an isometric rail -> floating glass-line Prism ->
// stacked Smart Note sheets with crisp isometric text lines & accent marker.
// =============================================================================

@Composable
fun CapturePrismIsoFigure(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val parallax = rememberHairlineTouchParallax()
    val palette = rememberHairlineIsoPalette()
    val smooth = RecruitTapeTokens.prefs.smoothAnimations

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(parallax.pointerModifier)
    ) {
        val unit = (size.minDimension / 8.2f).coerceAtLeast(10f)
        val ambientTiltX = if (smooth) sin(t * 0.95f) * 0.24f else 0f
        val ambientTiltY = if (smooth) cos(t * 0.75f) * 0.16f else 0f
        val cam = IsoCamera(
            origin = Offset(size.width * 0.50f, size.height * 0.54f),
            unit = unit,
            tiltX = parallax.smoothX * 0.78f + ambientTiltX,
            tiltY = parallax.smoothY * 0.56f + ambientTiltY
        )
        val strokePx = 1.25.dp.toPx()

        // 1. Subtle isometric precision floor grid
        drawIsoFloorGrid(
            cam = cam,
            xRange = -3..3,
            yRange = -3..3,
            z = -1.25f,
            step = 1.05f,
            dotColor = palette.gridDot,
            dotRadiusPx = 0.95.dp.toPx()
        )

        // 2. Back-left acoustic rail plinth
        drawIsoSlab(
            cam = cam,
            x0 = -3.35f, y0 = -0.75f, z0 = -1.15f,
            dx = 2.55f, dy = 1.55f, dz = 0.28f,
            topFill = palette.topFill,
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokeMuted,
            strokeWidthPx = strokePx * 0.9f
        )

        // 3. 6 sculpted isometric acoustic bars with lively multi-harmonic motion & traveling glow crest
        val barCount = 6
        val activeBarPos = ((t * 2.1f) % barCount.toFloat())
        for (i in 0 until barCount) {
            val u = i.toFloat() / (barCount - 1).toFloat()
            val bx = -3.15f + i * 0.39f
            val wave = if (smooth) {
                val primary = 0.5f + 0.5f * sin(t * 4.2f - i * 0.85f)
                val harmonic = 0.5f + 0.5f * sin(t * 6.8f + i * 1.35f)
                (primary * 0.68f + harmonic * 0.32f)
            } else {
                0.35f + 0.45f * sin(i * 1.1f)
            }
            val touchBoost = parallax.touchIntensity * (1f - abs((u * 2f - 1f) - parallax.smoothX)).coerceIn(0f, 1f) * 0.55f
            val barH = (0.28f + wave * 1.52f + touchBoost).coerceIn(0.28f, 2.08f)
            val distFromCrest = abs(i - activeBarPos).coerceAtMost(barCount - abs(i - activeBarPos))
            val isLeadBar = distFromCrest < 0.9f
            drawIsoSlab(
                cam = cam,
                x0 = bx, y0 = -0.35f, z0 = -0.87f,
                dx = 0.24f, dy = 0.76f, dz = barH,
                topFill = if (isLeadBar) palette.accentSoft else palette.elevatedTopFill,
                leftFill = palette.leftFill,
                rightFill = palette.rightFill,
                strokeColor = if (isLeadBar) palette.accent else palette.strokePrimary,
                strokeWidthPx = if (isLeadBar) strokePx * 1.18f else strokePx * 0.95f,
                accentRim = if (isLeadBar) palette.accent else null,
                roundness = 0.08f
            )
        }

        // 4. Precision hairline signal rail bridge linking acoustic deck -> prism -> notes
        val bridgeStart = cam.project(-0.82f, 0.02f, -0.35f)
        val bridgeMid = cam.project(-0.22f, 0.02f, -0.15f)
        val bridgeOutStart = cam.project(1.08f, 0.02f, 0.10f)
        val bridgeOutEnd = cam.project(1.62f, 0.02f, 0.35f)
        drawLine(palette.strokeMuted, bridgeStart, bridgeMid, strokeWidth = strokePx, cap = StrokeCap.Round)
        drawLine(palette.strokeMuted, bridgeOutStart, bridgeOutEnd, strokeWidth = strokePx, cap = StrokeCap.Round)

        // Traveling luminous signal sparks flowing across BOTH input and output bridges
        for (pIdx in 0 until 2) {
            val uIn = if (smooth) ((t * 1.05f) + pIdx * 0.5f) % 1f else 0.45f
            val inPos = Offset(
                bridgeStart.x + (bridgeMid.x - bridgeStart.x) * uIn,
                bridgeStart.y + (bridgeMid.y - bridgeStart.y) * uIn
            )
            drawCircle(palette.accent.copy(alpha = 0.24f), radius = 5.5.dp.toPx(), center = inPos)
            drawCircle(palette.accent, radius = 2.4.dp.toPx(), center = inPos)

            val uOut = if (smooth) ((t * 1.05f) + 0.25f + pIdx * 0.5f) % 1f else 0.6f
            val outPos = Offset(
                bridgeOutStart.x + (bridgeOutEnd.x - bridgeOutStart.x) * uOut,
                bridgeOutStart.y + (bridgeOutEnd.y - bridgeOutStart.y) * uOut
            )
            drawCircle(palette.accent.copy(alpha = 0.24f), radius = 5.5.dp.toPx(), center = outPos)
            drawCircle(palette.accent, radius = 2.4.dp.toPx(), center = outPos)
        }

        // 5. Central floating Acoustic Prism (two stacked precision rounded slabs with levitation & radar pulse)
        val prismFloat = if (smooth) sin(t * 2.15f) * 0.22f else 0f
        drawIsoOpenFrame(
            cam = cam,
            x0 = -0.35f, y0 = -0.82f, z = -1.18f,
            dx = 1.45f, dy = 1.65f,
            strokeColor = palette.strokeMuted.copy(alpha = 0.48f),
            strokeWidthPx = strokePx * 0.85f
        )
        drawIsoSlab(
            cam = cam,
            x0 = -0.35f, y0 = -0.82f, z0 = -0.58f + prismFloat * 0.55f,
            dx = 1.45f, dy = 1.65f, dz = 0.44f,
            topFill = palette.topFill,
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx
        )
        val crownZ = 0.08f + prismFloat + parallax.touchIntensity * 0.16f
        val rimPulse = if (smooth) 0.55f + 0.45f * sin(t * 3.0f) else 0.75f
        drawIsoSlab(
            cam = cam,
            x0 = -0.22f, y0 = -0.68f, z0 = crownZ,
            dx = 1.18f, dy = 1.38f, dz = 0.34f,
            topFill = palette.elevatedTopFill,
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx * 1.05f,
            accentRim = palette.accent.copy(alpha = rimPulse)
        )
        // Expanding concentric signal pulse on the prism crown
        val crownDot = cam.project(0.37f, 0.01f, crownZ + 0.35f)
        val ringCycle = if (smooth) (t * 0.9f) % 1f else 0.4f
        drawCircle(
            color = palette.accent.copy(alpha = (1f - ringCycle) * 0.42f),
            radius = (4.dp.toPx() + ringCycle * 11.dp.toPx()),
            center = crownDot,
            style = Stroke(width = 1.2.dp.toPx())
        )
        drawCircle(palette.accent.copy(alpha = 0.24f), radius = 6.5.dp.toPx(), center = crownDot)
        drawCircle(palette.accent, radius = 2.8.dp.toPx(), center = crownDot)

        // 6. Right wing: 3 layered floating Smart Note Sheets with live self-writing note lines
        for (sheet in 0 until 3) {
            val lift = sheet * 0.46f + (if (smooth) sin(t * 2.0f + sheet * 0.85f) * 0.11f else 0f) +
                parallax.touchIntensity * sheet * 0.10f
            val sx0 = 1.55f - sheet * 0.08f
            val sy0 = -0.92f + sheet * 0.10f
            val sz0 = -0.65f + lift
            val isTopSheet = sheet == 2

            drawIsoSlab(
                cam = cam,
                x0 = sx0, y0 = sy0, z0 = sz0,
                dx = 1.78f, dy = 1.88f, dz = 0.14f,
                topFill = if (isTopSheet) palette.elevatedTopFill else palette.topFill,
                leftFill = palette.leftFill,
                rightFill = palette.rightFill,
                strokeColor = if (isTopSheet) palette.strokePrimary else palette.strokeMuted,
                strokeWidthPx = if (isTopSheet) strokePx * 1.05f else strokePx * 0.9f,
                roundness = 0.09f
            )

            // Animated progressive note lines streaming onto the top sheet face
            if (isTopSheet) {
                val topZ = sz0 + 0.15f
                val lineLengths = floatArrayOf(1.22f, 0.98f, 1.14f, 0.80f)
                val writeCycle = if (smooth) (t % 4.0f) / 4.0f else 1f
                lineLengths.forEachIndexed { idx, fullLen ->
                    val segStart = idx * 0.20f
                    val segProgress = if (smooth) {
                        ((writeCycle - segStart) / 0.18f).coerceIn(0.18f, 1f)
                    } else {
                        1f
                    }
                    val len = fullLen * segProgress
                    val ly = sy0 + 0.38f + idx * 0.36f
                    val pStart = cam.project(sx0 + 0.24f, ly, topZ)
                    val pEnd = cam.project(sx0 + 0.24f + len, ly, topZ)
                    val isWritingNow = smooth && writeCycle >= segStart && writeCycle < (segStart + 0.20f)
                    val isAccentLine = idx == 0 || isWritingNow
                    drawLine(
                        color = if (isAccentLine) palette.accent else palette.strokeMuted,
                        start = pStart,
                        end = pEnd,
                        strokeWidth = if (isAccentLine) strokePx * 1.38f else strokePx * 0.95f,
                        cap = StrokeCap.Round
                    )
                    if (isWritingNow) {
                        drawCircle(palette.accent, radius = 2.3.dp.toPx(), center = pEnd)
                    }
                }
            }
        }
    }
}

// =============================================================================
// FIGURE 2 — Onboarding Slide 2: HiringSieveIsoFigure
// Inspired by Hairline's Sieve & Drawer: stacked isometric inquiry planes
// gliding through a central architectural Sieve Frame into an anchored
// Verified Hiring Manager Answer slab with touch-reactive Z-depth separation.
// =============================================================================

@Composable
fun HiringSieveIsoFigure(
    isActive: Boolean,
    cycleProgress: Float,
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive)
    val parallax = rememberHairlineTouchParallax()
    val palette = rememberHairlineIsoPalette()
    val smooth = RecruitTapeTokens.prefs.smoothAnimations

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(parallax.pointerModifier)
    ) {
        val unit = (size.minDimension / 7.2f).coerceAtLeast(10f)
        val ambientTiltX = if (smooth) sin(t * 0.85f) * 0.22f else 0f
        val ambientTiltY = if (smooth) cos(t * 0.68f) * 0.15f else 0f
        val cam = IsoCamera(
            origin = Offset(size.width * 0.50f, size.height * 0.56f),
            unit = unit,
            tiltX = parallax.smoothX * 0.78f + ambientTiltX,
            tiltY = parallax.smoothY * 0.58f + ambientTiltY
        )
        val strokePx = 1.25.dp.toPx()

        // 1. Subtle architectural floor grid
        drawIsoFloorGrid(
            cam = cam,
            xRange = -2..2,
            yRange = -2..2,
            z = -1.65f,
            step = 1.15f,
            dotColor = palette.gridDot,
            dotRadiusPx = 0.95.dp.toPx()
        )

        // Vertical guide post behind slabs
        val backPostTop = cam.project(-1.45f, -1.15f, 1.55f)
        val backPostBot = cam.project(-1.45f, -1.15f, -1.45f)
        drawLine(
            color = palette.strokeMuted.copy(alpha = 0.35f),
            start = backPostBot,
            end = backPostTop,
            strokeWidth = strokePx * 0.85f
        )

        // 2. Bottom Anchored Distilled Decision Slab (pulsing studioAccent rim + impact ripple)
        val verifyPulse = if (smooth) (0.5f + 0.5f * sin(t * 3.2f)) * 0.40f + 0.60f else 0.85f
        val baseZ = -1.45f
        drawIsoSlab(
            cam = cam,
            x0 = -1.55f, y0 = -1.22f, z0 = baseZ,
            dx = 3.10f, dy = 2.44f, dz = 0.42f,
            topFill = lerp(palette.elevatedTopFill, palette.accentSoft, 0.52f),
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx * 1.05f,
            accentRim = palette.accent.copy(alpha = 0.85f * verifyPulse),
            roundness = 0.08f
        )

        // Crisp distilled insight lines on the anchored slab
        val slabTopZ = baseZ + 0.43f
        val lineGrow = (0.35f + 0.65f * cycleProgress.coerceIn(0f, 1f))
        val ansLine1A = cam.project(-1.05f, -0.55f, slabTopZ)
        val ansLine1B = cam.project(-1.05f + 1.90f * lineGrow, -0.55f, slabTopZ)
        val ansLine2A = cam.project(-1.05f, 0.05f, slabTopZ)
        val ansLine2B = cam.project(-1.05f + 1.47f * lineGrow, 0.05f, slabTopZ)
        drawLine(palette.accent, ansLine1A, ansLine1B, strokeWidth = strokePx * 1.45f, cap = StrokeCap.Round)
        drawLine(palette.strokeMuted, ansLine2A, ansLine2B, strokeWidth = strokePx, cap = StrokeCap.Round)

        // Privacy Lock pulse node on right corner of base slab
        val vaultDot = cam.project(1.08f, 0.68f, slabTopZ)
        val lockRing = if (smooth) (t * 0.8f) % 1f else 0.35f
        drawCircle(
            color = palette.accent.copy(alpha = (1f - lockRing) * 0.36f),
            radius = (4.dp.toPx() + lockRing * 8.dp.toPx()),
            center = vaultDot,
            style = Stroke(width = 1.1.dp.toPx())
        )
        drawCircle(palette.accentSoft, radius = 5.5.dp.toPx(), center = vaultDot)
        drawCircle(palette.accent, radius = 2.7.dp.toPx(), center = vaultDot)

        // 3. Central Hairline Sieve Frame with sweeping live scan beam
        val sieveZ = -0.18f + parallax.touchIntensity * 0.16f + (if (smooth) sin(t * 2.1f) * 0.14f else 0f)
        drawIsoOpenFrame(
            cam = cam,
            x0 = -1.62f, y0 = -1.28f, z = sieveZ,
            dx = 3.24f, dy = 2.56f,
            strokeColor = palette.strokePrimary.copy(alpha = 0.78f),
            strokeWidthPx = strokePx * 1.08f,
            cornerTickColor = palette.accent
        )
        // Fine parallel sieve bars + active luminous scan beam sweeping smoothly across the aperture
        val scanY = if (smooth) sin(t * 2.6f) * 1.05f else 0f
        for (k in -2..2) {
            val sy = k * 0.44f
            val sA = cam.project(-1.42f, sy, sieveZ)
            val sB = cam.project(1.42f, sy, sieveZ)
            val nearBeam = (1f - abs(sy - scanY) / 0.55f).coerceIn(0f, 1f)
            drawLine(
                color = lerp(palette.strokeMuted.copy(alpha = 0.42f), palette.accent, nearBeam * 0.85f),
                start = sA,
                end = sB,
                strokeWidth = strokePx * (0.75f + nearBeam * 0.75f),
                cap = StrokeCap.Round
            )
        }
        val beamA = cam.project(-1.52f, scanY, sieveZ)
        val beamB = cam.project(1.52f, scanY, sieveZ)
        drawLine(
            color = palette.accent.copy(alpha = 0.75f),
            start = beamA,
            end = beamB,
            strokeWidth = strokePx * 1.6f,
            cap = StrokeCap.Round
        )

        // 4. Descending illuminated signal bead + trailing sparks from Inquiry Deck -> Sieve -> Slab
        val dropZ = 1.28f - (cycleProgress.coerceIn(0f, 1f) * 2.30f)
        val dropStart = cam.project(0f, 0f, 1.32f)
        val dropEnd = cam.project(0f, 0f, slabTopZ)
        drawLine(
            color = palette.accent.copy(alpha = 0.34f),
            start = dropStart,
            end = dropEnd,
            strokeWidth = strokePx * 1.15f,
            cap = StrokeCap.Round
        )
        val clampedDropZ = dropZ.coerceIn(slabTopZ, 1.32f)
        val trailZ = (clampedDropZ + 0.34f).coerceIn(slabTopZ, 1.32f)
        drawCircle(palette.accent.copy(alpha = 0.35f), radius = 2.0.dp.toPx(), center = cam.project(0f, 0f, trailZ))
        val bead = cam.project(0f, 0f, clampedDropZ)
        drawCircle(palette.accent.copy(alpha = 0.28f), radius = 7.5.dp.toPx(), center = bead)
        drawCircle(palette.accent, radius = 3.0.dp.toPx(), center = bead)

        // Expanding landing ripple when signal bead hits the bottom slab
        if (cycleProgress > 0.78f) {
            val rippleP = ((cycleProgress - 0.78f) / 0.22f).coerceIn(0f, 1f)
            drawCircle(
                color = palette.accent.copy(alpha = (1f - rippleP) * 0.55f),
                radius = 4.dp.toPx() + rippleP * 14.dp.toPx(),
                center = dropEnd,
                style = Stroke(width = 1.3.dp.toPx())
            )
        }

        // 5. Upper Floating Inquiry Deck (2 tiered monochrome conversation planes with visible breathing)
        for (layer in 0 until 2) {
            val zFloat = 0.68f + layer * 0.56f +
                (if (smooth) sin(t * 2.1f + layer * 1.05f) * 0.16f else 0f) +
                parallax.touchIntensity * (0.18f + layer * 0.14f)
            val inset = layer * 0.12f
            val isTop = layer == 1

            drawIsoSlab(
                cam = cam,
                x0 = -1.32f + inset, y0 = -1.00f + inset, z0 = zFloat,
                dx = 2.64f - inset * 2f, dy = 2.00f - inset * 2f, dz = 0.15f,
                topFill = if (isTop) palette.elevatedTopFill else palette.topFill,
                leftFill = palette.leftFill,
                rightFill = palette.rightFill,
                strokeColor = if (isTop) palette.strokePrimary else palette.strokeMuted,
                strokeWidthPx = if (isTop) strokePx * 1.05f else strokePx * 0.9f,
                roundness = 0.09f
            )

            if (isTop) {
                val topZ = zFloat + 0.16f
                val qDot = cam.project(-0.82f, -0.35f, topZ)
                drawCircle(palette.accent, radius = 2.6.dp.toPx(), center = qDot)
                val q1A = cam.project(-0.52f, -0.35f, topZ)
                val q1B = cam.project(0.84f, -0.35f, topZ)
                val q2A = cam.project(-0.82f, 0.18f, topZ)
                val q2B = cam.project(0.45f, 0.18f, topZ)
                drawLine(palette.strokePrimary, q1A, q1B, strokeWidth = strokePx * 1.15f, cap = StrokeCap.Round)
                drawLine(palette.strokeMuted, q2A, q2B, strokeWidth = strokePx * 0.95f, cap = StrokeCap.Round)
            }
        }
    }
}

// =============================================================================
// FIGURE 3 — Meetings Archive Empty State: ArchiveTapeIsoFigure
// Touch-reactive compact Hairline isometric studio cassette reel & transcript stack.
// =============================================================================

@Composable
fun ArchiveTapeIsoFigure(
    modifier: Modifier = Modifier
) {
    val t = rememberHairlineIsoClock(isActive = true)
    val parallax = rememberHairlineTouchParallax()
    val palette = rememberHairlineIsoPalette()
    val smooth = RecruitTapeTokens.prefs.smoothAnimations

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(parallax.pointerModifier)
    ) {
        val unit = (size.minDimension / 6.2f).coerceAtLeast(9f)
        val ambientTiltX = if (smooth) sin(t * 0.7f) * 0.12f else 0f
        val ambientTiltY = if (smooth) cos(t * 0.55f) * 0.08f else 0f
        val cam = IsoCamera(
            origin = Offset(size.width * 0.50f, size.height * 0.56f),
            unit = unit,
            tiltX = parallax.smoothX * 0.65f + ambientTiltX,
            tiltY = parallax.smoothY * 0.48f + ambientTiltY
        )
        val strokePx = 1.25.dp.toPx()

        // Floor matrix
        drawIsoFloorGrid(
            cam = cam,
            xRange = -2..2,
            yRange = -2..2,
            z = -0.85f,
            step = 1.0f,
            dotColor = palette.gridDot,
            dotRadiusPx = 0.9.dp.toPx()
        )

        // Back transcript card rising softly behind the studio tape body
        val cardFloat = if (smooth) sin(t * 1.3f) * 0.08f else 0f
        drawIsoSlab(
            cam = cam,
            x0 = -1.15f, y0 = -1.65f, z0 = -0.15f + cardFloat + parallax.touchIntensity * 0.14f,
            dx = 2.15f, dy = 1.25f, dz = 0.14f,
            topFill = palette.topFill,
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokeMuted,
            strokeWidthPx = strokePx * 0.95f
        )

        // Main Isometric Studio Tape Deck Body
        val deckFloat = if (smooth) sin(t * 1.3f + 1.1f) * 0.06f else 0f
        drawIsoSlab(
            cam = cam,
            x0 = -1.68f, y0 = -0.78f, z0 = -0.58f + deckFloat,
            dx = 3.36f, dy = 1.92f, dz = 0.54f,
            topFill = palette.elevatedTopFill,
            leftFill = palette.leftFill,
            rightFill = palette.rightFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx * 1.05f,
            roundness = 0.08f
        )

        // Dual gently rotating studio tape reels resting cleanly on the deck top
        val reelTopZ = -0.03f + deckFloat
        val spinAngle = if (smooth) t * 0.95f else 0.4f
        drawIsoDisc(
            cam = cam,
            cx = -0.72f, cy = 0.16f, z = reelTopZ,
            radius = 0.56f,
            fillColor = palette.topFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx,
            spokeAngleRad = spinAngle,
            spokeColor = palette.strokeMuted
        )
        drawIsoDisc(
            cam = cam,
            cx = 0.72f, cy = 0.16f, z = reelTopZ,
            radius = 0.56f,
            fillColor = palette.topFill,
            strokeColor = palette.strokePrimary,
            strokeWidthPx = strokePx,
            spokeAngleRad = spinAngle + 0.6f,
            spokeColor = palette.strokeMuted
        )

        // Tape bridge connecting the two reels + single restrained accent record LED
        val tapeA = cam.project(-0.55f, 0.74f, reelTopZ)
        val tapeB = cam.project(0.55f, 0.74f, reelTopZ)
        drawLine(palette.strokePrimary, tapeA, tapeB, strokeWidth = strokePx, cap = StrokeCap.Round)

        val ledPos = cam.project(1.24f, -0.42f, reelTopZ)
        drawCircle(palette.accent.copy(alpha = 0.24f), radius = 5.5.dp.toPx(), center = ledPos)
        drawCircle(palette.accent, radius = 2.3.dp.toPx(), center = ledPos)
    }
}
