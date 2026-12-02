package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FILL_ID = 1L
private const val BLOCKER_ID = 2L
private const val OTHER_ID = 3L

class FillRowTest {

    private fun tile(
        id: Long,
        column: Int,
        row: Int,
        columnSpan: Int = 1,
        rowSpan: Int = 1,
        fillRow: Boolean = false,
        target: HomeTileTargetRef = HomeTileTargetRef.Game(id)
    ) = HomeTile(
        id = id,
        pageIndex = 0,
        rect = TileRect(column, row, columnSpan, rowSpan),
        target = target,
        fillRow = fillRow
    )

    private fun fill(column: Int, row: Int, columnSpan: Int = 1, rowSpan: Int = 1) =
        tile(FILL_ID, column, row, columnSpan, rowSpan, fillRow = true)

    private fun List<HomeTile>.rectOf(id: Long): TileRect = single { it.id == id }.rect

    @Test
    fun `a fill tile on an empty row reaches the last column`() {
        val measured = measureFillRows(listOf(fill(1, 0)), columns = 5)

        assertEquals(TileRect(1, 0, 4, 1), measured.rectOf(FILL_ID))
        val placed = placeTiles(listOf(fill(1, 0)), columns = 5, rows = 2).placed
        assertEquals(TileRect(1, 0, 4, 1), placed.rectOf(FILL_ID))
    }

    @Test
    fun `a fill tile stops at the nearest tile to its right`() {
        val tiles = listOf(fill(0, 0), tile(BLOCKER_ID, 4, 0), tile(OTHER_ID, 3, 0))

        assertEquals(TileRect(0, 0, 3, 1), measureFillRows(tiles, columns = 6).rectOf(FILL_ID))
    }

    @Test
    fun `a tile to the left or on another row does not stop a fill tile`() {
        val tiles = listOf(fill(2, 1), tile(BLOCKER_ID, 0, 1), tile(OTHER_ID, 4, 0))

        assertEquals(TileRect(2, 1, 4, 1), measureFillRows(tiles, columns = 6).rectOf(FILL_ID))
    }

    @Test
    fun `a two-row fill tile stops at the nearest blocker in either row`() {
        val lowerNearer = listOf(fill(0, 0, rowSpan = 2), tile(BLOCKER_ID, 4, 0), tile(OTHER_ID, 2, 1))
        val upperNearer = listOf(fill(0, 0, rowSpan = 2), tile(BLOCKER_ID, 2, 0), tile(OTHER_ID, 4, 1))

        assertEquals(TileRect(0, 0, 2, 2), measureFillRows(lowerNearer, columns = 6).rectOf(FILL_ID))
        assertEquals(TileRect(0, 0, 2, 2), measureFillRows(upperNearer, columns = 6).rectOf(FILL_ID))
    }

    @Test
    fun `a tall blocker anchored above the fill tile's row still stops it`() {
        val tiles = listOf(fill(0, 1), tile(BLOCKER_ID, 3, 0, rowSpan = 2))

        assertEquals(TileRect(0, 1, 3, 1), measureFillRows(tiles, columns = 6).rectOf(FILL_ID))
    }

    @Test
    fun `a tile dropped into the stretch shrinks the fill tile and stays where it was dropped`() {
        val settled = settleAfterEdit(
            editing = tile(BLOCKER_ID, 2, 0),
            others = listOf(fill(0, 0, columnSpan = 4)),
            columns = 4,
            rows = 2
        )

        assertEquals(TileRect(2, 0, 1, 1), settled.placed.rectOf(BLOCKER_ID))
        assertEquals(TileRect(0, 0, 2, 1), settled.placed.rectOf(FILL_ID))
        assertTrue(settled.displaced.isEmpty())
    }

    @Test
    fun `a blocker moving away lets the fill tile grow back to the edge`() {
        val settled = settleAfterEdit(
            editing = tile(BLOCKER_ID, 2, 1),
            others = listOf(fill(0, 0, columnSpan = 2)),
            columns = 4,
            rows = 2
        )

        assertEquals(TileRect(0, 0, 4, 1), settled.placed.rectOf(FILL_ID))
    }

    @Test
    fun `a tile pushed into the stretch shrinks the fill tile`() {
        val settled = settleAfterEdit(
            editing = tile(OTHER_ID, 0, 1, columnSpan = 4),
            others = listOf(fill(0, 0, columnSpan = 4), tile(BLOCKER_ID, 2, 1)),
            columns = 4,
            rows = 2
        )

        assertEquals(TileRect(2, 0, 1, 1), settled.placed.rectOf(BLOCKER_ID))
        assertEquals(TileRect(0, 0, 2, 1), settled.placed.rectOf(FILL_ID))
        assertTrue(settled.displaced.isEmpty())
    }

    @Test
    fun `a fill tile being arranged is measured where it lands`() {
        val settled = settleAfterEdit(
            editing = fill(1, 0, columnSpan = 1),
            others = listOf(tile(BLOCKER_ID, 4, 0)),
            columns = 6,
            rows = 2
        )

        assertEquals(TileRect(1, 0, 3, 1), settled.placed.rectOf(FILL_ID))
    }

    @Test
    fun `a column count change re-measures the fill tile`() {
        val stored = listOf(fill(1, 0, columnSpan = 3))

        assertEquals(TileRect(1, 0, 5, 1), placeTiles(stored, columns = 6, rows = 1).placed.rectOf(FILL_ID))
        assertEquals(TileRect(1, 0, 2, 1), placeTiles(stored, columns = 3, rows = 1).placed.rectOf(FILL_ID))
    }

    @Test
    fun `a fill tile never measures below its minimum span`() {
        val media = tile(
            FILL_ID, 0, 0, columnSpan = 2, rowSpan = 2, fillRow = true,
            target = HomeTileTargetRef.LocalMedia("/clip.mp4")
        )

        assertEquals(
            TileRect(0, 0, 2, 2),
            measureFillRows(listOf(media, tile(BLOCKER_ID, 1, 0)), columns = 4).rectOf(FILL_ID)
        )
    }

    @Test
    fun `a fill tile squeezed below its minimum yields its place to the blocker`() {
        val media = tile(
            FILL_ID, 0, 0, columnSpan = 4, rowSpan = 2, fillRow = true,
            target = HomeTileTargetRef.LocalMedia("/clip.mp4")
        )
        val placement = placeTiles(listOf(media, tile(BLOCKER_ID, 1, 0)), columns = 4, rows = 3)

        assertEquals(listOf(BLOCKER_ID), placement.placed.map { it.id })
        assertEquals(listOf(FILL_ID), placement.displaced.map { it.id })
    }

    @Test
    fun `a fill tile squeezed below its minimum while settling is pushed like any other tile`() {
        val media = tile(
            FILL_ID, 0, 0, columnSpan = 4, rowSpan = 2, fillRow = true,
            target = HomeTileTargetRef.LocalMedia("/clip.mp4")
        )

        val settled = settleAfterEdit(editing = tile(BLOCKER_ID, 1, 0), others = listOf(media), columns = 4, rows = 3)

        assertEquals(TileRect(1, 0, 1, 1), settled.placed.rectOf(BLOCKER_ID))
        assertEquals(TileRect(2, 0, 2, 2), settled.placed.rectOf(FILL_ID))
    }

    @Test
    fun `fill row has no effect when the columns scroll`() {
        val stored = listOf(fill(0, 0, columnSpan = 2))

        assertEquals(stored, measureFillRows(stored, columns = SCROLL_AXIS_BOUND))
        assertEquals(
            TileRect(0, 0, 2, 1),
            placeScrollTiles(stored, lanes = 3, axis = HomeScrollAxis.HORIZONTAL).rectOf(FILL_ID)
        )
    }

    @Test
    fun `a fill tile on a vertically scrolling grid reaches the last lane`() {
        val stored = listOf(fill(1, 0), tile(BLOCKER_ID, 0, 1))

        assertEquals(
            TileRect(1, 0, 3, 1),
            placeScrollTiles(stored, lanes = 4, axis = HomeScrollAxis.VERTICAL).rectOf(FILL_ID)
        )
    }

    @Test
    fun `a fill tile in a folder is left alone`() {
        val member = fill(0, 0).copy(parentTileId = 9L)

        assertEquals(listOf(member), measureFillRows(listOf(member), columns = 4))
    }
}
