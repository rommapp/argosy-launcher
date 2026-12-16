package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenRevealTest {

    private val woke = 10_000L

    @Test
    fun `a picture ready at the wake waits for the hold, then sweeps once`() {
        val reveal = LockScreenReveal(woke).apply { shotReady(woke) }

        assertEquals(0f, reveal.sweptFraction(woke + REVEAL_HOLD_MS), 0f)
        assertEquals(0.5f, reveal.sweptFraction(woke + REVEAL_HOLD_MS + REVEAL_SWEEP_MS / 2), 0.01f)
        assertEquals(1f, reveal.sweptFraction(woke + REVEAL_HOLD_MS + REVEAL_SWEEP_MS), 0f)
        assertTrue(reveal.isRunning(woke))
        assertFalse(reveal.isRunning(woke + REVEAL_HOLD_MS + REVEAL_SWEEP_MS))
    }

    @Test
    fun `a late picture sweeps from when it arrives`() {
        val ready = woke + REVEAL_LATEST_MS
        val reveal = LockScreenReveal(woke).apply { shotReady(ready) }

        assertEquals(0f, reveal.sweptFraction(ready), 0f)
        assertEquals(1f, reveal.sweptFraction(ready + REVEAL_SWEEP_MS), 0f)
    }

    @Test
    fun `a picture later than that stays hidden`() {
        val reveal = LockScreenReveal(woke).apply { shotReady(woke + REVEAL_LATEST_MS + 1) }

        assertFalse(reveal.reaches)
        assertFalse(reveal.isRunning(woke + REVEAL_LATEST_MS + 1))
        assertEquals(0f, reveal.sweptFraction(woke + 60_000), 0f)
    }

    @Test
    fun `no picture means no sweep`() {
        val reveal = LockScreenReveal(woke)

        assertFalse(reveal.reaches)
        assertFalse(reveal.isRunning(woke + REVEAL_HOLD_MS))
    }

    @Test
    fun `a second report does not restart the sweep`() {
        val reveal = LockScreenReveal(woke).apply {
            shotReady(woke)
            shotReady(woke + 900)
        }

        assertEquals(1f, reveal.sweptFraction(woke + REVEAL_HOLD_MS + REVEAL_SWEEP_MS), 0f)
    }
}
