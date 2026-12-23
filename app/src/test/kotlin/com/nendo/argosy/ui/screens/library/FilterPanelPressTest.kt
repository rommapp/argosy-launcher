package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.ui.components.filter.FilterPanelOutcome
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterPanelPressTest {

    private val panel = FilterPanelState(
        filterOptions = FilterOptions(genres = listOf("Action", "RPG", "Puzzle"))
    ).opened()

    private fun FilterPanelState.after(vararg presses: FilterPanelPress): FilterPanelState =
        presses.fold(this) { state, press ->
            (state.pressed(press) as FilterPanelOutcome.Moved).panel
        }

    @Test
    fun `the drawer opens on the categories`() {
        assertFalse(panel.inOptions)
        assertEquals(FilterCategory.SORT, panel.currentFilterCategory)
    }

    @Test
    fun `up and down walk the categories that have options`() {
        val moved = panel.after(FilterPanelPress.DOWN, FilterPanelPress.DOWN, FilterPanelPress.DOWN)

        assertEquals(FilterCategory.GENRE, moved.currentFilterCategory)
        assertFalse(moved.inOptions)
    }

    @Test
    fun `right and confirm both enter the options, and left or back returns`() {
        assertTrue(panel.after(FilterPanelPress.RIGHT).inOptions)
        assertTrue(panel.after(FilterPanelPress.CONFIRM).inOptions)
        assertFalse(panel.after(FilterPanelPress.RIGHT, FilterPanelPress.LEFT).inOptions)
        assertFalse(panel.after(FilterPanelPress.RIGHT, FilterPanelPress.BACK).inOptions)
    }

    @Test
    fun `left or back on the categories closes the drawer`() {
        assertEquals(FilterPanelOutcome.Close, panel.pressed(FilterPanelPress.LEFT))
        assertEquals(FilterPanelOutcome.Close, panel.pressed(FilterPanelPress.BACK))
    }

    @Test
    fun `confirm inside the options picks instead of moving`() {
        val inOptions = panel.after(FilterPanelPress.RIGHT)

        assertEquals(FilterPanelOutcome.Confirm, inOptions.pressed(FilterPanelPress.CONFIRM))
    }

    @Test
    fun `up and down inside the options move the option and keep the category`() {
        val genre = panel.withCategory(FilterCategory.GENRE).after(FilterPanelPress.RIGHT)

        val moved = genre.after(FilterPanelPress.DOWN, FilterPanelPress.DOWN, FilterPanelPress.DOWN)

        assertEquals(2, moved.optionIndex)
        assertEquals(FilterCategory.GENRE, moved.currentFilterCategory)
    }

    @Test
    fun `paging only moves inside the options`() {
        assertEquals(panel, panel.after(FilterPanelPress.PAGE_DOWN))

        val genre = panel.withCategory(FilterCategory.GENRE).after(FilterPanelPress.RIGHT, FilterPanelPress.PAGE_DOWN)
        assertEquals(2, genre.optionIndex)
    }

    @Test
    fun `a category with nothing to pick is not entered`() {
        val empty = FilterPanelState().withCategory(FilterCategory.GENRE)

        assertFalse(empty.after(FilterPanelPress.RIGHT).inOptions)
    }

    private val filtered = panel.copy(activeFilters = ActiveFilters(genres = setOf("RPG")))

    private fun FilterPanelState.onLastCategory(): FilterPanelState = withCategory(availableCategories.last())

    @Test
    fun `down from the last category reaches clear all while a filter is on`() {
        val moved = filtered.onLastCategory().after(FilterPanelPress.DOWN)

        assertTrue(moved.isClearAllFocused)
        assertEquals(filtered.availableCategories.last(), moved.currentFilterCategory)
    }

    @Test
    fun `down from the last category stays put with nothing filtered`() {
        val last = panel.onLastCategory()

        assertFalse(panel.showsClearAll)
        assertEquals(last, last.after(FilterPanelPress.DOWN))
    }

    @Test
    fun `down from an earlier category moves to the next one, not to clear all`() {
        val moved = filtered.after(FilterPanelPress.DOWN)

        assertFalse(moved.isClearAllFocused)
        assertEquals(FilterCategory.SEARCH, moved.currentFilterCategory)
    }

    @Test
    fun `confirm on clear all clears, and up returns to the last category`() {
        val onClearAll = filtered.onLastCategory().after(FilterPanelPress.DOWN)

        assertEquals(FilterPanelOutcome.ClearAll, onClearAll.pressed(FilterPanelPress.CONFIRM))
        val back = onClearAll.after(FilterPanelPress.UP)
        assertFalse(back.isClearAllFocused)
        assertEquals(filtered.availableCategories.last(), back.currentFilterCategory)
    }

    @Test
    fun `clear all has no options to enter and closes on left or back`() {
        val onClearAll = filtered.onLastCategory().after(FilterPanelPress.DOWN)

        assertEquals(onClearAll, onClearAll.after(FilterPanelPress.RIGHT))
        assertEquals(onClearAll, onClearAll.after(FilterPanelPress.DOWN))
        assertEquals(FilterPanelOutcome.Close, onClearAll.pressed(FilterPanelPress.LEFT))
        assertEquals(FilterPanelOutcome.Close, onClearAll.pressed(FilterPanelPress.BACK))
    }

    @Test
    fun `clear all loses the cursor once nothing is filtered`() {
        val cleared = filtered.onLastCategory().after(FilterPanelPress.DOWN).copy(activeFilters = ActiveFilters())

        assertFalse(cleared.isClearAllFocused)
        assertTrue(cleared.after(FilterPanelPress.RIGHT).inOptions)
    }

    @Test
    fun `picking a category or leaving the options takes the cursor off clear all`() {
        val onClearAll = filtered.onLastCategory().after(FilterPanelPress.DOWN)

        assertFalse(onClearAll.withCategory(FilterCategory.GENRE).isClearAllFocused)
        assertFalse(onClearAll.copy(inOptions = true).after(FilterPanelPress.LEFT).isClearAllFocused)
        assertFalse(onClearAll.opened().isClearAllFocused)
    }

    @Test
    fun `the sort category offers ten sorts`() {
        assertEquals(10, panel.currentOptionCount)
    }
}
