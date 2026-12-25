package com.nendo.argosy.data.social

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepGraceTest {

    private var suspendedMs = 0L

    private fun TestScope.grace(startsPresent: Boolean = true) = SleepGrace(
        scope = backgroundScope,
        startsPresent = startsPresent,
        elapsedMs = { testScheduler.currentTime + suspendedMs }
    )

    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `asleep for thirty seconds is away`() = runTest {
        val grace = grace()
        grace.onLocked()
        pass(29_000)
        assertTrue(grace.present.value)
        pass(1_000)
        assertFalse(grace.present.value)
    }

    @Test
    fun `a quick unlock stays present`() = runTest {
        val grace = grace()
        grace.onLocked()
        pass(20_000)
        grace.onUnlocked()
        pass(60_000)
        assertTrue(grace.present.value)
    }

    @Test
    fun `the lock screen starts the countdown again`() = runTest {
        val grace = grace()
        grace.onLocked()
        pass(20_000)
        grace.onLocked()
        pass(20_000)
        assertTrue(grace.present.value)
        pass(10_000)
        assertFalse(grace.present.value)
    }

    @Test
    fun `the lock screen does not bring back a player who is away`() = runTest {
        val grace = grace()
        grace.onLocked()
        pass(30_000)
        grace.onLocked()
        pass(5_000)
        assertFalse(grace.present.value)
        grace.onUnlocked()
        assertTrue(grace.present.value)
    }

    @Test
    fun `time spent with the processor stopped counts`() = runTest {
        val grace = grace()
        grace.onLocked()
        pass(5_000)
        suspendedMs = 600_000
        grace.onLocked()
        assertFalse(grace.present.value)
    }

    @Test
    fun `a process started behind the lock screen waits for the unlock`() = runTest {
        val grace = grace(startsPresent = false)
        grace.onLocked()
        pass(5_000)
        assertFalse(grace.present.value)
        grace.onUnlocked()
        assertTrue(grace.present.value)
    }
}
