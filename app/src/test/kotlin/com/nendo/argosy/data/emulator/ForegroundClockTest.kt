package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundClockTest {

    private var now = 0L
    private val clock = ForegroundClock { now }

    @Test
    fun `counts only the time between a resume and a pause`() {
        clock.reset(running = true)
        now = 10_000
        clock.pause()
        now = 25_000
        clock.resume()
        now = 30_000
        clock.pause()
        now = 90_000

        assertEquals(15_000, clock.elapsedMs())
    }

    @Test
    fun `a second resume while running does not restart the count`() {
        clock.reset(running = false)
        clock.resume()
        now = 4_000
        clock.resume()
        now = 9_000

        assertEquals(9_000, clock.elapsedMs())
    }

    @Test
    fun `time spent spectating is left out`() {
        clock.reset(running = true)
        now = 5_000
        clock.setSpectating(true)
        now = 20_000
        clock.pause()
        clock.resume()
        now = 60_000
        clock.setSpectating(false)
        now = 70_000

        assertEquals(15_000, clock.elapsedMs())
    }

    @Test
    fun `a new session does not start as spectating`() {
        clock.setSpectating(true)
        clock.reset(running = true)
        now = 5_000

        assertEquals(5_000, clock.elapsedMs())
    }

    @Test
    fun `a pause while paused adds nothing`() {
        clock.reset(running = true)
        now = 3_000
        clock.pause()
        now = 8_000
        clock.pause()

        assertEquals(3_000, clock.elapsedMs())
    }

    @Test
    fun `reset drops the previous session and starts paused or running`() {
        clock.reset(running = true)
        now = 50_000
        clock.reset(running = false)
        now = 60_000
        assertEquals(0, clock.elapsedMs())

        clock.reset(running = true)
        now = 62_000
        assertEquals(2_000, clock.elapsedMs())
    }

    @Test
    fun `reset can carry on from time already played`() {
        clock.reset(running = false, playedMs = 40_000)
        assertFalse(clock.hasRunSinceReset)

        clock.resume()
        now = 5_000

        assertEquals(45_000, clock.elapsedMs())
        assertTrue(clock.hasRunSinceReset)
    }
}
