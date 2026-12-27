package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.ui.gamesview.GamesViewHeaderFilters
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryLandingFocusTest {

    private fun landing(focused: Int, stop: GamesViewRegion? = null) = LibraryUiState(
        platformCells = List(5) { mockk<LibraryCellUi>() },
        landingColumns = 3,
        platformGridFocusedIndex = focused,
        landingHeaderStop = stop
    )

    private fun LibraryUiState.stop(direction: FocusMove) = landingMoved(direction)?.landingHeaderStop

    @Test
    fun `up from the top row reaches Search, and from lower rows the row above`() {
        assertEquals(GamesViewRegion.SEARCH_BUTTON, landing(2).stop(FocusMove.UP))
        assertEquals(1, landing(4).landingMoved(FocusMove.UP)?.platformGridFocusedIndex)
        assertNull(landing(4).stop(FocusMove.UP))
    }

    @Test
    fun `down returns to the platform it left`() {
        val back = landing(2, GamesViewRegion.FILTER_BUTTON).landingMoved(FocusMove.DOWN)

        assertNull(back?.landingHeaderStop)
        assertEquals(2, back?.platformGridFocusedIndex)
    }

    @Test
    fun `left and right walk the two buttons, and left from Search leaves`() {
        assertEquals(GamesViewRegion.FILTER_BUTTON, landing(0, GamesViewRegion.SEARCH_BUTTON).stop(FocusMove.RIGHT))
        assertEquals(GamesViewRegion.SEARCH_BUTTON, landing(0, GamesViewRegion.FILTER_BUTTON).stop(FocusMove.LEFT))
        assertNull(landing(0, GamesViewRegion.SEARCH_BUTTON).landingMoved(FocusMove.LEFT))
    }

    @Test
    fun `down past the last row wraps to the first, and left from the first column leaves`() {
        assertEquals(1, landing(4).landingMoved(FocusMove.DOWN)?.platformGridFocusedIndex)
        assertNull(landing(3).landingMoved(FocusMove.LEFT))
    }

    @Test
    fun `the buttons show the search and count the filters without the sort`() {
        val filters = ActiveFilters(
            searchQuery = "mario",
            source = SourceFilter.FAVORITES,
            genres = setOf("Platform", "Racing"),
            sort = ActiveSort(SortOption.RATING)
        )

        assertEquals(GamesViewHeaderFilters("mario", 3), filters.headerFilters)
    }
}
