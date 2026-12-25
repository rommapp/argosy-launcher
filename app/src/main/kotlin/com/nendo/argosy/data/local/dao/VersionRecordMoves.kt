package com.nendo.argosy.data.local.dao

import androidx.room.Query
import androidx.room.Transaction

/**
 * Moves the save and state records of one of a game's files to another.
 */
interface VersionRecordMoves {

    @Query("SELECT EXISTS(SELECT 1 FROM game_files WHERE gameId = :gameId AND rommFileId = :rommFileId)")
    suspend fun hasFile(gameId: Long, rommFileId: Long): Boolean

    @Query("UPDATE save_cache SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveSaveCache(gameId: Long, from: Long, to: Long)

    @Query("UPDATE OR IGNORE save_sync SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveSaveSync(gameId: Long, from: Long, to: Long)

    @Query("UPDATE OR IGNORE save_channels SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveSaveChannels(gameId: Long, from: Long, to: Long)

    @Query("UPDATE OR IGNORE snapshot_channels SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveSnapshotChannels(gameId: Long, from: Long, to: Long)

    @Query("UPDATE save_ownership SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveSaveOwnership(gameId: Long, from: Long, to: Long)

    @Query("UPDATE OR IGNORE state_cache SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveStateCache(gameId: Long, from: Long, to: Long)

    @Query("UPDATE state_ownership SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun moveStateOwnership(gameId: Long, from: Long, to: Long)

    @Query("UPDATE pending_sync_queue SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun movePendingSyncQueue(gameId: Long, from: Long, to: Long)

    @Query("UPDATE OR IGNORE pending_conflicts SET romFileId = :to WHERE gameId = :gameId AND romFileId = :from")
    suspend fun movePendingConflicts(gameId: Long, from: Long, to: Long)

    /**
     * Moves a game's records from one file to another. A record whose place the other file already
     * fills stays where it is.
     */
    @Transaction
    suspend fun moveRecords(gameId: Long, from: Long, to: Long) {
        moveSaveCache(gameId, from, to)
        moveSaveSync(gameId, from, to)
        moveSaveChannels(gameId, from, to)
        moveSnapshotChannels(gameId, from, to)
        moveSaveOwnership(gameId, from, to)
        moveStateCache(gameId, from, to)
        moveStateOwnership(gameId, from, to)
        movePendingSyncQueue(gameId, from, to)
        movePendingConflicts(gameId, from, to)
    }

    /**
     * Gives the main file [after] the records of the earlier main file [before], unless [before] is
     * still one of the game's files.
     */
    @Transaction
    suspend fun moveRecordsOfReplacedMainFile(gameId: Long, before: Long, after: Long) {
        if (before <= 0L || after <= 0L || before == after || hasFile(gameId, before)) return
        moveRecords(gameId, before, after)
    }
}
