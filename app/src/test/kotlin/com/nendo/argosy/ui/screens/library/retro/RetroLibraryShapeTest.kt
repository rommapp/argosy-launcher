package com.nendo.argosy.ui.screens.library.retro

import com.nendo.argosy.data.preferences.GridDensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroLibraryShapeTest {

    private val bars = 73

    private fun page(width: Int, height: Int) = RetroLibraryShape(width, height - bars)

    @Test
    fun `a 640 by 360 page has the drawn layout`() {
        val shape = page(640, 360)

        assertEquals(8 to 4, shape.columns to shape.rows)
        assertEquals(10, shape.listRows)
        assertEquals(170 to 454, shape.gamesLeft to shape.gamesWidth)
        assertEquals(204 to 204, shape.listHeight to shape.gamesHeight)
        assertEquals(listOf(172, 188, 610), listOf(shape.ticksLeft, shape.tilesLeft, shape.barLeft))
    }

    @Test
    fun `other pages give or take columns and rows`() {
        assertEquals(5 to 4, page(480, 360).let { it.columns to it.rows })
        assertEquals(4 to 4, page(413, 360).let { it.columns to it.rows })
        assertEquals(8 to 6, page(640, 480).let { it.columns to it.rows })
        assertEquals(11 to 4, page(800, 360).let { it.columns to it.rows })
        assertEquals(3, page(640, 340).rows)
    }

    @Test
    fun `on a narrow page the console names get the room no cover fits in`() {
        val shape = page(413, 360)

        assertEquals(143, shape.listWidth)
        assertEquals(4, shape.columns)
        GridDensity.entries.forEach { density ->
            val sized = RetroLibraryShape(413, 360 - bars, density = density)
            assertTrue("$density", sized.listWidth in 106..146)
        }
    }

    @Test
    fun `the covers stay between the letter ticks and the scrollbar`() {
        listOf(413 to 360, 480 to 360, 640 to 360, 640 to 480, 800 to 360).forEach { (width, height) ->
            val shape = page(width, height)
            assertTrue("$width", shape.ticksLeft > shape.gamesLeft)
            assertTrue("$width", shape.ticksLeft + TICKS_WIDTH <= shape.tilesLeft)
            assertTrue("$width", shape.tilesLeft + shape.tilesWidth <= shape.barLeft)
            assertTrue("$width", shape.tilesTop + shape.tilesHeight <= shape.gamesTop + shape.gamesHeight)
        }
    }

    @Test
    fun `an upright page has the consoles over the preview, and then the games on the whole width`() {
        val landing = RetroLibraryShape(360, 800 - bars, onLanding = true)
        assertTrue(landing.showsList)
        assertEquals(landing.innerWidth, landing.listWidth)
        assertTrue(landing.windowTop + landing.listHeight < landing.gamesTop)
        assertTrue(landing.gamesTop + landing.gamesHeight < landing.infoTop)

        val games = RetroLibraryShape(360, 800 - bars)
        assertTrue(!games.showsList)
        assertEquals(games.innerWidth, games.gamesWidth)
        assertEquals(3, games.columns)
    }

    @Test
    fun `the size chosen for the Library changes the covers on both pages`() {
        fun columns(width: Int, height: Int) = GridDensity.entries.map {
            RetroLibraryShape(width, height - bars, density = it).columns
        }

        assertEquals(listOf(8, 8, 6), columns(640, 360))
        assertEquals(listOf(4, 3, 2), columns(360, 800))
    }

    @Test
    fun `the grid moves only as far as the focused row needs`() {
        assertEquals(2, firstRowShowing(first = 2, row = 4, shown = 4, count = 20))
        assertEquals(3, firstRowShowing(first = 2, row = 6, shown = 4, count = 20))
        assertEquals(1, firstRowShowing(first = 2, row = 1, shown = 4, count = 20))
        assertEquals(16, firstRowShowing(first = 18, row = 19, shown = 4, count = 20))
        assertEquals(0, firstRowShowing(first = 5, row = 1, shown = 4, count = 2))
    }

    @Test
    fun `covers are ready one row past the partly visible ones`() {
        assertEquals(0..5, rowsAround(first = 0, shown = 4, count = 20))
        assertEquals(4..10, rowsAround(first = 5, shown = 4, count = 20))
        assertEquals(15..19, rowsAround(first = 16, shown = 4, count = 20))
        assertTrue(rowsAround(first = 0, shown = 4, count = 0).isEmpty())
    }

    @Test
    fun `a last row that isn't full counts as a row`() {
        assertEquals(0, rowCount(0, 8))
        assertEquals(1, rowCount(8, 8))
        assertEquals(2, rowCount(9, 8))
    }

    @Test
    fun `a tap on a tick finds its label`() {
        listOf(RetroTicks(26, 192), RetroTicks(60, 192)).forEach { ticks ->
            (0 until ticks.count).forEach { assertEquals(it, ticks.indexAt(ticks.topOf(it) + ticks.side / 2)) }
            assertTrue(ticks.topOf(ticks.count - 1) + ticks.side <= ticks.height)
            assertEquals(ticks.count - 1, ticks.indexAt(ticks.height + 20))
        }
        assertNull(RetroTicks(0, 192).indexAt(5))
    }

    @Test
    fun `text breaks at spaces, and anywhere in scripts without them`() {
        assertEquals(listOf("Add games", "to your", "folder"), wrapText("Add games to your folder") { it.length <= 9 })
        assertEquals(listOf("正在", "加载"), wrapText("正在加载") { it.length <= 2 })
        assertEquals(listOf("a", "extraordinary", "b"), wrapText("a extraordinary b") { it.length <= 5 })
        assertEquals(emptyList<String>(), wrapText("") { true })
    }
}
