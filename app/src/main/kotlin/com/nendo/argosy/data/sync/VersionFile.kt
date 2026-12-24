package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.entity.GameEntity

/**
 * The file one version of a game runs, built by [VersionFileResolver]. [game] carries that file's
 * path, IDs and cartridge features in place of the main file's, so it is never stored.
 * [variantFileId] is the file's `game_files.id`, null for the main file.
 */
data class VersionFile(
    val version: SaveVersion,
    val game: GameEntity,
    val variantFileId: Long?
) {
    val isMain: Boolean get() = variantFileId == null

    val romPath: String? get() = game.localPath

    /**
     * The ID its saves are looked up by: the save ID, else the title ID.
     */
    val lookupId: String? get() = game.saveId ?: game.titleId

    fun withoutIds(): VersionFile = copy(game = game.copy(titleId = null, saveId = null))

    companion object {
        fun ofMain(game: GameEntity): VersionFile = VersionFile(SaveVersionKeys.mainOf(game.id), game, variantFileId = null)
    }
}
