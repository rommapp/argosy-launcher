package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.primitives.ValueRowKind
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsValueEditTest {

    private val state = MutableStateFlow(
        SettingsUiState(
            currentSection = SettingsSection.NAVIGATION,
            railEntry = settingsRailEntryFor(SettingsSection.NAVIGATION) ?: SettingsRailEntry.THEME,
            focusedIndex = 2,
            railFocused = false
        )
    )
    private val edit = ValueEditState()
    private val vm = mockk<SettingsViewModel>(relaxed = true).also {
        every { it.uiState } returns state
        every { it._uiState } returns state
        every { it.valueEdit } returns edit
        every { it.moveFocus(any()) } returns true
    }
    private val handler = SettingsInputHandler(vm) {}

    private fun focusValueRow(kind: ValueRowKind = ValueRowKind.Adjust) = edit.claim(Any(), kind)

    @Test
    fun `Confirm on a value row enters edit mode without acting on the row`() {
        focusValueRow()

        assertEquals(InputResult.handled(SoundType.SELECT), handler.onConfirm())

        assertTrue(edit.editing)
        verify(exactly = 0) { vm.handleConfirm() }
    }

    @Test
    fun `Confirm on a list enum never enters edit mode`() {
        focusValueRow(ValueRowKind.Picker)

        handler.onConfirm()

        assertFalse(edit.editing)
    }

    @Test
    fun `Left on a value row outside edit mode moves to the rail like any other row`() {
        focusValueRow()

        assertTrue(handler.onLeft().handled)

        assertTrue(state.value.railFocused)
    }

    @Test
    fun `Left on a list enum outside edit mode moves to the rail like any other row`() {
        focusValueRow(ValueRowKind.Picker)

        handler.onLeft()

        assertTrue(state.value.railFocused)
    }

    @Test
    fun `Right on a value row outside edit mode is left unhandled like any other row`() {
        focusValueRow()

        assertEquals(InputResult.UNHANDLED, handler.onRight())
    }

    @Test
    fun `Left in edit mode stays on the row even when the value cannot move`() {
        focusValueRow()
        handler.onConfirm()

        assertTrue(handler.onLeft().handled)

        assertFalse(state.value.railFocused)
        assertTrue(edit.editing)
    }

    @Test
    fun `Back in edit mode leaves it and stays on the screen`() {
        focusValueRow()
        handler.onConfirm()

        assertEquals(InputResult.handled(SoundType.BACK), handler.onBack())

        assertFalse(edit.editing)
        verify(exactly = 0) { vm.navigateBack() }
    }

    @Test
    fun `Confirm in edit mode leaves it`() {
        focusValueRow()
        handler.onConfirm()

        handler.onConfirm()

        assertFalse(edit.editing)
        verify(exactly = 0) { vm.handleConfirm() }
    }

    @Test
    fun `Down in edit mode leaves it and moves to the next row in the same press`() {
        focusValueRow()
        handler.onConfirm()

        handler.onDown()

        assertFalse(edit.editing)
        verify { vm.moveFocus(1) }
    }

    @Test
    fun `focus moving to another row ends edit mode`() {
        focusValueRow()
        handler.onConfirm()

        focusValueRow()

        assertFalse(edit.editing)
    }
}
