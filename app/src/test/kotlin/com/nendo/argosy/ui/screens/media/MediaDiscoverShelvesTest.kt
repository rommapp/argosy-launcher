package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.screens.media.components.nearestRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDiscoverShelvesTest {

    private fun title(id: String, genres: String? = null) = MediaItemUi(
        itemId = id,
        title = id,
        posterUrl = "",
        backdropUrl = "",
        thumbUrl = "",
        genres = genres
    )

    private fun titles(count: Int, prefix: String, genres: String? = null) = List(count) { title("$prefix$it", genres) }

    private fun List<MediaShelfUi>.genre(name: String) = first { it.genre == name }

    private fun ids(shelf: MediaShelfUi) = shelf.items.map { it.itemId }

    @Test
    fun `favorites lead, then genres from the largest, then the other rows`() {
        val items = titles(7, "c", "Comedy") + titles(9, "a", "Action").map { it.copy(addedAtMillis = 5) } +
            title("fav").copy(isFavorite = true) + titles(6, "w", "Comedy").map { it.copy(played = true) }

        val rows = mediaDiscoverShelves(items, emptySet(), day = 1)

        assertEquals(
            listOf("FAVORITES", "GENREAction", "GENREComedy", "RECENTLY_ADDED", "WATCH_AGAIN"),
            rows.map { it.key }
        )
    }

    @Test
    fun `a genre row holds only titles not started or watched`() {
        val items = titles(6, "new", "Drama") + title("seen", "Drama").copy(played = true) +
            title("half", "Drama").copy(resumeTicks = 10) + title("show", "Drama").copy(isSeries = true)

        val row = mediaDiscoverShelves(items, startedIds = setOf("show"), day = 1).genre("Drama")

        assertEquals(titles(6, "new").map { it.itemId }.toSet(), ids(row).toSet())
    }

    @Test
    fun `two names for one genre share a row`() {
        val items = titles(3, "a", "Sci-Fi") + titles(3, "b", "Science Fiction, sci-fi") + titles(2, "c", "Sci-Fi & Fantasy")

        val rows = mediaDiscoverShelves(items, emptySet(), day = 1)

        assertEquals(listOf("Science Fiction"), rows.mapNotNull { it.genre })
        assertEquals(8, rows.genre("Science Fiction").items.size)
    }

    @Test
    fun `picks hold still through a day and change the next`() {
        val items = titles(40, "x", "Drama")
        fun picks(day: Long) = ids(mediaDiscoverShelves(items.shuffled(), emptySet(), day).genre("Drama"))

        assertEquals(picks(1), picks(1))
        assertNotEquals(picks(1), picks(2))
        assertEquals(20, picks(1).size)
    }

    @Test
    fun `a title shown in one genre comes last in the next`() {
        val items = titles(8, "both", "Action,Comedy") + titles(8, "action", "Action") + titles(7, "comedy", "Comedy")

        val comedy = ids(mediaDiscoverShelves(items, emptySet(), day = 1).genre("Comedy"))

        assertTrue(comedy.take(7).all { it.startsWith("comedy") })
    }

    @Test
    fun `a row comes around at both ends only on a fresh press`() {
        val row = MediaShelfUi(MediaShelfKind.WATCH_AGAIN, titles(3, "t"))

        assertEquals(2, row.stepped(-1, loops = true)?.focusedIndex)
        assertEquals(0, row.copy(focusedIndex = 2).stepped(1, loops = true)?.focusedIndex)
        assertNull(row.copy(focusedIndex = 2).stepped(1, loops = false))
        assertNull(row.copy(items = titles(1, "t")).stepped(1, loops = true))
    }

    @Test
    fun `stepping past an end carries on in the same direction`() {
        assertEquals(5, nearestRepeat(position = 4, index = 0, size = 5))
        assertEquals(-1, nearestRepeat(position = 0, index = 4, size = 5))
        assertEquals(9, nearestRepeat(position = 10, index = 4, size = 5))
        assertEquals(7, nearestRepeat(position = 7, index = 2, size = 5))
    }

    @Test
    fun `a new row above keeps focus on the same title, or at the top`() {
        val drama = MediaShelfUi(MediaShelfKind.GENRE, titles(6, "d"), genre = "Drama")
        val favorites = MediaShelfUi(MediaShelfKind.FAVORITES, titles(1, "d"))
        val state = MediaLibraryUiState(shelves = listOf(drama.copy(focusedIndex = 3)))

        val moved = state.withShelves(listOf(favorites, drama.copy(items = drama.items.drop(1))))
        assertEquals("d3", moved.focusedItem?.itemId)

        val atTop = state.copy(shelves = listOf(drama)).withShelves(listOf(favorites, drama))
        assertEquals(MediaShelfKind.FAVORITES, atTop.focusedShelf?.kind)
    }

    @Test
    fun `the landing page holds its place until its rows are known`() {
        val library = MediaLibraryUi(libraryId = "films", name = "Films", itemCount = 1)
        val waiting = MediaLibraryUiState(libraries = listOf(library), shelvesLoaded = false)

        assertEquals(MediaLibraryView.UP_NEXT, waiting.view)
        assertEquals(MediaLibraryView.POSTERS, waiting.withShelves(emptyList()).view)
        assertFalse(waiting.withShelves(null).shelvesLoaded)
    }
}
