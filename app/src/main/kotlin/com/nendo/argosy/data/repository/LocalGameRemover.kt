package com.nendo.argosy.data.repository

import androidx.room.withTransaction
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.GameDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Takes a local-library game out of the library: its row, its home tiles and the queue, sync and
 * channel rows that name it, in one transaction. Play sessions and cached saves and states stay.
 * No file on disk is touched. Each call returns false and changes nothing when the row did not
 * match.
 */
@Singleton
class LocalGameRemover @Inject constructor(private val database: ALauncherDatabase) {

    suspend fun removeMissing(gameId: Long): Boolean = remove(gameId) { it.deleteMissingLocalGame(gameId) }

    suspend fun removeLocalOnly(gameId: Long): Boolean = remove(gameId) { it.deleteLocalOnlyGame(gameId) }

    private suspend fun remove(gameId: Long, deleteRow: suspend (GameDao) -> Int): Boolean =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                if (deleteRow(database.gameDao()) == 0) return@withTransaction false
                database.homeTileDao().deleteTilesForMissingGames()
                database.pendingSyncQueueDao().deleteByGameId(gameId)
                database.downloadQueueDao().deleteByGameId(gameId)
                database.saveSyncDao().deleteByGame(gameId)
                database.saveChannelDao().deleteAllForGame(gameId)
                database.snapshotChannelDao().deleteAllForGame(gameId)
                true
            }
        }
}
