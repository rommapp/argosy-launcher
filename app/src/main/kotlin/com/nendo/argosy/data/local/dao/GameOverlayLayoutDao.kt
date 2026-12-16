package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.GameOverlayLayoutEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GameOverlayLayoutDao {

    @Query("SELECT * FROM game_overlay_layouts WHERE gameId = :gameId")
    fun observe(gameId: Long): Flow<GameOverlayLayoutEntity?>

    @Query("SELECT * FROM game_overlay_layouts WHERE gameId = :gameId")
    suspend fun get(gameId: Long): GameOverlayLayoutEntity?

    @Upsert
    suspend fun upsert(layout: GameOverlayLayoutEntity)

    @Query("DELETE FROM game_overlay_layouts WHERE gameId = :gameId")
    suspend fun delete(gameId: Long)
}
