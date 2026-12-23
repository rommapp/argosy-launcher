package com.nendo.argosy.ui.components

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.hardware.DeviceScreens
import com.nendo.argosy.hardware.deviceScreensOf
import com.nendo.argosy.util.AttachedScreen
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

private const val DEFAULT_PANEL = 0
private const val OTHER_PANEL = 4
private const val MONITOR = 2

class QuickBrightnessLabelTest {

    private val context = mockk<Context> {
        every { getString(R.string.ui_quick_settings_brightness) } returns "Brightness"
        every { getString(R.string.ui_quick_settings_brightness_screen, *anyVararg()) } answers {
            val number = call.invocation.args.drop(1).flatMap { if (it is Array<*>) it.toList() else listOf(it) }
            "Screen ${number.single()}"
        }
    }

    private fun screen(displayId: Int, number: Int, builtIn: Boolean = true) =
        AttachedScreen("display:$displayId", displayId, number, widthPx = 1920, heightPx = 1080, builtIn = builtIn)

    private fun labels(state: QuickSettingsState) = listOf(
        quickBrightnessLabel(context, state, QuickSettingsItem.ScreenBrightness),
        quickBrightnessLabel(context, state, QuickSettingsItem.SecondScreenBrightness)
    )

    @Test
    fun `each slider names the screen it dims whichever one is the control screen`() {
        val screens = deviceScreensOf(listOf(screen(DEFAULT_PANEL, 1), screen(OTHER_PANEL, 2)))

        listOf(false, true).forEach { swapped ->
            val state = QuickSettingsState(
                isDualScreenActive = true,
                isRolesSwapped = swapped,
                deviceScreens = screens
            )
            assertEquals(listOf("Screen 1", "Screen 2"), labels(state))
        }
    }

    @Test
    fun `the second slider skips a monitor and keeps the panel's own number`() {
        val screens = deviceScreensOf(
            listOf(screen(DEFAULT_PANEL, 1), screen(MONITOR, 2, builtIn = false), screen(OTHER_PANEL, 3))
        )

        assertEquals(DeviceScreens(primary = 1, secondary = 3), screens)
        assertEquals(
            listOf("Screen 1", "Screen 3"),
            labels(QuickSettingsState(isDualScreenActive = true, deviceScreens = screens))
        )
    }

    @Test
    fun `one screen in use leaves the slider unnumbered`() {
        val state = QuickSettingsState(deviceScreens = DeviceScreens(primary = 1, secondary = 2))

        assertEquals("Brightness", quickBrightnessLabel(context, state, QuickSettingsItem.ScreenBrightness))
    }
}
