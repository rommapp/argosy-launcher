package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity

/**
 * Rows are keyed by the RomM file a channel was resolved to. That is never read from
 * `games.mainRomFileId`, which can stay at 0 while the channels name a real file.
 */
@Dao
interface SnapshotChannelDao {
    @Query(
        "SELECT * FROM snapshot_channels WHERE ownerUserId = :ownerUserId AND gameId = :gameId " +
            "AND romFileId = :romFileId AND label = :label COLLATE NOCASE"
    )
    suspend fun get(ownerUserId: Long, gameId: Long, romFileId: Long, label: String): SnapshotChannelEntity?

    @Query(
        "SELECT * FROM snapshot_channels WHERE ownerUserId = :ownerUserId AND gameId = :gameId " +
            "AND label = :label COLLATE NOCASE"
    )
    suspend fun getForEveryFile(ownerUserId: Long, gameId: Long, label: String): List<SnapshotChannelEntity>

    @Upsert
    suspend fun upsert(entity: SnapshotChannelEntity)

    @Query("DELETE FROM snapshot_channels WHERE gameId = :gameId")
    suspend fun deleteAllForGame(gameId: Long)

    @Query("DELETE FROM snapshot_channels WHERE gameId = :gameId AND romFileId NOT IN (:keptRomFileIds)")
    suspend fun deleteForGameExcept(gameId: Long, keptRomFileIds: List<Long>)
}
