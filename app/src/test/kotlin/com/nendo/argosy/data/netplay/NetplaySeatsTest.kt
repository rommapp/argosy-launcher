package com.nendo.argosy.data.netplay

import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.libretro.ui.NetplaySectionAction
import com.nendo.argosy.libretro.ui.NetplaySectionSession
import com.nendo.argosy.libretro.ui.netplaySectionActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NetplaySeatsTest {

    @Test
    fun `a single-player game has one seat`() {
        assertEquals(1, netplaySeats("1"))
        assertEquals(1, netplaySeats(" 1 "))
    }

    @Test
    fun `other player counts get two seats`() {
        listOf("1-2", "2", "1-4", "8+", null, "", "unknown").forEach {
            assertEquals("$it", 2, netplaySeats(it))
        }
    }

    @Test
    fun `whoever plays can pass and only a spectating host can take back`() {
        val pass = NetplaySectionAction.PassController
        val take = NetplaySectionAction.TakeController
        assertEquals(listOf(pass), seatActions(NetplayMenuRole.Host, NetplaySeat.PLAYING))
        assertEquals(listOf(take), seatActions(NetplayMenuRole.Host, NetplaySeat.SPECTATING))
        assertEquals(listOf(pass), seatActions(NetplayMenuRole.Guest, NetplaySeat.PLAYING))
        assertEquals(emptyList<NetplaySectionAction>(), seatActions(NetplayMenuRole.Guest, NetplaySeat.SPECTATING))
        assertEquals(emptyList<NetplaySectionAction>(), seatActions(NetplayMenuRole.Host, null))
    }

    @Test
    fun `nothing to pass while nobody is connected`() {
        val actions = netplaySectionActions(
            NetplaySectionSession(true, NetplayMenuRole.Host, false, peerConnected = false, NetplaySeat.PLAYING)
        )
        assertFalse(NetplaySectionAction.PassController in actions)
    }

    private fun seatActions(role: NetplayMenuRole, seat: NetplaySeat?): List<NetplaySectionAction> =
        netplaySectionActions(NetplaySectionSession(true, role, false, peerConnected = true, seat))
            .filter { it == NetplaySectionAction.PassController || it == NetplaySectionAction.TakeController }
}
