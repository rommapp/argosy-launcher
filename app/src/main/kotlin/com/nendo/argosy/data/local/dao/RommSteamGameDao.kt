package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RommSteamGameDao {

    @Query("SELECT * FROM romm_steam_games WHERE ownerUserId = :ownerUserId")
    suspend fun getAll(ownerUserId: Long): List<RommSteamGameEntity>

    @Query("SELECT * FROM romm_steam_games WHERE ownerUserId = :ownerUserId AND steamAppId = :steamAppId")
    suspend fun getBySteamAppId(ownerUserId: Long, steamAppId: Long): RommSteamGameEntity?

    @Query("SELECT * FROM romm_steam_games WHERE ownerUserId = :ownerUserId AND steamAppId = :steamAppId")
    fun observeBySteamAppId(ownerUserId: Long, steamAppId: Long): Flow<RommSteamGameEntity?>

    /**
     * Writes [game], first dropping any row of the same owner that holds its rommId or its
     * steamAppId.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(game: RommSteamGameEntity)

    @Query(
        "UPDATE romm_steam_games SET lastBackupChangeNumber = :changeNumber " +
            "WHERE ownerUserId = :ownerUserId AND rommId = :rommId"
    )
    suspend fun setLastBackupChangeNumber(ownerUserId: Long, rommId: Long, changeNumber: Long)

    @Query("DELETE FROM romm_steam_games WHERE ownerUserId = :ownerUserId AND rommId IN (:rommIds)")
    suspend fun deleteByRommIds(ownerUserId: Long, rommIds: Collection<Long>)

    @Query("DELETE FROM romm_steam_games WHERE ownerUserId = :ownerUserId")
    suspend fun deleteByOwner(ownerUserId: Long)
}
