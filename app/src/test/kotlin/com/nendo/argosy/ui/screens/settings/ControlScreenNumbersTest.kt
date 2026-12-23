package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.preferences.DisplayRoleOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val DEFAULT_PANEL = 0
private const val OTHER_PANEL = 4
private const val MONITOR = 7

class ControlScreenNumbersTest {

    private val handheld = mapOf(DEFAULT_PANEL to 1, OTHER_PANEL to 2)
    private val withMonitor = handheld + (MONITOR to 3)

    @Test
    fun `each choice names the same screen whichever panel is the control screen now`() {
        listOf(OTHER_PANEL to DEFAULT_PANEL, DEFAULT_PANEL to OTHER_PANEL).forEach { roles ->
            val numbers = controlScreenNumbersOf(roles, handheld)

            assertNull(numbers.numberFor(DisplayRoleOverride.AUTO))
            assertEquals(2, numbers.numberFor(DisplayRoleOverride.STANDARD))
            assertEquals(1, numbers.numberFor(DisplayRoleOverride.SWAPPED))
        }
    }

    @Test
    fun `a monitor holding a role is named by its own number`() {
        listOf(MONITOR to DEFAULT_PANEL, DEFAULT_PANEL to MONITOR).forEach { roles ->
            assertEquals(ControlScreenNumbers(standard = 3, swapped = 1), controlScreenNumbersOf(roles, withMonitor))
        }
    }

    @Test
    fun `the numbers come from the screen list, not from the panel`() {
        val reversed = mapOf(DEFAULT_PANEL to 2, OTHER_PANEL to 1)

        assertEquals(
            ControlScreenNumbers(standard = 1, swapped = 2),
            controlScreenNumbersOf(OTHER_PANEL to DEFAULT_PANEL, reversed)
        )
    }

    @Test
    fun `without a layout the choices are the first two screens`() {
        assertEquals(ControlScreenNumbers(standard = 2, swapped = 1), controlScreenNumbersOf(null, withMonitor))
    }

    @Test
    fun `a second screen that is not attached counts as the next number`() {
        assertEquals(
            ControlScreenNumbers(standard = 2, swapped = 1),
            controlScreenNumbersOf(null, mapOf(DEFAULT_PANEL to 1))
        )
    }
}
