package com.nendo.argosy.ui.screens.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.nendo.argosy.ui.common.expandingRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnsTakeoverGeometryTest {

    private val stripWidth = 1280f
    private val geometry = homeColumnsGeometry(stripWidth, slots = 5, gap = 8f)

    @Test
    fun `the focused column does not move`() {
        assertEquals(0f, geometry.pushTravel(0, stripWidth), EPSILON)
    }

    @Test
    fun `the column before the focused one ends just past the strip's leading edge`() {
        val end = geometry.startOf(-1f) + geometry.widthAt(-1f) + geometry.pushTravel(-1, stripWidth)
        assertEquals(-geometry.gap, end, EPSILON)
    }

    @Test
    fun `the column after the focused one ends just past the strip's trailing edge`() {
        val start = geometry.startOf(1f) + geometry.pushTravel(1, stripWidth)
        assertEquals(stripWidth + geometry.gap, start, EPSILON)
    }

    @Test
    fun `columns further out move with their neighbour and stay off the strip`() {
        assertEquals(geometry.pushTravel(-1, stripWidth), geometry.pushTravel(-2, stripWidth), EPSILON)
        assertEquals(geometry.pushTravel(1, stripWidth), geometry.pushTravel(2, stripWidth), EPSILON)
        assertTrue(geometry.startOf(2f) + geometry.pushTravel(2, stripWidth) > stripWidth)
    }

    @Test
    fun `the expanding box sits exactly on the column at rest`() {
        val column = Rect(400f, 60f, 880f, 600f)
        assertEquals(column, expandingRect(column, Size(stripWidth, 720f), 0f))
    }

    @Test
    fun `the expanding box fills the layout when fully grown`() {
        val column = Rect(400f, 60f, 880f, 600f)
        assertEquals(Rect(Offset.Zero, Size(stripWidth, 720f)), expandingRect(column, Size(stripWidth, 720f), 1f))
    }

    private companion object {
        const val EPSILON = 0.01f
    }
}
