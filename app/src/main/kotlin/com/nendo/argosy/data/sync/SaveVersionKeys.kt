package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The `romFileId` a save or state record carries: the RomM ID of the file it belongs to, minus
 * `game_files.id` for a file RomM does not have, or [MAIN_FILE].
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
        if (variantFileId == null) return saveVersionDao.mainFileOf(gameId) ?: MAIN_FILE
        return gameFileDao.getById(variantFileId)?.let { ofFile(it) } ?: -variantFileId
    }

    /**
     * The version a session plays, where a null [variantFileId] is the main file.
     */
    suspend fun versionOfSession(gameId: Long, variantFileId: Long?): SaveVersion =
        if (variantFileId == null) mainOf(gameId) else SaveVersion(gameId, ofSession(gameId, variantFileId))

    /**
     * The version a session's save picture is stored under: the file's own ID, for the main file too
     * once RomM's ID for it is known.
     */
    suspend fun pictureVersionOf(gameId: Long, variantFileId: Long?): SaveVersion =
        SaveVersion(gameId, ofSession(gameId, variantFileId))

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

    /**
     * Gives a file RomM now lists under another ID, or lists for the first time, its ID, along with
     * its records. [listed] is the file name of each ID RomM lists for the rom, and [isComplete]
     * says it is all of them. A file is matched by its name, when one unlisted file row and one
     * listed ID without a row carry it.
     */
    suspend fun adoptListedFiles(gameId: Long, romId: Long, listed: Map<Long, String>, isComplete: Boolean) {
        if (listed.isEmpty()) return
        val unlisted = saveVersionDao.filesWithoutListedId(gameId, romId, listed.keys.toList(), isComplete)
            .groupBy { it.fileName }
        if (unlisted.isEmpty()) return
        val idsByName = listed.entries.groupBy({ it.value }, { it.key })
        for ((name, rows) in unlisted) {
            val row = rows.singleOrNull() ?: continue
            val rommFileId = idsByName[name]?.singleOrNull() ?: continue
            if (gameFileDao.getByRommFileId(rommFileId) != null) continue
            saveVersionDao.renumberFile(gameId, row.id, from = ofFile(row), rommFileId = rommFileId)
        }
    }

    companion object {
        /**
         * The game's main file, whatever its RomM ID is. The database looks the ID up whenever a
         * query or a new record names this, so only a record of a main file whose ID is not known
         * keeps it.
         */
        const val MAIN_FILE = 0L

        fun ofMainFile(game: GameEntity?): Long = game?.mainRomFileId ?: MAIN_FILE

        fun ofFile(file: GameFileEntity): Long = file.rommFileId ?: -file.id

        /**
         * The version the game's main file is.
         */
        fun mainOf(gameId: Long): SaveVersion = SaveVersion(gameId, MAIN_FILE)

        /**
         * The version a stored record belongs to, from the record's own [gameId] and [romFileId].
         */
        fun ofRecord(gameId: Long, romFileId: Long): SaveVersion = SaveVersion(gameId, romFileId)
    }
}

/**
 * The `romFileId` a new record of [version] is stored under: for the main file, its RomM ID once
 * that is known.
 */
suspend fun GameDao.recordFileIdOf(version: SaveVersion): Long =
    if (version.romFileId != SaveVersionKeys.MAIN_FILE) version.romFileId
    else SaveVersionKeys.ofMainFile(getById(version.gameId))
