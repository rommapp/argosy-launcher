package com.nendo.argosy.ui.screens.common

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.hardware.AmbientLedContext
import com.nendo.argosy.hardware.AmbientLedManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FocusLedColorsTest {

    private val red = Color.Red to Color(0xFF800000)
    private val blue = Color.Blue to Color(0xFF000080)
    private val leds = mockk<AmbientLedManager>(relaxed = true) {
        every { coverArtEnabled } returns true
        every { isDeviceAwake } returns true
    }
    private val gradients = mockk<GradientExtractionDelegate> { coEvery { loadGradient(any()) } returns null }
    private val focusLeds = FocusLedColors(leds, gradients)

    @Test
    fun `a focused game lights the LEDs with its cover colours`() = runTest {
        focusLeds.show(1L, red)

        verifyOrder {
            leds.setContext(AmbientLedContext.GAME_HOVER)
            leds.setHoverColors(red.first, red.second)
        }
    }

    @Test
    fun `colours the screen has not extracted yet come from the stored gradients`() = runTest {
        coEvery { gradients.loadGradient(2L) } returns blue

        focusLeds.show(2L, null)

        verify { leds.setHoverColors(blue.first, blue.second) }
    }

    @Test
    fun `no focused game hands the LEDs back to the launcher colours`() = runTest {
        focusLeds.show(null, null)

        verify { leds.clearHoverColors() }
        verify { leds.setContext(AmbientLedContext.ARGOSY_UI) }
    }

    @Test
    fun `a focus reported while the device sleeps leaves the LEDs to the game`() = runTest {
        every { leds.isDeviceAwake } returns false

        focusLeds.show(1L, red)
        focusLeds.show(null, null)

        verify(exactly = 0) { leds.setContext(any()) }
        verify(exactly = 0) { leds.setHoverColors(any(), any()) }
        verify(exactly = 0) { leds.clearHoverColors() }
    }

    @Test
    fun `cover-art LEDs off leaves the hover colours alone`() = runTest {
        every { leds.coverArtEnabled } returns false

        focusLeds.show(1L, red)

        verify(exactly = 0) { leds.setHoverColors(any(), any()) }
    }

    @Test
    fun `following a screen relights the LEDs each time its focus moves`() = runTest(UnconfinedTestDispatcher()) {
        val focus = MutableStateFlow<Pair<Long, Pair<Color, Color>?>?>(1L to red)
        val job = launch { focusLeds.follow(focus) }

        focus.value = 2L to blue

        verifyOrder {
            leds.setHoverColors(red.first, red.second)
            leds.setHoverColors(blue.first, blue.second)
        }
        job.cancel()
    }
}
