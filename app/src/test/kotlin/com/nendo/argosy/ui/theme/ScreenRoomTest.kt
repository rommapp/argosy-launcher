package com.nendo.argosy.ui.theme

import com.nendo.argosy.data.preferences.UiScaleStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenRoomTest {

    @Test
    fun `every home layout is offered from a small square screen at Default up`() {
        assertTrue(fitsEveryHomeLayout(620, 620))
        assertTrue(fitsEveryHomeLayout(711, 533))
        assertTrue(fitsEveryHomeLayout(800, 450))
        assertTrue(fitsEveryHomeLayout(720, 1600))
    }

    @Test
    fun `a screen too narrow or too short offers the grids alone`() {
        assertFalse(fitsEveryHomeLayout(387, 387))
        assertFalse(fitsEveryHomeLayout(443, 443))
        assertFalse(fitsEveryHomeLayout(508, 381))
        assertFalse(fitsEveryHomeLayout(571, 429))
        assertFalse(fitsEveryHomeLayout(692, 389))
        assertFalse(fitsEveryHomeLayout(450, 1000))
    }

    @Test
    fun `a short screen needs the width a long title takes`() {
        assertFalse(fitsEveryHomeLayout(612, 442))
        assertFalse(fitsEveryHomeLayout(653, 490))
        assertFalse(fitsEveryHomeLayout(675, 450))
        assertFalse(fitsEveryHomeLayout(720, 450))
        assertFalse(fitsEveryHomeLayout(762, 442))
        assertFalse(fitsEveryHomeLayout(791, 444))
    }

    @Test
    fun `the smallest screens stop at Large`() {
        assertEquals(UiScaleStep.LARGE, largestUiScaleStep(720, 720, 295f, 240))
        assertEquals(UiScaleStep.LARGE, largestUiScaleStep(640, 480, 229f, 229))
        assertEquals(UiScaleStep.LARGE, largestUiScaleStep(480, 640, 229f, 229))
        assertEquals(UiScaleStep.LARGE, largestUiScaleStep(960, 720, 343f, 343))
    }

    @Test
    fun `a small screen that is wide enough keeps Extra Large`() {
        assertEquals(UiScaleStep.EXTRA_LARGE, largestUiScaleStep(1280, 720, 294f, 294))
        assertEquals(UiScaleStep.EXTRA_LARGE, largestUiScaleStep(1280, 960, 356f, 356))
        assertEquals(UiScaleStep.EXTRA_LARGE, largestUiScaleStep(1240, 1080, 419f, 419))
    }

    @Test
    fun `an ordinary handheld keeps every scale step`() {
        assertEquals(UiScaleStep.EXTRA_LARGE, largestUiScaleStep(1920, 1080, 367f, 367))
        assertEquals(UiScaleStep.EXTRA_LARGE, largestUiScaleStep(1080, 1920, 367f, 367))
    }

    @Test
    fun `a step past the largest draws at the largest`() {
        val largest = largestUiScaleStep(640, 480, 229f, 229)

        assertEquals(UiScaleStep.LARGE, largest)
        assertEquals(
            canvasPxPerUnit(640, 480, 229f, 229, UiScaleStep.LARGE),
            canvasPxPerUnit(640, 480, 229f, 229, UiScaleStep.EXTRA_LARGE),
            0f
        )
    }

    @Test
    fun `Default is offered however small the screen is`() {
        assertEquals(UiScaleStep.DEFAULT, largestUiScaleStep(320, 240, 300f, 300))
    }
}
