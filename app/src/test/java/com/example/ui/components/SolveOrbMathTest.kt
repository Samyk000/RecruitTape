package com.example.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class SolveOrbMathTest {

    @Test
    fun fibonacciSphereDirectionsAreUnitLength() {
        val out = FloatArray(36 * 3)
        for (i in 0 until 36) {
            fibDirection(i, 36, out, i * 3)
            val x = out[i * 3]
            val y = out[i * 3 + 1]
            val z = out[i * 3 + 2]
            val len = sqrt(x * x + y * y + z * z)
            assertTrue("Expected unit vector for node $i, got $len", abs(len - 1f) < 0.0005f)
        }
    }

    @Test
    fun criticallyDampedSpringConvergesSmoothlyWithoutOvershoot() {
        val spring = CriticallyDampedSpring(0f)
        repeat(60) {
            spring.step(target = 1f, dt = 1f / 60f, omega = 12f)
            assertTrue("Spring value must stay in [0, 1.02], got ${spring.value}", spring.value in 0f..1.02f)
        }
        assertTrue("Expected spring to settle near 1f, got ${spring.value}", spring.value > 0.98f)
    }

    @Test
    fun webConstellationBufferProducesFiniteEdgesAndDepthSortedMarks() {
        val buffer = WebSolveOrbBuffer(nodeCount = 36, signalCount = 5)

        buffer.computeFrame(
            widthPx = 336f,
            heightPx = 336f,
            density = 3f,
            clockSec = 3.25f,
            voiceAmp = 0.62f,
            voiceBlend = 1f,
            isRecording = true
        )

        assertTrue("Expected edges between constellation nodes, got ${buffer.edgeCount}", buffer.edgeCount > 15)
        assertTrue("Expected 36 nodes + up to 5 signals, got ${buffer.markCount}", buffer.markCount in 36..41)

        for (ei in 0 until buffer.edgeCount) {
            assertTrue(buffer.edgeX1[ei].isFinite())
            assertTrue(buffer.edgeY1[ei].isFinite())
            assertTrue(buffer.edgeX2[ei].isFinite())
            assertTrue(buffer.edgeY2[ei].isFinite())
            assertTrue(buffer.edgeAlpha[ei] >= 0.02f)
        }

        for (drawIdx in 0 until buffer.markCount) {
            val idx = buffer.markOrder[drawIdx]
            assertTrue(buffer.markX[idx].isFinite())
            assertTrue(buffer.markY[idx].isFinite())
            assertTrue(buffer.markR[idx] > 0f)
            if (drawIdx > 0) {
                val prevIdx = buffer.markOrder[drawIdx - 1]
                assertTrue(
                    "Marks must be sorted far-to-near (z ascending)",
                    buffer.markZ[prevIdx] <= buffer.markZ[idx] + 0.0001f
                )
            }
        }
    }
}
