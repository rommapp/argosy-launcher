package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.ui.screens.settings.sections.focusIndexOfKey
import com.nendo.argosy.ui.screens.settings.sections.focusableKeys
import com.nendo.argosy.ui.screens.settings.sections.headingAbove
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import com.nendo.argosy.ui.screens.settings.sections.visibleKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceRowLayoutTest {

    private val layout = interfaceSettings.layout
    private val defaults = SettingsUiState()

    private fun state(display: DisplayState) = SettingsUiState(display = display)

    private fun shows(key: String, state: SettingsUiState) = key in interfaceSettings.visibleKeys(state)

    private fun focusIndex(key: String, state: SettingsUiState = defaults) =
        interfaceSettings.focusIndexOfKey(key, state)

    private fun keyAt(index: Int, state: SettingsUiState = defaults) = layout.itemAtFocusIndex(index, state)?.key

    @Test
    fun `every visible interface row stays reachable by focus index`() {
        val visible = layout.allItems.filter { it.visibleWhen(defaults) && layout.isFocusable(it) }

        assertEquals(visible.size - 1, layout.maxFocusIndex(defaults))
        visible.forEach { item ->
            assertEquals(item, layout.itemAtFocusIndex(layout.focusIndexOf(item, defaults), defaults))
        }
    }

    @Test
    fun `a group jump lands on general, home app, status bar, notifications and overlay in turn`() {
        assertEquals(
            listOf("language", "homeApp", "statusClock", "notifications", "overlayEnabled"),
            layout.buildSections(defaults).map { keyAt(it.focusStartIndex) }
        )
    }

    @Test
    fun `the recap rows close the notifications group and stay while notices are off`() {
        val off = state(DisplayState(notificationsEnabled = false))

        listOf("preLaunchRecaps", "monthlyRecap").forEach { key ->
            assertEquals("notificationsHeader", interfaceSettings.headingAbove(key))
            assertTrue(key, shows(key, off))
        }
        assertEquals(focusIndex("notifyControllers") + 1, focusIndex("preLaunchRecaps"))
        assertEquals(focusIndex("notifyControllers") + 2, focusIndex("monthlyRecap"))
    }

    @Test
    fun `the overlay group closes the page with its switch, and the editor row only while it is on`() {
        fun overlay(enabled: Boolean) =
            SettingsUiState(overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = enabled)))

        val off = overlay(false)
        val on = overlay(true)
        val lastNotification = focusIndex("monthlyRecap", on)

        assertEquals("overlayEnabled", keyAt(lastNotification + 1, on))
        assertEquals("overlayEditor", keyAt(lastNotification + 2, on))
        assertEquals(lastNotification + 2, layout.maxFocusIndex(on))
        assertFalse(shows("overlayEditor", off))
        assertEquals("overlayEnabled", keyAt(layout.maxFocusIndex(off), off))
        assertEquals(focusIndex("monthlyRecap", off) + 1, layout.maxFocusIndex(off))
    }

    @Test
    fun `the downloads, charging and controller rows show only while notifications are on, battery always`() {
        val off = state(DisplayState(notificationsEnabled = false))

        listOf("notifyDownloadsFinished", "notifyCharging", "notifyControllers").forEach { key ->
            assertTrue(key, shows(key, defaults))
            assertFalse(key, shows(key, off))
        }
        assertTrue(shows("notifyBattery", defaults))
        assertTrue(shows("notifyBattery", off))
        assertEquals(layout.maxFocusIndex(defaults) - 3, layout.maxFocusIndex(off))
        assertTrue("notifyBattery" in interfaceSettings.focusableKeys(off))
    }

    @Test
    fun `the notice position row follows the notifications toggle and stays while notices are off`() {
        val off = state(DisplayState(notificationsEnabled = false))

        assertEquals(focusIndex("notifications") + 1, focusIndex("noticeCorner"))
        assertTrue(shows("noticeCorner", off))
        assertTrue("noticeCorner" in interfaceSettings.focusableKeys(off))
    }

    @Test
    fun `the general group opens the page in order`() {
        val general = listOf("language", "uiScale", "keyboardSize", "reducedMotion", "filePicker")

        assertEquals(general, interfaceSettings.focusableKeys(defaults).take(general.size))
        general.forEach { key -> assertEquals(key, "generalHeader", interfaceSettings.headingAbove(key)) }
    }
}
