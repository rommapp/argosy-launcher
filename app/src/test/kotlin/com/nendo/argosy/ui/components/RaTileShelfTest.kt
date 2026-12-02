package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RaTileShelfTest {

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
    fun `the shelf count never exceeds the entries or goes below zero`() {
        assertEquals(1, raShelfCount(RaTileSize.LARGE, followsGame = true, entryCount = 1))
        assertEquals(5, raShelfCount(RaTileSize.LARGE, followsGame = true, entryCount = 9))
        assertEquals(0, raShelfCount(RaTileSize.SMALL, followsGame = false, entryCount = 8))
        assertEquals(0, raShelfCount(RaTileSize.WIDE, followsGame = false, entryCount = 0))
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
}
