package com.nendo.argosy.ui.theme

import com.nendo.argosy.data.preferences.UiScaleStep
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasScaleTest {

    private val tolerance = 0.0005f

    private fun dpiOf(widthPx: Int, heightPx: Int, diagonalInches: Float): Float =
        sqrt((widthPx * widthPx + heightPx * heightPx).toFloat()) / diagonalInches

    private fun floorAt(dpi: Float): Float = 1.2f / 25.4f * dpi / 12f

    private fun scale(
        widthPx: Int,
        heightPx: Int,
        ydpi: Float,
        step: UiScaleStep = UiScaleStep.DEFAULT,
        densityDpi: Int = ydpi.toInt()
    ): Float = canvasPxPerUnit(widthPx, heightPx, ydpi, densityDpi, step)

    @Test
    fun `a six inch 1080p screen gets the plain canvas scale at Default`() {
        val dpi = dpiOf(1920, 1080, 6f)

        assertTrue(floorAt(dpi) < 1.5f)
        assertEquals(1.5f, scale(1920, 1080, dpi), tolerance)
    }

    @Test
    fun `a 4 by 3 screen of the same height gets the same scale`() {
        assertEquals(scale(1920, 1080, 300f), scale(1440, 1080, 300f), tolerance)
    }

    @Test
    fun `a small dense screen is held up at the physical floor`() {
        val dpi = dpiOf(1240, 1080, 3.92f)

        assertTrue(floorAt(dpi) > 1.5f)
        assertEquals(floorAt(dpi), scale(1240, 1080, dpi), tolerance)
    }

    @Test
    fun `Compact is 90 percent of Default where the floor allows it`() {
        assertEquals(1.35f, scale(1920, 1080, 200f, UiScaleStep.COMPACT), tolerance)
    }

    @Test
    fun `Compact stops at the floor`() {
        val dpi = dpiOf(1920, 1080, 6f)

        assertTrue(floorAt(dpi) > 1.35f)
        assertEquals(floorAt(dpi), scale(1920, 1080, dpi, UiScaleStep.COMPACT), tolerance)
    }

    @Test
    fun `Compact does nothing where Default already sits on the floor`() {
        val dpi = dpiOf(1240, 1080, 3.92f)

        assertEquals(
            scale(1240, 1080, dpi, UiScaleStep.DEFAULT),
            scale(1240, 1080, dpi, UiScaleStep.COMPACT),
            tolerance
        )
    }

    @Test
    fun `Large is 140 percent of Default`() {
        val dpi = dpiOf(1920, 1080, 6f)

        assertEquals(2.1f, scale(1920, 1080, dpi, UiScaleStep.LARGE), tolerance)
    }

    @Test
    fun `Large is 140 percent of Default on the floor too`() {
        val dpi = dpiOf(1240, 1080, 3.92f)

        assertEquals(
            scale(1240, 1080, dpi, UiScaleStep.DEFAULT) * 1.4f,
            scale(1240, 1080, dpi, UiScaleStep.LARGE),
            tolerance
        )
    }

    @Test
    fun `Extra Large is 160 percent of Default, on the floor or off it`() {
        val sixInch = dpiOf(1920, 1080, 6f)
        val pocket = dpiOf(1240, 1080, 3.92f)

        assertEquals(2.4f, scale(1920, 1080, sixInch, UiScaleStep.EXTRA_LARGE), tolerance)
        assertEquals(
            scale(1240, 1080, pocket, UiScaleStep.DEFAULT) * 1.6f,
            scale(1240, 1080, pocket, UiScaleStep.EXTRA_LARGE),
            tolerance
        )
    }

    @Test
    fun `Default is never a short screen on a handheld, and Extra Large always is`() {
        listOf(
            Triple(1920, 1080, 6f),
            Triple(1280, 720, 5f),
            Triple(1280, 960, 4.5f),
            Triple(960, 720, 3.5f),
            Triple(640, 480, 3.5f),
            Triple(720, 720, 3.45f)
        ).forEach { (width, height, inches) ->
            val dpi = dpiOf(width, height, inches)
            val units = { step: UiScaleStep -> (height / scale(width, height, dpi, step)).toInt() }

            assertFalse("$width x $height at Default", isShortHeight(units(UiScaleStep.DEFAULT)))
            assertTrue("$width x $height at Extra Large", isShortHeight(units(UiScaleStep.EXTRA_LARGE)))
        }
    }

    @Test
    fun `portrait scales by the shorter side`() {
        assertEquals(1.5f, scale(1080, 2400, 300f), tolerance)
        assertEquals(scale(2400, 1080, 300f), scale(1080, 2400, 300f), tolerance)
    }

    @Test
    fun `a ydpi that is zero, not a number or far from the density falls back to densityDpi`() {
        val expected = floorAt(320f)

        assertTrue(expected > 480f / 720f)
        listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, 2000f, 40f).forEach { ydpi ->
            assertEquals("ydpi $ydpi", expected, scale(640, 480, ydpi, densityDpi = 320), tolerance)
        }
    }

    @Test
    fun `a ydpi near the density is used as read`() {
        assertEquals(floorAt(300f), scale(640, 480, 300f, densityDpi = 320), tolerance)
    }

    @Test
    fun `a configuration length that spans the window is restated from the exact pixels`() {
        assertEquals(720, canvasUnitsFor(configDp = 411, configDensity = 2.625f, windowPx = 1080, pxPerUnit = 1.5f))
    }

    @Test
    fun `a configuration length shorter than the window keeps its own extent`() {
        assertEquals(667, canvasUnitsFor(configDp = 500, configDensity = 2f, windowPx = 1080, pxPerUnit = 1.5f))
    }
}
