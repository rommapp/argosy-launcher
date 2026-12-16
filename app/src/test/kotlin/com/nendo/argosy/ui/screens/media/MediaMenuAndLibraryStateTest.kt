package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.home.HomeRowItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private val movies = MediaLibraryUi(libraryId = "movies", name = "Movies", isSeriesLibrary = false, itemCount = 2)
    private val shows = MediaLibraryUi(libraryId = "shows", name = "Shows", isSeriesLibrary = true, itemCount = 1)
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
        assertEquals(3, withShelf.searchHeaderIndex)
    }

    @Test
    fun `a library of shows is the columns view and an unknown tab key shows the first tab`() {
        val state = MediaLibraryUiState(libraries = listOf(movies, shows))

        assertEquals(MediaLibraryView.SHOWS, state.copy(selectedTabKey = "shows").view)
        assertEquals(1, state.copy(selectedTabKey = "shows").selectedTabIndex)
        assertEquals(0, state.copy(selectedTabKey = "gone").selectedTabIndex)
    }

    @Test
    fun `a show's column holds the show until its episodes load`() {
        val show = item("show", isSeries = true)
        val episodes = listOf(item("e1", seriesId = "show"), item("e2", seriesId = "show"))

        val resting = buildShowColumns(listOf(show), emptyMap()).single()
        val loaded = buildShowColumns(listOf(show), mapOf("show" to episodes)).single()

        assertEquals(listOf("show"), resting.items.map { (it as HomeRowItem.Media).media.itemId })
        assertEquals(listOf("e1", "e2"), loaded.items.map { (it as HomeRowItem.Media).media.itemId })
        assertTrue(loaded.items.all { (it as HomeRowItem.Media).media.seriesId == "show" })
        assertEquals("thumb/e1", (loaded.items.first() as HomeRowItem.Media).media.backdropUrl)
        assertNull((resting.items.first() as HomeRowItem.Media).media.backdropUrl)
    }

    @Test
    fun `the shows cursor names the episode its column is turned to`() {
        val show = item("show", isSeries = true)
        val episodes = listOf(item("e1", seriesId = "show"), item("e2", seriesId = "show"))
        val loaded = mapOf("show" to episodes)
        val columns = ColumnsState().rebuiltWith(buildShowColumns(listOf(show), loaded))
        val state = MediaLibraryUiState(
            libraries = listOf(shows),
            items = listOf(show),
            shows = columns,
            showEpisodes = loaded
        )

        assertEquals("show", state.focusedShow?.itemId)
        assertEquals("e1", state.focusedItem?.itemId)
        assertEquals("e2", state.copy(shows = columns.copy(itemIndex = mapOf("show" to 1))).focusedItem?.itemId)
        assertEquals("show", state.copy(showEpisodes = emptyMap()).focusedItem?.itemId)
        assertEquals("show", episodes.first().detailItemId)
    }
}
