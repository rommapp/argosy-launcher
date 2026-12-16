package com.nendo.argosy.ui.gamesview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesViewTravelTest {

    private fun vertical(index: Int, direction: GamesViewDirection, count: Int = 10, lanes: Int = 4) =
        gamesViewLaneMove(index, count, lanes, direction, horizontal = false)

    private fun horizontal(index: Int, direction: GamesViewDirection, count: Int = 10, lanes: Int = 3) =
        gamesViewLaneMove(index, count, lanes, direction, horizontal = true)

    @Test
    fun `a vertical grid steps within a row and stops at its two ends`() {
        assertEquals(2, vertical(1, GamesViewDirection.RIGHT))
        assertEquals(0, vertical(1, GamesViewDirection.LEFT))
        assertNull(vertical(0, GamesViewDirection.LEFT))
        assertNull(vertical(3, GamesViewDirection.RIGHT))
        assertNull(vertical(4, GamesViewDirection.LEFT))
        assertNull(vertical(9, GamesViewDirection.RIGHT))
    }

    @Test
    fun `a vertical grid moves a row at a time and lands on the last game of a short last row`() {
        assertEquals(5, vertical(1, GamesViewDirection.DOWN))
        assertEquals(1, vertical(5, GamesViewDirection.UP))
        assertNull(vertical(2, GamesViewDirection.UP))
        assertEquals(9, vertical(7, GamesViewDirection.DOWN))
        assertNull(vertical(9, GamesViewDirection.DOWN))
        assertNull(vertical(8, GamesViewDirection.DOWN))
    }

    @Test
    fun `a horizontal grid steps within a column and travels a column at a time`() {
        assertEquals(1, horizontal(0, GamesViewDirection.DOWN))
        assertNull(horizontal(2, GamesViewDirection.DOWN))
        assertNull(horizontal(3, GamesViewDirection.UP))
        assertEquals(4, horizontal(1, GamesViewDirection.RIGHT))
        assertEquals(1, horizontal(4, GamesViewDirection.LEFT))
        assertNull(horizontal(1, GamesViewDirection.LEFT))
        assertEquals(9, horizontal(8, GamesViewDirection.RIGHT))
        assertNull(horizontal(9, GamesViewDirection.RIGHT))
        assertNull(horizontal(9, GamesViewDirection.DOWN))
    }

    @Test
    fun `a list is one lane and an empty set goes nowhere`() {
        assertEquals(1, vertical(0, GamesViewDirection.DOWN, lanes = 1))
        assertNull(vertical(0, GamesViewDirection.RIGHT, lanes = 1))
        assertNull(vertical(0, GamesViewDirection.LEFT, lanes = 1))
        assertNull(vertical(0, GamesViewDirection.DOWN, count = 0))
    }

    @Test
    fun `an index past the set is read as its last game`() {
        assertEquals(1, vertical(40, GamesViewDirection.UP, count = 6))
    }

    @Test
    fun `masonry picks the nearest overlapping cell and falls back to the column count up and down`() {
        val cells = listOf(
            GamesViewCellBounds(gameIndex = 0, left = 0, top = 0, right = 100, bottom = 150),
            GamesViewCellBounds(gameIndex = 1, left = 110, top = 0, right = 210, bottom = 100),
            GamesViewCellBounds(gameIndex = 2, left = 110, top = 110, right = 210, bottom = 260)
        )

        assertEquals(1, gamesViewMasonryMove(cells, 0, GamesViewDirection.RIGHT, columns = 2, gamesCount = 9))
        assertEquals(2, gamesViewMasonryMove(cells, 1, GamesViewDirection.DOWN, columns = 2, gamesCount = 9))
        assertNull(gamesViewMasonryMove(cells, 0, GamesViewDirection.LEFT, columns = 2, gamesCount = 9))
        assertEquals(4, gamesViewMasonryMove(cells, 2, GamesViewDirection.DOWN, columns = 2, gamesCount = 9))
        assertNull(gamesViewMasonryMove(cells, 7, GamesViewDirection.DOWN, columns = 2, gamesCount = 9))
    }

    @Test
    fun `a group jump names the neighbouring label and stops at either end`() {
        val labels = listOf("Inst", "Favs", "Rest")

        assertEquals("Favs", gamesViewAdjacentJumpLabel(labels, "Inst", 1))
        assertEquals("Inst", gamesViewAdjacentJumpLabel(labels, "Favs", -1))
        assertNull(gamesViewAdjacentJumpLabel(labels, "Inst", -1))
        assertNull(gamesViewAdjacentJumpLabel(labels, "Rest", 1))
        assertEquals("Inst", gamesViewAdjacentJumpLabel(labels, "", 1))
        assertNull(gamesViewAdjacentJumpLabel(emptyList(), "", 1))
    }

    private class Host(override val hasSwitcher: Boolean, override val hasViewButton: Boolean) : GamesViewNavHost {
        override var focus = GamesViewFocus()
        override val jumpLabels: List<String> = emptyList()
        override val currentJumpLabel: String = ""
        override fun moveGames(direction: GamesViewDirection): Boolean = false
        override fun jumpTo(label: String) = Unit
    }

    @Test
    fun `a host with no view button never focuses one`() {
        val host = Host(hasSwitcher = true, hasViewButton = false)
        val navigator = GamesViewNavigator(host)

        assertTrue(navigator.move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.SWITCHER, host.focus.region)
        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.SWITCHER, host.focus.region)
    }

    @Test
    fun `up from the games goes nowhere when the header has neither stop`() {
        val host = Host(hasSwitcher = false, hasViewButton = false)

        assertFalse(GamesViewNavigator(host).move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `a host with only the view button still reaches it`() {
        val host = Host(hasSwitcher = false, hasViewButton = true)

        assertTrue(GamesViewNavigator(host).move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.VIEW_BUTTON, host.focus.region)
    }
}
