package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.ui.screens.settings.sections.MetadataProvidersItem
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersMaxFocusIndex
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataProvidersFocusTest {

    private val defaultState = SettingsUiState(
        currentSection = SettingsSection.METADATA_PROVIDERS,
        railFocused = false
    )

    @Test
    fun `every row of the default section is reachable`() {
        assertEquals(7, metadataProvidersMaxFocusIndex(defaultState))
        assertEquals(MetadataProvidersItem.IgdbClientId, metadataProvidersItemAtFocusIndex(0, defaultState))
        assertEquals(MetadataProvidersItem.ScanForGames, metadataProvidersItemAtFocusIndex(7, defaultState))
    }

    @Test
    fun `entering the section focuses the first row`() {
        val entered = SettingsUiState(focusedIndex = 5).pushedSection(SettingsSection.METADATA_PROVIDERS)

        assertEquals(0, entered.focusedIndex)
        assertEquals(MetadataProvidersItem.IgdbClientId, metadataProvidersItemAtFocusIndex(0, entered))
    }

    @Test
    fun `moving focus walks down the default section`() {
        val state = MutableStateFlow(defaultState)
        val vm = mockk<SettingsViewModel>()
        every { vm._uiState } returns state

        assertTrue(routeMoveFocus(vm, 1))
        assertEquals(1, state.value.focusedIndex)
        assertTrue(routeMoveFocus(vm, 1))
        assertEquals(2, state.value.focusedIndex)
        assertTrue(routeMoveFocus(vm, -1))
        assertEquals(1, state.value.focusedIndex)
    }

    @Test
    fun `dpad down and up move focus through the settings handler`() {
        val state = MutableStateFlow(defaultState)
        val vm = mockk<SettingsViewModel>(relaxed = true)
        every { vm.uiState } returns state
        every { vm._uiState } returns state
        every { vm.moveFocus(any()) } answers { routeMoveFocus(vm, firstArg()) }
        val handler = SettingsInputHandler(vm) {}

        handler.onDown()
        handler.onDown()
        assertEquals(2, state.value.focusedIndex)

        handler.onUp()
        assertEquals(1, state.value.focusedIndex)
    }

    @Test
    fun `dpad down moves off a row focused by touch`() {
        val state = MutableStateFlow(defaultState.copy(focusedIndex = 4, isTouchMode = true))
        val vm = mockk<SettingsViewModel>(relaxed = true)
        every { vm.uiState } returns state
        every { vm._uiState } returns state
        every { vm.moveFocus(any()) } answers { routeMoveFocus(vm, firstArg()) }

        SettingsInputHandler(vm) {}.onDown()

        assertEquals(5, state.value.focusedIndex)
    }
}
