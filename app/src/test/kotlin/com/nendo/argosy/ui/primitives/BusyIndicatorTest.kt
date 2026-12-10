package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class BusyIndicatorTest {

    @Test
    fun everyHexagonRestsAtBothEndsOfTheLoop() {
        BusyHexCells.forEach { cell ->
            assertEquals(REST, hexWaveAlpha(0f, cell.waveOffset, REST, PEAK, WIDTH), TOLERANCE)
            assertEquals(REST, hexWaveAlpha(1f, cell.waveOffset, REST, PEAK, WIDTH), TOLERANCE)
        }
    }

    @Test
    fun theStillPhasePeaksOnTheCentreHexagon() {
        val centre = BusyHexCells.single { it.dx == 0f && it.dy == 0f }
        assertEquals(PEAK, hexWaveAlpha(BUSY_STILL_PHASE, centre.waveOffset, REST, PEAK, WIDTH), TOLERANCE)
        BusyHexCells.filter { it != centre }.forEach { cell ->
            assertTrue(hexWaveAlpha(BUSY_STILL_PHASE, cell.waveOffset, REST, PEAK, WIDTH) < PEAK)
        }
    }

    @Test
    fun theCrestReachesEachHexagonInOrderOfItsOffset() {
        val steps = 400
        val peakPhases = BusyHexCells.map { cell ->
            (0..steps).maxByOrNull { hexWaveAlpha(it / steps.toFloat(), cell.waveOffset, REST, PEAK, WIDTH) }!!
        }
        val byOffset = BusyHexCells.map { it.waveOffset }.zip(peakPhases).sortedBy { it.first }
        byOffset.zipWithNext().forEach { (earlier, later) ->
            if (earlier.first < later.first) assertTrue(earlier.second < later.second)
        }
    }

    @Test
    fun alphaStaysBetweenRestAndPeak() {
        for (step in 0..100) {
            BusyHexCells.forEach { cell ->
                val alpha = hexWaveAlpha(step / 100f, cell.waveOffset, REST, PEAK, WIDTH)
                assertTrue(alpha >= REST - TOLERANCE && alpha <= PEAK + TOLERANCE)
            }
        }
    }

    @Test
    fun aZeroWidthWaveLeavesEveryHexagonAtRest() {
        assertEquals(REST, hexWaveAlpha(0.5f, 0.5f, REST, PEAK, 0f), TOLERANCE)
    }

    @Test
    fun theSevenHexagonsFitTheSquareTheyAreGiven() {
        val extent = 40f
        val radius = busyHexRadiusPx(extent, GAP)
        val pitch = sqrt(3f) * radius * (1f + GAP)
        val halfWidth = sqrt(3f) / 2f * radius
        BusyHexCells.forEach { cell ->
            assertTrue(abs(cell.dx * pitch) + halfWidth <= extent / 2f + TOLERANCE)
            assertTrue(abs(cell.dy * pitch) + radius <= extent / 2f + TOLERANCE)
        }
        assertEquals(extent / 2f, pitch + halfWidth, TOLERANCE)
    }

    @Test
    fun neighbouringHexagonsDoNotTouch() {
        val radius = busyHexRadiusPx(40f, GAP)
        val pitch = sqrt(3f) * radius * (1f + GAP)
        assertTrue(pitch > sqrt(3f) * radius)
    }

    private companion object {
        const val REST = 0.25f
        const val PEAK = 1f
        const val WIDTH = 0.5f
        const val GAP = 0.14f
        const val TOLERANCE = 0.0001f
    }
}
