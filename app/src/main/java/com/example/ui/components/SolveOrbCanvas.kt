package com.example.ui.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.audio.LiveAudioLevel
import com.example.ui.theme.RecruitTapeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal fun orbHash(a: Int, b: Float): Float {
    val raw = sin(a * 12.9898 + b * 78.233) * 43758.5453
    return (raw - floor(raw)).toFloat()
}

/**
 * Fast trig-free integer lattice hash in [0, 1) so 120Hz value noise runs with zero lag.
 */
internal fun fastLatticeHash(xi: Int, yi: Int): Float {
    var h = xi * 374761393 + yi * 668265263 + 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x00FFFFFF) / 16777216f
}

internal fun orbFrac(x: Float): Float = x - floor(x)

internal fun orbValueNoise(x: Float, y: Float): Float {
    val xi = floor(x).toInt()
    val yi = floor(y).toInt()
    var fx = x - xi
    var fy = y - yi
    // Quintic C2-continuous interpolation eliminates grid inflection bumps
    fx = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f)
    fy = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
    val a = fastLatticeHash(xi, yi)
    val b = fastLatticeHash(xi + 1, yi)
    val c = fastLatticeHash(xi, yi + 1)
    val d = fastLatticeHash(xi + 1, yi + 1)
    return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy
}

/**
 * Critically-damped second-order spring step (C1 velocity continuity) so 20Hz mic samples
 * translate into silky 60-120Hz motion without jagged slope changes.
 */
internal class CriticallyDampedSpring(initial: Float = 0f) {
    var value: Float = initial
    private var velocity: Float = 0f

    fun step(target: Float, dt: Float, omega: Float) {
        val f = 1f + 2f * dt * omega
        val oo = omega * omega
        val hoo = dt * oo
        val hhoo = dt * hoo
        val detInv = 1f / (f + hhoo)
        val detX = f * value + dt * velocity + hhoo * target
        val detV = velocity + hoo * (target - value)
        value = detX * detInv
        velocity = detV * detInv
    }

    fun reset(v: Float) {
        value = v
        velocity = 0f
    }
}

/**
 * Deterministic direction on a unit sphere via the Fibonacci golden-angle lattice.
 */
internal fun fibDirection(i: Int, n: Int, out: FloatArray, offset: Int) {
    val golden = PI.toFloat() * (3f - sqrt(5f))
    val y = 1f - (2f * (i + 0.5f)) / n
    val rad = sqrt(max(0f, 1f - y * y))
    val angle = i * golden
    out[offset] = rad * cos(angle)
    out[offset + 1] = y
    out[offset + 2] = rad * sin(angle)
}

/**
 * Zero-allocation frame buffer for the subtle 3D Web Constellation Solve Orb
 * (`connecting` / "Solving..." preset in ThinkingOrbsKit `web.ts`).
 */
internal class WebSolveOrbBuffer(
    val nodeCount: Int = 36,
    val signalCount: Int = 5
) {
    private val maxEdges = (nodeCount * (nodeCount - 1)) / 2
    private val maxMarks = nodeCount + signalCount

    private val baseFib = FloatArray(nodeCount * 3).also { arr ->
        for (i in 0 until nodeCount) fibDirection(i, nodeCount, arr, i * 3)
    }
    private val nodes3d = FloatArray(nodeCount * 3)
    private val projNodeX = FloatArray(nodeCount)
    private val projNodeY = FloatArray(nodeCount)
    private val projNodeZ = FloatArray(nodeCount)

    val edgeX1 = FloatArray(maxEdges)
    val edgeY1 = FloatArray(maxEdges)
    val edgeX2 = FloatArray(maxEdges)
    val edgeY2 = FloatArray(maxEdges)
    val edgeAlpha = FloatArray(maxEdges)
    val edgeDepth = FloatArray(maxEdges)
    var edgeWidthPx: Float = 1f
    var edgeCount: Int = 0

    val markX = FloatArray(maxMarks)
    val markY = FloatArray(maxMarks)
    val markZ = FloatArray(maxMarks)
    val markR = FloatArray(maxMarks)
    val markAlpha = FloatArray(maxMarks)
    val markDepth = FloatArray(maxMarks)
    val markIsSignal = BooleanArray(maxMarks)
    val markOrder = IntArray(maxMarks)
    var markCount: Int = 0

    fun computeFrame(
        widthPx: Float,
        heightPx: Float,
        density: Float,
        clockSec: Float,
        voiceAmp: Float,
        voiceBlend: Float,
        isRecording: Boolean
    ) {
        val minDim = min(widthPx, heightPx)
        val cx = widthPx * 0.5f
        val cy = heightPx * 0.5f

        // Smooth voice-reactive expansion: calm when silent, silky breathing swell when speaking
        val breatheScale = if (isRecording) {
            1f + 0.095f * voiceAmp + 0.008f * sin(clockSec * 1.4f)
        } else {
            1f + 0.006f * sin(clockSec * 0.9f)
        }
        val radius = (minDim * 0.415f) * breatheScale
        val sizeRatio = max(0.5f, (minDim / density) / 112f)
        val rsDp = sizeRatio.pow(0.6f) * density

        val yaw = clockSec * 0.085f
        val tilt = 0.30f + 0.025f * sin(clockSec * 0.35f)
        val sy = sin(yaw)
        val cyw = cos(yaw)
        val st = sin(tilt)
        val ct = cos(tilt)

        // 1. Subtle C2-smooth node drift over the Fibonacci lattice (graceful, never chaotic)
        val driftScale = 0.135f + if (isRecording) voiceAmp * 0.045f else 0f
        val noiseTimeX = clockSec * 0.14f
        val noiseTimeY = clockSec * 0.12f
        val noiseTimeZ = clockSec * 0.16f

        for (i in 0 until nodeCount) {
            val baseOff = i * 3
            val nx = baseFib[baseOff] + driftScale * (orbValueNoise(i * 0.31f + 9f, noiseTimeX) - 0.5f) * 2f
            val ny = baseFib[baseOff + 1] + driftScale * (orbValueNoise(i * 0.53f + 27f, noiseTimeY) - 0.5f) * 2f
            val nz = baseFib[baseOff + 2] + driftScale * (orbValueNoise(i * 0.77f + 55f, noiseTimeZ) - 0.5f) * 2f
            val invLen = 1f / max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
            val ux = nx * invLen
            val uy = ny * invLen
            val uz = nz * invLen
            nodes3d[baseOff] = ux
            nodes3d[baseOff + 1] = uy
            nodes3d[baseOff + 2] = uz

            val x1 = ux * cyw + uz * sy
            val z1 = -ux * sy + uz * cyw
            val y1 = uy * ct - z1 * st
            val z2 = uy * st + z1 * ct
            projNodeX[i] = cx + x1 * radius
            projNodeY[i] = cy - y1 * radius
            projNodeZ[i] = z2
        }

        // 2. Subtle hairline proximity links between neighboring nodes
        val thr = 0.76f
        val thrSq = thr * thr
        edgeWidthPx = max(0.75f * density, 0.85f * rsDp)
        var eIdx = 0
        for (i in 0 until nodeCount) {
            val iOff = i * 3
            val ix = nodes3d[iOff]
            val iy = nodes3d[iOff + 1]
            val iz = nodes3d[iOff + 2]
            for (j in (i + 1) until nodeCount) {
                val jOff = j * 3
                val dx = ix - nodes3d[jOff]
                val dy = iy - nodes3d[jOff + 1]
                val dz = iz - nodes3d[jOff + 2]
                val distSq = dx * dx + dy * dy + dz * dz
                if (distSq >= thrSq) continue
                val dist = sqrt(distSq)
                val dAvg = ((projNodeZ[i] + projNodeZ[j]) * 0.5f + 1f) * 0.5f
                val alpha = (1f - dist / thr) * (0.18f + 0.44f * dAvg.coerceIn(0f, 1f))
                if (alpha < 0.02f) continue

                edgeX1[eIdx] = projNodeX[i]
                edgeY1[eIdx] = projNodeY[i]
                edgeX2[eIdx] = projNodeX[j]
                edgeY2[eIdx] = projNodeY[j]
                edgeAlpha[eIdx] = alpha
                edgeDepth[eIdx] = dAvg.coerceIn(0f, 1f)
                eIdx++
            }
        }
        edgeCount = eIdx

        // 3. Smoothly pulsing constellation nodes responsive to live voice
        val nodeR = 1.40f
        val nodeRDepth = 1.75f
        var mIdx = 0
        for (i in 0 until nodeCount) {
            val zr = projNodeZ[i]
            val dNorm = ((zr + 1f) * 0.5f).coerceIn(0f, 1f)
            val gentleShimmer = 1f + 0.10f * sin(clockSec * 1.1f + i * 2.7f)
            val voicePulse = if (isRecording) 1f + voiceAmp * (0.28f + 0.12f * dNorm) else gentleShimmer
            markX[mIdx] = projNodeX[i]
            markY[mIdx] = projNodeY[i]
            markZ[mIdx] = zr
            markR[mIdx] = max(0.85f * rsDp, (nodeR + nodeRDepth * dNorm) * voicePulse * rsDp)
            markAlpha[mIdx] = 0.40f + 0.58f * dNorm
            markDepth[mIdx] = dNorm
            markIsSignal[mIdx] = false
            markOrder[mIdx] = mIdx
            mIdx++
        }

        // 4. Signal packets traveling subtly along connected paths
        for (s in 0 until signalCount) {
            val phase = clockSec * 0.42f + s * 7.31f
            val seg = floor(phase).toInt()
            val a = min(nodeCount - 1, floor(orbHash(seg, s * 3.1f + 1.7f) * nodeCount).toInt())
            val b = min(nodeCount - 1, floor(orbHash(seg, s * 5.7f + 4.2f) * nodeCount).toInt())
            if (a == b) continue

            val f = orbFrac(phase)
            val edgeFade = sin(f * PI.toFloat()).pow(0.65f).coerceIn(0f, 1f)
            val aOff = a * 3
            val bOff = b * 3
            val sx = nodes3d[aOff] + (nodes3d[bOff] - nodes3d[aOff]) * f
            val sy3 = nodes3d[aOff + 1] + (nodes3d[bOff + 1] - nodes3d[aOff + 1]) * f
            val sz = nodes3d[aOff + 2] + (nodes3d[bOff + 2] - nodes3d[aOff + 2]) * f
            val invLen = 1f / max(1e-6f, sqrt(sx * sx + sy3 * sy3 + sz * sz))
            val ux = sx * invLen
            val uy = sy3 * invLen
            val uz = sz * invLen

            val x1 = ux * cyw + uz * sy
            val z1 = -ux * sy + uz * cyw
            val y1 = uy * ct - z1 * st
            val z2 = uy * st + z1 * ct
            val dNorm = ((z2 + 1f) * 0.5f).coerceIn(0f, 1f)
            val boost = 1f + (if (isRecording) voiceAmp * 0.34f + voiceBlend * 0.10f else 0f)

            markX[mIdx] = cx + x1 * radius
            markY[mIdx] = cy - y1 * radius
            markZ[mIdx] = z2
            markR[mIdx] = max(1.1f * rsDp, (nodeR * 1.40f + nodeRDepth * dNorm) * boost * rsDp)
            markAlpha[mIdx] = (0.45f + 0.55f * dNorm) * edgeFade
            markDepth[mIdx] = dNorm
            markIsSignal[mIdx] = true
            markOrder[mIdx] = mIdx
            mIdx++
        }
        markCount = mIdx

        // 5. Back-to-front depth sort on markOrder[] (zero allocations)
        for (i in 1 until markCount) {
            val keyIdx = markOrder[i]
            val keyZ = markZ[keyIdx]
            var j = i - 1
            while (j >= 0 && markZ[markOrder[j]] > keyZ) {
                markOrder[j + 1] = markOrder[j]
                j--
            }
            markOrder[j + 1] = keyIdx
        }
    }
}

/**
 * Native Jetpack Compose port of ThinkingOrbsKit's 2nd "Solving..." Constellation Web Orb (`web.ts`),
 * tuned for subtle idle motion, compact proportions, and silky critically-damped voice responsiveness.
 */
@Composable
fun VoiceReactiveSolveOrb(
    audioLevelProvider: () -> LiveAudioLevel,
    isRecording: Boolean,
    isPaused: Boolean,
    isSpeechDetected: Boolean,
    modifier: Modifier = Modifier,
    orbSize: Dp = 112.dp
) {
    val uiPrefs = RecruitTapeTokens.prefs
    val colors = RecruitTapeTokens.colors
    val smooth = uiPrefs.smoothAnimations
    val isDark = uiPrefs.isDarkTheme

    val primaryInk = MaterialTheme.colorScheme.onBackground
    val farInk = remember(isDark) {
        if (isDark) Color(0xFF47433E) else Color(0xFFA8A298)
    }
    val accentInk = colors.studioAccent
    val pausedInk = colors.modifiedInk
    val hairline = colors.hairline

    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    val currentRecording by rememberUpdatedState(isRecording)
    val currentPaused by rememberUpdatedState(isPaused)
    val currentSpeech by rememberUpdatedState(isSpeechDetected)
    val currentProvider by rememberUpdatedState(audioLevelProvider)

    val orbBuffer = remember { WebSolveOrbBuffer(nodeCount = 36, signalCount = 5) }
    val ringPath = remember { Path() }
    val ampSpring = remember { CriticallyDampedSpring(0f) }
    val speechSpring = remember { CriticallyDampedSpring(0f) }

    val clockSecState = remember { mutableFloatStateOf(2.4f) }
    val frameTick = remember { mutableLongStateOf(0L) }

    LaunchedEffect(smooth, isRecording, isPaused, lifecycleOwner) {
        if (!smooth) {
            ampSpring.reset(if (isRecording && isSpeechDetected) 0.35f else 0f)
            speechSpring.reset(if (isRecording && isSpeechDetected) 0.7f else 0f)
            frameTick.longValue = frameTick.longValue + 1L
            return@LaunchedEffect
        }

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            var lastDrawNanos = 0L
            var lastPowerCheck = 0L
            var isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos == 0L) {
                        lastNanos = frameNanos
                        lastDrawNanos = frameNanos
                        return@withFrameNanos
                    }

                    if (frameNanos - lastPowerCheck > 2_000_000_000L) {
                        lastPowerCheck = frameNanos
                        isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
                    }

                    if (isPowerSave && (frameNanos - lastDrawNanos) < 33_000_000L) {
                        return@withFrameNanos
                    }

                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastNanos = frameNanos
                    lastDrawNanos = frameNanos

                    // Perceptual compression lifts conversational speech smoothly without sudden jumps
                    val targetAmp = if (currentRecording) {
                        val raw = currentProvider().amplitude.coerceIn(0f, 1f).pow(0.75f)
                        if (currentSpeech) max(raw, 0.22f) else raw * 0.65f
                    } else {
                        0f
                    }
                    val targetSpeech = if (currentRecording && currentSpeech) 1f else 0f

                    val ampOmega = if (targetAmp > ampSpring.value) 14f else 6.5f
                    ampSpring.step(targetAmp, dt, ampOmega)
                    speechSpring.step(targetSpeech, dt, 7.5f)

                    // Subtle, continuous monotonic phase integration
                    val phaseSpeed = when {
                        currentPaused -> 0f
                        currentRecording -> 0.55f + ampSpring.value * 1.45f + speechSpring.value * 0.30f
                        else -> 0.38f
                    }
                    clockSecState.floatValue = clockSecState.floatValue + dt * phaseSpeed
                    frameTick.longValue = frameTick.longValue + 1L
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(orbSize)
            .testTag("record_solve_orb"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            frameTick.longValue

            val amp = ampSpring.value.coerceIn(0f, 1.2f)
            val speech = speechSpring.value.coerceIn(0f, 1f)
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val minDim = size.minDimension

            val ringRadius = minDim * (0.478f + if (isRecording) amp * 0.015f else 0f)
            val ringColor = when {
                isRecording && speech > 0.12f -> lerp(hairline.copy(alpha = 0.45f), accentInk.copy(alpha = 0.56f), speech * 0.85f)
                isPaused -> pausedInk.copy(alpha = 0.36f)
                else -> hairline.copy(alpha = 0.34f)
            }
            val ringStrokePx = (0.85f + if (isRecording) amp * 0.55f else 0f).dp.toPx()
            if (isRecording && smooth && amp >= 0.008f) {
                ringPath.reset()
                val ringSteps = 72
                val buzzAmpPx = 1.65f.dp.toPx() * amp.coerceIn(0f, 1.15f)
                val tRing = clockSecState.floatValue
                for (step in 0 until ringSteps) {
                    val theta = (step.toFloat() / ringSteps) * (2f * PI.toFloat())
                    val harmonic = 0.50f * sin(3f * theta + tRing * 5.2f) +
                        0.32f * cos(5f * theta - tRing * 7.8f) +
                        0.18f * sin(8f * theta + tRing * 11.4f)
                    val r = ringRadius + harmonic * buzzAmpPx
                    val px = cx + cos(theta) * r
                    val py = cy + sin(theta) * r
                    if (step == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
                }
                ringPath.close()
                drawPath(
                    path = ringPath,
                    color = ringColor,
                    style = Stroke(width = ringStrokePx)
                )
            } else {
                drawCircle(
                    color = ringColor,
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = ringStrokePx)
                )
            }

            orbBuffer.computeFrame(
                widthPx = size.width,
                heightPx = size.height,
                density = density,
                clockSec = clockSecState.floatValue,
                voiceAmp = amp,
                voiceBlend = speech,
                isRecording = isRecording
            )

            val activeTint = if (isPaused) pausedInk else accentInk

            for (ei in 0 until orbBuffer.edgeCount) {
                val d = orbBuffer.edgeDepth[ei]
                val baseEdgeColor = lerp(farInk, primaryInk, d * 0.82f)
                val edgeColor = if (isRecording && speech > 0.08f && d > 0.50f) {
                    lerp(baseEdgeColor, activeTint, (speech * 0.30f + amp * 0.25f).coerceIn(0f, 0.55f))
                } else {
                    baseEdgeColor
                }
                drawLine(
                    color = edgeColor.copy(alpha = orbBuffer.edgeAlpha[ei]),
                    start = Offset(orbBuffer.edgeX1[ei], orbBuffer.edgeY1[ei]),
                    end = Offset(orbBuffer.edgeX2[ei], orbBuffer.edgeY2[ei]),
                    strokeWidth = orbBuffer.edgeWidthPx,
                    cap = StrokeCap.Round
                )
            }

            for (drawPos in 0 until orbBuffer.markCount) {
                val i = orbBuffer.markOrder[drawPos]
                val d = orbBuffer.markDepth[i]
                val alpha = orbBuffer.markAlpha[i].coerceIn(0.02f, 1f)
                val cxDot = orbBuffer.markX[i]
                val cyDot = orbBuffer.markY[i]
                val rDot = orbBuffer.markR[i]

                if (orbBuffer.markIsSignal[i]) {
                    val signalColor = when {
                        isRecording -> lerp(primaryInk, activeTint, (0.65f + amp * 0.35f).coerceIn(0f, 1f))
                        isPaused -> lerp(primaryInk, pausedInk, 0.6f)
                        else -> lerp(primaryInk, accentInk, 0.38f)
                    }
                    drawCircle(
                        color = signalColor.copy(alpha = alpha * if (isRecording) 0.22f else 0.12f),
                        radius = rDot * 1.90f,
                        center = Offset(cxDot, cyDot)
                    )
                    drawCircle(
                        color = signalColor.copy(alpha = alpha),
                        radius = rDot,
                        center = Offset(cxDot, cyDot)
                    )
                } else {
                    val baseInk = lerp(farInk, primaryInk, d)
                    val nodeColor = if (isRecording && (speech > 0.08f || amp > 0.12f) && d > 0.58f) {
                        lerp(baseInk, activeTint, (amp * 0.48f).coerceIn(0f, 0.48f))
                    } else {
                        baseInk
                    }
                    drawCircle(
                        color = nodeColor.copy(alpha = alpha),
                        radius = rDot,
                        center = Offset(cxDot, cyDot)
                    )
                }
            }
        }
    }
}
