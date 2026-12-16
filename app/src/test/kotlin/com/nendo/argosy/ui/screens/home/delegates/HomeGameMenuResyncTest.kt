package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGameMenuResyncTest {

    private val game = homeGame(isRommGame = false)

    private fun rows(serverState: ServerState, onPlatformRow: Boolean = true) =
        homeOptionRows(homeMenuState(game, serverState, onPlatformRow), game)

    @Test
    fun `a platform row offers resync platform with a configured server`() {
        assertTrue(rows(ServerState.ONLINE).single { it.id == GameOptionId.RESYNC_PLATFORM }.isEnabled)
    }

    @Test
    fun `resync platform is shown disabled while the server is offline`() {
        assertFalse(rows(ServerState.CONFIGURED_OFFLINE).single { it.id == GameOptionId.RESYNC_PLATFORM }.isEnabled)
    }

    @Test
    fun `a platform row never offers resync platform without a server`() {
        assertFalse(rows(ServerState.NOT_CONFIGURED).any { it.id == GameOptionId.RESYNC_PLATFORM })
    }

    @Test
    fun `resync platform belongs to platform rows alone`() {
        assertFalse(rows(ServerState.ONLINE, onPlatformRow = false).any { it.id == GameOptionId.RESYNC_PLATFORM })
    }

    @Test
    fun `the menu is one row shorter without a server`() {
        assertEquals(rows(ServerState.ONLINE).size - 1, rows(ServerState.NOT_CONFIGURED).size)
    }
}
