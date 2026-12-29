package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.core.input.GrabbedPad
import org.junit.Assert.assertEquals
import org.junit.Test

class SeatsHeldByTest {

    private val deviceIds = mapOf("a" to 11, "c" to 13)

    private fun pad(player: Int, descriptor: String, builtIn: Boolean = false) =
        GrabbedPad(player, 0x57e, 0x2009, descriptor, "pad $descriptor", builtIn)

    private fun seats(vararg pads: GrabbedPad) = seatsHeldBy(pads.toList()) { deviceIds[it] }

    @Test
    fun `the remaining players keep their ports and the lost seat stays open`() {
        val seats = seats(pad(3, "c"), pad(1, "a"), pad(4, "d", builtIn = true))

        assertEquals(listOf("1406:8201:a", null, "1406:8201:c", "1406:8201:d"), seats.map { it?.controllerId })
        assertEquals(true, seats[3]?.builtIn)
    }

    @Test
    fun `each seat carries the android device behind its pad for its icon`() {
        val seats = seats(pad(1, "a"), pad(3, "c"), pad(4, "d"))

        assertEquals(listOf(11, null, 13, null), seats.map { it?.deviceId })
    }

    @Test
    fun `a Joy-Con pair carries both halves' devices`() {
        val pair = seats(GrabbedPad(1, 0x57e, 0x200e, "a+c", "pair", false)).first()

        assertEquals(11 to 13, pair?.deviceId to pair?.otherHalfDeviceId)
    }

    @Test
    fun `a pad with no seat yet takes no port`() {
        assertEquals(List(4) { null }, seats(pad(0, "a")))
    }
}
