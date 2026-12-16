package com.nendo.argosy.libretro.ui

import com.nendo.argosy.ui.primitives.EnumForm
import com.nendo.argosy.ui.screens.settings.CoreOptionViewItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InGameRowFormsTest {

    private fun option(
        values: List<String>,
        current: String = values.first(),
        labels: Map<String, String> = emptyMap(),
        held: Boolean = false
    ) = CoreOptionViewItem(
        key = "core_option",
        displayName = "Option",
        description = null,
        values = values,
        currentValue = current,
        isOverridden = false,
        valueLabels = labels,
        isHeldByDualScreen = held
    )

    @Test
    fun `a short core option is a pill`() {
        assertEquals(EnumForm.Pill, coreOptionForm(option(listOf("enabled", "disabled"))))
    }

    @Test
    fun `a core option past the width budget is a list`() {
        val values = listOf("Nearest", "Bilinear", "Sharp bilinear", "CRT")
        assertEquals(EnumForm.List, coreOptionForm(option(values)))
    }

    @Test
    fun `the display labels decide the form, not the stored tokens`() {
        val values = listOf("a", "b")
        val labels = mapOf(
            "a" to "A label that runs well past the pill budget",
            "b" to "Another label of the same length as that"
        )
        assertEquals(EnumForm.List, coreOptionForm(option(values, labels = labels)))
    }

    @Test
    fun `a core option with one value or held by dual screen has no form`() {
        assertNull(coreOptionForm(option(listOf("only"))))
        assertNull(coreOptionForm(option(listOf("on", "off"), held = true)))
    }

    @Test
    fun `current value index falls back to the first value`() {
        assertEquals(1, option(listOf("on", "off"), current = "off").currentValueIndex())
        assertEquals(0, option(listOf("on", "off"), current = "missing").currentValueIndex())
    }

    @Test
    fun `controller type form follows the device names`() {
        fun port(options: List<String>) = ControllerPortOption(
            port = 0,
            options = options,
            selectedIndex = 0,
            autoIndex = null,
            followsAuto = false,
            isOverridden = false
        )
        assertNull(controllerTypeForm(port(listOf("RetroPad"))))
        assertEquals(EnumForm.Pill, controllerTypeForm(port(listOf("RetroPad", "Mouse"))))
        assertEquals(
            EnumForm.List,
            controllerTypeForm(port(listOf("RetroPad", "RetroPad w/ Analog", "Light Gun", "Keyboard", "Mouse")))
        )
    }

    @Test
    fun `an empty slot offers save alone`() {
        assertEquals(listOf(StateSlotAction.SAVE), stateSlotActions(isOccupied = false, loadAllowed = true))
        assertEquals(listOf(StateSlotAction.SAVE), stateSlotActions(isOccupied = false, loadAllowed = false))
    }

    @Test
    fun `an occupied slot offers load only where loading is allowed`() {
        assertEquals(
            listOf(StateSlotAction.LOAD, StateSlotAction.SAVE, StateSlotAction.DELETE),
            stateSlotActions(isOccupied = true, loadAllowed = true)
        )
        assertEquals(
            listOf(StateSlotAction.SAVE, StateSlotAction.DELETE),
            stateSlotActions(isOccupied = true, loadAllowed = false)
        )
    }

    @Test
    fun `the rail keeps resume and the sections`() {
        assertTrue(inGameRailShows(InGameMenuAction.Resume))
        InGameMenuSection.entries.forEach { assertTrue(inGameRailShows(it.action)) }
        assertFalse(inGameRailShows(InGameMenuAction.QuickSave))
        assertFalse(inGameRailShows(InGameMenuAction.QuickLoad))
        assertFalse(inGameRailShows(InGameMenuAction.Reset))
        assertFalse(inGameRailShows(InGameMenuAction.Quit))
        assertFalse(inGameOpensSection(InGameMenuAction.Resume))
    }

    @Test
    fun `reset and quit sit apart and nothing else does`() {
        assertTrue(inGameSitsApart(InGameMenuAction.Reset))
        assertTrue(inGameSitsApart(InGameMenuAction.Quit))
        assertFalse(inGameSitsApart(InGameMenuAction.Resume))
        assertFalse(inGameSitsApart(InGameMenuAction.Settings))
    }

    @Test
    fun `rows at and after the rule shift one grid position`() {
        assertEquals(2, menuGridPosition(position = 2, ruleBefore = 3))
        assertEquals(4, menuGridPosition(position = 3, ruleBefore = 3))
        assertEquals(6, menuGridPosition(position = 5, ruleBefore = 3))
        assertEquals(5, menuGridPosition(position = 5, ruleBefore = -1))
    }
}
