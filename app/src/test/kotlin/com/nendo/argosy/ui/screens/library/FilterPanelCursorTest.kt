package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.domain.model.PlayerCountBucket
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterPanelCursorTest {

    private val filters = ActiveFilters(
        source = SourceFilter.FAVORITES,
        players = PlayerCountBucket.THREE,
        sort = ActiveSort(option = SortOption.RELEASE_YEAR)
    )
    private val panel = FilterPanelState(
        activeFilters = filters,
        filterOptions = FilterOptions(genres = listOf("Action", "RPG"))
    )

    @Test
    fun `a single-choice category opens on the choice in effect`() {
        assertEquals(SortOption.RELEASE_YEAR.ordinal, panel.withCategory(FilterCategory.SORT).optionIndex)
        assertEquals(SourceFilter.FAVORITES.ordinal, panel.withCategory(FilterCategory.SOURCE).optionIndex)
        assertEquals(PlayerCountBucket.THREE.ordinal, panel.withCategory(FilterCategory.PLAYERS).optionIndex)
    }

    @Test
    fun `players with no bucket chosen opens on the first row`() {
        val open = FilterPanelState().withCategory(FilterCategory.PLAYERS)

        assertEquals(0, open.optionIndex)
    }

    @Test
    fun `search and multi-select categories open on their first row`() {
        assertEquals(0, panel.withCategory(FilterCategory.SEARCH).optionIndex)
        assertEquals(0, panel.withCategory(FilterCategory.GENRE).optionIndex)
    }

    @Test
    fun `opening the panel lands on the first category's choice in effect`() {
        val opened = panel.copy(categoryIndex = 4, optionIndex = 1).opened()

        assertEquals(FilterCategory.entries.first(), opened.currentFilterCategory)
        assertEquals(SortOption.RELEASE_YEAR.ordinal, opened.optionIndex)
    }
}
