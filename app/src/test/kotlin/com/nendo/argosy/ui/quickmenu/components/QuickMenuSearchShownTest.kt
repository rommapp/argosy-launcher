package com.nendo.argosy.ui.quickmenu.components

import com.nendo.argosy.ui.quickmenu.QuickMenuGameUi
import com.nendo.argosy.ui.quickmenu.RecentSearchUi
import com.nendo.argosy.ui.quickmenu.SearchResultsPreview
import com.nendo.argosy.ui.quickmenu.SearchTabState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class QuickMenuSearchShownTest {

    private fun game(id: Long) = QuickMenuGameUi(
        id = id,
        title = "Game $id",
        platformId = 1,
        platformSlug = "snes",
        platformName = "SNES",
        coverPath = null,
        backdropPath = null,
        backdropIsScreenshotOrArt = false,
        year = 1994,
        developer = null,
        genre = "Adventure",
        rating = null,
        description = null,
        isDownloaded = true,
        needsInstall = false,
        isFavorite = false,
        playTimeMinutes = 85,
        lastPlayed = Instant.ofEpochMilli(5_000),
        addedAt = Instant.EPOCH
    )

    private val searched = SearchTabState(
        recentSearches = listOf(RecentSearchUi("zelda", 2, emptyList()), RecentSearchUi("rpg", 3, emptyList())),
        isLoaded = true
    )

    private val unsearched = SearchTabState(recentlyAdded = listOf(game(5), game(6), game(7)), isLoaded = true)

    @Test
    fun `the field holds focus at index zero and shows no query`() {
        val shown = quickMenuSearchShown(searched, results = null, focusIndex = 0)

        assertTrue(shown.fieldFocused)
        assertEquals("", shown.query)
        assertTrue(shown.games.isEmpty())
        assertNull(shown.resultCount)
    }

    @Test
    fun `a focused recent search fills the field and shows its results as covers that take no focus`() {
        val results = SearchResultsPreview("rpg", listOf(game(1), game(2), game(3)))

        val shown = quickMenuSearchShown(searched, results, focusIndex = 2)

        assertEquals("rpg", shown.query)
        assertEquals(1, shown.focusedRecent)
        assertEquals(listOf(1L, 2L, 3L), shown.games.map { it.id })
        assertEquals(3, shown.resultCount)
        assertFalse(shown.gamesFocusable)
        assertEquals(-1, shown.focusedGame)
        assertFalse(shown.isSearching)
    }

    @Test
    fun `results still loading show no covers and no count`() {
        val shown = quickMenuSearchShown(searched, SearchResultsPreview("zelda", null), focusIndex = 1)

        assertTrue(shown.isSearching)
        assertTrue(shown.games.isEmpty())
        assertNull(shown.resultCount)
    }

    @Test
    fun `results of another query are not shown under the focused one`() {
        val stale = SearchResultsPreview("zelda", listOf(game(1)))

        val shown = quickMenuSearchShown(searched, stale, focusIndex = 2)

        assertTrue(shown.games.isEmpty())
        assertNull(shown.resultCount)
        assertFalse(shown.isSearching)
    }

    @Test
    fun `with nothing searched the recently added games are the grid and take focus`() {
        val shown = quickMenuSearchShown(unsearched, results = null, focusIndex = 2)

        assertTrue(shown.gamesFocusable)
        assertEquals(listOf(5L, 6L, 7L), shown.games.map { it.id })
        assertEquals(1, shown.focusedGame)
        assertEquals(-1, shown.focusedRecent)
        assertEquals("", shown.query)
    }

    @Test
    fun `a quick menu game keeps its facts on the games view`() {
        val mapped = game(9).toGamesViewGame()

        assertEquals(9L, mapped.id)
        assertEquals("SNES", mapped.platformName)
        assertEquals(1994, mapped.details.releaseYear)
        assertEquals("Adventure", mapped.details.genre)
        assertEquals(85, mapped.details.playTimeMinutes)
        assertEquals(5_000L, mapped.details.lastPlayedEpochMilli)
        assertTrue(mapped.isDownloaded)
    }
}
