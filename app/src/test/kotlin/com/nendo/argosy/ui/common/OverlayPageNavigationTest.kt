package com.nendo.argosy.ui.common

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.preferences.MenuWrapMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayPageNavigationTest {

    private val page = OverlayPageUi(
        layout = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED),
        canDrag = true,
        hasRoot = true
    )

    private val stats = page.rows.indexOf(OverlayPageRow.Readouts(OverlayGroup.STATS))
    private val performance = page.rows.indexOf(OverlayPageRow.Readouts(OverlayGroup.PERFORMANCE))
    private val lastPosition = page.rows.indexOf(OverlayPageRow.Position(OverlayGroup.PLAYERS))
    private val drag = page.rows.indexOf(OverlayPageRow.Drag)

    private fun at(row: Int, chip: Int = 0) = OverlayPageFocus(row, chip)

    @Test
    fun `the expanded page lays out five stats chips and two performance chips`() {
        assertEquals(
            listOf(
                OverlayPageRow.Detail,
                OverlayPageRow.Style,
                OverlayPageRow.Position(OverlayGroup.STATS),
                OverlayPageRow.Position(OverlayGroup.PERFORMANCE),
                OverlayPageRow.Position(OverlayGroup.PLAYERS),
                OverlayPageRow.Readouts(OverlayGroup.STATS),
                OverlayPageRow.Readouts(OverlayGroup.PERFORMANCE),
                OverlayPageRow.Drag
            ),
            page.rows
        )
        assertEquals(5, page.chipCount(page.rows[stats]))
        assertEquals(2, page.chipCount(page.rows[performance]))
    }

    @Test
    fun `Down from the row above a grid enters its top line`() {
        assertEquals(at(stats, 0), OverlayPageNavigation.down(page, at(lastPosition), MenuWrapMode.OFF))
    }

    @Test
    fun `Down inside a grid moves one line and lands on the last chip of a short line`() {
        assertEquals(at(stats, 4), OverlayPageNavigation.down(page, at(stats, 1), MenuWrapMode.OFF))
        assertEquals(at(stats, 4), OverlayPageNavigation.down(page, at(stats, 2), MenuWrapMode.OFF))
    }

    @Test
    fun `Down from the bottom line of a grid enters the next grid in the same column`() {
        assertEquals(at(performance, 1), OverlayPageNavigation.down(page, at(stats, 4), MenuWrapMode.OFF))
        assertEquals(at(performance, 0), OverlayPageNavigation.down(page, at(stats, 3), MenuWrapMode.OFF))
    }

    @Test
    fun `Down from the bottom line of the last grid moves to the next row`() {
        assertEquals(at(drag), OverlayPageNavigation.down(page, at(performance, 1), MenuWrapMode.OFF))
    }

    @Test
    fun `Up inside a grid moves one line`() {
        assertEquals(at(stats, 0), OverlayPageNavigation.up(page, at(stats, 3), MenuWrapMode.OFF))
        assertEquals(at(stats, 1), OverlayPageNavigation.up(page, at(stats, 4), MenuWrapMode.OFF))
    }

    @Test
    fun `Up from the top line of a grid moves to the row above`() {
        assertEquals(at(lastPosition), OverlayPageNavigation.up(page, at(stats, 2), MenuWrapMode.OFF))
    }

    @Test
    fun `Up into a grid from below lands on its bottom line in the same column`() {
        assertEquals(at(stats, 4), OverlayPageNavigation.up(page, at(performance, 1), MenuWrapMode.OFF))
        assertEquals(at(stats, 3), OverlayPageNavigation.up(page, at(performance, 0), MenuWrapMode.OFF))
        assertEquals(at(performance, 0), OverlayPageNavigation.up(page, at(drag), MenuWrapMode.OFF))
    }

    @Test
    fun `Up at the top and Down at the bottom stop without wrapping`() {
        assertNull(OverlayPageNavigation.up(page, at(0), MenuWrapMode.OFF))
        assertNull(OverlayPageNavigation.down(page, at(drag), MenuWrapMode.OFF))
    }

    @Test
    fun `Up at the top and Down at the bottom wrap with wrapping on`() {
        assertEquals(at(drag), OverlayPageNavigation.up(page, at(0), MenuWrapMode.AUTO))
        assertEquals(at(0), OverlayPageNavigation.down(page, at(drag), MenuWrapMode.AUTO))
    }

    @Test
    fun `Left moves one chip and stops at the first column`() {
        assertEquals(at(stats, 0), OverlayPageNavigation.left(page, at(stats, 1)))
        assertNull(OverlayPageNavigation.left(page, at(stats, 0)))
        assertNull(OverlayPageNavigation.left(page, at(stats, 3)))
    }

    @Test
    fun `Right moves one chip and stops past the last chip on a line`() {
        assertEquals(at(stats, 1), OverlayPageNavigation.right(page, at(stats, 0)))
        assertNull(OverlayPageNavigation.right(page, at(stats, 2)))
        assertNull(OverlayPageNavigation.right(page, at(stats, 4)))
        assertNull(OverlayPageNavigation.right(page, at(performance, 1)))
    }

    @Test
    fun `Left and Right leave rows without a grid to the row's own control`() {
        assertNull(OverlayPageNavigation.left(page, at(0)))
        assertNull(OverlayPageNavigation.right(page, at(0)))
        assertNull(OverlayPageNavigation.right(page, at(drag)))
    }

    @Test
    fun `entering a grid shorter than the column clamps to its last chip`() {
        val noRoot = page.copy(hasRoot = false)

        assertEquals(1, noRoot.chipCount(noRoot.rows[performance]))
        assertEquals(at(performance, 0), OverlayPageNavigation.down(noRoot, at(stats, 4), MenuWrapMode.OFF))
    }

    @Test
    fun `focus keeps its row when rows above it disappear`() {
        val compact = page.copy(layout = page.layout.copy(detail = OverlayDetail.COMPACT))

        val kept = OverlayPageNavigation.retarget(page, compact, at(drag))

        assertEquals(OverlayPageRow.Drag, compact.rows[kept.row])
    }

    @Test
    fun `focus on a row that disappears is clamped into the page`() {
        val compact = page.copy(layout = page.layout.copy(detail = OverlayDetail.COMPACT))

        val kept = OverlayPageNavigation.retarget(page, compact, at(performance, 1))

        assertEquals(OverlayPageNavigation.clamp(compact, at(performance, 1)), kept)
    }
}
