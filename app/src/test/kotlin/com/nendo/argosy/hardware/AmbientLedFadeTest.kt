package com.nendo.argosy.hardware

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import io.mockk.every
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.util.ScreenInteractivity
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test

class AmbientLedFadeTest {

    private val screenOn = MutableStateFlow(true)
    private val screen = mockk<ScreenInteractivity> {
        every { screenOn } returns this@AmbientLedFadeTest.screenOn
        every { isAwake } answers { this@AmbientLedFadeTest.screenOn.value }
    }

    private fun shade(color: Color) = SideColors(color, color, color)

    @Test
    fun `waking the device writes the current color again`() {
        val preferences = mockk<DisplayPreferencesRepository> {
            every { preferences } returns MutableStateFlow(
                DisplayPreferences(ambientLedEnabled = true, ambientLedAudioBrightness = false)
            )
        }
        val leds = mockk<LEDController>(relaxed = true) { every { isAvailable } returns true }
        val manager = AmbientLedManager(mockk(relaxed = true), leds, preferences, screen)
        Thread.sleep(300)
        manager.setUiColor(Color.Red)
        verify(timeout = 1_000, exactly = 1) { leds.setColor(Color.Red, Color.Red) }

        screenOn.value = false
        Thread.sleep(200)
        verify(exactly = 1) { leds.setColor(Color.Red, Color.Red) }

        screenOn.value = true
        verify(timeout = 1_000, exactly = 2) { leds.setColor(Color.Red, Color.Red) }
    }

    @Test
    fun `nothing is written before the app has chosen a color`() {
        val preferences = mockk<DisplayPreferencesRepository> {
            every { preferences } returns MutableStateFlow(
                DisplayPreferences(ambientLedEnabled = true, ambientLedAudioBrightness = false)
            )
        }
        val leds = mockk<LEDController>(relaxed = true) { every { isAvailable } returns true }
        val manager = AmbientLedManager(mockk(relaxed = true), leds, preferences, screen)
        Thread.sleep(300)
        verify(exactly = 0) { leds.setColor(any(), any()) }

        manager.setUiColor(Color.Red)
        verify(timeout = 1_000) { leds.setColor(Color.Red, Color.Red) }
    }

    @Test
    fun `a game's own process leaves the colors to the app`() {
        mockkObject(GameSlots)
        try {
            every { GameSlots.isSlotProcess } returns true
            val preferences = mockk<DisplayPreferencesRepository> {
                every { preferences } returns MutableStateFlow(DisplayPreferences(ambientLedEnabled = true))
            }
            val leds = mockk<LEDController>(relaxed = true) { every { isAvailable } returns true }
            val manager = AmbientLedManager(mockk(relaxed = true), leds, preferences, screen)
            Thread.sleep(200)
            manager.setUiColor(Color.Red)
            Thread.sleep(200)
            verify(exactly = 0) { leds.setColor(any(), any()) }
        } finally {
            unmockkObject(GameSlots)
        }
    }

    @Test
    fun `a color that arrives during a fade is faded to at once`() = runBlocking {
        val applied = CompletableDeferred<Unit>()
        val preferences = mockk<DisplayPreferencesRepository> {
            every { preferences } returns flow {
                emit(DisplayPreferences(ambientLedTransitionMs = FADE_MS))
                applied.complete(Unit)
            }
        }
        val manager = AmbientLedManager(mockk(relaxed = true), mockk(relaxed = true), preferences, screen)
        withTimeout(FADE_MS / 2L) { applied.await() }

        manager.setInGameColors(shade(Color.Black), shade(Color.Black))
        manager.setInGameColors(shade(Color.Red), shade(Color.Red))
        manager.awaitLeftColor { it.red > 0.02f }
        manager.setInGameColors(shade(Color.Blue), shade(Color.Blue))

        manager.awaitLeftColor { it.blue > 0.05f }
    }

    private suspend fun AmbientLedManager.awaitLeftColor(isReached: (Color) -> Boolean) {
        withTimeout(FADE_MS / 2L) { state.first { led -> led.leftSideColors?.mid?.let(isReached) == true } }
    }

    private companion object {
        const val FADE_MS = 6_000
    }
}
