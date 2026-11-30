package com.nendo.argosy.hardware

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDoubleTapGateTest {

    private val gate = HomeDoubleTapGate(windowMs = WINDOW_MS)

    private fun takenTap(downAtMs: Long, upAtMs: Long): Boolean {
        val down = gate.onDown(isRepeat = false, atMs = downAtMs)
        val up = gate.onUp()
        gate.onTakenRelease(upAtMs, held = false)
        return down || up
    }

    @Test
    fun `a single tap is never passed through`() {
        assertFalse(takenTap(downAtMs = 0, upAtMs = 80))
    }

    @Test
    fun `a second press inside the window passes through down, repeat and up`() {
        takenTap(downAtMs = 0, upAtMs = 80)

        assertTrue(gate.onDown(isRepeat = false, atMs = 80 + WINDOW_MS - 1))
        assertTrue(gate.onDown(isRepeat = true, atMs = 80 + WINDOW_MS + 40))
        assertTrue(gate.onUp())
    }

    @Test
    fun `a second press exactly at the window edge still passes through`() {
        takenTap(downAtMs = 0, upAtMs = 80)

        assertTrue(gate.onDown(isRepeat = false, atMs = 80 + WINDOW_MS))
    }

    @Test
    fun `two taps outside the window are both taken`() {
        takenTap(downAtMs = 0, upAtMs = 80)

        assertFalse(gate.onDown(isRepeat = false, atMs = 80 + WINDOW_MS + 1))
        assertFalse(gate.onUp())
    }

    @Test
    fun `a hold does not arm the gate`() {
        gate.onDown(isRepeat = false, atMs = 0)
        gate.onUp()
        gate.onTakenRelease(atMs = 700, held = true)

        assertFalse(gate.onDown(isRepeat = false, atMs = 750))
        assertFalse(gate.onUp())
    }

    @Test
    fun `a third quick press is read as a new first press`() {
        takenTap(downAtMs = 0, upAtMs = 80)
        gate.onDown(isRepeat = false, atMs = 150)
        gate.onUp()

        assertFalse(gate.onDown(isRepeat = false, atMs = 220))
    }

    @Test
    fun `a press that was not taken does not arm the gate`() {
        gate.onDown(isRepeat = false, atMs = 0)
        gate.onUp()

        assertFalse(gate.onDown(isRepeat = false, atMs = 50))
    }

    @Test
    fun `reset disarms a pending double tap`() {
        takenTap(downAtMs = 0, upAtMs = 80)
        gate.reset()

        assertFalse(gate.onDown(isRepeat = false, atMs = 120))
    }

    private companion object {
        const val WINDOW_MS = 300L
    }
}
