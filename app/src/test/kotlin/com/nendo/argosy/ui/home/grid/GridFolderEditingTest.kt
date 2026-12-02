package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.FOLDER_MEMBER_PAGE_INDEX
import com.nendo.argosy.domain.model.FolderCoverStyle
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.TilePickerEntry
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridFolderEditingTest {

    private val repository = mockk<HomeTileRepository>(relaxed = true)

    private val context = mockk<Context>(relaxed = true).also {
        every { it.getString(R.string.ui_folder_default_name) } returns DEFAULT_NAME
    }

    private val notices = mutableListOf<Int>()

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))

    private val folder = HomeTile(
        id = 2L,
        pageIndex = 0,
        rect = TileRect(2, 0),
        target = HomeTileTargetRef.Folder(name = "RPGs")
    )

    private val autoFolder = HomeTile(
        id = 3L,
        pageIndex = 0,
        rect = TileRect(3, 0),
        target = HomeTileTargetRef.Folder(name = "Unplayed", rule = LibraryLinkFilters())
    )

    private fun member(id: Long, position: Int) = HomeTile(
        id = id,
        pageIndex = FOLDER_MEMBER_PAGE_INDEX,
        rect = TileRect(position, 0),
        target = HomeTileTargetRef.Game(id + 100),
        parentTileId = folder.id
    )

    private var state = CustomGridState(
        tiles = listOf(game, folder, autoFolder, member(10L, 0), member(11L, 1)),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 1,
        storedPages = 1
    )

    private val coordinator = CustomGridCoordinator(
        context = context,
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        onNotice = { notices += it },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val editor = coordinator.editor

    private fun cardIndex(id: EditorCardId): Int = state.editorStrip.indexOfFirst { it.id == id }

    private fun zoomIntoFolder() {
        state = state.copy(cell = GridCell(2, 0))
        editor.enter(EditorLevel.TILE)
        assertEquals(EditorPress.SECTION, editor.stepLevel(-1))
    }

    @Test
    fun `an inward step on a hand folder opens it, and an outward step closes it with the folder focused`() {
        zoomIntoFolder()

        assertEquals(EditorLevel.FOLDER, state.editor?.level)
        assertEquals(folder.id, state.folderOverlay?.folderId)
        assertTrue(state.isFolderZoomed)
        assertEquals(
            listOf(EditorCardId.LOOK, EditorCardId.TAKE_OUT, EditorCardId.REMOVE),
            state.editorStrip.map { it.id }
        )

        assertEquals(EditorPress.SECTION, editor.stepLevel(1))

        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertNull(state.folderOverlay)
        assertEquals(folder.id, state.focusedTile?.id)
    }

    @Test
    fun `back inside a folder zooms out instead of leaving edit mode`() {
        zoomIntoFolder()

        assertEquals(EditorPress.SECTION, editor.back())

        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertNull(state.folderOverlay)
    }

    @Test
    fun `leaving edit mode inside a folder closes the folder`() {
        zoomIntoFolder()

        editor.exit()

        assertNull(state.editor)
        assertNull(state.folderOverlay)
    }

    @Test
    fun `an auto folder and an ordinary tile do not zoom`() {
        state = state.copy(cell = GridCell(3, 0))
        editor.enter(EditorLevel.TILE)
        assertEquals(EditorPress.BOUNDARY, editor.stepLevel(-1))

        coordinator.setCell(GridCell(0, 0))
        assertEquals(EditorPress.BOUNDARY, editor.stepLevel(-1))
        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertNull(state.folderOverlay)
    }

    @Test
    fun `the open card zooms into the folder for a remote`() {
        state = state.copy(cell = GridCell(2, 0))
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.OPEN))

        assertEquals(EditorPress.SECTION, editor.confirm())

        assertEquals(EditorLevel.FOLDER, state.editor?.level)
        assertEquals(folder.id, state.folderOverlay?.folderId)
    }

    @Test
    fun `a lifted member moves along the folder and its drop writes the new order`() {
        zoomIntoFolder()

        assertEquals(EditorPress.SELECT, editor.confirm())
        assertTrue(state.isHoldingMember)
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.RIGHT))
        assertEquals(listOf(11L, 10L), state.openFolderMembers.map { it.id })
        assertEquals(EditorPress.BOUNDARY, editor.move(GridDirection2D.RIGHT))

        assertEquals(EditorPress.SELECT, editor.confirm())

        assertFalse(state.isHoldingMember)
        assertEquals(listOf(11L, 10L), state.openFolderMembers.map { it.id })
        coVerify(exactly = 1) { repository.reorderFolder(folder.id, listOf(11L, 10L)) }
    }

    @Test
    fun `back puts a lifted member back where it was`() {
        zoomIntoFolder()
        editor.confirm()
        editor.move(GridDirection2D.RIGHT)

        assertEquals(EditorPress.BACK, editor.back())

        assertFalse(state.isHoldingMember)
        assertEquals(listOf(10L, 11L), state.openFolderMembers.map { it.id })
        assertEquals(0, state.folderOverlay?.focusIndex)
        assertEquals(EditorLevel.FOLDER, state.editor?.level)
        coVerify(exactly = 0) { repository.reorderFolder(any(), any()) }
    }

    @Test
    fun `width and height do nothing inside a folder`() {
        zoomIntoFolder()

        assertEquals(EditorPress.BOUNDARY, editor.stepWidth(1))
        assertEquals(EditorPress.BOUNDARY, editor.stepHeight(1))
        coVerify(exactly = 0) { repository.move(any(), any(), any()) }
    }

    @Test
    fun `remove inside a folder deletes the focused member and leaves the folder`() {
        zoomIntoFolder()
        editor.focusCard(cardIndex(EditorCardId.REMOVE))

        editor.confirmDestructive(EditorCardId.REMOVE)

        coVerify(exactly = 1) { repository.remove(10L) }
        coVerify(exactly = 0) { repository.deleteFolder(any(), any()) }
    }

    @Test
    fun `take out returns the focused member to the page`() {
        zoomIntoFolder()
        editor.focusCard(cardIndex(EditorCardId.TAKE_OUT))

        editor.confirm()

        coVerify(exactly = 1) { repository.removeFromFolder(10L, any()) }
    }

    @Test
    fun `dropping a held tile on a hand folder files it inside`() {
        editor.enter(EditorLevel.TILE)
        editor.confirm()
        editor.move(GridDirection2D.RIGHT)
        assertNull(state.dropFolder)
        editor.move(GridDirection2D.RIGHT)
        assertEquals(folder.id, state.dropFolder?.id)
        assertFalse(folder.id in state.overlappedTileIds)

        assertEquals(EditorPress.SELECT, editor.confirm())

        assertFalse(state.isEditing)
        assertEquals(folder.id, state.tiles.first { it.id == game.id }.parentTileId)
        assertEquals(listOf(10L, 11L, 1L), com.nendo.argosy.domain.model.folderMembers(state.tiles, folder.id).map { it.id })
        coVerify(exactly = 1) { repository.moveIntoFolder(game.id, folder.id) }
        coVerify(exactly = 0) { repository.move(any(), any(), any()) }
        assertTrue(notices.isEmpty())
    }

    @Test
    fun `dropping a held tile on an auto folder bounces it back with a notice`() {
        editor.enter(EditorLevel.TILE)
        editor.confirm()
        repeat(3) { editor.move(GridDirection2D.RIGHT) }
        assertEquals(autoFolder.id, state.dropFolder?.id)

        editor.confirm()

        assertFalse(state.isEditing)
        assertEquals(GridCell(0, 0), state.cell)
        assertNull(state.tiles.first { it.id == game.id }.parentTileId)
        assertEquals(listOf(R.string.home_editor_notice_auto_folder), notices)
        coVerify(exactly = 0) { repository.moveIntoFolder(any(), any()) }
        coVerify(exactly = 0) { repository.move(any(), any(), any()) }
    }

    @Test
    fun `a lifted folder never files into another folder`() {
        state = state.copy(cell = GridCell(2, 0))
        editor.enter(EditorLevel.TILE)
        editor.confirm()
        editor.move(GridDirection2D.RIGHT)

        assertNull(state.dropFolder)
    }

    @Test
    fun `new folder in the folder chooser takes the default name and the tile, with no naming step`() {
        coordinator.openFolderChooser()

        coordinator.confirmFolderChooser(0)

        assertNull(state.folderChooser)
        assertNull(state.folderNaming)
        coVerify(exactly = 1) {
            repository.place(
                null,
                HomeGridKind.PAGED,
                0,
                TileRect(0, 0),
                HomeTileTargetRef.Folder(name = DEFAULT_NAME),
                any()
            )
        }
        coVerify(exactly = 1) { repository.moveIntoFolder(game.id, any()) }
    }

    @Test
    fun `a folder added from the picker is placed under the default name`() {
        state = state.copy(cell = GridCell(1, 0))
        val auto = HomeTileTargetRef.Folder(name = "", rule = LibraryLinkFilters())

        coordinator.selectPickerEntry(TilePickerEntry(target = auto, title = "", subtitle = ""))

        assertNull(state.folderNaming)
        coVerify(exactly = 1) {
            repository.place(null, HomeGridKind.PAGED, 0, TileRect(1, 0), auto.copy(name = DEFAULT_NAME), any())
        }
    }

    @Test
    fun `removing a hand folder returns its members through the repository instead of deleting them`() {
        state = state.copy(cell = GridCell(2, 0))
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.REMOVE))

        editor.confirmDestructive(EditorCardId.REMOVE)

        coVerify(exactly = 1) { repository.deleteFolder(folder.id, any()) }
        coVerify(exactly = 0) { repository.remove(any()) }
    }

    @Test
    fun `a folder card changes the folder's look at once and stores it`() {
        state = state.copy(cell = GridCell(2, 0))
        editor.enter(EditorLevel.TILE)
        editor.focusCard(cardIndex(EditorCardId.FOLDER_COVER))

        assertEquals(EditorPress.SELECT, editor.confirm())
        assertEquals(EditorPress.DONE, editor.move(GridDirection2D.UP))

        val stored = state.tiles.first { it.id == folder.id }.target as HomeTileTargetRef.Folder
        assertEquals(FolderCoverStyle.IMAGE, stored.appearance.cover)
        assertTrue(EditorCardId.FOLDER_COVER_PICTURE in state.editorStrip.map { it.id })
        coVerify(exactly = 1) { repository.retarget(folder.id, stored, emptyList()) }
    }

    private companion object {
        const val DEFAULT_NAME = "Folder"
    }
}
