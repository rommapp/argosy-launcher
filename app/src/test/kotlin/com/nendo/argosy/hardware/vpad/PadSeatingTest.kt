package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.libretro.SeatPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PadSeatingTest {

    private val pads = mutableListOf<SourcePad>()
    private val policy = SeatPolicy { pads.map { it.facts() } }
    private val handheld = pad("1:1:own", builtIn = true)
    private val external = pad("2:2:ext")

    private fun pad(id: String, builtIn: Boolean = false) =
        SourcePad(id.substringAfterLast(':'), id, id, builtIn, mutableListOf(), hasSelect = true)

    private fun settle() {
        policy.releaseDisconnected(pads.mapTo(mutableSetOf()) { it.controllerId })
        val changes = PadSeating.changes(pads, policy::seatOf)
        changes.leaving.forEach { it.player = 0 }
        changes.moving.forEach { (pad, player) -> pad.player = player }
    }

    @Test
    fun `the handheld gives player one back when the pad saved there returns`() {
        policy.setSavedOrder(mapOf(external.controllerId to 0))
        pads += handheld
        settle()
        assertEquals(1, handheld.player)

        pads += external
        settle()

        assertEquals(1, external.player)
        assertEquals(0, handheld.player)
    }

    @Test
    fun `a pad without a seat keeps its player while nobody else needs it`() {
        pads += handheld
        handheld.player = 2

        val changes = PadSeating.changes(pads, policy::seatOf)

        assertTrue(changes.leaving.isEmpty())
        assertTrue(changes.moving.isEmpty())
    }

    @Test
    fun `a pad already on its player stays as it is`() {
        policy.setSavedOrder(mapOf(external.controllerId to 0))
        pads += external
        settle()

        assertTrue(PadSeating.changes(pads, policy::seatOf).moving.isEmpty())
    }

    @Test
    fun `pads alike get ids apart, the first the one Android would give it`() {
        val first = PadSeating.freeId(0x0f0d, 0x00c1, "", "abc", emptyList())
        val second = PadSeating.freeId(0x0f0d, 0x00c1, "", "abc", listOf(first))

        assertEquals("3853:193:abc", first)
        assertEquals("3853:193:${InputDescriptor.of(0x0f0d, 0x00c1, nonce = 1)}", second)
    }
}
