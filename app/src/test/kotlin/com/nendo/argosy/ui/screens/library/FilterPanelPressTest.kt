package com.nendo.argosy.ui.screens.library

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

    @Test
    fun `the sort category offers ten sorts`() {
        assertEquals(10, panel.currentOptionCount)
    }
}
