package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.screens.settings.sections.InterfaceItem
import com.nendo.argosy.ui.screens.settings.sections.InterfaceLayoutState
import com.nendo.argosy.ui.screens.settings.sections.interfaceFocusIndexOf
import com.nendo.argosy.ui.screens.settings.sections.interfaceItemAtFocusIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceHomeAppLayoutTest {

    private val notHome = InterfaceLayoutState(display = DisplayState(isDefaultHome = false))
    private val home = InterfaceLayoutState(display = DisplayState(isDefaultHome = true))

    @Test
    fun `the switch row is reachable while argosy is not the default home`() {
        assertTrue(InterfaceItem.HomeApp.visibleWhen(notHome))
        assertFalse(InterfaceItem.HomeAppLocked.visibleWhen(notHome))
        val index = interfaceFocusIndexOf(InterfaceItem.HomeApp, notHome)
        assertEquals(InterfaceItem.HomeApp, interfaceItemAtFocusIndex(index, notHome))
    }

    @Test
    fun `the locked row replaces the switch and takes no focus while argosy is the default home`() {
        assertFalse(InterfaceItem.HomeApp.visibleWhen(home))
        assertTrue(InterfaceItem.HomeAppLocked.visibleWhen(home))
        assertFalse(InterfaceItem.HomeAppLocked.isFocusable)
        assertEquals(-1, interfaceFocusIndexOf(InterfaceItem.HomeApp, home))
        assertEquals(-1, interfaceFocusIndexOf(InterfaceItem.HomeAppLocked, home))
    }

    @Test
    fun `the home app row sits in the screens group after the lock screen rows`() {
        val lockScreenArt = InterfaceItem.ALL.indexOf(InterfaceItem.LockScreenArt)
        assertEquals(lockScreenArt + 1, InterfaceItem.ALL.indexOf(InterfaceItem.LockScreenStyle))
        assertEquals(lockScreenArt + 2, InterfaceItem.ALL.indexOf(InterfaceItem.HomeApp))
        assertEquals(InterfaceItem.LockScreenArt.section, InterfaceItem.HomeApp.section)
        assertEquals(InterfaceItem.LockScreenArt.section, InterfaceItem.HomeAppLocked.section)
    }

    @Test
    fun `the keyboard rows follow the home app rows and show by keyboard status`() {
        fun state(isHome: Boolean, status: ArgosyKeyboardStatus) =
            InterfaceLayoutState(display = DisplayState(isDefaultHome = isHome), keyboardStatus = status)

        val homeAppLocked = InterfaceItem.ALL.indexOf(InterfaceItem.HomeAppLocked)
        assertEquals(homeAppLocked + 1, InterfaceItem.ALL.indexOf(InterfaceItem.ArgosyKeyboard))
        assertEquals(homeAppLocked + 2, InterfaceItem.ALL.indexOf(InterfaceItem.KeyboardSize))

        assertFalse(InterfaceItem.ArgosyKeyboard.visibleWhen(state(true, ArgosyKeyboardStatus.UNAVAILABLE)))
        assertFalse(InterfaceItem.ArgosyKeyboard.visibleWhen(state(false, ArgosyKeyboardStatus.OFF)))
        assertTrue(InterfaceItem.ArgosyKeyboard.visibleWhen(state(true, ArgosyKeyboardStatus.OFF)))
        assertTrue(InterfaceItem.ArgosyKeyboard.visibleWhen(state(true, ArgosyKeyboardStatus.ACTIVE)))

        listOf(true, false).forEach { isHome ->
            ArgosyKeyboardStatus.entries.forEach { status ->
                assertTrue(InterfaceItem.KeyboardSize.visibleWhen(state(isHome, status)))
            }
        }

        val enabled = state(true, ArgosyKeyboardStatus.ENABLED)
        val keyboard = interfaceFocusIndexOf(InterfaceItem.ArgosyKeyboard, enabled)
        assertEquals(InterfaceItem.ArgosyKeyboard, interfaceItemAtFocusIndex(keyboard, enabled))
        assertEquals(InterfaceItem.KeyboardSize, interfaceItemAtFocusIndex(keyboard + 1, enabled))
    }

    @Test
    fun `the lock screen style shows only while argosy can draw the lock screen and is allowed to`() {
        fun showsStyle(relevant: Boolean, granted: Boolean): Boolean {
            val availability = if (granted) PermissionAvailability.GRANTED else PermissionAvailability.MISSING
            val snapshot = PermissionSnapshot(
                availability = mapOf(ArgosyPermission.LIVE_WALLPAPER to availability),
                relevant = if (relevant) setOf(ArgosyPermission.LIVE_WALLPAPER) else emptySet()
            )
            val state = SettingsUiState(permissions = PermissionsState(snapshot = snapshot))
            return InterfaceItem.LockScreenStyle.visibleWhen(InterfaceLayoutState.from(state))
        }

        assertTrue(showsStyle(relevant = true, granted = true))
        assertFalse(showsStyle(relevant = true, granted = false))
        assertFalse(showsStyle(relevant = false, granted = true))
        assertFalse(showsStyle(relevant = false, granted = false))
    }
}
