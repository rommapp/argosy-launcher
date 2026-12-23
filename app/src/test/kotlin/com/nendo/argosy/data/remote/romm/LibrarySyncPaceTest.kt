package com.nendo.argosy.data.remote.romm

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibrarySyncPaceTest {

    private val pace = LibrarySyncPace(playingPauseMs = 5_000L)

    @Test
    fun `with no game running full pages follow each other without a wait`() = runTest {
        assertEquals(100, pace.nextPageSize())
        assertEquals(100, pace.nextPageSize())

        assertEquals(0L, currentTime)
    }

    @Test
    fun `during play every page waits and asks for half as much`() = runTest {
        pace.slowForPlay(true)

        assertEquals(50, pace.nextPageSize())
        assertEquals(50, pace.nextPageSize())

        assertEquals(10_000L, currentTime)
    }

    @Test
    fun `quitting the game ends the wait and brings back full pages`() = runTest {
        pace.slowForPlay(true)
        val next = async { pace.nextPageSize() }
        advanceTimeBy(1_000L)
        assertFalse(next.isCompleted)

        pace.slowForPlay(false)
        runCurrent()

        assertTrue(next.isCompleted)
        assertEquals(100, next.await())
        assertEquals(1_000L, currentTime)
    }
}
