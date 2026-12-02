package com.nendo.argosy.ui.components

import com.nendo.argosy.R
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridEditorFooterTest {

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))

    private fun grid(editor: GridEditorState?, editMode: TileEditMode = TileEditMode.NONE) = CustomGridState(
        tiles = listOf(game),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 2,
        storedPages = 1,
        editMode = editMode,
        editingTileId = 1L.takeIf { editMode != TileEditMode.NONE },
        editingRect = game.rect.takeIf { editMode != TileEditMode.NONE },
        editor = editor
    )

    private fun hints(state: CustomGridState) = state.editorFooterHints()?.map { it.button to it.labelRes }

    @Test
    fun `outside edit mode there are no editor hints`() {
        assertNull(grid(editor = null).editorFooterHints())
    }

    @Test
    fun `a lifted tile shows width, height, look and done`() {
        val lifted = grid(GridEditorState(level = EditorLevel.TILE), TileEditMode.MOVE)

        assertEquals(
            listOf(
                InputButton.LB_RB to R.string.home_footer_editor_width,
                InputButton.LT_RT to R.string.home_footer_editor_height,
                InputButton.Y to R.string.home_footer_editor_look,
                InputButton.START to R.string.home_footer_editor_done
            ),
            hints(lifted)
        )
    }

    @Test
    fun `the strip shows level, grid and done`() {
        val strip = grid(GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP))

        assertEquals(
            listOf(
                InputButton.LT_RT to R.string.home_footer_editor_level,
                InputButton.X to R.string.home_footer_editor_grid,
                InputButton.START to R.string.home_footer_editor_done
            ),
            hints(strip)
        )
    }

    @Test
    fun `a tile on the grid shows level, lift, hold for settings, options and done`() {
        val onGrid = grid(GridEditorState(level = EditorLevel.TILE))

        assertEquals(
            listOf(
                InputButton.LT_RT to R.string.home_footer_editor_level,
                InputButton.A to R.string.home_footer_editor_lift,
                InputButton.A to R.string.home_footer_editor_hold_settings,
                InputButton.X to R.string.home_footer_editor_options,
                InputButton.START to R.string.home_footer_editor_done
            ),
            hints(onGrid)
        )
    }

    @Test
    fun `an empty cell and the page level offer no lift or hold hint`() {
        val emptyCell = grid(GridEditorState(level = EditorLevel.TILE)).copy(cell = GridCell(3, 1))
        val page = grid(GridEditorState(level = EditorLevel.PAGE))

        listOf(emptyCell, page).forEach { state ->
            assertEquals(emptyList<Pair<InputButton, Int>>(), hints(state)?.filter { it.first == InputButton.A })
        }
    }

    @Test
    fun `a focused destructive card adds its hold hint`() {
        val base = grid(GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP))
        val removeIndex = base.editorStrip.indexOfFirst { it.id == EditorCardId.REMOVE }
        val onRemove = base.copy(editor = base.editor?.copy(cardIndex = removeIndex))

        assertEquals(
            InputButton.A to R.string.home_footer_editor_hold_remove,
            hints(onRemove)?.single { it.first == InputButton.A }
        )
    }

    @Test
    fun `an engaged card shows keep and revert`() {
        val keepRevert = listOf(
            InputButton.A to R.string.home_footer_editor_keep,
            InputButton.B to R.string.home_footer_editor_revert
        )
        val slider = grid(
            GridEditorState(level = EditorLevel.PAGE, area = EditorArea.STRIP, solo = EditorSolo(EditorCardId.BLUR, null))
        )
        val width = grid(
            GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP, solo = EditorSolo(EditorCardId.WIDTH, 1)),
            TileEditMode.MOVE
        )

        assertEquals(keepRevert, hints(slider))
        assertEquals(keepRevert, hints(width))
    }

    @Test
    fun `every editor hint survives the footer's category split`() {
        val lifted = grid(GridEditorState(level = EditorLevel.TILE), TileEditMode.MOVE)
        val strip = grid(GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP))
        val buttons = (hints(lifted).orEmpty() + hints(strip).orEmpty()).map { it.first }.toSet()

        assertEquals(
            setOf(InputButton.LB_RB, InputButton.LT_RT, InputButton.Y, InputButton.X, InputButton.START),
            buttons
        )
    }

    @Test
    fun `a picker lists only the controls it offers`() {
        val tabbed = FullScreenPickerUi(
            kind = GridPickerKind.TILE,
            tabs = listOf(PickerTab("a", R.string.home_footer_tile_picker_tab), PickerTab("b", R.string.home_footer_tile_picker_tab)),
            search = PickerSearch("", focused = false, keyboardOpen = false),
            emptyRes = R.string.ui_page_chooser_empty,
            jumpsByLetter = true
        )
        val plain = FullScreenPickerUi(kind = GridPickerKind.FOLDER, emptyRes = R.string.ui_page_chooser_empty)

        assertEquals(
            listOf(
                InputButton.LB_RB to R.string.home_footer_tile_picker_tab,
                InputButton.LT_RT to R.string.home_footer_tile_picker_jump,
                InputButton.Y to R.string.home_footer_tile_picker_search,
                InputButton.B to R.string.home_footer_tile_picker_back
            ),
            tabbed.footerHints().map { it.button to it.labelRes }
        )
        assertEquals(
            listOf(InputButton.B to R.string.home_footer_tile_picker_back),
            plain.footerHints().map { it.button to it.labelRes }
        )
    }

    @Test
    fun `the add page stub offers adding a page at the tile and page levels`() {
        val addPage = InputButton.A to R.string.home_footer_editor_add_page
        val onStub = { level: EditorLevel, area: EditorArea ->
            grid(GridEditorState(level = level, area = area)).copy(page = 2)
        }

        assertTrue(addPage in hints(onStub(EditorLevel.TILE, EditorArea.GRID)).orEmpty())
        assertTrue(addPage in hints(onStub(EditorLevel.PAGE, EditorArea.GRID)).orEmpty())
        assertFalse(addPage in hints(onStub(EditorLevel.TILE, EditorArea.PILL)).orEmpty())
        assertFalse(addPage in hints(onStub(EditorLevel.ALL, EditorArea.GRID)).orEmpty())
        assertFalse(addPage in hints(grid(GridEditorState(level = EditorLevel.TILE))).orEmpty())
    }

    @Test
    fun `an engaged card keeps keep and revert at every level`() {
        val keepRevert = listOf(
            InputButton.A to R.string.home_footer_editor_keep,
            InputButton.B to R.string.home_footer_editor_revert
        )
        val columns = grid(
            GridEditorState(
                level = EditorLevel.ALL,
                area = EditorArea.STRIP,
                solo = EditorSolo(EditorCardId.COLUMNS, 0, entryConfig = com.nendo.argosy.domain.model.CustomGridConfig())
            )
        )

        assertEquals(keepRevert, hints(columns))
    }

    @Test
    fun `the grid cursor shows only at the tile and folder levels while the grid holds the d-pad`() {
        assertTrue(grid(editor = null).showsGridCursor)
        assertTrue(grid(GridEditorState(level = EditorLevel.TILE)).showsGridCursor)
        assertFalse(grid(GridEditorState(level = EditorLevel.PAGE)).showsGridCursor)
        assertFalse(grid(GridEditorState(level = EditorLevel.ALL)).showsGridCursor)
        assertFalse(grid(GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP)).showsGridCursor)
        assertFalse(grid(GridEditorState(level = EditorLevel.TILE, area = EditorArea.PILL)).showsGridCursor)
    }

    @Test
    fun `the strip scrolls to the focused card only while it holds the d-pad`() {
        assertEquals(3, stripScrollIndex(focused = true, cardIndex = 3, cardCount = 5))
        assertEquals(4, stripScrollIndex(focused = true, cardIndex = 9, cardCount = 5))
        assertEquals(0, stripScrollIndex(focused = false, cardIndex = 3, cardCount = 5))
        assertEquals(0, stripScrollIndex(focused = true, cardIndex = 3, cardCount = 0))
    }
}
