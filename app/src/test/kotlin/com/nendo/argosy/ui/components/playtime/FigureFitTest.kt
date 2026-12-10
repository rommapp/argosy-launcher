package com.nendo.argosy.ui.components.playtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FigureFitTest {

    @Test
    fun `the wide board's grid gives the board's cell`() {
        val side = calendarCellSide(width = 1103f, height = 283f, columns = 27, gap = 4f, min = 18f, max = 37f)

        assertEquals(37f, side, 0.01f)
    }

    @Test
    fun `a narrow column sets the cell and it stays square`() {
        val side = calendarCellSide(width = 833f, height = 283f, columns = 27, gap = 4f, min = 18f, max = 37f)

        assertEquals(27f, side, 0.01f)
    }

    @Test
    fun `a short card sets the cell from its height`() {
        val side = calendarCellSide(width = 1103f, height = 206f, columns = 27, gap = 4f, min = 18f, max = 37f)

        assertEquals(26f, side, 0.01f)
    }

    @Test
    fun `the cell never drops under its floor or grows past its cap`() {
        assertEquals(18f, calendarCellSide(200f, 60f, 27, 4f, 18f, 37f), 0f)
        assertEquals(37f, calendarCellSide(4000f, 4000f, 27, 4f, 18f, 37f), 0f)
    }

    @Test
    fun `seven wave rows share the height between the floor and the board's row`() {
        assertEquals(40f, waveRowHeightFit(height = 400f, gap = 2f, min = 24f, max = 40f), 0f)
        assertEquals(30f, waveRowHeightFit(height = 222f, gap = 2f, min = 24f, max = 40f), 0.01f)
        assertEquals(24f, waveRowHeightFit(height = 100f, gap = 2f, min = 24f, max = 40f), 0f)
    }

    @Test
    fun `a tile takes its caption only when the fade and both lines fit`() {
        assertTrue(mosaicCaptionFits(heightPx = 96f, captionTopPx = 48f, paddingPx = 10f, linesPx = 38f))
        assertFalse(mosaicCaptionFits(heightPx = 95f, captionTopPx = 48f, paddingPx = 10f, linesPx = 38f))
    }
}
