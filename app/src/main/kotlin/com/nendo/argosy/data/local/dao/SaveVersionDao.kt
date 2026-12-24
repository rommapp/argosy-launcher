package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

data class MainRomFile(
    val localPath: String,
    val romFileId: Long
)

/**
 * Keeps `games.mainRomFileId` and the save and state records that belong to a game's main file.
 */
@Dao
interface SaveVersionDao {

    @Query("SELECT mainRomFileId FROM games WHERE id = :gameId")
    suspend fun mainFileOf(gameId: Long): Long?

    @Query("SELECT mainRomFileId FROM games WHERE id = :gameId AND localPath = :localPath")
    suspend fun mainFileAt(gameId: Long, localPath: String): Long?

    @Query("""
        SELECT g.localPath AS localPath, MIN(f.rommFileId) AS romFileId
        FROM game_files f
        INNER JOIN games g ON g.id = f.gameId
        WHERE f.gameId = :gameId AND f.rommFileId IS NOT NULL AND f.localPath = g.localPath
          AND g.isMultiDisc = 0 AND g.m3uPath IS NULL AND LOWER(g.localPath) NOT LIKE '%.m3u'
        GROUP BY g.id
        HAVING COUNT(*) = 1
    """)
    suspend fun recordedMainFile(gameId: Long): MainRomFile?

    @Query("UPDATE games SET mainRomFileId = :romFileId WHERE id = :gameId")
    suspend fun setMainFile(gameId: Long, romFileId: Long)

    @Query("UPDATE save_cache SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillSaveCache(gameId: Long, romFileId: Long)

    @Query("UPDATE OR IGNORE save_sync SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillSaveSync(gameId: Long, romFileId: Long)

    @Query("UPDATE OR IGNORE save_channels SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillSaveChannels(gameId: Long, romFileId: Long)

    @Query("UPDATE OR IGNORE snapshot_channels SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillSnapshotChannels(gameId: Long, romFileId: Long)

    @Query("UPDATE save_ownership SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillSaveOwnership(gameId: Long, romFileId: Long)

    @Query("UPDATE OR IGNORE state_cache SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillStateCache(gameId: Long, romFileId: Long)

    @Query("UPDATE state_ownership SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillStateOwnership(gameId: Long, romFileId: Long)

    @Query("UPDATE pending_sync_queue SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillPendingSyncQueue(gameId: Long, romFileId: Long)

    @Query("UPDATE OR IGNORE pending_conflicts SET romFileId = :romFileId WHERE gameId = :gameId AND romFileId = 0")
    suspend fun fillPendingConflicts(gameId: Long, romFileId: Long)

    /**
     * Records [romFileId] as the RomM file at [localPath], unless the game's own path is another
     * one. Records still waiting for the main file's ID take it, except a record whose place the
     * file already fills, which stays as it is. Records of an earlier main file keep theirs.
     */
    @Transaction
    suspend fun recordMainFile(gameId: Long, localPath: String, romFileId: Long) {
        val known = mainFileAt(gameId, localPath) ?: return
        if (known != romFileId) setMainFile(gameId, romFileId)
        if (known != 0L && known != romFileId) return
        fillSaveCache(gameId, romFileId)
        fillSaveSync(gameId, romFileId)
        fillSaveChannels(gameId, romFileId)
        fillSnapshotChannels(gameId, romFileId)
        fillSaveOwnership(gameId, romFileId)
        fillStateCache(gameId, romFileId)
        fillStateOwnership(gameId, romFileId)
        fillPendingSyncQueue(gameId, romFileId)
        fillPendingConflicts(gameId, romFileId)
    }
}
