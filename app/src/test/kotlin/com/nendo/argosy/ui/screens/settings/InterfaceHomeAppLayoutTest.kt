package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.screens.settings.sections.focusIndexOfKey
import com.nendo.argosy.ui.screens.settings.sections.focusableKeys
import com.nendo.argosy.ui.screens.settings.sections.headingAbove
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import com.nendo.argosy.ui.screens.settings.sections.item
import com.nendo.argosy.ui.screens.settings.sections.visibleKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceHomeAppLayoutTest {

    private val notHome = SettingsUiState(display = DisplayState(isDefaultHome = false))
    private val home = SettingsUiState(display = DisplayState(isDefaultHome = true))

    private fun shows(key: String, state: SettingsUiState) = key in interfaceSettings.visibleKeys(state)

    private fun declaredIndex(key: String) = interfaceSettings.layout.allItems.indexOfFirst { it.key == key }

    @Test
    fun `the switch row is reachable while argosy is not the default home`() {
        assertTrue(shows("homeApp", notHome))
        assertFalse(shows("homeAppLocked", notHome))
        assertTrue("homeApp" in interfaceSettings.focusableKeys(notHome))
    }

    @Test
    fun `the locked row replaces the switch and takes no focus while argosy is the default home`() {
        assertFalse(shows("homeApp", home))
        assertTrue(shows("homeAppLocked", home))
        assertFalse(interfaceSettings.layout.isFocusable(interfaceSettings.item("homeAppLocked")))
        assertEquals(-1, interfaceSettings.focusIndexOfKey("homeApp", home))
        assertEquals(-1, interfaceSettings.focusIndexOfKey("homeAppLocked", home))
    }

    @Test
    fun `the home app row sits in the screens group after the lock screen rows`() {
        val lockScreenArt = declaredIndex("lockScreenArt")
        assertEquals(lockScreenArt + 1, declaredIndex("lockScreenStyle"))
        assertEquals(lockScreenArt + 2, declaredIndex("homeApp"))
        listOf("lockScreenArt", "homeApp", "homeAppLocked").forEach { key ->
            assertEquals("screensHeader", interfaceSettings.headingAbove(key))
        }
    }

    @Test
    fun `the keyboard rows follow the home app rows and show by keyboard status`() {
        fun state(isHome: Boolean, status: ArgosyKeyboardStatus) = SettingsUiState(
            display = DisplayState(isDefaultHome = isHome),
            argosyKeyboard = ArgosyKeyboardSettingsState(status = status)
        )

        val homeAppLocked = declaredIndex("homeAppLocked")
        assertEquals(homeAppLocked + 1, declaredIndex("argosyKeyboard"))
        assertEquals(homeAppLocked + 2, declaredIndex("keyboardSize"))

        assertFalse(shows("argosyKeyboard", state(true, ArgosyKeyboardStatus.UNAVAILABLE)))
        assertFalse(shows("argosyKeyboard", state(false, ArgosyKeyboardStatus.OFF)))
        assertTrue(shows("argosyKeyboard", state(true, ArgosyKeyboardStatus.OFF)))
        assertTrue(shows("argosyKeyboard", state(true, ArgosyKeyboardStatus.ACTIVE)))

        listOf(true, false).forEach { isHome ->
            ArgosyKeyboardStatus.entries.forEach { status ->
                assertTrue(shows("keyboardSize", state(isHome, status)))
            }
        }

        val enabled = interfaceSettings.focusableKeys(state(true, ArgosyKeyboardStatus.ENABLED))
        assertTrue("argosyKeyboard" in enabled)
        assertEquals("keyboardSize", enabled[enabled.indexOf("argosyKeyboard") + 1])
    }

    @Test
    fun `the lock screen style shows only while argosy can draw the lock screen and is allowed to`() {
        fun showsStyle(relevant: Boolean, granted: Boolean): Boolean {
            val availability = if (granted) PermissionAvailability.GRANTED else PermissionAvailability.MISSING
            val snapshot = PermissionSnapshot(
                availability = mapOf(ArgosyPermission.LIVE_WALLPAPER to availability),
                relevant = if (relevant) setOf(ArgosyPermission.LIVE_WALLPAPER) else emptySet()
            )
            return shows("lockScreenStyle", SettingsUiState(permissions = PermissionsState(snapshot = snapshot)))
        }

        assertTrue(showsStyle(relevant = true, granted = true))
        assertFalse(showsStyle(relevant = true, granted = false))
        assertFalse(showsStyle(relevant = false, granted = true))
        assertFalse(showsStyle(relevant = false, granted = false))
    }
}
