package com.nendo.argosy.libretro

import com.nendo.argosy.data.local.entity.ControllerOrderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerSeatingTest {

    private val builtIn = SeatedPad("builtin", isBuiltIn = true)
    private val padA = SeatedPad("a", isBuiltIn = false)
    private val padB = SeatedPad("b", isBuiltIn = false)

    @Test
    fun `the same pads as last seated keep their seats`() {
        assertFalse(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA), setOf("builtin", "a")))
        assertFalse(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA, padB), setOf("builtin", "a", "b")))
    }

    @Test
    fun `the same pads prompt again once seats are stale`() {
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA), setOf("builtin", "a"), stale = true))
        assertFalse(ControllerSeating.shouldPromptForSeats(listOf(padA), setOf("a"), stale = true))
    }

    @Test
    fun `a built-in pad and a plugged-in pad never seated prompt`() {
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA), emptySet()))
    }

    @Test
    fun `a pad added since the last seating prompts`() {
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA, padB), setOf("builtin", "a")))
    }

    @Test
    fun `a pad swapped for another prompts`() {
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padB), setOf("builtin", "a")))
    }

    @Test
    fun `one pad fewer prompts while two or more remain`() {
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(padA, padB), setOf("builtin", "a", "b")))
    }

    @Test
    fun `one pad never prompts`() {
        assertFalse(ControllerSeating.shouldPromptForSeats(listOf(padA), setOf("builtin", "a")))
        assertFalse(ControllerSeating.shouldPromptForSeats(listOf(padA), emptySet()))
    }

    @Test
    fun `a lone pad becomes the whole saved order so the other pad returning prompts`() {
        assertEquals(padA, ControllerSeating.soloSeat(listOf(padA), setOf("builtin", "a")))
        assertEquals(null, ControllerSeating.soloSeat(listOf(padA), setOf("a")))
        assertEquals(null, ControllerSeating.soloSeat(listOf(builtIn, padA), setOf("a")))
        assertTrue(ControllerSeating.shouldPromptForSeats(listOf(builtIn, padA), setOf("a")))
    }

    @Test
    fun `docked launch pad takes player one from the built-in pad`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = true,
            launchPadId = "a",
            connected = listOf(builtIn, padA),
            seats = mapOf("builtin" to 0)
        )

        assertEquals(mapOf("a" to 0, "builtin" to 1), seats)
    }

    @Test
    fun `docked launch pad trades seats with the built-in pad`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = true,
            launchPadId = "a",
            connected = listOf(builtIn, padA, padB),
            seats = mapOf("builtin" to 0, "b" to 1, "a" to 2)
        )

        assertEquals(mapOf("a" to 0, "builtin" to 2), seats)
    }

    @Test
    fun `undocked launch changes no seat`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = false,
            launchPadId = "a",
            connected = listOf(builtIn, padA),
            seats = mapOf("builtin" to 0)
        )

        assertTrue(seats.isEmpty())
    }

    @Test
    fun `launch from the built-in pad changes no seat`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = true,
            launchPadId = "builtin",
            connected = listOf(builtIn, padA),
            seats = mapOf("a" to 0, "builtin" to 1)
        )

        assertTrue(seats.isEmpty())
    }

    @Test
    fun `external pad on player one is left alone`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = true,
            launchPadId = "a",
            connected = listOf(builtIn, padA, padB),
            seats = mapOf("b" to 0, "builtin" to 1)
        )

        assertTrue(seats.isEmpty())
    }

    @Test
    fun `launch pad that is not connected changes no seat`() {
        val seats = ControllerSeating.launchPadSeats(
            docked = true,
            launchPadId = "a",
            connected = listOf(builtIn),
            seats = mapOf("builtin" to 0)
        )

        assertTrue(seats.isEmpty())
    }

    private fun saved(port: Int, id: String) = ControllerOrderEntity(port = port, controllerId = id, controllerName = id)

    private fun seatsOf(orders: List<ControllerOrderEntity>) = orders.associate { it.controllerId to it.port }

    @Test
    fun `a missing player one is dropped and the next pad takes its seat`() {
        val present = ControllerSeating.presentSeats(listOf(saved(0, "ps4"), saved(1, "a")), setOf("a"))

        assertEquals(mapOf("a" to 0), seatsOf(present))
    }

    @Test
    fun `seats close up in saved order around every missing pad`() {
        val present = ControllerSeating.presentSeats(
            listOf(saved(2, "c"), saved(0, "gone"), saved(3, "d"), saved(1, "b")),
            setOf("b", "c", "d")
        )

        assertEquals(mapOf("b" to 0, "c" to 1, "d" to 2), seatsOf(present))
    }

    @Test
    fun `seats stay as saved when every pad is connected`() {
        val present = ControllerSeating.presentSeats(listOf(saved(0, "a"), saved(1, "b")), setOf("a", "b"))

        assertEquals(mapOf("a" to 0, "b" to 1), seatsOf(present))
    }

    @Test
    fun `no connected saved pad leaves no seats`() {
        assertTrue(ControllerSeating.presentSeats(listOf(saved(0, "ps4")), setOf("a")).isEmpty())
    }
}
