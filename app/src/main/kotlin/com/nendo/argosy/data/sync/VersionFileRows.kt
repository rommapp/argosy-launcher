package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adds and removes `game_files` rows. A file that comes back after its row was removed gets that
 * row's ID again, and with it the saves, states and `variants` folder filed under the ID.
 */
@Singleton
class VersionFileRows @Inject constructor(
    private val gameFileDao: GameFileDao,
    private val saveVersionDao: SaveVersionDao,
    private val removedRows: RemovedVersionRows
) {
    /**
     * To be called before [files] are deleted.
     */
    suspend fun rememberRemoved(files: List<GameFileEntity>) = withContext(Dispatchers.IO) {
        removedRows.add(files.filter { it.isLaunchTarget })
    }

    suspend fun remove(file: GameFileEntity) {
        rememberRemoved(listOf(file))
        gameFileDao.deleteById(file.id)
    }

    /**
     * Inserts [files] of one game. A new one is matched to a removed row by its RomM ID, else by a
     * file name only the two of them have.
     */
    suspend fun insertAll(files: List<GameFileEntity>) = withContext(Dispatchers.IO) {
        val former = formerRowsOf(files)
        moveRecords(former)
        gameFileDao.insertAll(files.map { file -> former[file]?.let { file.copy(id = it.rowId) } ?: file })
        if (former.isNotEmpty()) removedRows.forget(former.values)
    }

    suspend fun insert(file: GameFileEntity) = withContext(Dispatchers.IO) {
        val former = formerRowsOf(listOf(file))
        moveRecords(former)
        gameFileDao.insert(former[file]?.let { file.copy(id = it.rowId) } ?: file)
        if (former.isNotEmpty()) removedRows.forget(former.values)
    }

    /**
     * Makes [extra] and [listed], two rows for one file, one row with the records of both. It keeps
     * the ID of [extra] when [listed] was never downloaded. Returns the row that stays.
     */
    suspend fun fold(extra: GameFileEntity, listed: GameFileEntity): GameFileEntity {
        saveVersionDao.moveRecords(extra.gameId, SaveVersionKeys.ofFile(extra), SaveVersionKeys.ofFile(listed))
        if (listed.rommFileId == null || listed.downloadedAt != null) {
            gameFileDao.deleteById(extra.id)
            return listed
        }
        val kept = listed.copy(id = extra.id, localPath = extra.localPath, downloadedAt = extra.downloadedAt)
        gameFileDao.insert(kept)
        gameFileDao.deleteById(listed.id)
        return kept
    }

    private suspend fun formerRowsOf(files: List<GameFileEntity>): Map<GameFileEntity, RemovedVersionRow> {
        val added = files.filter { it.id == 0L && it.isLaunchTarget }
        val removed = added.firstOrNull()?.let { removedRows.of(it.gameId) }.orEmpty()
        if (removed.isEmpty()) return emptyMap()
        val byId = added.mapNotNull { file ->
            removed.firstOrNull { it.rommFileId != null && it.rommFileId == file.rommFileId }?.let { file to it }
        }.toMap()
        val unmatched = added - byId.keys
        val byName = unmatched.mapNotNull { file ->
            val row = (removed - byId.values.toSet()).singleOrNull { it.fileName == file.fileName } ?: return@mapNotNull null
            (file to row).takeIf { unmatched.count { it.fileName == file.fileName } == 1 }
        }.toMap()
        return (byId + byName).filterValues { gameFileDao.getById(it.rowId) == null }
    }

    private suspend fun moveRecords(former: Map<GameFileEntity, RemovedVersionRow>) {
        former.forEach { (file, row) ->
            val key = file.rommFileId ?: -row.rowId
            if (key != row.romFileKey) saveVersionDao.moveRecords(row.gameId, from = row.romFileKey, to = key)
            Logger.info(TAG, "${file.fileName} of gameId=${row.gameId} is back, as file row ${row.rowId}")
        }
    }

    private companion object {
        const val TAG = "VersionFileRows"
    }
}
