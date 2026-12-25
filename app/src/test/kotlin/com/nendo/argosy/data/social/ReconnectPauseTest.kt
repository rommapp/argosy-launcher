package com.nendo.argosy.data.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReconnectPauseTest {

    private var clock = 0L
    private val shortest = object : Random() {
        override fun nextBits(bitCount: Int) = 0
        override fun nextLong(until: Long) = 0L
    }

    private fun pause(random: Random = shortest) = ReconnectPause(now = { clock }, random = random)

    @Test
    fun `each pause is longer than the last, up to a minute`() {
        val pause = pause()

        assertEquals(listOf(1L, 2L, 4L, 8L, 16L, 32L, 60L, 60L), List(8) { pause.next() / 1_000 })
    }

    @Test
    fun `a connection that drops again within a minute doesn't start the pauses over`() {
        val pause = pause()
        repeat(3) { pause.next() }
        pause.onConnected()
        clock += ReconnectPause.HELD_MS - 1

        assertEquals(8_000L, pause.next())
    }

    @Test
    fun `a connection that held for a minute starts the pauses over`() {
        val pause = pause()
        repeat(3) { pause.next() }
        pause.onConnected()
        clock += ReconnectPause.HELD_MS

        assertEquals(1_000L, pause.next())
    }

    @Test
    fun `devices that drop at the same moment come back spread out`() {
        val first = List(200) { pause(Random(it)).next() }

        assertTrue(first.all { it in 1_000L until 3_000L })
        assertTrue(first.max() - first.min() > 1_500L)
    }

    @Test
    fun `it counts as retrying from the first pause until it is reset`() {
        val pause = pause()
        assertFalse(pause.isRetrying)
        pause.next()
        assertTrue(pause.isRetrying)
        pause.reset()
        assertFalse(pause.isRetrying)
    }
}
