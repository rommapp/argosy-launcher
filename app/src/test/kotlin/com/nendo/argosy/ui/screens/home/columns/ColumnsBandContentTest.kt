package com.nendo.argosy.ui.screens.home.columns

import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ColumnsBandContentTest {

    private fun game(id: Long) = HomeGameUi(
        id = id,
        title = "Game $id",
        platformId = 1L,
        platformSlug = "snes",
        platformDisplayName = "Super Nintendo",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true
    )

    private fun content(columnId: String, index: Int, gameId: Long = index.toLong()) = ColumnsBandContent(
        columnId = columnId,
        itemIndex = index,
        item = HomeRowItem.Game(game(gameId)),
        progress = null,
        friends = emptyList()
    )

    @Test
    fun `stepping down a column brings the cover in from above`() {
        assertEquals(-1, bandCoverEntry(content("a", 1), content("a", 2)))
    }

    @Test
    fun `stepping up a column brings the cover in from below`() {
        assertEquals(1, bandCoverEntry(content("a", 2), content("a", 1)))
    }

    @Test
    fun `the same row of one column keeps the entry from above`() {
        assertEquals(-1, bandCoverEntry(content("a", 2, gameId = 7L), content("a", 2, gameId = 8L)))
    }

    @Test
    fun `changing column brings the cover in from above whichever rows are involved`() {
        assertEquals(-1, bandCoverEntry(content("a", 3), content("b", 0)))
        assertEquals(-1, bandCoverEntry(content("a", 0), content("b", 3)))
    }

    @Test
    fun `the first cover enters from above`() {
        assertEquals(-1, bandCoverEntry(null, content("a", 0)))
        assertEquals(-1, bandCoverEntry(content("a", 0), null))
    }

    @Test
    fun `the band keys on the game, not on where it sits`() {
        assertEquals(content("a", 0, gameId = 5L).key, content("b", 4, gameId = 5L).key)
        assertNotEquals(content("a", 0, gameId = 5L).key, content("a", 0, gameId = 6L).key)
    }

    @Test
    fun `a game shows its own title and no subtitle`() {
        val shown = content("a", 0, gameId = 9L)

        assertEquals("Game 9", shown.title)
        assertEquals(null, shown.subtitle)
        assertEquals(9L, shown.game?.id)
    }
}
