package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceGripReserveLayoutTest {

    private fun state(mode: GripReserveMode) = SettingsUiState(display = DisplayState(gripReserveMode = mode))

    private fun rows(mode: GripReserveMode): List<String> = controllerGripSettings.focusableKeys(state(mode))

    @Test
    fun `off shows the mode row alone`() {
        assertEquals(listOf("gripMode"), rows(GripReserveMode.OFF))
    }

    @Test
    fun `the reserved height row appears for on and auto but never for off`() {
        assertFalse("gripReservePercent" in rows(GripReserveMode.OFF))
        assertTrue("gripReservePercent" in rows(GripReserveMode.ON))
        assertTrue("gripReservePercent" in rows(GripReserveMode.AUTO))
    }

    @Test
    fun `the controllers row appears only for auto`() {
        assertFalse("gripControllers" in rows(GripReserveMode.OFF))
        assertFalse("gripControllers" in rows(GripReserveMode.ON))
        assertTrue("gripControllers" in rows(GripReserveMode.AUTO))
    }

    @Test
    fun `the mode row is always reachable`() {
        GripReserveMode.entries.forEach { mode -> assertTrue("gripMode" in rows(mode)) }
    }

    @Test
    fun `auto adds exactly one row over on`() {
        assertEquals(
            controllerGripSettings.layout.maxFocusIndex(state(GripReserveMode.ON)) + 1,
            controllerGripSettings.layout.maxFocusIndex(state(GripReserveMode.AUTO))
        )
    }

    @Test
    fun `the reserved height row shifts up when the controllers row is hidden`() {
        assertEquals(
            rows(GripReserveMode.AUTO).indexOf("gripReservePercent") - 1,
            rows(GripReserveMode.ON).indexOf("gripReservePercent")
        )
    }
}
