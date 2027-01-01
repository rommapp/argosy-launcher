package com.nendo.argosy.ui.screens.music.retro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroShelfLayoutTest {

    private val sizes = listOf(640 to 287, 480 to 287, 640 to 407, 413 to 287, 640 to 267)

    @Test
    fun `the window ends above the bottom bar on every screen and never touches the shelf`() {
        sizes.forEach { (width, height) ->
            val layout = RetroShelfLayout(width, height)

            assertEquals(height - WINDOW_GAP, layout.windowTop + layout.windowHeight)
            assertTrue(layout.plankTop + PLANK_HEIGHT <= layout.windowTop)
            assertTrue(layout.windowHeight >= 100)
            assertTrue(ShelfPlace(0f, layout).top > 24)
        }
    }

    @Test
    fun `covers are as large as the page has room for`() {
        assertEquals(ShelfSize.LARGE, RetroShelfLayout(640, 287).size)
        assertEquals(ShelfSize.SMALL, RetroShelfLayout(640, 267).size)
        assertEquals(ShelfSize.LARGE, RetroShelfLayout(360, 560).size)
        assertEquals(ShelfSize.HUGE, RetroShelfLayout(360, 727).size)
    }

    @Test
    fun `an upright page shows the record and a part of both neighbours`() {
        listOf(560, 610, 727, 880).forEach { height ->
            val layout = RetroShelfLayout(360, height)
            val (before, focused, after) = listOf(-1f, 0f, 1f).map { ShelfPlace(it, layout) }

            assertTrue(before.left + before.side > 0)
            assertTrue(focused.left + focused.side + focused.recordOut <= after.left)
            assertTrue(after.left < layout.width)
            assertTrue(focused.top > 36)
            assertTrue(layout.windowTop + layout.windowHeight <= height - WINDOW_GAP)
        }
    }

    @Test
    fun `sleeves at rest stand beside each other without overlapping`() {
        (sizes + listOf(360 to 560, 360 to 727)).forEach { (width, height) ->
            val layout = RetroShelfLayout(width, height)
            val places = (-3..3).map { ShelfPlace(it.toFloat(), layout) }

            places.zipWithNext { left, right -> assertTrue(left.left + left.side <= right.left) }
            assertEquals(1, places.count { it.standsOut })
        }
    }

    @Test
    fun `a tap finds the sleeve under it`() {
        val place = ShelfPlace(0f, RetroShelfLayout(640, 287))

        assertTrue(place.holds(place.left, place.top))
        assertFalse(place.holds(place.left + place.side, place.top))
        assertFalse(place.holds(place.left, place.top + place.side))
    }

    @Test
    fun `a shelf that loops goes round its ends and names each sleeve once`() {
        val layout = RetroShelfLayout(640, 287)

        assertEquals(listOf(0, 1, 7, 2, 6), layout.around(focus = 0, count = 8, loops = true).take(5))
        assertEquals(8, layout.around(focus = 0, count = 8, loops = true).size)
        assertEquals(listOf(0, 1, 2), layout.around(focus = 0, count = 3, loops = false))
        assertEquals(emptyList<Int>(), layout.around(focus = 0, count = 0, loops = true))
    }

    @Test
    fun `steps go the short way round only when the shelf loops`() {
        assertEquals(-1, stepsBetween(focus = 0, index = 9, count = 10, loops = true))
        assertEquals(1, stepsBetween(focus = 9, index = 0, count = 10, loops = true))
        assertEquals(9, stepsBetween(focus = 0, index = 9, count = 10, loops = false))
        assertEquals(0, stepsBetween(focus = 4, index = 4, count = 10, loops = true))
    }

    @Test
    fun `tabs fill the room, and the widest give way when it is short`() {
        assertEquals(listOf(30, 40, 30), sharedWidths(listOf(20, 30, 20), room = 100))
        assertEquals(listOf(20, 35, 35), sharedWidths(listOf(20, 90, 60), room = 90))
        assertEquals(101, sharedWidths(listOf(20, 30, 20), room = 101).sum())
        assertEquals(listOf(0, 0), sharedWidths(listOf(5, 5), room = -3))
        assertEquals(emptyList<Int>(), sharedWidths(emptyList(), room = 50))
    }

    @Test
    fun `the header's tabs end before its buttons`() {
        listOf(640, 480, 413).forEach { width ->
            val header = RetroHeaderLayout(width, natural = listOf(60, 50, 52, 44, 50), buttons = 2)

            assertTrue(header.tabLefts.last() < header.buttonLefts.first())
            assertEquals(0, header.tabAt(header.left))
            assertEquals(4, header.tabAt(header.tabLefts.last() - 1))
            assertNull(header.tabAt(header.buttonLefts.first()))
            assertEquals(1, header.buttonAt(header.buttonLefts.last()))
        }
    }

    @Test
    fun `words wrap at spaces and a long word breaks inside`() {
        val fits = { text: String -> text.length <= 6 }

        assertEquals(listOf("one", "two", "three four"), wrapWords("one two three four", most = 3) { it.length <= 5 })
        assertEquals(listOf("one", "two"), wrapWords("one two", most = 4) { it.length <= 3 })
        assertEquals(listOf("abcdef", "ghi"), wrapWords("abcdefghi", most = 4, fits = fits))
        assertEquals(listOf("short"), wrapWords(" short ", most = 1, fits = fits))
        assertEquals(emptyList<String>(), wrapWords("", most = 2, fits = fits))
    }

    @Test
    fun `the track list keeps the focused row in view and a drag stays inside the list`() {
        val rows = RetroTrackRows(width = 386, height = 276, count = 40, hasFacts = false, withArtist = false)

        assertEquals(0, rows.first(focus = 0, dragged = 0))
        assertTrue(20 in rows.first(20, 0) until rows.first(20, 0) + rows.shown)
        assertEquals(40 - rows.shown, rows.first(focus = 39, dragged = 0))
        assertEquals(40 - rows.shown, rows.first(focus = 0, dragged = 500))
        assertEquals(0, rows.first(focus = 39, dragged = -500))
    }

    @Test
    fun `a tap on the track list finds a row and nothing outside the rows`() {
        val rows = RetroTrackRows(width = 386, height = 276, count = 3, hasFacts = true, withArtist = true)

        assertNull(rows.rowAt(rows.top - 1, first = 0))
        assertEquals(0, rows.rowAt(rows.top, first = 0))
        assertEquals(2, rows.rowAt(rows.top + 2 * rows.pitch, first = 0))
        assertNull(rows.rowAt(rows.top + 3 * rows.pitch, first = 0))
        assertEquals(1, rows.moveAt(rows.right - 1))
        assertEquals(-1, rows.moveAt(rows.right - 30))
        assertNull(rows.moveAt(100))
    }
}
