package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.model.GameOverlayLayout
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

class InterfaceRowLayoutTest {

    private val layout = interfaceSettings.layout
    private val defaults = SettingsUiState()

    private fun state(display: DisplayState) = SettingsUiState(display = display)

    private fun shows(key: String, state: SettingsUiState) = key in interfaceSettings.visibleKeys(state)

    private fun focusIndex(key: String, state: SettingsUiState = defaults) =
        interfaceSettings.focusIndexOfKey(key, state)

    private fun keyAt(index: Int, state: SettingsUiState = defaults) = layout.itemAtFocusIndex(index, state)?.key

    @Test
    fun `the screen rows keep their declared order after ui scale`() {
        val laterRows = listOf("homeScreen", "libraryView", "boxArt").map { focusIndex(it) }

        assertTrue("all sit after ui scale", laterRows.all { it > focusIndex("uiScale") })
        assertEquals("and in the order they are declared", laterRows.sorted(), laterRows)
    }

    @Test
    fun `every visible interface row stays reachable by focus index`() {
        val visible = layout.allItems.filter { it.visibleWhen(defaults) && layout.isFocusable(it) }

        assertEquals(visible.size - 1, layout.maxFocusIndex(defaults))
        visible.forEach { item ->
            assertEquals(item, layout.itemAtFocusIndex(layout.focusIndexOf(item, defaults), defaults))
        }
    }

    @Test
    fun `presentation shows only while dual screen has a second display`() {
        val off = state(DisplayState(dualScreenEnabled = false, hasSecondaryDisplay = true))
        val noScreen = state(DisplayState(dualScreenEnabled = true, hasSecondaryDisplay = false))
        val on = state(DisplayState(dualScreenEnabled = true, hasSecondaryDisplay = true))

        assertFalse(shows("presentation", off))
        assertFalse(shows("presentation", noScreen))
        assertTrue(shows("presentation", on))
        assertTrue("presentation" in interfaceSettings.focusableKeys(on))
    }

    @Test
    fun `the screen reads general, then screens, then the status bar, then recaps, then notifications`() {
        val order = listOf(
            "language", "controllerGrip", "homeScreen", "boxArt", "statusClock", "statusNetwork", "compactStatusBar",
            "preLaunchRecaps", "monthlyRecap", "notifications", "notifyDownloadsFinished", "notifyBattery",
            "notifyCharging", "notifyControllers"
        ).map { focusIndex(it) }

        assertTrue(order.all { it >= 0 })
        assertEquals(order.sorted(), order)
        assertEquals(6, layout.buildSections(defaults).size)
    }

    @Test
    fun `the overlay group follows notifications with its switch, and the editor row only while it is on`() {
        fun overlay(enabled: Boolean) =
            SettingsUiState(overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = enabled)))

        val off = overlay(false)
        val on = overlay(true)
        val notifyControllers = focusIndex("notifyControllers", on)

        assertEquals("overlayEnabled", keyAt(notifyControllers + 1, on))
        assertEquals("overlayEditor", keyAt(notifyControllers + 2, on))
        assertEquals(notifyControllers + 2, layout.maxFocusIndex(on))
        assertFalse(shows("overlayEditor", off))
        assertEquals("overlayEnabled", keyAt(layout.maxFocusIndex(off), off))
        assertEquals(focusIndex("notifyControllers", off) + 1, layout.maxFocusIndex(off))
        assertEquals(6, layout.buildSections(off).size)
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
    fun `the system bar rows follow ui scale in the general group`() {
        val uiScale = focusIndex("uiScale")

        assertEquals(uiScale + 1, focusIndex("hideSystemNavigationBar"))
        assertEquals(uiScale + 2, focusIndex("hideSystemStatusBar"))
        assertEquals(uiScale + 3, focusIndex("controllerGrip"))
        listOf("uiScale", "hideSystemNavigationBar", "hideSystemStatusBar").forEach { key ->
            assertEquals("generalHeader", interfaceSettings.headingAbove(key))
        }
    }

    @Test
    fun `reduced motion is a general row directly before ui scale`() {
        assertTrue(layout.isFocusable(interfaceSettings.item("reducedMotion")))
        assertEquals("generalHeader", interfaceSettings.headingAbove("reducedMotion"))
        assertEquals("reducedMotion", keyAt(focusIndex("uiScale") - 1))
    }

    @Test
    fun `the controller grip submenu row is reachable like its siblings`() {
        val index = focusIndex("controllerGrip")

        assertTrue(index > 0)
        assertEquals("controllerGrip", keyAt(index))
    }
}
