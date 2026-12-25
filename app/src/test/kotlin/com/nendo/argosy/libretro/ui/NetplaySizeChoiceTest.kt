package com.nendo.argosy.libretro.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NetplaySizeChoiceTest {

    @Test
    fun `a room always fits somebody beside the host`() {
        val pair = NetplaySizeChoice(players = 2, spectators = 0, mostPlayers = 4)
        assertEquals(2, pair.withPlayers(-1).players)
        assertEquals(1, pair.withSpectators(1).withPlayers(-1).players)

        val solo = NetplaySizeChoice(players = 1, spectators = 1, mostPlayers = 1)
        assertEquals(1, solo.withSpectators(-1).spectators)
    }

    @Test
    fun `the game and the server set the upper limits`() {
        val full = NetplaySizeChoice(players = 4, spectators = 8, mostPlayers = 4)
        assertEquals(full, full.withPlayers(1).withSpectators(1))
    }
}
