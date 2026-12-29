package com.nendo.argosy.ui.screens.home.carousel

import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselArtSettleTest {

    private val tokens = ComponentDefaults.HomeCarousel

    @Test
    fun `settled art is unzoomed and still wherever its drift was`() {
        DRIFTS.forEach { drift ->
            assertEquals(1f, carouselArtScale(drift, settle = 1f), EPSILON)
            assertEquals(0f, carouselArtShift(drift, settle = 1f), EPSILON)
        }
    }

    @Test
    fun `resting art keeps its drift`() {
        val overscan = 1f + tokens.artOverscanRatio * 2f
        assertEquals(overscan * tokens.artDriftScaleFrom, carouselArtScale(0f, settle = 0f), EPSILON)
        assertEquals(overscan * tokens.artDriftScaleTo, carouselArtScale(1f, settle = 0f), EPSILON)
        assertEquals(-1f, carouselArtShift(1f, settle = 0f), EPSILON)
    }

    @Test
    fun `settling art never leaves an edge of the screen bare`() {
        DRIFTS.forEach { drift ->
            (0..STEPS).map { it / STEPS.toFloat() }.forEach { settle ->
                val spare = (carouselArtScale(drift, settle) - 1f) / 2f
                val shift = -carouselArtShift(drift, settle)
                val label = "drift $drift settle $settle"
                assertTrue(label, spare * SMALL_WIDTH_DP + EPSILON >= shift * tokens.artDriftXDp)
                assertTrue(label, spare * SMALL_HEIGHT_DP + EPSILON >= shift * tokens.artDriftYDp)
            }
        }
    }

    @Test
    fun `the player's look eases to the plain picture`() {
        val look = CarouselArtLook(blur = 20.dp, saturation = 0f, opacity = 0.4f)

        assertEquals(look, look.settled(0f))
        assertEquals(CarouselArtLook.PLAIN, look.settled(1f))
        assertEquals(10f, look.settled(0.5f).blur.value, EPSILON)
    }

    private companion object {
        const val EPSILON = 0.001f
        const val STEPS = 20
        const val SMALL_WIDTH_DP = 480f
        const val SMALL_HEIGHT_DP = 360f
        val DRIFTS = listOf(0f, 0.5f, 1f)
    }
}
