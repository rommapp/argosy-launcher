package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.data.media.MediaAvailability
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterDelegate
import com.nendo.argosy.ui.screens.media.delegates.MediaFilterMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFiltersTest {

    private fun item(title: String) = MediaItemUi(
        itemId = title,
        title = title,
        posterUrl = "",
        backdropUrl = "",
        thumbUrl = ""
    )

    private val films = listOf(
        item("Cobalt").copy(year = 1999, communityRating = 6.1f, played = true, genres = "Drama, War"),
        item("The Amber").copy(sortTitle = "amber", year = 2015, communityRating = 9.2f, isFavorite = true),
        item("12 Rooms").copy(year = 1984, resumeTicks = 5, genres = "Comedy"),
        item("Birch").copy(year = 2011, genres = "Drama", availability = MediaAvailability.PRESENT)
    )

    private fun listed(filters: MediaFilters) = mediaListingOf(films, filters).items.map { it.title }

    private val library = MediaLibraryUi(libraryId = "films", name = "Films", itemCount = films.size)

    private fun stateOf(filters: MediaFilters = MediaFilters()) =
        MediaLibraryUiState(libraries = listOf(library), columnsCount = 2)
            .withListing(mediaListingOf(films, filters), filters)

    @Test
    fun `titles are listed by sort name and jump by letter`() {
        val listing = mediaListingOf(films, MediaFilters())

        assertEquals(listOf("12 Rooms", "The Amber", "Birch", "Cobalt"), listing.items.map { it.title })
        assertEquals(
            listOf(
                MediaSectionStart("#", 0),
                MediaSectionStart("A", 1),
                MediaSectionStart("B", 2),
                MediaSectionStart("C", 3)
            ),
            listing.sections
        )
    }

    @Test
    fun `the other sorts lead with the newest and the best rated, and unrated titles come last`() {
        assertEquals(
            listOf("The Amber", "Birch", "Cobalt", "12 Rooms"),
            listed(MediaFilters(sort = ActiveSort(SortOption.RELEASE_YEAR)))
        )
        assertEquals(
            listOf("The Amber", "Cobalt"),
            listed(MediaFilters(sort = ActiveSort(SortOption.RATING))).take(2)
        )
    }

    @Test
    fun `each Show choice keeps its own titles`() {
        fun shown(show: MediaShow) = listed(MediaFilters(show = show))

        assertEquals(listOf("12 Rooms", "The Amber", "Birch"), shown(MediaShow.UNWATCHED))
        assertEquals(listOf("12 Rooms"), shown(MediaShow.IN_PROGRESS))
        assertEquals(listOf("Cobalt"), shown(MediaShow.WATCHED))
        assertEquals(listOf("The Amber"), shown(MediaShow.FAVORITES))
        assertEquals(listOf("Birch"), shown(MediaShow.DOWNLOADED))
    }

    @Test
    fun `a filter that hides everything is told apart from an empty library`() {
        val filters = MediaFilters(genres = setOf("Western"))

        assertTrue(mediaListingOf(films, filters).isFilteredOut)
        assertFalse(mediaListingOf(emptyList(), filters).isFilteredOut)
    }

    @Test
    fun `a new filter goes to the top, and a refresh stays on the same title`() {
        val onCobalt = stateOf().copy(focusedIndex = 3)
        val refreshed = onCobalt.withListing(mediaListingOf(films.drop(1) + films.first(), MediaFilters()), MediaFilters())
        val byYear = MediaFilters(sort = ActiveSort(SortOption.RELEASE_YEAR))

        assertEquals("Cobalt", refreshed.focusedItem?.title)
        assertEquals(0, onCobalt.withListing(mediaListingOf(films, byYear), byYear).focusedIndex)
    }

    @Test
    fun `a letter jump goes to the first title of the next letter and stops at the ends`() {
        val atStart = stateOf()

        assertEquals("The Amber", atStart.withSectionJump(1)?.focusedItem?.title)
        assertNull(atStart.withSectionJump(-1))
        assertNull(atStart.copy(focusedIndex = 3).withSectionJump(1))
    }

    @Test
    fun `one letter has no jump list`() {
        val filters = MediaFilters(show = MediaShow.WATCHED)

        assertFalse(stateOf(filters).showsJumpList)
        assertEquals(
            MediaLibraryZone.CONTENT,
            stateOf().copy(zone = MediaLibraryZone.JUMP_LIST).withListing(mediaListingOf(films, filters), filters).zone
        )
    }

    @Test
    fun `a library of shows leaves out the choices a show never has`() {
        val panel = MediaFilterPanel(isSeriesLibrary = true)

        assertEquals(
            listOf(MediaShow.ALL, MediaShow.UNWATCHED, MediaShow.WATCHED, MediaShow.FAVORITES),
            panel.shows
        )
    }

    @Test
    fun `choosing the current sort again turns it around`() {
        val once = MediaFilterPanel(optionIndex = MEDIA_SORTS.indexOf(SortOption.RATING)).confirmed()

        assertEquals(ActiveSort(SortOption.RATING, descending = true), once.filters.sort)
        assertEquals(ActiveSort(SortOption.RATING, descending = false), once.confirmed().filters.sort)
    }

    @Test
    fun `each library keeps its own filters when the page is opened again`() {
        val memory = MediaFilterMemory()
        val filter = MediaFilterDelegate(memory)
        filter.showLibrary("films")
        filter.setLibraryItems(films)
        filter.open()
        listOf(FilterPanelPress.DOWN, FilterPanelPress.RIGHT, FilterPanelPress.DOWN, FilterPanelPress.CONFIRM)
            .forEach(filter::press)

        filter.showLibrary("shows")
        assertEquals(MediaFilters(), filter.state.value.panel.filters)

        val reopened = MediaFilterDelegate(memory).apply { showLibrary("films") }
        assertEquals(MediaShow.UNWATCHED, reopened.state.value.panel.filters.show)
    }

    @Test
    fun `search focus goes from the field to the results and back up`() {
        val search = MediaSearchUi(items = films)
        val first = search.moved(GamesViewDirection.DOWN, columns = 2)

        assertEquals(false, first?.onField)
        assertEquals(2, first?.moved(GamesViewDirection.DOWN, columns = 2)?.focusedIndex)
        assertEquals(true, first?.moved(GamesViewDirection.UP, columns = 2)?.onField)
        assertNull(MediaSearchUi().moved(GamesViewDirection.DOWN, columns = 2))
    }
}
