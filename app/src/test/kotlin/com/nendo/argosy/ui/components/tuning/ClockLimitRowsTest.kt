package com.nendo.argosy.ui.components.tuning

import com.nendo.argosy.hardware.ClockLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockLimitRowsTest {

    private val little = ClockLimitRow(listOf(0, 1, 2), steps = listOf(300_000, 1_459_200, 2_016_000), index = 1)
    private val prime = ClockLimitRow(listOf(7), steps = listOf(500_000, 3_187_200), index = 1)
    private val gpu = ClockLimitRow(emptyList(), steps = listOf(220_000_000, 401_000_000, 680_000_000), index = 0)
    private val rows = listOf(little, prime, gpu)

    @Test
    fun `only the row without cpus is the gpu row`() {
        assertEquals(listOf(false, false, true), rows.map { it.isGpu })
    }

    @Test
    fun `rows become limits with cpu groups in order and the gpu apart`() {
        assertEquals(ClockLimits(listOf(1_459_200, 3_187_200), 220_000_000), rows.toClockLimits())
    }

    @Test
    fun `a gpu row placed between cpu rows still lands in the gpu limit`() {
        assertEquals(ClockLimits(listOf(1_459_200, 3_187_200), 220_000_000), listOf(little, gpu, prime).toClockLimits())
    }

    @Test
    fun `a step down moves only that row`() {
        assertEquals(listOf(0, 1, 0), rows.withLimitStepped(0, -1)?.map { it.index })
    }

    @Test
    fun `a step up moves only that row`() {
        assertEquals(listOf(1, 1, 1), rows.withLimitStepped(2, 1)?.map { it.index })
    }

    @Test
    fun `a step past the top step is refused`() {
        assertNull(rows.withLimitStepped(1, 1))
    }

    @Test
    fun `a step past the bottom step is refused`() {
        assertNull(rows.withLimitStepped(2, -1))
    }

    @Test
    fun `a step on a row that does not exist is refused`() {
        assertNull(rows.withLimitStepped(3, -1))
    }

    @Test
    fun `an index outside the steps clamps to the nearest end`() {
        assertEquals(listOf(2, 1, 0), rows.withLimitIndex(0, 9).map { it.index })
        assertEquals(listOf(0, 1, 0), rows.withLimitIndex(0, -4).map { it.index })
    }

    @Test
    fun `a fraction picks the nearest step on that row only`() {
        assertEquals(listOf(1, 1, 2), rows.withLimitFraction(2, 0.9f).map { it.index })
        assertEquals(listOf(1, 1, 1), rows.withLimitFraction(2, 0.5f).map { it.index })
        assertEquals(listOf(1, 1, 0), rows.withLimitFraction(2, -1f).map { it.index })
    }

    @Test
    fun `a fraction on a row that does not exist leaves the rows alone`() {
        assertEquals(rows, rows.withLimitFraction(5, 1f))
    }

    @Test
    fun `the top step reads as stock`() {
        assertTrue(prime.isStock)
        assertFalse(little.isStock)
    }
}
