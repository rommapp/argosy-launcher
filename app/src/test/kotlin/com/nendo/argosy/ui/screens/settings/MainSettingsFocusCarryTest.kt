package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.ui.screens.settings.sections.MainSettingsItem
import com.nendo.argosy.ui.screens.settings.sections.mainSettingsFocusCarriedOver
import com.nendo.argosy.ui.screens.settings.sections.mainSettingsItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.mainSettingsMaxFocusIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MainSettingsFocusCarryTest {

    private fun main(available: Boolean, focusedIndex: Int = 0) = SettingsUiState(
        currentSection = SettingsSection.MAIN,
        focusedIndex = focusedIndex,
        performanceProfiles = PerformanceProfilesState(available = available)
    )

    private fun indexOf(item: MainSettingsItem, state: SettingsUiState): Int =
        (0..mainSettingsMaxFocusIndex(state)).first { mainSettingsItemAtFocusIndex(it, state) == item }

    @Test
    fun `a row appearing above the focused row keeps focus on the same row`() {
        val hidden = main(available = false)
        val before = hidden.copy(focusedIndex = indexOf(MainSettingsItem.Platforms, hidden))
        val after = before.copy(performanceProfiles = PerformanceProfilesState(available = true))

        val carried = mainSettingsFocusCarriedOver(before, after)

        assertNotEquals(before.focusedIndex, carried)
        assertEquals(MainSettingsItem.Platforms, mainSettingsItemAtFocusIndex(carried, after))
    }

    @Test
    fun `a row disappearing above the focused row keeps focus on the same row`() {
        val shown = main(available = true)
        val before = shown.copy(focusedIndex = indexOf(MainSettingsItem.About, shown))
        val after = before.copy(performanceProfiles = PerformanceProfilesState(available = false))

        val carried = mainSettingsFocusCarriedOver(before, after)

        assertEquals(MainSettingsItem.About, mainSettingsItemAtFocusIndex(carried, after))
    }

    @Test
    fun `a row above the new entry keeps its index`() {
        val hidden = main(available = false)
        val before = hidden.copy(focusedIndex = indexOf(MainSettingsItem.Theme, hidden))
        val after = before.copy(performanceProfiles = PerformanceProfilesState(available = true))

        assertEquals(before.focusedIndex, mainSettingsFocusCarriedOver(before, after))
    }

    @Test
    fun `the focused row disappearing keeps focus within the list`() {
        val shown = main(available = true)
        val before = shown.copy(focusedIndex = indexOf(MainSettingsItem.PerformanceProfiles, shown))
        val after = before.copy(performanceProfiles = PerformanceProfilesState(available = false))

        val carried = mainSettingsFocusCarriedOver(before, after)

        assertEquals(before.focusedIndex.coerceAtMost(mainSettingsMaxFocusIndex(after)), carried)
    }
}
