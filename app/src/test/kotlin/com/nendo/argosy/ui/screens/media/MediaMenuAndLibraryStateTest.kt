package com.nendo.argosy.ui.screens.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaMenuAndLibraryStateTest {

    private fun item(id: String, isSeries: Boolean = false, seriesId: String? = null) = MediaItemUi(
        itemId = id,
        title = id,
        posterUrl = "poster/$id",
        backdropUrl = "backdrop/$id",
        thumbUrl = "thumb/$id",
        isSeries = isSeries,
        seriesId = seriesId
    )

    private val movies = MediaLibraryUi(libraryId = "movies", name = "Movies", itemCount = 2)
    private val shows = MediaLibraryUi(libraryId = "shows", name = "Shows", itemCount = 1)
    private val shelf = MediaShelfUi(MediaShelfKind.CONTINUE_WATCHING, listOf(item("ep", seriesId = "show")))

    @Test
    fun `a library item's menu leads with Details and ends with Refresh Library`() {
        val actions = buildMediaMenu(
            MediaMenuContext(target = MediaMenuTarget.LIBRARY_ITEM, isDownloaded = true)
        )

        assertEquals(
            listOf(
                MediaMenuAction.OpenDetails,
                MediaMenuAction.ToggleWatched,
                MediaMenuAction.ToggleFavorite,
                MediaMenuAction.Download,
                MediaMenuAction.RemoveDownloads,
                MediaMenuAction.RefreshLibrary
            ),
            actions
        )
    }

    @Test
    fun `a library with nothing focused offers only Refresh Library`() {
        val actions = buildMediaMenu(
            MediaMenuContext(target = MediaMenuTarget.LIBRARY_ITEM, hasItem = false)
        )

        assertEquals(listOf(MediaMenuAction.RefreshLibrary), actions)
    }

    @Test
    fun `a film's menu leaves out the actions its page has buttons for`() {
        val actions = buildMediaMenu(MediaMenuContext(target = MediaMenuTarget.TITLE, hasLibrary = true))

        assertEquals(listOf(MediaMenuAction.ToggleWatched, MediaMenuAction.GoToLibrary), actions)
    }

    @Test
    fun `a show's menu holds the episode chooser, removal and refresh`() {
        val actions = buildMediaMenu(
            MediaMenuContext(
                target = MediaMenuTarget.TITLE,
                isSeries = true,
                isDownloaded = true,
                canStartOver = true,
                canRefreshEpisodes = true,
                hasLibrary = true
            )
        )

        assertEquals(
            listOf(
                MediaMenuAction.StartOver,
                MediaMenuAction.ToggleWatched,
                MediaMenuAction.Download,
                MediaMenuAction.RemoveDownloads,
                MediaMenuAction.RefreshSeries,
                MediaMenuAction.GoToLibrary
            ),
            actions
        )
    }

    @Test
    fun `an episode's menu offers its own download and its season's`() {
        val fresh = buildMediaMenu(
            MediaMenuContext(target = MediaMenuTarget.EPISODE, canDownloadSeason = true)
        )
        val held = buildMediaMenu(
            MediaMenuContext(target = MediaMenuTarget.EPISODE, isDownloaded = true, seasonHasDownloads = true)
        )

        assertEquals(
            listOf(
                MediaMenuAction.ToggleWatched,
                MediaMenuAction.ToggleFavorite,
                MediaMenuAction.Download,
                MediaMenuAction.DownloadSeason
            ),
            fresh
        )
        assertEquals(
            listOf(
                MediaMenuAction.ToggleWatched,
                MediaMenuAction.ToggleFavorite,
                MediaMenuAction.RemoveDownloads,
                MediaMenuAction.RemoveSeasonDownloads
            ),
            held
        )
    }

    @Test
    fun `Up Next leads the tabs only while it has a shelf`() {
        val bare = MediaLibraryUiState(libraries = listOf(movies, shows))
        val withShelf = bare.copy(shelves = listOf(shelf))

        assertEquals(listOf("movies", "shows"), bare.tabs.map { it.key })
        assertEquals(MediaLibraryView.POSTERS, bare.view)
        assertEquals(listOf(UP_NEXT_TAB_KEY, "movies", "shows"), withShelf.tabs.map { it.key })
        assertEquals(MediaLibraryView.UP_NEXT, withShelf.view)
        assertEquals(listOf(MediaHeaderButton.SWITCHER, MediaHeaderButton.SEARCH), withShelf.headerButtons)
        assertEquals(MediaHeaderButton.entries.toList(), bare.headerButtons)
    }

    @Test
    fun `the d-pad walks the header stops and stays in the same library`() {
        val state = MediaLibraryUiState(
            libraries = listOf(movies, shows),
            selectedTabKey = "shows",
            zone = MediaLibraryZone.HEADER
        )

        assertEquals(MediaHeaderButton.SWITCHER, state.focusedHeaderButton)
        assertEquals(null, state.headerStop(-1))
        assertEquals(MediaHeaderButton.FILTER, state.headerStop(1))
        val onSearch = state.copy(headerButton = MediaHeaderButton.SEARCH)
        assertEquals(null, onSearch.headerStop(1))
        assertEquals(shows, onSearch.selectedLibrary)
    }

    @Test
    fun `a single library has no switcher, and a stop that went away falls back to the first`() {
        val state = MediaLibraryUiState(libraries = listOf(movies), zone = MediaLibraryZone.HEADER)

        assertEquals(listOf(MediaHeaderButton.FILTER, MediaHeaderButton.SEARCH), state.headerButtons)
        assertEquals(MediaHeaderButton.FILTER, state.focusedHeaderButton)
    }

    @Test
    fun `every library is a poster grid and an unknown tab key shows the first tab`() {
        val state = MediaLibraryUiState(libraries = listOf(movies, shows))

        assertEquals(MediaLibraryView.POSTERS, state.copy(selectedTabKey = "movies").view)
        assertEquals(MediaLibraryView.POSTERS, state.copy(selectedTabKey = "shows").view)
        assertEquals(1, state.copy(selectedTabKey = "shows").selectedTabIndex)
        assertEquals(0, state.copy(selectedTabKey = "gone").selectedTabIndex)
    }

    @Test
    fun `the cursor in a library of shows is on the show, and an episode's details are its show's`() {
        val state = MediaLibraryUiState(
            libraries = listOf(shows),
            items = listOf(item("a", isSeries = true), item("b", isSeries = true)),
            focusedIndex = 1
        )

        assertEquals("b", state.focusedItem?.itemId)
        assertEquals("show", item("e1", seriesId = "show").detailItemId)
    }
}
