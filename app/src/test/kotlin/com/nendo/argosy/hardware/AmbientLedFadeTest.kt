package com.nendo.argosy.hardware

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import io.mockk.every
import com.nendo.argosy.libretro.slot.GameSlots
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientLedFadeTest {

    private fun shade(color: Color) = SideColors(color, color, color)

    @Test
    fun `nothing is written before the app has chosen a color`() {
        val preferences = mockk<DisplayPreferencesRepository> {
            every { preferences } returns MutableStateFlow(
                DisplayPreferences(ambientLedEnabled = true, ambientLedAudioBrightness = false)
            )
        }
        val leds = mockk<LEDController>(relaxed = true) { every { isAvailable } returns true }
        val manager = AmbientLedManager(mockk(relaxed = true), leds, preferences)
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
            val manager = AmbientLedManager(mockk(relaxed = true), leds, preferences)
            Thread.sleep(200)
            manager.setUiColor(Color.Red)
            Thread.sleep(200)
            verify(exactly = 0) { leds.setColor(any(), any()) }
        } finally {
            unmockkObject(GameSlots)
        }
    }

    @Test
    fun `a color that arrives during a fade is faded to at once`() {
        val preferences = mockk<DisplayPreferencesRepository> {
            every { preferences } returns MutableStateFlow(DisplayPreferences(ambientLedTransitionMs = 2_000))
        }
        val manager = AmbientLedManager(mockk(relaxed = true), mockk(relaxed = true), preferences)
        Thread.sleep(200)

        manager.setInGameColors(shade(Color.Black), shade(Color.Black))
        manager.setInGameColors(shade(Color.Red), shade(Color.Red))
        Thread.sleep(200)
        manager.setInGameColors(shade(Color.Blue), shade(Color.Blue))
        Thread.sleep(600)

        assertTrue(manager.state.value.leftSideColors!!.mid.blue > 0.05f)
    }
}
