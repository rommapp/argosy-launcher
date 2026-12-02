package com.nendo.argosy.ui.components

import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassSamplingTest {

    @Test
    fun theSampleIsAQuarterPerSideAtTheTokenDownscale() {
        assertEquals(4f, ComponentDefaults.SurfaceMaterial.glassSampleDownscale)
        assertEquals(IntSize(480, 270), glassSampleSize(1920f, 1080f, 4f))
        assertEquals(IntSize(270, 160), glassSampleSize(1080f, 640f, 4f))
    }

    @Test
    fun theSampleRoundsUpAndNeverCollapses() {
        assertEquals(IntSize(251, 1), glassSampleSize(1001f, 1f, 4f))
        assertEquals(IntSize(1, 1), glassSampleSize(0.5f, 0.5f, 4f))
    }

    @Test
    fun aDownscaleBelowOneSamplesAtFullSize() {
        assertEquals(IntSize(800, 600), glassSampleSize(800f, 600f, 0f))
        assertEquals(24f, glassSampleRadius(24f, 0.5f))
    }

    @Test
    fun theBlurRadiusShrinksWithTheSample() {
        assertEquals(6f, glassSampleRadius(24f, 4f))
        assertEquals(12f, glassSampleRadius(24f, 2f))
    }

    @Test
    fun thirtyHertzAdmitsOneFrameInEveryThirtyThreeMillis() {
        val interval = glassFrameIntervalMs(ComponentDefaults.SurfaceMaterial.glassMaxBlurHz)
        assertEquals(33L, interval)
        assertFalse(admitsGlassFrame(lastShownMs = 1000L, nowMs = 1016L, intervalMs = interval))
        assertTrue(admitsGlassFrame(lastShownMs = 1000L, nowMs = 1033L, intervalMs = interval))
        assertTrue(admitsGlassFrame(lastShownMs = 1000L, nowMs = 1050L, intervalMs = interval))
    }

    @Test
    fun aSixtyHertzSourceIsHalvedByTheThrottle() {
        val interval = glassFrameIntervalMs(ComponentDefaults.SurfaceMaterial.glassMaxBlurHz)
        var shown = 0L
        var admitted = 0
        (1..60).forEach { frame ->
            val now = frame * 1000L / 60
            if (admitsGlassFrame(shown, now, interval)) {
                shown = now
                admitted++
            }
        }
        assertTrue("admitted $admitted", admitted in 28..31)
    }

    @Test
    fun noThrottleAdmitsEveryFrame() {
        assertEquals(0L, glassFrameIntervalMs(0))
        assertTrue(admitsGlassFrame(lastShownMs = 1000L, nowMs = 1000L, intervalMs = 0L))
        assertTrue(admitsGlassFrame(lastShownMs = 1000L, nowMs = 1001L, intervalMs = 0L))
    }
}
