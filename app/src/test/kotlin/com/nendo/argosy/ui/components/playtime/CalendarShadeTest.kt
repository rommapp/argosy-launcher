package com.nendo.argosy.ui.components.playtime

import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarShadeTest {

    private val low = ComponentDefaults.PlayTimeChart.calendarShadeLow
    private val high = ComponentDefaults.PlayTimeChart.calendarShadeHigh

    @Test
    fun `a day not played has no shade`() {
        assertEquals(0f, calendarShades(listOf(0L, 3_600_000L))[0], 0f)
    }

    @Test
    fun `the busiest day takes the high shade and a short day the low one`() {
        val shades = calendarShades(listOf(60_000L, 18_000_000L))

        assertEquals(low, shades[0], 0.0001f)
        assertEquals(high, shades[1], 0.0001f)
    }

    @Test
    fun `every played day stays inside the shade range and longer never shades lighter`() {
        val minutes = listOf(1L, 5L, 20L, 45L, 90L, 180L, 300L)
        val shades = calendarShades(minutes.map { it * 60_000L })

        assertTrue(shades.all { it in low..high })
        assertEquals(shades, shades.sorted())
    }
}
