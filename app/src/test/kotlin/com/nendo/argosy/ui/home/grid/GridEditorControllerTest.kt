package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.StickerOutlineColor
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.GridPageSettings
import com.nendo.argosy.ui.components.pageThumbs
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridEditorControllerTest {

    private val repository = mockk<HomeTileRepository>(relaxed = true)

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))

    private val sticker = HomeTile(
        id = 2L,
        pageIndex = 0,
        rect = TileRect(1, 0),
        target = HomeTileTargetRef.Sticker(TileImageSource.File("/s.png"))
    )

    private var state = CustomGridState(
        tiles = listOf(game, sticker),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 1,
        storedPages = 2,
        engagedTileId = 1L
    )

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val editor = coordinator.editor

    private fun cardIndex(id: EditorCardId): Int = state.editorStrip.indexOfFirst { it.id == id }

    @Test
    fun `entering edit mode starts at the given level on the grid and lets go of an engaged tile`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertEquals(EditorArea.GRID, state.editor?.area)
        assertNull(state.engagedTileId)
    }

    @Test
    fun `up past the top row lands on the pill, which steps levels and returns down to the grid`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.UP))
        assertEquals(EditorArea.PILL, state.editor?.area)
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.RIGHT))
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.RIGHT))
        assertEquals(EditorLevel.ALL, state.editor?.level)
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.RIGHT))
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.UP))
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.GRID, state.editor?.area)
    }

    @Test
    fun `down past the bottom row enters the strip, where left and right wrap`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.STRIP, state.editor?.area)
        editor.move(GridDirection2D.LEFT)
        assertEquals(state.editorStrip.lastIndex, state.editor?.cardIndex)
        editor.move(GridDirection2D.RIGHT)
        assertEquals(0, state.editor?.cardIndex)
    }

    @Test
    fun `an empty cell has no strip to enter`() {
        state = state.copy(cell = GridCell(3, 0))
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.GRID, state.editor?.area)
        assertEquals(EditorPress.BOUNDARY, editor.toggleStrip())
    }

    @Test
    fun `up on a card without an in-place value returns to the grid`() {
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.FOLDER))

        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.UP))
        assertEquals(EditorArea.GRID, state.editor?.area)
    }

    @Test
    fun `up and down on the look card change a sticker's outline in place`() {
        state = state.copy(cell = GridCell(1, 0))
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.LOOK))

        editor.move(GridDirection2D.UP)

        val outline = (state.tiles.first { it.id == 2L }.target as HomeTileTargetRef.Sticker).outline
        assertTrue(outline.enabled)
        assertEquals(StickerOutlineColor.WHITE, outline.color)
        assertEquals(EditorArea.STRIP, state.editor?.area)
    }

    @Test
    fun `the strip toggles with the grid and stays put while a tile is lifted`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.SECTION, editor.toggleStrip())
        assertEquals(EditorArea.STRIP, state.editor?.area)
        assertEquals(EditorPress.SECTION, editor.toggleStrip())
        assertEquals(EditorArea.GRID, state.editor?.area)
        editor.confirm()
        assertEquals(EditorPress.SILENT, editor.toggleStrip())
    }

    @Test
    fun `a level with no cards moves focus out of the strip`() {
        state = state.copy(cell = GridCell(3, 0))
        editor.enter(EditorLevel.PAGE)
        editor.toggleStrip()

        editor.setLevel(EditorLevel.TILE)

        assertEquals(EditorArea.GRID, state.editor?.area)
        assertEquals(0, state.editor?.cardIndex)
    }

    @Test
    fun `a blur slider steps up from default and back restores default`() {
        editor.enter(EditorLevel.PAGE)
        editor.focusCard(cardIndex(EditorCardId.BLUR))
        editor.confirm()

        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.LEFT))
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.RIGHT))
        assertEquals(0, state.pageSettings[0]?.blurPercent)
        editor.move(GridDirection2D.RIGHT)
        assertTrue((state.pageSettings[0]?.blurPercent ?: 0) > 0)

        assertEquals(EditorPress.BACK, editor.back())
        assertNull(state.pageSettings[0]?.blurPercent)
        assertNull(state.editor?.solo)
    }

    @Test
    fun `a slider stepped down below zero returns to default`() {
        state = state.copy(pageSettings = mapOf(0 to GridPageSettings(blurPercent = 0)))
        editor.enter(EditorLevel.PAGE)
        editor.focusCard(cardIndex(EditorCardId.BLUR))
        editor.confirm()

        editor.move(GridDirection2D.LEFT)

        assertNull(state.pageSettings[0]?.blurPercent)
        assertEquals(EditorPress.SELECT, editor.confirm())
        assertNull(state.pageSettings[0]?.blurPercent)
    }

    @Test
    fun `back on an untouched slider writes nothing`() {
        editor.enter(EditorLevel.PAGE)
        editor.focusCard(cardIndex(EditorCardId.DIM))
        editor.confirm()

        editor.back()

        assertNull(state.pageSettings[0])
    }

    @Test
    fun `the all pages level moves between page thumbnails and wraps`() {
        editor.enter(EditorLevel.ALL)

        assertEquals(0, state.editor?.thumbIndex)
        editor.move(GridDirection2D.LEFT)
        assertEquals(2, state.editor?.thumbIndex)
        editor.move(GridDirection2D.RIGHT)
        assertEquals(0, state.editor?.thumbIndex)
        assertEquals(EditorPress.SECTION, editor.move(GridDirection2D.DOWN))
        assertEquals(EditorArea.STRIP, state.editor?.area)
    }

    @Test
    fun `a page thumbnail opens that page at the page level`() {
        editor.enter(EditorLevel.ALL)
        editor.move(GridDirection2D.RIGHT)

        assertEquals(EditorPress.SELECT, editor.confirm())

        assertEquals(1, state.page)
        assertEquals(EditorLevel.PAGE, state.editor?.level)
    }

    @Test
    fun `the new page thumbnail adds a page and stays at all pages`() {
        editor.enter(EditorLevel.ALL)
        editor.activateThumb(2)

        assertEquals(2, state.pendingPage)
        assertEquals(2, state.page)
        assertEquals(EditorLevel.ALL, state.editor?.level)
        assertEquals(4, pageThumbs(state).size)
    }

    @Test
    fun `an all pages card writes the stepped grid config through the store`() {
        val written = mutableListOf<CustomGridConfig>()
        val storing = CustomGridCoordinator(
            context = mockk<Context>(relaxed = true),
            scope = CoroutineScope(Dispatchers.Unconfined),
            repository = repository,
            ownerUserId = { null },
            pickerEntries = { _, _, _ -> emptyList() },
            onGridConfig = { written += it },
            read = { state },
            write = { transform -> state = transform(state) }
        )
        state = state.copy(gridConfig = CustomGridConfig(columns = GridAxis.Fixed(4), rows = GridAxis.Fixed(1)))
        storing.editor.enter(EditorLevel.ALL)
        storing.editor.focusCard(cardIndex(EditorCardId.COLUMNS))

        assertEquals(EditorPress.DONE, storing.editor.move(GridDirection2D.UP))

        assertEquals(GridAxis.Fixed(5), written.single().columns)
        assertEquals(GridAxis.Fixed(5), state.gridConfig.columns)
    }

    @Test
    fun `an all pages card does nothing on a surface with no store`() {
        editor.enter(EditorLevel.ALL)
        editor.focusCard(cardIndex(EditorCardId.COLUMNS))

        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.UP))
    }

    @Test
    fun `confirm lifts the focused tile and back puts it back without leaving edit mode`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.SELECT, editor.confirm())
        assertTrue(state.isEditing)
        editor.stepWidth(1)
        assertEquals(EditorPress.BACK, editor.back())
        assertFalse(state.isEditing)
        assertEquals(EditorLevel.TILE, state.editor?.level)
        coVerify(exactly = 0) { repository.move(any(), any(), any()) }
    }

    @Test
    fun `width steps through every span, then fill row, and back`() {
        editor.enter(EditorLevel.TILE)
        editor.confirm()

        repeat(3) { assertEquals(EditorPress.DONE, editor.stepWidth(1)) }
        assertEquals(4, state.editingRect?.columnSpan)
        assertEquals(EditorPress.DONE, editor.stepWidth(1))
        assertEquals(true, state.editingFillRow)
        assertEquals(EditorPress.BOUNDARY, editor.stepWidth(1))
        assertEquals(EditorPress.DONE, editor.stepWidth(-1))
        assertEquals(false, state.editingFillRow)
        assertEquals(4, state.editingRect?.columnSpan)
    }

    @Test
    fun `width on a grid whose columns scroll stops at the columns the screen shows`() {
        state = state.copy(
            tiles = listOf(game.copy(kind = HomeGridKind.SCROLL)),
            scrollAxis = HomeScrollAxis.HORIZONTAL
        )
        editor.enter(EditorLevel.TILE)
        editor.confirm()

        repeat(3) { assertEquals(EditorPress.DONE, editor.stepWidth(1)) }
        assertEquals(4, state.editingRect?.columnSpan)
        assertEquals(EditorPress.BOUNDARY, editor.stepWidth(1))
        assertEquals(4, state.editingRect?.columnSpan)
        assertEquals(EditorPress.DONE, editor.stepWidth(-1))
        assertEquals(3, state.editingRect?.columnSpan)
    }

    @Test
    fun `dropping a fill row draft stores the flag`() {
        editor.enter(EditorLevel.TILE)
        editor.confirm()
        repeat(4) { editor.stepWidth(1) }

        editor.confirm()

        assertFalse(state.isEditing)
        assertNull(state.editingFillRow)
        coVerify(exactly = 1) { repository.setFillRow(1L, true) }
    }

    @Test
    fun `a width step on a resting tile commits through the drop`() {
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.DONE, editor.stepWidth(1))

        assertFalse(state.isEditing)
        coVerify(exactly = 1) { repository.move(any(), TileRect(0, 0, 2, 1), 0) }
    }

    @Test
    fun `back on the grid leaves the tile level and steps zoom down from the others`() {
        editor.enter(EditorLevel.PAGE)

        assertEquals(EditorPress.SECTION, editor.back())
        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertEquals(EditorPress.BACK, editor.back())
        assertNull(state.editor)
    }

    @Test
    fun `back from the strip returns to the grid`() {
        editor.enter(EditorLevel.TILE)
        editor.toggleStrip()

        assertEquals(EditorPress.BACK, editor.back())
        assertEquals(EditorArea.GRID, state.editor?.area)
    }

    @Test
    fun `leaving edit mode drops a lifted tile`() {
        editor.enter(EditorLevel.TILE)
        editor.confirm()
        editor.stepWidth(1)

        editor.exit()

        assertNull(state.editor)
        assertFalse(state.isEditing)
        coVerify(exactly = 1) { repository.move(any(), TileRect(0, 0, 2, 1), 0) }
    }

    @Test
    fun `leaving edit mode steps the cursor off a sticker`() {
        state = state.copy(cell = GridCell(1, 0))
        editor.enter(EditorLevel.TILE)

        editor.exit()

        assertNotEquals(GridCell(1, 0), state.cell)
    }

    @Test
    fun `the look shortcut works only on a lifted tile`() {
        state = state.copy(cell = GridCell(1, 0))
        editor.enter(EditorLevel.TILE)

        assertEquals(EditorPress.SILENT, editor.cycleLook())
        editor.confirm()
        assertEquals(EditorPress.TOGGLE, editor.cycleLook())

        val outline = (state.tiles.first { it.id == 2L }.target as HomeTileTargetRef.Sticker).outline
        assertTrue(outline.enabled)
    }

    @Test
    fun `a completed hold runs only the destructive card still focused`() {
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.WIDTH))

        editor.confirmDestructive(EditorCardId.REMOVE)
        coVerify(exactly = 0) { repository.remove(any()) }

        editor.focusCard(cardIndex(EditorCardId.REMOVE))
        editor.confirmDestructive(EditorCardId.REMOVE)
        coVerify(exactly = 1) { repository.remove(1L) }
        assertEquals(EditorArea.GRID, state.editor?.area)
    }

    @Test
    fun `a tap on the grid takes focus back from the strip`() {
        editor.enter(EditorLevel.TILE)
        editor.toggleStrip()

        coordinator.setCell(GridCell(2, 0))

        assertEquals(EditorArea.GRID, state.editor?.area)
    }

    @Test
    fun `a confirm on a destructive card does nothing by itself`() {
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.REMOVE))

        assertEquals(EditorPress.SILENT, editor.confirm())
        coVerify(exactly = 0) { repository.remove(any()) }
    }
}
