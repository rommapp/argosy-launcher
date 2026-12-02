package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.adjacentSectionStart
import com.nendo.argosy.domain.model.sectionLines
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.GridPageSettings
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridEditorPageLevelTest {

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))
    private val other = HomeTile(id = 2L, pageIndex = 0, rect = TileRect(1, 0), target = HomeTileTargetRef.Game(8L))

    private var state = CustomGridState(
        tiles = listOf(game, other),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 1,
        storedPages = 2
    )

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = mockk<HomeTileRepository>(relaxed = true),
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val editor = coordinator.editor

    private val sections = mapOf(0 to GridPageSettings(), 4 to GridPageSettings(), 9 to GridPageSettings())

    private fun scrolling(axis: HomeScrollAxis, cell: GridCell) {
        state = state.copy(scrollAxis = axis, cell = cell, sectionSettings = sections, rows = 3)
    }

    @Test
    fun `adjacent sections step through every start including the implicit first`() {
        val starts = setOf(4, 9)

        assertEquals(4, adjacentSectionStart(0, starts, 1))
        assertEquals(9, adjacentSectionStart(4, starts, 1))
        assertNull(adjacentSectionStart(9, starts, 1))
        assertEquals(0, adjacentSectionStart(4, starts, -1))
        assertNull(adjacentSectionStart(0, starts, -1))
    }

    @Test
    fun `a section runs to the next start and the last runs on`() {
        val starts = setOf(0, 4, 9)

        assertEquals(0 until 4, sectionLines(0, starts))
        assertEquals(4 until 9, sectionLines(4, starts))
        assertEquals(9..Int.MAX_VALUE, sectionLines(9, starts))
        assertEquals(0..Int.MAX_VALUE, sectionLines(0, emptySet()))
    }

    @Test
    fun `on a paged grid the d-pad at the page level moves no cursor`() {
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.RIGHT))
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.LEFT))
        assertEquals(GridCell(0, 0), state.cell)
        assertEquals(0, state.page)
    }

    @Test
    fun `confirm at the page level opens the strip instead of lifting the tile under the cursor`() {
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.SECTION, editor.confirm())
        assertEquals(EditorArea.STRIP, state.editor?.area)
        assertNull(state.editingTileId)
    }

    @Test
    fun `on a paged grid the page level goes down into the strip and up to the pill`() {
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.STRIP, state.editor?.area)
        editor.move(GridDirection2D.UP)
        assertEquals(EditorArea.GRID, state.editor?.area)
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.UP))
        assertEquals(EditorArea.PILL, state.editor?.area)
        assertEquals(GridCell(0, 0), state.cell)
    }

    @Test
    fun `on a vertical scrolling grid up and down step between sections`() {
        scrolling(HomeScrollAxis.VERTICAL, GridCell(2, 5))
        editor.enter(EditorLevel.PAGE)

        assertEquals(4 until 9, state.focusedSectionLines)
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.DOWN))
        assertEquals(9, state.currentSectionStart)
        assertEquals(GridCell(2, 9), state.cell)
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.UP))
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.UP))
        assertEquals(0, state.currentSectionStart)
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.RIGHT))
        assertEquals(GridCell(2, 0), state.cell)
    }

    @Test
    fun `on a vertical scrolling grid the first section goes up to the pill and the last down to the strip`() {
        scrolling(HomeScrollAxis.VERTICAL, GridCell(0, 0))
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.UP))
        assertEquals(EditorArea.PILL, state.editor?.area)

        editor.move(GridDirection2D.DOWN)
        editor.move(GridDirection2D.DOWN)
        editor.move(GridDirection2D.DOWN)
        assertEquals(9, state.currentSectionStart)
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.STRIP, state.editor?.area)
    }

    @Test
    fun `on a horizontal scrolling grid left and right step between sections and down enters the strip`() {
        scrolling(HomeScrollAxis.HORIZONTAL, GridCell(4, 0))
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.RIGHT))
        assertEquals(GridCell(9, 0), state.cell)
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.RIGHT))
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.LEFT))
        assertEquals(GridCell(4, 0), state.cell)
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.STRIP, state.editor?.area)
    }

    @Test
    fun `the section band shows only at the section level while the grid holds the d-pad`() {
        scrolling(HomeScrollAxis.VERTICAL, GridCell(0, 5))

        assertNull(state.focusedSectionLines)
        editor.enter(EditorLevel.TILE)
        assertNull(state.focusedSectionLines)
        editor.setLevel(EditorLevel.PAGE)
        assertEquals(4 until 9, state.focusedSectionLines)
        editor.toggleStrip()
        assertNull(state.focusedSectionLines)
    }

    @Test
    fun `a paged grid draws no section band`() {
        editor.enter(EditorLevel.PAGE)

        assertNull(state.focusedSectionLines)
    }

    @Test
    fun `the tile level still moves the cursor between tiles`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.RIGHT))
        assertEquals(other, state.focusedTile)
    }
}
