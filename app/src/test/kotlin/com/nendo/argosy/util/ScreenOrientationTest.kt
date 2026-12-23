package com.nendo.argosy.util

import android.content.pm.ActivityInfo
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.ui.components.QuickSettingsItem
import com.nendo.argosy.ui.components.QuickSettingsPage
import com.nendo.argosy.ui.components.QuickSettingsState
import com.nendo.argosy.ui.components.quickSettingsFocusableItems
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.sections.focusableKeys
import com.nendo.argosy.ui.screens.settings.sections.headingAbove
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOrientationTest {

    @Test
    fun `auto leaves the window to its own default`() {
        assertNull(ScreenOrientationMode.AUTO.fixedRequest())
    }

    @Test
    fun `fixed modes follow the sensor within their axis`() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, ScreenOrientationMode.LANDSCAPE.fixedRequest())
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, ScreenOrientationMode.PORTRAIT.fixedRequest())
    }

    @Test
    fun `a stored token reads back as its mode and anything else as auto`() {
        ScreenOrientationMode.entries.forEach { assertEquals(it, ScreenOrientationMode.fromString(it.name)) }
        assertEquals(ScreenOrientationMode.AUTO, ScreenOrientationMode.fromString(null))
        assertEquals(ScreenOrientationMode.AUTO, ScreenOrientationMode.fromString("sideways"))
    }

    @Test
    fun `the interface orientation row closes the general group and is reachable`() {
        val rows = interfaceSettings.focusableKeys(SettingsUiState())

        assertTrue("screenOrientation" in rows)
        assertEquals(rows.indexOf("controllerGrip") + 1, rows.indexOf("screenOrientation"))
        assertEquals(
            interfaceSettings.headingAbove("controllerGrip"),
            interfaceSettings.headingAbove("screenOrientation")
        )
    }

    @Test
    fun `the quick panel offers orientation on a single-screen device`() {
        assertTrue(QuickSettingsItem.ScreenOrientation in quickSettingsFocusableItems(QuickSettingsPage.QUICK, QuickSettingsState()))
    }
}
