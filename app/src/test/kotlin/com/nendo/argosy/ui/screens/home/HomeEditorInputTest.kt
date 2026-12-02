package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.FolderOverlayState
import com.nendo.argosy.ui.components.GridEditorState
import com.nendo.argosy.ui.components.PageChooserKind
import com.nendo.argosy.ui.components.PageChooserState
import com.nendo.argosy.ui.components.TileEditMode
import com.nendo.argosy.ui.home.grid.EditorPress
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeEditorInputTest {

    private val editing = CustomGridState(editor = GridEditorState())

    private val lifted = CustomGridState(editor = GridEditorState(), editMode = TileEditMode.MOVE, editingTileId = 1L)

    private fun handler(
        grid: CustomGridState,
        followTriggers: Boolean = false
    ): Pair<HomeInputHandler, HomeInputActions> {
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(HomeUiState(layoutKind = HomeLayoutKind.CUSTOM_GRID, customGrid = grid))
        every { actions.quickNavigation() } returns followTriggers
        every { actions.rowsFollowTriggers() } returns followTriggers
        every { actions.editorMove(any()) } returns EditorPress.DONE
        every { actions.editorConfirm() } returns EditorPress.SELECT
        every { actions.editorLongConfirm() } returns EditorPress.SECTION
        every { actions.editorBack() } returns EditorPress.BACK
        every { actions.editorToggleStrip() } returns EditorPress.SECTION
        every { actions.editorStepLevel(any()) } returns EditorPress.SECTION
        every { actions.editorStepWidth(any()) } returns EditorPress.DONE
        every { actions.editorStepHeight(any()) } returns EditorPress.DONE
        every { actions.editorCycleLook() } returns EditorPress.TOGGLE
        return HomeInputHandler(actions, true, {}, {}, {}) to actions
    }

    @Test
    fun `the d-pad, confirm and back go to the editor`() {
        val (handler, actions) = handler(editing)

        handler.onUp()
        handler.onDown()
        handler.onLeft()
        handler.onRight()
        assertTrue(handler.onConfirm().handled)
        assertTrue(handler.onBack().handled)

        GridDirection2D.entries.forEach { direction -> verify(exactly = 1) { actions.editorMove(direction) } }
        verify(exactly = 1) { actions.editorConfirm() }
        verify(exactly = 1) { actions.editorBack() }
        verify(exactly = 0) { actions.moveCustomGridFocus(any()) }
        verify(exactly = 0) { actions.focusAppBar() }
    }

    @Test
    fun `the triggers switch levels and the bumpers turn pages whatever the navigation settings`() {
        listOf(false, true).forEach { follow ->
            val (handler, actions) = handler(editing, followTriggers = follow)

            assertTrue(handler.onNextTrigger().handled)
            assertTrue(handler.onPrevSection().handled)

            verify(exactly = 1) { actions.editorStepLevel(1) }
            verify(exactly = 1) { actions.turnCustomGridPage(-1) }
            verify(exactly = 0) { actions.nextRow() }
            verify(exactly = 0) { actions.previousRow() }
        }
    }

    @Test
    fun `a lifted tile takes the bumpers for width and the triggers for height`() {
        val (handler, actions) = handler(lifted)

        handler.onNextSection()
        handler.onPrevTrigger()

        verify(exactly = 1) { actions.editorStepWidth(1) }
        verify(exactly = 1) { actions.editorStepHeight(-1) }
        verify(exactly = 0) { actions.turnCustomGridPage(any()) }
    }

    @Test
    fun `x moves to the strip and y steps the look, with no grid shortcut leaking through`() {
        val (handler, actions) = handler(editing)

        assertTrue(handler.onContextMenu().handled)
        assertTrue(handler.onSecondaryAction().handled)

        verify(exactly = 1) { actions.editorToggleStrip() }
        verify(exactly = 1) { actions.editorCycleLook() }
        verify(exactly = 0) { actions.advanceFocusGame() }
        verify(exactly = 0) { actions.rerollRandomTile() }
    }

    @Test
    fun `holding confirm goes to the editor, resting or lifted, and never opens the tile menu`() {
        listOf(editing, lifted).forEach { grid ->
            val (handler, actions) = handler(grid)

            assertTrue(handler.onLongConfirm().handled)

            verify(exactly = 1) { actions.editorLongConfirm() }
            verify(exactly = 0) { actions.editorConfirm() }
            verify(exactly = 0) { actions.holdGridCell() }
        }
    }

    @Test
    fun `holding confirm under an open chooser stays with the chooser`() {
        val (handler, actions) = handler(
            editing.copy(pageChooser = PageChooserState(kind = PageChooserKind.MUSIC, page = 0))
        )

        assertTrue(handler.onLongConfirm().handled)

        verify(exactly = 0) { actions.editorLongConfirm() }
    }

    @Test
    fun `start leaves edit mode instead of opening the drawer`() {
        var drawerToggles = 0
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(HomeUiState(layoutKind = HomeLayoutKind.CUSTOM_GRID, customGrid = editing))
        val handler = HomeInputHandler(actions, true, {}, {}, { drawerToggles++ })

        assertTrue(handler.onMenu().handled)

        verify(exactly = 1) { actions.exitEditMode() }
        assertTrue(drawerToggles == 0)
    }

    @Test
    fun `an open folder hands every press to the editor in edit mode`() {
        val zoomed = editing.copy(
            editor = GridEditorState(level = EditorLevel.FOLDER),
            folderOverlay = FolderOverlayState(folderId = 2L)
        )
        val (handler, actions) = handler(zoomed)
        val folder = handler.folderOverlayInput

        assertTrue(folder.onLeft().handled)
        assertTrue(folder.onConfirm().handled)
        assertTrue(folder.onBack().handled)
        assertTrue(folder.onContextMenu().handled)
        assertTrue(folder.onNextTrigger().handled)
        assertTrue(folder.onMenu().handled)

        verify(exactly = 1) { actions.editorMove(GridDirection2D.LEFT) }
        verify(exactly = 1) { actions.editorConfirm() }
        verify(exactly = 1) { actions.editorBack() }
        verify(exactly = 1) { actions.editorToggleStrip() }
        verify(exactly = 1) { actions.editorStepLevel(1) }
        verify(exactly = 1) { actions.exitEditMode() }
        verify(exactly = 0) { actions.moveFolderFocus(any()) }
        verify(exactly = 0) { actions.closeFolder() }
        verify(exactly = 0) { actions.removeFocusedFolderMember() }
    }

    @Test
    fun `an open folder outside edit mode keeps its own moves, back and take out`() {
        val (handler, actions) = handler(CustomGridState(folderOverlay = FolderOverlayState(folderId = 2L)))
        val folder = handler.folderOverlayInput

        folder.onLeft()
        folder.onContextMenu()
        folder.onBack()
        folder.onNextTrigger()

        verify(exactly = 1) { actions.moveFolderFocus(GridDirection2D.LEFT) }
        verify(exactly = 1) { actions.removeFocusedFolderMember() }
        verify(exactly = 1) { actions.closeFolder() }
        verify(exactly = 0) { actions.editorMove(any()) }
        verify(exactly = 0) { actions.editorStepLevel(any()) }
    }

    @Test
    fun `a chooser opened from a card keeps the d-pad and shoulders`() {
        val (handler, actions) = handler(
            editing.copy(pageChooser = PageChooserState(kind = PageChooserKind.BACKDROP, page = 0))
        )

        assertTrue(handler.onLeft().handled)
        assertTrue(handler.onDown().handled)
        assertTrue(handler.onNextTrigger().handled)

        verify(exactly = 0) { actions.editorMove(any()) }
        verify(exactly = 0) { actions.editorStepLevel(any()) }
        verify(exactly = 0) { actions.editorToggleStrip() }
    }
}
