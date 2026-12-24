package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The `romFileId` a save or state record carries: the RomM ID of the file it belongs to, minus
 * `game_files.id` for a file RomM does not have, or [UNKNOWN_MAIN_FILE].
 */
@Singleton
class SaveVersionKeys @Inject constructor(
    private val saveVersionDao: SaveVersionDao,
    private val gameFileDao: GameFileDao
) {
    /**
     * The key of the version a session plays, where a null [variantFileId] is the main file.
     */
    suspend fun ofSession(gameId: Long, variantFileId: Long?): Long {
        if (variantFileId == null) return saveVersionDao.mainFileOf(gameId) ?: UNKNOWN_MAIN_FILE
        return gameFileDao.getById(variantFileId)?.let { ofFile(it) } ?: -variantFileId
    }

    /**
     * Records [rommFileId] as the RomM file of the game's main file. Does nothing when [localPath]
     * is not the game's own path.
     */
    suspend fun recordMainFile(gameId: Long, localPath: String?, rommFileId: Long) {
        if (localPath != null && rommFileId > 0) saveVersionDao.recordMainFile(gameId, localPath, rommFileId)
    }

    /**
     * Records the main file's RomM file when exactly one `game_files` row stands at the game's own
     * path. A disc set is left alone.
     */
    suspend fun recordMainFileFromRows(gameId: Long) {
        val file = saveVersionDao.recordedMainFile(gameId) ?: return
        recordMainFile(gameId, file.localPath, file.romFileId)
    }

    companion object {
        /**
         * The main file, while its RomM ID is not known.
         */
        const val UNKNOWN_MAIN_FILE = 0L

        fun ofMainFile(game: GameEntity?): Long = game?.mainRomFileId ?: UNKNOWN_MAIN_FILE

        fun ofFile(file: GameFileEntity): Long = file.rommFileId ?: -file.id
    }
}
