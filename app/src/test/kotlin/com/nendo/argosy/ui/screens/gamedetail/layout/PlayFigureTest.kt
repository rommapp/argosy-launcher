package com.nendo.argosy.ui.screens.gamedetail.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlayFigureTest {

    private val today = LocalDate.of(2026, 12, 25)

    @Test
    fun `bars of similar length keep their proportions`() {
        assertEquals(listOf(0.25f, 0f, 0.5f, 1f), barShares(listOf(10L, 0L, 20L, 40L), peakMedians = 4))
    }

    @Test
    fun `one very long bar does not flatten the rest`() {
        val shares = barShares(listOf(10L, 10L, 10L, 1000L), peakMedians = 4)

        assertEquals(listOf(0.25f, 0.25f, 0.25f, 1f), shares)
    }

    @Test
    fun `nothing played draws no bars`() {
        assertEquals(listOf(0f, 0f), barShares(listOf(0L, 0L), peakMedians = 4))
    }

    @Test
    fun `the calendar ends today while the selected day still fits`() {
        val window = calendarWindow(today.minusWeeks(3), today, weeks = 10)

        assertEquals(today, window.endInclusive)
        assertEquals(LocalDate.of(2026, 10, 19), window.start)
    }

    @Test
    fun `an older day moves the calendar back by whole stretches`() {
        val selected = LocalDate.of(2025, 1, 15)
        val window = calendarWindow(selected, today, weeks = 10)

        assertTrue(selected in window)
        assertEquals(10 * 7L, java.time.temporal.ChronoUnit.DAYS.between(window.start, window.endInclusive) + 1)
    }
}
