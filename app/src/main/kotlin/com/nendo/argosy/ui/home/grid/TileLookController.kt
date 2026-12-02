package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.FolderAppearance
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.StickerOutline
import com.nendo.argosy.domain.model.StickerOutlineColor
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.LOOK_STICKER_OUTLINES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Edits how a folder or a decoration tile looks. Each change lands on the grid's own tiles at once and
 * is then written to the tile's row, one write at a time.
 */
class TileLookController(
    private val scope: CoroutineScope,
    private val repository: HomeTileRepository?,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    private val writes = Mutex()

    /**
     * Sets the folder card [id] on folder [folderId] to option [index]. Answers false for a card that
     * is not a folder choice or a tile that is not a folder.
     */
    fun chooseFolder(folderId: Long, id: EditorCardId, index: Int): Boolean {
        val transform: (FolderAppearance) -> FolderAppearance = when (id) {
            EditorCardId.FOLDER_COVER -> { look -> look.copy(cover = look.cover.entryAt(index)) }
            EditorCardId.FOLDER_OUTLINE -> { look -> look.copy(coverOutline = look.coverOutline.withChoice(index)) }
            EditorCardId.FOLDER_BACKDROP -> { look -> look.copy(backdrop = look.backdrop.entryAt(index)) }
            EditorCardId.FOLDER_ACCENT -> { look -> look.copy(accent = look.accent.entryAt(index)) }
            EditorCardId.FOLDER_SIZE -> { look -> look.copy(memberSize = look.memberSize.entryAt(index)) }
            else -> return false
        }
        return updateFolder(folderId, transform)
    }

    fun setFolderShowsName(folderId: Long, shows: Boolean): Boolean =
        updateFolder(folderId) { it.copy(showName = shows) }

    fun setFolderCover(folderId: Long, source: TileImageSource): Boolean =
        updateFolder(folderId) { it.copy(coverSource = source) }

    fun setFolderBackdrop(folderId: Long, source: TileImageSource): Boolean =
        updateFolder(folderId) { it.copy(backdropSource = source) }

    /**
     * Points the image or sticker tile [tileId] at [source], keeping a sticker's outline.
     */
    fun setDecorSource(tileId: Long, source: TileImageSource): Boolean = retarget(tileId) { target ->
        when (target) {
            is HomeTileTargetRef.Image -> target.copy(source = source)
            is HomeTileTargetRef.Sticker -> target.copy(source = source)
            else -> null
        }
    }

    fun updateSticker(tileId: Long, transform: (StickerOutline) -> StickerOutline): Boolean =
        retarget(tileId) { target ->
            (target as? HomeTileTargetRef.Sticker)?.let { it.copy(outline = transform(it.outline)) }
        }

    private fun updateFolder(folderId: Long, transform: (FolderAppearance) -> FolderAppearance): Boolean =
        retarget(folderId) { target ->
            (target as? HomeTileTargetRef.Folder)?.let { it.copy(appearance = transform(it.appearance)) }
        }

    private fun retarget(tileId: Long, change: (HomeTileTargetRef) -> HomeTileTargetRef?): Boolean {
        val tile = read().tiles.firstOrNull { it.id == tileId } ?: return false
        val retargeted = change(tile.target) ?: return false
        write { state ->
            state.copy(tiles = state.tiles.map { if (it.id == tileId) it.copy(target = retargeted) else it })
        }
        val tiles = repository ?: return true
        scope.launch { writes.withLock { tiles.retarget(tileId, retargeted, emptyList()) } }
        return true
    }
}

private inline fun <reified T : Enum<T>> T.entryAt(index: Int): T {
    val values = enumValues<T>()
    return values[index.mod(values.size)]
}

private fun StickerOutline.withChoice(index: Int): StickerOutline {
    val choice: StickerOutlineColor? = LOOK_STICKER_OUTLINES[index.mod(LOOK_STICKER_OUTLINES.size)]
    return if (choice == null) copy(enabled = false) else copy(enabled = true, color = choice)
}
