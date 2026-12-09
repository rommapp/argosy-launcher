package com.nendo.argosy.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RaTileShelfTest {

    @Test
    fun `the cover wash never drops below the light ground floor in light themes`() {
        assertEquals(ComponentDefaults.RaTile.coverWashAlpha, raCoverWashAlpha(isDark = true))
        assertTrue(raCoverWashAlpha(isDark = false) >= ComponentDefaults.SurfaceMaterial.lightGroundFloorAlpha)
        assertTrue(raCoverWashAlpha(isDark = false) >= ComponentDefaults.RaTile.coverWashAlpha)
    }

    @Test
    fun `a band tap on an unfocused tile taps the tile and never confirms the focused one`() {
        val confirm: () -> Unit = {}
        val tileTap: () -> Unit = {}

        assertSame(tileTap, raBandTap(isFocused = false, onBandTap = confirm, onTileTap = tileTap))
        assertSame(confirm, raBandTap(isFocused = true, onBandTap = confirm, onTileTap = tileTap))
        assertNull(raBandTap(isFocused = true, onBandTap = null, onTileTap = tileTap))
        assertNull(raBandTap(isFocused = false, onBandTap = null, onTileTap = tileTap))
    }

    @Test
    fun `the size tier follows the span`() {
        assertEquals(RaTileSize.SMALL, raTileSizeOf(TileRect(0, 0, 1, 1)))
        assertEquals(RaTileSize.WIDE, raTileSizeOf(TileRect(0, 0, 2, 1)))
        assertEquals(RaTileSize.TALL, raTileSizeOf(TileRect(0, 0, 1, 2)))
        assertEquals(RaTileSize.LARGE, raTileSizeOf(TileRect(0, 0, 2, 2)))
        assertEquals(RaTileSize.LARGE, raTileSizeOf(TileRect(0, 0, 4, 2)))
        assertEquals(RaTileSize.LARGE, raTileSizeOf(TileRect(0, 0, 2, 4)))
    }

    @Test
    fun `a strip one cell deep keeps the wide or tall layout however long it is`() {
        assertEquals(RaTileSize.WIDE, raTileSizeOf(TileRect(0, 0, 4, 1)))
        assertEquals(RaTileSize.TALL, raTileSizeOf(TileRect(0, 0, 1, 3)))
    }

    @Test
    fun `the tier comes from the span, not the position`() {
        assertEquals(raTileSizeOf(TileRect(0, 0, 2, 1)), raTileSizeOf(TileRect(3, 2, 2, 1)))
    }

    @Test
    fun `an account shelf is empty at one cell and grows with the tile`() {
        assertEquals(0, RaTileSize.SMALL.shelfCapacity(followsGame = false))
        assertEquals(2, RaTileSize.WIDE.shelfCapacity(followsGame = false))
        assertEquals(6, RaTileSize.TALL.shelfCapacity(followsGame = false))
        assertEquals(8, RaTileSize.LARGE.shelfCapacity(followsGame = false))
    }

    @Test
    fun `a followed game's shelf holds its latest unlock and the next locked ones`() {
        assertEquals(2, RaTileSize.SMALL.shelfCapacity(followsGame = true))
        assertEquals(3, RaTileSize.WIDE.shelfCapacity(followsGame = true))
        assertEquals(4, RaTileSize.TALL.shelfCapacity(followsGame = true))
        assertEquals(5, RaTileSize.LARGE.shelfCapacity(followsGame = true))
    }

    @Test
    fun `the large tile draws a rail up to the segment limit and a bar past it`() {
        val limit = ComponentDefaults.RaTile.railMaxSegments
        assertTrue(raProgressUsesRail(1))
        assertTrue(raProgressUsesRail(89))
        assertTrue(raProgressUsesRail(limit))
        assertFalse(raProgressUsesRail(limit + 1))
        assertFalse(raProgressUsesRail(300))
    }

    @Test
    fun `a game with no achievements draws no rail`() {
        assertFalse(raProgressUsesRail(0))
    }

    @Test
    fun `a shelf with room for the cap draws every row at the cap`() {
        val side = shelfSide(width = 200.dp, height = 400.dp, rows = 3)
        assertEquals(48f, side.value, TOLERANCE)
    }

    @Test
    fun `a short shelf shrinks every row to the size at which all rows fit`() {
        val side = shelfSide(width = 200.dp, height = 120.dp, rows = 3)
        val expected = (120f - 2 * ROW_GAP) / 3 - ROW_CHROME
        assertEquals(expected, side.value, TOLERANCE)
        val stacked = 3 * (side.value + ROW_CHROME) + 2 * ROW_GAP
        assertTrue(stacked <= 120f + TOLERANCE)
    }

    @Test
    fun `a narrow shelf sizes every row by the width`() {
        val side = shelfSide(width = 60.dp, height = 400.dp, rows = 3)
        assertEquals((60f - COLUMN_GAP) / 2, side.value, TOLERANCE)
    }

    @Test
    fun `an unbounded height leaves the width and cap to decide`() {
        assertEquals(48f, shelfSide(width = 200.dp, height = Dp.Infinity, rows = 3).value, TOLERANCE)
    }

    @Test
    fun `no room draws no badge rather than a negative one`() {
        assertEquals(0f, shelfSide(width = 200.dp, height = 10.dp, rows = 3).value, TOLERANCE)
    }

    private fun shelfSide(width: Dp, height: Dp, rows: Int): Dp = raShelfBadgeSide(
        width = width,
        height = height,
        rows = rows,
        columns = 2,
        columnGap = COLUMN_GAP.dp,
        rowGap = ROW_GAP.dp,
        rowChrome = ROW_CHROME.dp,
        cap = 48.dp
    )

    private companion object {
        const val TOLERANCE = 0.01f
        const val COLUMN_GAP = 8f
        const val ROW_GAP = 8f
        const val ROW_CHROME = 6f
    }
}
