package com.nendo.argosy.data.emulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundGraceTest {

    private val sessionStart = Instant.ofEpochMilli(1_000)
    private val graceMs = BackgroundGrace.GRACE_MS

    private fun TestScope.grace() = BackgroundGrace(
        scope = backgroundScope,
        nowMs = { testScheduler.currentTime },
        graceMs = graceMs,
        pollMs = 1_000
    )

    @Test
    fun `ends the session once the grace runs out`() = runTest {
        val grace = grace()
        var ended = 0
        grace.begin(sessionStart, isLive = { true }) { ended++ }

        advanceTimeBy(graceMs - 2_000)
        runCurrent()
        assertEquals(0, ended)

        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(1, ended)
    }

    @Test
    fun `a return to the launcher ends the session after its own short wait`() = runTest {
        val grace = grace()
        var ended = 0
        grace.begin(sessionStart, isLive = { true }, holdMs = BackgroundGrace.RETURN_TO_LAUNCHER_MS) { ended++ }

        advanceTimeBy(BackgroundGrace.RETURN_TO_LAUNCHER_MS - 2_000)
        runCurrent()
        assertEquals(0, ended)

        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(1, ended)
    }

    @Test
    fun `a return to the launcher cuts short a longer wait already running`() = runTest {
        val grace = grace()
        val ended = mutableListOf<String>()
        grace.begin(sessionStart, isLive = { true }) { ended += "away" }
        advanceTimeBy(20_000)
        assertFalse(
            grace.begin(sessionStart, isLive = { true }, holdMs = BackgroundGrace.RETURN_TO_LAUNCHER_MS) { ended += "launcher" }
        )

        advanceTimeBy(BackgroundGrace.RETURN_TO_LAUNCHER_MS - 2_000)
        runCurrent()
        assertEquals(emptyList<String>(), ended)

        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(listOf("launcher"), ended)
        assertEquals("play time still stops when the game was left", Instant.ofEpochMilli(0), grace.leftAt(sessionStart))

        advanceTimeBy(graceMs)
        runCurrent()
        assertEquals(listOf("launcher"), ended)
    }

    @Test
    fun `a wait that would end later changes nothing`() = runTest {
        val grace = grace()
        val ended = mutableListOf<String>()
        grace.begin(sessionStart, isLive = { true }) { ended += "first" }
        advanceTimeBy(graceMs - 3_000)
        grace.begin(sessionStart, isLive = { true }, holdMs = BackgroundGrace.RETURN_TO_LAUNCHER_MS) { ended += "second" }

        advanceTimeBy(4_000)
        runCurrent()

        assertEquals(listOf("first"), ended)
    }

    @Test
    fun `going back to the game after the wait was cut short keeps the session`() = runTest {
        val grace = grace()
        var ended = 0
        grace.begin(sessionStart, isLive = { true }) { ended++ }
        grace.begin(sessionStart, isLive = { true }, holdMs = BackgroundGrace.RETURN_TO_LAUNCHER_MS) { ended++ }

        advanceTimeBy(2_000)
        grace.clear()
        advanceTimeBy(graceMs)
        runCurrent()

        assertEquals(0, ended)
        assertFalse(grace.isHolding)
    }

    @Test
    fun `a return inside the grace keeps the session`() = runTest {
        val grace = grace()
        var ended = 0
        grace.begin(sessionStart, isLive = { true }) { ended++ }

        advanceTimeBy(graceMs - 10_000)
        grace.clear()
        advanceTimeBy(graceMs)
        runCurrent()

        assertEquals(0, ended)
        assertFalse(grace.isHolding)
    }

    @Test
    fun `leaving again keeps the first departure time`() = runTest {
        val grace = grace()
        advanceTimeBy(5_000)
        assertTrue(grace.begin(sessionStart, isLive = { true }) {})
        val firstLeft = testScheduler.currentTime

        advanceTimeBy(30_000)
        assertFalse(grace.begin(sessionStart, isLive = { true }) {})

        assertEquals(Instant.ofEpochMilli(firstLeft), grace.leftAt(sessionStart))
    }

    @Test
    fun `departure time belongs to its own session`() = runTest {
        val grace = grace()
        grace.begin(sessionStart, isLive = { true }) {}

        assertNull(grace.leftAt(Instant.ofEpochMilli(2_000)))
    }

    @Test
    fun `a session that already ended is not ended again`() = runTest {
        val grace = grace()
        var ended = 0
        grace.begin(sessionStart, isLive = { false }) { ended++ }

        advanceTimeBy(graceMs + 2_000)
        runCurrent()

        assertEquals(0, ended)
        assertFalse(grace.isHolding)
    }
}
