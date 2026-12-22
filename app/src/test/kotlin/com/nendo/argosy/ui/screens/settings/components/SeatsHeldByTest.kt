package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.core.input.GrabbedPad
import org.junit.Assert.assertEquals
import org.junit.Test

class SeatsHeldByTest {

    private fun pad(player: Int, descriptor: String, builtIn: Boolean = false) =
        GrabbedPad(player, 0x57e, 0x2009, descriptor, "pad $descriptor", builtIn)

    @Test
    fun `the remaining players keep their ports and the lost seat stays open`() {
        val seats = seatsHeldBy(listOf(pad(3, "c"), pad(1, "a"), pad(4, "d", builtIn = true)))

        assertEquals(listOf("1406:8201:a", null, "1406:8201:c", "1406:8201:d"), seats.map { it?.controllerId })
        assertEquals(true, seats[3]?.builtIn)
    }

    @Test
    fun `a pad with no seat yet takes no port`() {
        assertEquals(List(4) { null }, seatsHeldBy(listOf(pad(0, "a"))))
    }
}
