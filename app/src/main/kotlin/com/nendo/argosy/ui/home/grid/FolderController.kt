package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.R
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.FOLDER_MEMBER_PAGE_INDEX
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.folderMembers
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.FolderChooserState
import com.nendo.argosy.ui.components.FolderNamingState
import com.nendo.argosy.ui.components.FolderOverlayState
import com.nendo.argosy.ui.components.columns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class FolderDrop { NONE, FILED, REFUSED }

/**
 * Opens, fills, names and reorders the custom grid's folders. [autoFolderGames] answers an
 * auto-folder's games, null where the library cannot be queried; [onNotice] shows a string resource.
 */
class FolderController(
    private val scope: CoroutineScope,
    private val repository: HomeTileRepository?,
    private val ownerUserId: suspend () -> Long?,
    private val autoFolderGames: (suspend (LibraryLinkFilters) -> List<Long>)?,
    private val defaultFolderName: () -> String,
    private val onNotice: ((Int) -> Unit)?,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    fun open(folder: HomeTile) {
        val target = folder.target as? HomeTileTargetRef.Folder ?: return
        val rule = target.rule
        write {
            it.copy(
                folderOverlay = FolderOverlayState(
                    folderId = folder.id,
                    autoMembers = if (rule == null) null else emptyList(),
                    isLoading = rule != null && autoFolderGames != null
                ),
                showMenu = false,
                engagedTileId = null
            )
        }
        if (rule != null) refreshAutoMembers(folder, rule)
    }

    private fun refreshAutoMembers(folder: HomeTile, rule: LibraryLinkFilters) {
        val resolve = autoFolderGames ?: return
        scope.launch {
            val members = resolve(rule).mapIndexed { index, gameId ->
                HomeTile(
                    id = -(index + 1L),
                    pageIndex = FOLDER_MEMBER_PAGE_INDEX,
                    rect = TileRect(index, 0),
                    target = HomeTileTargetRef.Game(gameId),
                    kind = folder.kind,
                    parentTileId = folder.id
                )
            }
            write { state ->
                val overlay = state.folderOverlay?.takeIf { it.folderId == folder.id } ?: return@write state
                state.copy(
                    folderOverlay = overlay.copy(
                        autoMembers = members,
                        isLoading = false,
                        focusIndex = overlay.focusIndex.coerceIn(0, (members.size - 1).coerceAtLeast(0))
                    )
                )
            }
        }
    }

    fun close(): Boolean {
        if (read().folderOverlay == null) return false
        write { it.copy(folderOverlay = null) }
        return true
    }

    /**
     * Moves the overlay's cursor. Left and right wrap through the whole folder; up and down step a
     * row and stop at either end. Answers false when the press went nowhere.
     */
    fun moveFocus(direction: GridDirection2D): Boolean {
        val current = read()
        val overlay = current.folderOverlay ?: return false
        val count = current.openFolderMembers.size
        if (count == 0) return false
        val columns = current.openFolderAppearance.memberSize.columns
        val target = when (direction) {
            GridDirection2D.LEFT -> (overlay.focusIndex - 1).mod(count)
            GridDirection2D.RIGHT -> (overlay.focusIndex + 1).mod(count)
            GridDirection2D.UP -> (overlay.focusIndex - columns).takeIf { it >= 0 }
            GridDirection2D.DOWN -> (overlay.focusIndex + columns).takeIf { it < count }
        } ?: return false
        if (target == overlay.focusIndex) return false
        write { state -> state.copy(folderOverlay = state.folderOverlay?.copy(focusIndex = target)) }
        return true
    }

    fun focusMember(index: Int) = write { state ->
        val overlay = state.folderOverlay ?: return@write state
        if (overlay.heldMemberId != null || index !in state.openFolderMembers.indices) return@write state
        state.copy(
            folderOverlay = overlay.copy(focusIndex = index),
            editor = state.editor?.copy(area = EditorArea.GRID, solo = null)
        )
    }

    /**
     * Returns the focused member of a hand-filled folder to the grid. An auto-folder's members come
     * from its rule, so there is nothing to take out of one.
     */
    fun removeFocusedMember(): Boolean {
        val current = read()
        if (current.isOpenFolderAuto) return false
        val member = current.focusedFolderMember ?: return false
        val tiles = repository ?: return false
        clampFocusAfterLosing(current)
        val layout = current.layout
        scope.launch { tiles.removeFromFolder(member.id, layout) }
        return true
    }

    /**
     * Deletes the focused member of a hand-filled folder.
     */
    fun deleteFocusedMember(): Boolean {
        val current = read()
        if (current.isOpenFolderAuto) return false
        val member = current.focusedFolderMember ?: return false
        val tiles = repository ?: return false
        clampFocusAfterLosing(current)
        scope.launch { tiles.remove(member.id) }
        return true
    }

    private fun clampFocusAfterLosing(current: CustomGridState) {
        val remaining = current.openFolderMembers.size - 1
        write { state ->
            val overlay = state.folderOverlay ?: return@write state
            state.copy(
                folderOverlay = overlay.copy(
                    focusIndex = overlay.focusIndex.coerceAtMost((remaining - 1).coerceAtLeast(0))
                )
            )
        }
    }

    /**
     * Lifts the focused member of a hand-filled folder so the d-pad reorders it.
     */
    fun liftFocusedMember(): Boolean {
        val current = read()
        if (current.isOpenFolderAuto || current.isHoldingMember) return false
        val member = current.focusedFolderMember ?: return false
        val order = current.openFolderMembers.map { it.id }
        write { state ->
            state.copy(folderOverlay = state.folderOverlay?.copy(heldMemberId = member.id, draftOrder = order))
        }
        return true
    }

    /**
     * Moves the lifted member one place along the folder, or a row up or down, stopping at either end.
     */
    fun moveHeldMember(direction: GridDirection2D): Boolean {
        val current = read()
        val overlay = current.folderOverlay ?: return false
        val held = overlay.heldMemberId ?: return false
        val order = overlay.draftOrder ?: return false
        val from = order.indexOf(held)
        if (from < 0) return false
        val columns = current.openFolderAppearance.memberSize.columns
        val to = when (direction) {
            GridDirection2D.LEFT -> from - 1
            GridDirection2D.RIGHT -> from + 1
            GridDirection2D.UP -> from - columns
            GridDirection2D.DOWN -> from + columns
        }
        if (to !in order.indices) return false
        val rest = order - held
        val next = rest.take(to) + held + rest.drop(to)
        write { state -> state.copy(folderOverlay = state.folderOverlay?.copy(draftOrder = next, focusIndex = to)) }
        return true
    }

    /**
     * Settles the lifted member where it was moved to, rewriting the folder's order when it changed.
     */
    fun dropHeldMember(): Boolean {
        val current = read()
        val overlay = current.folderOverlay ?: return false
        if (overlay.heldMemberId == null) return false
        val order = overlay.draftOrder ?: return false
        val stored = folderMembers(current.tiles, overlay.folderId).map { it.id }
        val changed = order != stored
        write { state ->
            val tiles = if (!changed) {
                state.tiles
            } else {
                state.tiles.map { tile ->
                    val index = order.indexOf(tile.id)
                    if (tile.parentTileId == overlay.folderId && index >= 0) {
                        tile.copy(rect = tile.rect.copy(columnIndex = index))
                    } else {
                        tile
                    }
                }
            }
            state.copy(tiles = tiles, folderOverlay = state.folderOverlay?.copy(heldMemberId = null, draftOrder = null))
        }
        val tiles = repository
        if (changed && tiles != null) scope.launch { tiles.reorderFolder(overlay.folderId, order) }
        return true
    }

    /**
     * Abandons the lift, leaving the folder's order as stored.
     */
    fun putBackHeldMember(): Boolean {
        val current = read()
        val overlay = current.folderOverlay ?: return false
        val held = overlay.heldMemberId ?: return false
        val index = folderMembers(current.tiles, overlay.folderId).indexOfFirst { it.id == held }.coerceAtLeast(0)
        write { state ->
            state.copy(folderOverlay = state.folderOverlay?.copy(heldMemberId = null, draftOrder = null, focusIndex = index))
        }
        return true
    }

    /**
     * Files the lifted tile into the folder it is being dropped on. A hand folder takes it after its
     * last member; an auto-folder refuses it with a notice.
     */
    fun dropHeldTile(): FolderDrop {
        val current = read()
        val folder = current.dropFolder ?: return FolderDrop.NONE
        val heldId = current.editingTileId ?: return FolderDrop.NONE
        val target = folder.target as? HomeTileTargetRef.Folder ?: return FolderDrop.NONE
        if (target.rule != null) {
            onNotice?.invoke(R.string.home_editor_notice_auto_folder)
            return FolderDrop.REFUSED
        }
        val tiles = repository ?: return FolderDrop.NONE
        val order = (folderMembers(current.tiles, folder.id).maxOfOrNull { it.rect.columnIndex } ?: -1) + 1
        write { state ->
            state.copy(
                tiles = state.tiles.map { tile ->
                    if (tile.id != heldId) {
                        tile
                    } else {
                        tile.copy(
                            parentTileId = folder.id,
                            pageIndex = FOLDER_MEMBER_PAGE_INDEX,
                            kind = folder.kind,
                            rect = tile.rect.copy(columnIndex = order, rowIndex = 0)
                        )
                    }
                }
            )
        }
        scope.launch { tiles.moveIntoFolder(heldId, folder.id) }
        return FolderDrop.FILED
    }

    fun openChooser() {
        val tile = read().focusedTile ?: return
        if (tile.target is HomeTileTargetRef.Folder) return
        write { it.copy(folderChooser = FolderChooserState(tileId = tile.id), showMenu = false) }
    }

    fun closeChooser() = write { it.copy(folderChooser = null) }

    fun moveChooserFocus(delta: Int) = write { state ->
        val chooser = state.folderChooser ?: return@write state
        val rows = state.folderChooserTargets.size + 1
        state.copy(folderChooser = chooser.copy(focusIndex = (chooser.focusIndex + delta).mod(rows)))
    }

    /**
     * Acts on a chooser row: the first makes a new folder under the default name on the tile's cell
     * and moves the tile inside, any other moves the tile into that folder.
     */
    fun confirmChooser(index: Int? = null) {
        val current = read()
        val chooser = current.folderChooser ?: return
        val row = index ?: chooser.focusIndex
        if (row == 0) {
            write { it.copy(folderChooser = null) }
            createHolding(current, chooser.tileId)
            return
        }
        val folder = current.folderChooserTargets.getOrNull(row - 1) ?: return
        write { it.copy(folderChooser = null) }
        val tiles = repository ?: return
        scope.launch { tiles.moveIntoFolder(chooser.tileId, folder.id) }
    }

    /**
     * A folder not yet on the grid, under the default name, filled by hand or by [rule].
     */
    fun newFolder(rule: LibraryLinkFilters? = null): HomeTileTargetRef.Folder =
        HomeTileTargetRef.Folder(name = defaultFolderName(), rule = rule)

    private fun createHolding(current: CustomGridState, tileId: Long) {
        val tiles = repository ?: return
        val moving = current.tilesOnPage(current.page).firstOrNull { it.id == tileId }
        val anchor = moving?.rect ?: TileRect(current.cell.columnIndex, current.cell.rowIndex)
        val folder = newFolder()
        scope.launch {
            val folderId = tiles.place(
                ownerUserId = ownerUserId(),
                kind = current.kind,
                pageIndex = moving?.pageIndex ?: current.page,
                rect = TileRect(anchor.columnIndex, anchor.rowIndex),
                target = folder
            )
            tiles.moveIntoFolder(tileId, folderId)
        }
    }

    fun beginRename() {
        val tile = read().focusedTile ?: return
        val folder = tile.target as? HomeTileTargetRef.Folder ?: return
        write {
            it.copy(
                showMenu = false,
                folderNaming = FolderNamingState(folderId = tile.id, initialName = folder.name)
            )
        }
    }

    fun cancelNaming() = write { it.copy(folderNaming = null) }

    /**
     * Settles the rename prompt, rewriting the folder's name and keeping its rule and look.
     */
    fun submitName(name: String) {
        val current = read()
        val naming = current.folderNaming ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        write { it.copy(folderNaming = null) }
        val tiles = repository ?: return
        val existing = current.tiles.firstOrNull { it.id == naming.folderId }?.target as? HomeTileTargetRef.Folder
            ?: return
        val renamed = existing.copy(name = trimmed)
        write { state ->
            state.copy(tiles = state.tiles.map { if (it.id == naming.folderId) it.copy(target = renamed) else it })
        }
        scope.launch { tiles.retarget(naming.folderId, renamed, emptyList()) }
    }

    /**
     * Rewrites an auto-folder's rule, keeping its name.
     */
    fun updateRule(folderId: Long, rule: LibraryLinkFilters) {
        val current = read()
        val existing = current.tiles.firstOrNull { it.id == folderId }?.target as? HomeTileTargetRef.Folder ?: return
        val tiles = repository ?: return
        scope.launch { tiles.retarget(folderId, existing.copy(rule = rule), emptyList()) }
    }

    fun deleteFolder(folder: HomeTile) {
        val tiles = repository ?: return
        val layout = read().layout
        scope.launch { tiles.deleteFolder(folder.id, layout) }
    }
}
