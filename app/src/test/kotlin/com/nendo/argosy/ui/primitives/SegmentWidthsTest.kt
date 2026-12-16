package com.nendo.argosy.ui.primitives

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentWidthsTest {

    private fun assertWidths(expected: List<Dp>, actual: List<Dp>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e.value, a.value, 0.01f) }
    }

    @Test
    fun `labels that fit an equal share get equal segments`() {
        assertWidths(listOf(100.dp, 100.dp, 100.dp), segmentWidthsFor(listOf(40.dp, 90.dp, 60.dp), 300.dp))
    }

    @Test
    fun `a label wider than its share takes its width and the rest split the spare room`() {
        assertWidths(
            listOf(80.dp, 160.dp, 60.dp),
            segmentWidthsFor(listOf(40.dp, 120.dp, 20.dp), 300.dp)
        )
    }

    @Test
    fun `labels that overflow the track share it in proportion`() {
        assertWidths(listOf(100.dp, 300.dp), segmentWidthsFor(listOf(100.dp, 300.dp), 400.dp))
        assertWidths(listOf(50.dp, 150.dp), segmentWidthsFor(listOf(100.dp, 300.dp), 200.dp))
    }

    @Test
    fun `segments always fill the track`() {
        val widths = segmentWidthsFor(listOf(30.dp, 250.dp, 45.dp, 70.dp), 360.dp)

        assertEquals(360f, widths.sumOf { it.value.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun `no options give no segments`() {
        assertEquals(emptyList<Dp>(), segmentWidthsFor(emptyList(), 300.dp))
    }
}
