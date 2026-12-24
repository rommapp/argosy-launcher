package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.nendo.argosy.data.local.entity.OF_VERSION_SQL
import com.nendo.argosy.data.local.entity.ROM_FILE_ID_SQL
import com.nendo.argosy.data.local.entity.SaveChannelEntity
import java.time.Instant

/**
 * Every read is scoped to a version and an account, and a pre-account row carries a null owner and
 * counts for whoever is signed in - the same treatment the save cache gives its own rows.
 */
@Dao
interface SaveChannelDao {

    @Query(
        "SELECT * FROM save_channels WHERE $OF_VERSION_SQL " +
            "AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId) ORDER BY createdAt ASC"
    )
    suspend fun getForGame(gameId: Long, romFileId: Long, ownerUserId: Long?): List<SaveChannelEntity>

    @Query(
        "SELECT channelName FROM save_channels WHERE $OF_VERSION_SQL " +
            "AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId) AND isActive = 1 LIMIT 1"
    )
    suspend fun getActiveChannel(gameId: Long, romFileId: Long, ownerUserId: Long?): String?

    @Query(
        "INSERT INTO save_channels (ownerUserId, gameId, romFileId, channelName, isActive, createdAt) " +
            "SELECT :ownerUserId, :gameId, $ROM_FILE_ID_SQL, :channelName, 0, :createdAt " +
            "WHERE NOT EXISTS (SELECT 1 FROM save_channels WHERE ownerUserId = :ownerUserId " +
            "AND $OF_VERSION_SQL AND channelName = :channelName)"
    )
    suspend fun insertUnlessKnown(
        gameId: Long,
        romFileId: Long,
        channelName: String,
        ownerUserId: Long?,
        createdAt: Instant
    )

    @Query(
        "DELETE FROM save_channels WHERE $OF_VERSION_SQL AND channelName = :channelName " +
            "AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)"
    )
    suspend fun delete(gameId: Long, romFileId: Long, channelName: String, ownerUserId: Long?)

    @Query("DELETE FROM save_channels WHERE gameId = :gameId")
    suspend fun deleteAllForGame(gameId: Long)

    @Query(
        "UPDATE save_channels SET isActive = 0 WHERE $OF_VERSION_SQL " +
            "AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)"
    )
    suspend fun clearActive(gameId: Long, romFileId: Long, ownerUserId: Long?)

    @Query(
        "UPDATE save_channels SET isActive = 1 WHERE $OF_VERSION_SQL AND channelName = :channelName " +
            "AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)"
    )
    suspend fun markActive(gameId: Long, romFileId: Long, channelName: String, ownerUserId: Long?)

    /**
     * Records a slot and makes it this version's destination in one step.
     */
    @Transaction
    suspend fun registerAndActivate(gameId: Long, romFileId: Long, channelName: String, ownerUserId: Long?) {
        insertUnlessKnown(gameId, romFileId, channelName, ownerUserId, Instant.now())
        clearActive(gameId, romFileId, ownerUserId)
        markActive(gameId, romFileId, channelName, ownerUserId)
    }

    @Transaction
    suspend fun setActive(gameId: Long, romFileId: Long, channelName: String?, ownerUserId: Long?) {
        clearActive(gameId, romFileId, ownerUserId)
        if (channelName != null) markActive(gameId, romFileId, channelName, ownerUserId)
    }
}
