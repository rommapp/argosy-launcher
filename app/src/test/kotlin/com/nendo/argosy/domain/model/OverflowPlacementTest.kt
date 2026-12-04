package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FIRST_ID = 1L
private const val SECOND_ID = 2L
private const val RESIDENT_BASE_ID = 100L

class OverflowPlacementTest {

    private fun tile(
        id: Long,
        page: Int,
        column: Int,
        row: Int,
        columnSpan: Int = 1,
        rowSpan: Int = 1,
        target: HomeTileTargetRef = HomeTileTargetRef.Game(id)
    ) = HomeTile(
        id = id,
        pageIndex = page,
        rect = TileRect(column, row, columnSpan, rowSpan),
        target = target
    )

    private fun residents(page: Int, vararg cells: Pair<Int, Int>): List<HomeTile> =
        cells.mapIndexed { index, (column, row) ->
            tile(RESIDENT_BASE_ID + page * 10 + index, page, column, row)
        }

    private fun fullPage(page: Int) = residents(page, 0 to 0, 1 to 0, 0 to 1, 1 to 1)

    private fun List<HomeTile>.of(id: Long): HomeTile = single { it.id == id }

    @Test
    fun `a dropped tile lands on the next page in its first free cell`() {
        val dropped = tile(FIRST_ID, 0, 0, 0)

        val placed = overflowPlacements(
            dropped = listOf(dropped),
            tilesByPage = mapOf(0 to fullPage(0), 1 to residents(1, 0 to 0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(1, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(1, 0), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `a full next page opens a new page anchored at the first cell`() {
        val dropped = tile(FIRST_ID, 0, 1, 1)

        val placed = overflowPlacements(
            dropped = listOf(dropped),
            tilesByPage = mapOf(0 to fullPage(0), 1 to fullPage(1)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(2, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(0, 0), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `a full page between is skipped for the first later page with room`() {
        val dropped = tile(FIRST_ID, 0, 0, 0)

        val placed = overflowPlacements(
            dropped = listOf(dropped),
            tilesByPage = mapOf(0 to fullPage(0), 1 to fullPage(1), 2 to residents(2, 0 to 0, 1 to 0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(2, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(0, 1), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `a tile too big for the room on the next page shrinks to its minimum span there`() {
        val dropped = tile(FIRST_ID, 0, 0, 0, columnSpan = 2, rowSpan = 2)

        val placed = overflowPlacements(
            dropped = listOf(dropped),
            tilesByPage = mapOf(0 to fullPage(0), 1 to residents(1, 0 to 0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(1, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(1, 0, 1, 1), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `a tile that fits at its own span keeps it`() {
        val dropped = tile(FIRST_ID, 0, 0, 0, columnSpan = 2, rowSpan = 1)

        val placed = overflowPlacements(
            dropped = listOf(dropped),
            tilesByPage = mapOf(0 to fullPage(0), 1 to residents(1, 0 to 0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(1, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(0, 1, 2, 1), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `a media tile shrinks no further than its minimum span`() {
        val media = tile(
            FIRST_ID, 0, 0, 0, columnSpan = 3, rowSpan = 3,
            target = HomeTileTargetRef.LocalMedia("/clip.mp4")
        )

        val placed = overflowPlacements(
            dropped = listOf(media),
            tilesByPage = mapOf(1 to residents(1, 0 to 0)),
            startPage = 0,
            columns = 3,
            rows = 3
        )

        assertEquals(1, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(1, 0, MEDIA_TILE_MIN_SPAN, MEDIA_TILE_MIN_SPAN), placed.of(FIRST_ID).rect)
    }

    @Test
    fun `two dropped tiles go in reading order and never share a cell`() {
        val later = tile(SECOND_ID, 0, 1, 0)
        val earlier = tile(FIRST_ID, 0, 0, 0)

        val placed = overflowPlacements(
            dropped = listOf(later, earlier),
            tilesByPage = mapOf(0 to fullPage(0), 1 to residents(1, 0 to 0, 1 to 0, 0 to 1)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(listOf(FIRST_ID, SECOND_ID), placed.map { it.id })
        assertEquals(1, placed.of(FIRST_ID).pageIndex)
        assertEquals(TileRect(1, 1), placed.of(FIRST_ID).rect)
        assertEquals(2, placed.of(SECOND_ID).pageIndex)
        assertEquals(TileRect(0, 0), placed.of(SECOND_ID).rect)
    }

    @Test
    fun `a row above wins over a column to the left in reading order`() {
        val lowerLeft = tile(FIRST_ID, 0, 0, 1)
        val upperRight = tile(SECOND_ID, 0, 1, 0)

        val placed = overflowPlacements(
            dropped = listOf(lowerLeft, upperRight),
            tilesByPage = mapOf(1 to residents(1, 0 to 0, 1 to 0, 0 to 1)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertEquals(1, placed.of(SECOND_ID).pageIndex)
        assertEquals(2, placed.of(FIRST_ID).pageIndex)
    }

    @Test
    fun `a page with room absorbs every dropped tile without opening a new page`() {
        val first = tile(FIRST_ID, 0, 0, 0)
        val second = tile(SECOND_ID, 0, 1, 0)

        val placed = overflowPlacements(
            dropped = listOf(first, second),
            tilesByPage = mapOf(0 to fullPage(0), 1 to residents(1, 0 to 0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertTrue(placed.all { it.pageIndex == 1 })
        assertEquals(TileRect(1, 0), placed.of(FIRST_ID).rect)
        assertEquals(TileRect(0, 1), placed.of(SECOND_ID).rect)
    }

    @Test
    fun `tiles opening new pages share the new page while it has room`() {
        val first = tile(FIRST_ID, 0, 0, 0)
        val second = tile(SECOND_ID, 0, 1, 0)

        val placed = overflowPlacements(
            dropped = listOf(first, second),
            tilesByPage = mapOf(0 to fullPage(0), 1 to fullPage(1)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertTrue(placed.all { it.pageIndex == 2 })
        assertEquals(TileRect(0, 0), placed.of(FIRST_ID).rect)
        assertEquals(TileRect(1, 0), placed.of(SECOND_ID).rect)
    }

    @Test
    fun `no placed tile overlaps a tile already on its page`() {
        val dropped = listOf(tile(FIRST_ID, 0, 0, 0, columnSpan = 2), tile(SECOND_ID, 0, 0, 1))
        val nextPage = residents(1, 1 to 0, 0 to 1)

        val placed = overflowPlacements(dropped, mapOf(1 to nextPage), startPage = 0, columns = 2, rows = 2)

        placed.filter { it.pageIndex == 1 }.forEach { moved ->
            assertFalse(nextPage.any { it.rect.overlaps(moved.rect) })
        }
    }

    @Test
    fun `nothing dropped places nothing`() {
        val placed = overflowPlacements(
            dropped = emptyList(),
            tilesByPage = mapOf(0 to fullPage(0)),
            startPage = 0,
            columns = 2,
            rows = 2
        )

        assertTrue(placed.isEmpty())
    }
}
