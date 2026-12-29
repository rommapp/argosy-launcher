package com.nendo.argosy.core.input

import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeatLossDetectorTest {

    private val start = 100_000L
    private val padA = pad(player = 1, vendor = 1)
    private val padB = pad(player = 2, vendor = 2)

    private val detector = SeatLossDetector(graceMs = 2_000L, quietMs = 5_000L)

    private fun pad(player: Int, vendor: Int) =
        GrabbedPad(player = player, vendorId = vendor, productId = 1, descriptor = "d$vendor", name = "Pad $vendor", isBuiltIn = false)

    private fun running(vararg pads: GrabbedPad) =
        VirtualPadStatus(state = VpadState.RUNNING, mode = VpadMode.GATEKEEPER, pads = pads.toList())

    private fun watching(vararg pads: GrabbedPad) {
        detector.reset(running(*pads))
    }

    private val afterQuiet = start + 5_000L

    @Test
    fun `a seated pad gone past the grace is due`() {
        watching(padA, padB)
        detector.onStatus(running(padB), afterQuiet)

        assertEquals(afterQuiet + 2_000L, detector.nextCheckAt())
        assertNull(detector.takeDue(afterQuiet + 1_999L))
        assertEquals(1, detector.takeDue(afterQuiet + 2_000L))
    }

    @Test
    fun `a Joy-Con pair that loses a half loses its seat though the other half stays`() {
        val pair = GrabbedPad(1, 0x057e, 0x200e, "l+r", "Pair", isBuiltIn = false)
        val right = GrabbedPad(0, 0x057e, 0x2007, "r", "Right", isBuiltIn = false)
        watching(pair)

        detector.onStatus(running(right), afterQuiet)

        assertEquals(1, detector.takeDue(afterQuiet + 2_000L))
    }

    @Test
    fun `a flap shorter than the grace never comes due`() {
        watching(padA)
        detector.onStatus(running(), afterQuiet)
        detector.onStatus(running(padA), afterQuiet + 900L)

        assertNull(detector.nextCheckAt())
        assertNull(detector.takeDue(afterQuiet + 10_000L))
    }

    @Test
    fun `one absence is asked about once`() {
        watching(padA)
        detector.onStatus(running(), afterQuiet)

        assertEquals(1, detector.takeDue(afterQuiet + 2_000L))
        assertNull(detector.nextCheckAt())
        assertNull(detector.takeDue(afterQuiet + 60_000L))
    }

    @Test
    fun `a pad that comes back and leaves again is asked about after the grace`() {
        watching(padA)
        detector.onStatus(running(), afterQuiet)
        val asked = afterQuiet + 2_000L
        detector.takeDue(asked)
        detector.onStatus(running(padA), asked + 1_000L)
        val leftAgain = asked + 2_000L
        detector.onStatus(running(), leftAgain)

        assertEquals(leftAgain + 2_000L, detector.nextCheckAt())
        assertNull(detector.takeDue(leftAgain + 1_999L))
        assertEquals(1, detector.takeDue(leftAgain + 2_000L))
    }

    @Test
    fun `a seat another present pad now holds is not lost`() {
        watching(padA)
        detector.onStatus(running(pad(player = 1, vendor = 9)), afterQuiet)

        assertNull(detector.nextCheckAt())
    }

    @Test
    fun `a pad lost right after a reset is due after the grace alone`() {
        watching(padA)
        detector.onStatus(running(), start)

        assertEquals(start + 2_000L, detector.nextCheckAt())
        assertEquals(1, detector.takeDue(start + 2_000L))
    }

    @Test
    fun `nothing is due with the screen off or just after it comes on`() {
        watching(padA)
        detector.onStatus(running(), afterQuiet)
        detector.onScreen(false, afterQuiet + 1_000L)

        assertNull(detector.nextCheckAt())
        assertNull(detector.takeDue(afterQuiet + 10_000L))

        val on = afterQuiet + 20_000L
        detector.onScreen(true, on)
        assertEquals(on + 5_000L, detector.nextCheckAt())
        assertEquals(1, detector.takeDue(on + 5_000L))
    }

    @Test
    fun `a daemon that stops loses no seats`() {
        watching(padA)
        detector.onStatus(VirtualPadStatus(state = VpadState.STOPPED, mode = VpadMode.GATEKEEPER), afterQuiet)
        detector.onStatus(running(), afterQuiet + 1_000L)

        assertNull(detector.nextCheckAt())
    }

    @Test
    fun `nso only mode never watches`() {
        detector.reset(VirtualPadStatus(state = VpadState.RUNNING, mode = VpadMode.NSO_ONLY, pads = listOf(padA)))
        detector.onStatus(VirtualPadStatus(state = VpadState.RUNNING, mode = VpadMode.NSO_ONLY), afterQuiet)

        assertNull(detector.nextCheckAt())
    }

    @Test
    fun `pads leaving together take one prompt for the lowest seat`() {
        watching(padA, padB)
        detector.onStatus(running(), afterQuiet)

        assertEquals(1, detector.takeDue(afterQuiet + 2_000L))
        assertNull(detector.takeDue(afterQuiet + 2_000L))
    }

    @Test
    fun `a pad absent before the watch began is never asked about`() {
        watching(padB)
        detector.onStatus(running(padB), afterQuiet)

        assertNull(detector.nextCheckAt())
        assertNull(detector.takeDue(afterQuiet + 60_000L))
    }
}
