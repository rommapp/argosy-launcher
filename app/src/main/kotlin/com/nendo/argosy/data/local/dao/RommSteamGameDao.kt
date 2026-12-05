package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RommSteamGameDao {

    @Query("SELECT * FROM romm_steam_games")
    suspend fun getAll(): List<RommSteamGameEntity>

    @Query("SELECT * FROM romm_steam_games WHERE steamAppId = :steamAppId")
    suspend fun getBySteamAppId(steamAppId: Long): RommSteamGameEntity?

    @Query("SELECT * FROM romm_steam_games WHERE steamAppId = :steamAppId")
    fun observeBySteamAppId(steamAppId: Long): Flow<RommSteamGameEntity?>

    /**
     * Writes [game], first dropping any row that holds its rommId or its steamAppId.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(game: RommSteamGameEntity)

    @Query("UPDATE romm_steam_games SET lastBackupChangeNumber = :changeNumber WHERE rommId = :rommId")
    suspend fun setLastBackupChangeNumber(rommId: Long, changeNumber: Long)

    @Query("DELETE FROM romm_steam_games WHERE rommId IN (:rommIds)")
    suspend fun deleteByRommIds(rommIds: Collection<Long>)
}
