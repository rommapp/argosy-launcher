package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity

@Dao
interface SnapshotChannelDao {
    @Query(
        "SELECT * FROM snapshot_channels WHERE ownerUserId = :ownerUserId AND gameId = :gameId " +
            "AND label = :label COLLATE NOCASE"
    )
    suspend fun get(ownerUserId: Long, gameId: Long, label: String): SnapshotChannelEntity?

    @Upsert
    suspend fun write(entity: SnapshotChannelEntity)

    @Query(
        "UPDATE OR IGNORE snapshot_channels SET romFileId = :romFileId WHERE ownerUserId = :ownerUserId " +
            "AND gameId = :gameId AND label = :label AND romFileId != :romFileId"
    )
    suspend fun rekeyLabelFile(ownerUserId: Long, gameId: Long, label: String, romFileId: Long)

    /**
     * Writes the one record an account, game and label have, whichever RomM file the stored one
     * names.
     */
    @Transaction
    suspend fun upsert(entity: SnapshotChannelEntity) {
        rekeyLabelFile(entity.ownerUserId, entity.gameId, entity.label, entity.romFileId)
        write(entity)
    }

    @Query("DELETE FROM snapshot_channels WHERE gameId = :gameId")
    suspend fun deleteAllForGame(gameId: Long)
}
