package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridShape
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTileAutoAdd
import com.nendo.argosy.domain.model.MAX_GRID_AXIS_COUNT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridConfigAdjustedTest {

    private val measured = CustomGridShape(columns = 6, rows = 3)

    private fun config(columns: GridAxis, rows: GridAxis) = CustomGridConfig(columns = columns, rows = rows)

    private fun step(config: CustomGridConfig, id: EditorCardId, delta: Int): CustomGridConfig? =
        gridConfigAdjusted(config, id, delta, measured)

    @Test
    fun `settings no longer lists custom grid rows`() {
        assertTrue(homeLayoutFieldsFor(HomeLayoutKind.CUSTOM_GRID).isEmpty())
    }

    @Test
    fun `right from fill on columns reaches two and left returns to fill`() {
        val right = step(config(GridAxis.Fill, GridAxis.Fixed(3)), EditorCardId.COLUMNS, 1)!!
        val left = step(right, EditorCardId.COLUMNS, -1)!!

        assertEquals(GridAxis.Fixed(2), right.columns)
        assertEquals(GridAxis.Fill, left.columns)
    }

    @Test
    fun `stepping rows down to fill locks the open columns at the measured count`() {
        val adjusted = step(config(GridAxis.Fill, GridAxis.Fixed(2)), EditorCardId.ROWS, -1)!!

        assertEquals(GridAxis.Fixed(6), adjusted.columns)
        assertEquals(GridAxis.Fill, adjusted.rows)
    }

    @Test
    fun `stepping columns down to fill locks the open rows at the measured count`() {
        val adjusted = step(config(GridAxis.Fixed(2), GridAxis.Fill), EditorCardId.COLUMNS, -1)!!

        assertEquals(GridAxis.Fill, adjusted.columns)
        assertEquals(GridAxis.Fixed(3), adjusted.rows)
    }

    @Test
    fun `left from fill on rows reaches scroll with the columns still locked`() {
        val filled = step(config(GridAxis.Fill, GridAxis.Fixed(2)), EditorCardId.ROWS, -1)!!
        val scrolled = step(filled, EditorCardId.ROWS, -1)!!

        assertEquals(GridAxis.Fixed(6), scrolled.columns)
        assertEquals(GridAxis.Scroll, scrolled.rows)
    }

    @Test
    fun `scrolling the columns while the rows fill locks the rows`() {
        val filled = step(config(GridAxis.Fixed(2), GridAxis.Fill), EditorCardId.COLUMNS, -1)!!
        val scrolled = step(filled, EditorCardId.COLUMNS, -1)!!

        assertEquals(GridAxis.Scroll, scrolled.columns)
        assertEquals(GridAxis.Fixed(3), scrolled.rows)
    }

    @Test
    fun `a step past either end of the axis stepper changes nothing`() {
        val atEnds = config(GridAxis.Scroll, GridAxis.Fixed(MAX_GRID_AXIS_COUNT))

        assertNull(step(atEnds, EditorCardId.COLUMNS, -1))
        assertNull(step(atEnds, EditorCardId.ROWS, 1))
    }

    @Test
    fun `a step away from the end of the axis stepper moves`() {
        val atEnds = config(GridAxis.Scroll, GridAxis.Fixed(MAX_GRID_AXIS_COUNT))

        assertEquals(GridAxis.Fill, step(atEnds, EditorCardId.COLUMNS, 1)?.columns)
        assertEquals(GridAxis.Fixed(MAX_GRID_AXIS_COUNT - 1), step(atEnds, EditorCardId.ROWS, -1)?.rows)
    }

    @Test
    fun `toggles set on to the right and off to the left, and report a step that changes nothing`() {
        val base = CustomGridConfig(showEmptySlots = true, autoFit = false, persistBlankPages = false)

        assertNull(step(base, EditorCardId.EMPTY_SLOTS, 1))
        assertEquals(false, step(base, EditorCardId.EMPTY_SLOTS, -1)?.showEmptySlots)
        assertEquals(true, step(base, EditorCardId.AUTO_FIT, 1)?.autoFit)
        assertEquals(true, step(base, EditorCardId.KEEP_PAGES, 1)?.persistBlankPages)
    }

    @Test
    fun `adding new games wraps through its choices`() {
        val off = CustomGridConfig(autoAdd = HomeTileAutoAdd.OFF)

        assertEquals(HomeTileAutoAdd.AUTO, step(off, EditorCardId.AUTO_ADD, 1)?.autoAdd)
        assertEquals(HomeTileAutoAdd.PROMPT, step(off, EditorCardId.AUTO_ADD, -1)?.autoAdd)
    }

    @Test
    fun `a card outside the all pages level changes no grid setting`() {
        assertNull(step(CustomGridConfig(), EditorCardId.BLUR, 1))
        assertNull(step(CustomGridConfig(), EditorCardId.WIDTH, 1))
    }
}
