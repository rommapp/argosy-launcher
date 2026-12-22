package com.nendo.argosy.libretro

import org.junit.Assert.assertEquals
import org.junit.Test

class SeatPolicySavedOrderTest {

    private val pads = mutableListOf(PadFacts("a", isBuiltIn = false), PadFacts("b", isBuiltIn = false))
    private val policy = SeatPolicy { pads }

    @Test
    fun `a saved seat moves the pad that claimed it to the next free seat`() {
        policy.claim(pads[1], isGamepad = true)
        policy.claim(pads[0], isGamepad = true)

        policy.setSavedOrder(mapOf("a" to 0))

        assertEquals(0, policy.seatOf("a"))
        assertEquals(1, policy.seatOf("b"))
    }

    @Test
    fun `two pads saved in swapped seats trade places`() {
        policy.claim(pads[0], isGamepad = true)
        policy.claim(pads[1], isGamepad = true)

        policy.setSavedOrder(mapOf("a" to 1, "b" to 0))

        assertEquals(1, policy.seatOf("a"))
        assertEquals(0, policy.seatOf("b"))
    }

    @Test
    fun `a released claim frees its seat and leaves the saved seats alone`() {
        policy.setSavedOrder(mapOf("a" to 0))
        policy.claim(pads[1], isGamepad = true)

        policy.releaseClaims(setOf("a", "b"))

        assertEquals(0, policy.seatOf("a"))
        assertEquals(null, policy.seatOf("b"))
    }

    @Test
    fun `a benched pad's input claims no seat until it is given one`() {
        policy.setBenched(setOf("b"))

        assertEquals(SeatPolicy.NO_SEAT, policy.claim(pads[1], isGamepad = true))
        assertEquals(null, policy.seatOf("b"))

        policy.takeSeat("b", 1)

        assertEquals(1, policy.claim(pads[1], isGamepad = true))
    }

    @Test
    fun `a built-in pad keeps player one beside a benched pad`() {
        val handheld = mutableListOf(PadFacts("builtin", isBuiltIn = true), PadFacts("b", isBuiltIn = false))
        val seating = SeatPolicy { handheld }
        seating.setBenched(setOf("b"))

        assertEquals(0, seating.claim(handheld[0], isGamepad = true))
    }

    @Test
    fun `a claim on a seat no saved pad holds stays put`() {
        policy.claim(pads[0], isGamepad = true)
        policy.claim(pads[1], isGamepad = true)

        policy.setSavedOrder(mapOf("c" to 2))

        assertEquals(0, policy.seatOf("a"))
        assertEquals(1, policy.seatOf("b"))
    }
}
