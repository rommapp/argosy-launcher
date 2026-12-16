package com.nendo.argosy.ui.gamesview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesViewNavigatorTest {

    private class Host(
        override val jumpLabels: List<String> = listOf("A", "B", "C"),
        override var currentJumpLabel: String = "B",
        override val hasSwitcher: Boolean = true,
        override val hasViewButton: Boolean = true,
        override val hasActionButton: Boolean = false,
        var gamesMove: Boolean = false
    ) : GamesViewNavHost {
        override var focus = GamesViewFocus()
        val jumps = mutableListOf<String>()

        override fun moveGames(direction: GamesViewDirection): Boolean = gamesMove

        override fun jumpTo(label: String) {
            jumps += label
            currentJumpLabel = label
        }
    }

    private fun navigator(host: Host) = GamesViewNavigator(host)

    @Test
    fun `a move the games take stays on the games`() {
        val host = Host(gamesMove = true)

        assertTrue(navigator(host).move(GamesViewDirection.LEFT))

        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `left from the first column enters the jump list on the current label`() {
        val host = Host()

        assertTrue(navigator(host).move(GamesViewDirection.LEFT))

        assertEquals(GamesViewFocus(GamesViewRegion.JUMP_LIST, 1), host.focus)
    }

    @Test
    fun `left stays with the app when the set has too few labels for a jump list`() {
        val host = Host(jumpLabels = listOf("A"))

        assertFalse(navigator(host).move(GamesViewDirection.LEFT))

        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `up and down on the jump list jump at once and stop at the ends`() {
        val host = Host()
        val navigator = navigator(host)
        navigator.move(GamesViewDirection.LEFT)

        assertTrue(navigator.move(GamesViewDirection.DOWN))
        assertTrue(navigator.move(GamesViewDirection.DOWN))
        assertTrue(navigator.move(GamesViewDirection.UP))

        assertEquals(listOf("C", "B"), host.jumps)
        assertEquals(GamesViewFocus(GamesViewRegion.JUMP_LIST, 1), host.focus)
    }

    @Test
    fun `right and confirm leave the jump list, and left past it belongs to the app`() {
        val host = Host()
        val navigator = navigator(host)

        navigator.move(GamesViewDirection.LEFT)
        assertFalse(navigator.move(GamesViewDirection.LEFT))
        assertEquals(GamesViewRegion.JUMP_LIST, host.focus.region)

        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.GAMES, host.focus.region)

        navigator.move(GamesViewDirection.LEFT)
        assertEquals(GamesViewConfirm.CONSUMED, navigator.confirm())
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `up from the top row reaches the switcher, then the view button, and down returns`() {
        val host = Host()
        val navigator = navigator(host)

        assertTrue(navigator.move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.SWITCHER, host.focus.region)
        assertEquals(GamesViewConfirm.SWITCHER, navigator.confirm())

        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.VIEW_BUTTON, host.focus.region)
        assertEquals(GamesViewConfirm.VIEW, navigator.confirm())

        assertTrue(navigator.move(GamesViewDirection.LEFT))
        assertEquals(GamesViewRegion.SWITCHER, host.focus.region)

        assertTrue(navigator.move(GamesViewDirection.DOWN))
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `a set with no switcher goes straight to the view button`() {
        val host = Host(hasSwitcher = false)
        val navigator = navigator(host)

        navigator.move(GamesViewDirection.UP)

        assertEquals(GamesViewRegion.VIEW_BUTTON, host.focus.region)
        assertFalse(navigator.move(GamesViewDirection.LEFT))
    }

    @Test
    fun `the action button sits between the switcher and the view button`() {
        val host = Host(hasActionButton = true)
        val navigator = navigator(host)

        navigator.move(GamesViewDirection.UP)
        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.ACTION_BUTTON, host.focus.region)
        assertEquals(GamesViewConfirm.ACTION, navigator.confirm())

        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.VIEW_BUTTON, host.focus.region)

        assertTrue(navigator.move(GamesViewDirection.LEFT))
        assertEquals(GamesViewRegion.ACTION_BUTTON, host.focus.region)
    }

    @Test
    fun `a game set header with only the action button enters on it and keeps it at both ends`() {
        val host = Host(hasSwitcher = false, hasViewButton = false, hasActionButton = true)
        val navigator = navigator(host)

        assertTrue(navigator.move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.ACTION_BUTTON, host.focus.region)

        assertTrue(navigator.move(GamesViewDirection.RIGHT))
        assertEquals(GamesViewRegion.ACTION_BUTTON, host.focus.region)
        assertFalse(navigator.move(GamesViewDirection.LEFT))

        assertTrue(navigator.move(GamesViewDirection.DOWN))
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `a header with no stops leaves up from the top row to the app`() {
        val host = Host(hasSwitcher = false, hasViewButton = false)

        assertFalse(navigator(host).move(GamesViewDirection.UP))
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
    }

    @Test
    fun `back returns to the games once and is not consumed on them`() {
        val host = Host()
        val navigator = navigator(host)
        navigator.move(GamesViewDirection.UP)

        assertTrue(navigator.back())
        assertEquals(GamesViewRegion.GAMES, host.focus.region)
        assertFalse(navigator.back())
        assertEquals(GamesViewConfirm.GAME, navigator.confirm())
    }

    @Test
    fun `right and down past the games are not handled`() {
        val navigator = navigator(Host())

        assertFalse(navigator.move(GamesViewDirection.RIGHT))
        assertFalse(navigator.move(GamesViewDirection.DOWN))
    }
}
