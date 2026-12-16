package com.nendo.argosy.ui.screens.music

import com.nendo.argosy.domain.model.MusicColumnKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicLibrarySearchTest {

    @Test
    fun `a title matches a query inside it whatever the case`() {
        assertTrue(musicSearchMatches("Chrono Trigger", "  TRIG "))
        assertFalse(musicSearchMatches("Chrono Trigger", "cross"))
    }

    @Test
    fun `a blank query matches nothing`() {
        assertFalse(musicSearchMatches("Chrono Trigger", "   "))
    }

    @Test
    fun `hits keep only columns of the searched kind`() {
        val columns = listOf(
            fixtureColumn(kind = MusicColumnKind.ALBUM, key = "album:road"),
            fixtureColumn(kind = MusicColumnKind.RECENT, key = "recent"),
            fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:road")
        )
        val hits = musicSearchHits(MusicSearchKind.ALBUMS, columns, "road")
        assertEquals(listOf("ALBUMS:album:road"), hits.map { it.key })
    }

    @Test
    fun `left and right stay inside a row`() {
        assertEquals(1, musicGridMove(listOf(5), 3, 0, dx = 1, dy = 0))
        assertNull(musicGridMove(listOf(5), 3, 2, dx = 1, dy = 0))
        assertNull(musicGridMove(listOf(5), 3, 3, dx = -1, dy = 0))
        assertNull(musicGridMove(listOf(5), 3, 4, dx = 1, dy = 0))
    }

    @Test
    fun `down onto a short last row lands on its last tile`() {
        assertEquals(4, musicGridMove(listOf(5), 3, 2, dx = 0, dy = 1))
        assertEquals(3, musicGridMove(listOf(5), 3, 0, dx = 0, dy = 1))
    }

    @Test
    fun `down from the last row and up from the first row leave the grid`() {
        assertNull(musicGridMove(listOf(5), 3, 4, dx = 0, dy = 1))
        assertNull(musicGridMove(listOf(5), 3, 1, dx = 0, dy = -1))
    }

    @Test
    fun `down crosses into the next group keeping the column`() {
        assertEquals(4, musicGridMove(listOf(4, 2), 3, 3, dx = 0, dy = 1))
        assertEquals(3, musicGridMove(listOf(3, 2), 3, 0, dx = 0, dy = 1))
        assertEquals(4, musicGridMove(listOf(3, 2), 3, 1, dx = 0, dy = 1))
        assertEquals(4, musicGridMove(listOf(3, 2), 3, 2, dx = 0, dy = 1))
        assertEquals(3, musicGridMove(listOf(3, 0, 2), 3, 0, dx = 0, dy = 1))
    }

    @Test
    fun `up crosses into the last row of the previous group`() {
        assertEquals(3, musicGridMove(listOf(4, 2), 3, 4, dx = 0, dy = -1))
        assertEquals(3, musicGridMove(listOf(4, 2), 3, 5, dx = 0, dy = -1))
    }

    @Test
    fun `an index outside every group moves nowhere`() {
        assertNull(musicGridMove(listOf(2), 3, 7, dx = 0, dy = 1))
        assertNull(musicGridMove(emptyList(), 3, 0, dx = 1, dy = 0))
    }
}
