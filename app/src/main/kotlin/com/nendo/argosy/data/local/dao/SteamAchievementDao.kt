package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.nendo.argosy.data.local.entity.SteamAchievementEntity

@Dao
interface SteamAchievementDao {

    @Query(
        "SELECT * FROM steam_achievements WHERE gameId = :gameId AND steamId = :steamId " +
            "ORDER BY isUnlocked DESC, unlockedAt DESC, globalPercent DESC, title ASC"
    )
    suspend fun getForGame(gameId: Long, steamId: Long): List<SteamAchievementEntity>

    @Query(
        """
        SELECT s.gameId, s.apiName, s.title, s.description, s.iconUrl, s.unlockedAt, g.title AS gameTitle
        FROM steam_achievements s JOIN games g ON g.id = s.gameId
        WHERE s.steamId = :steamId AND s.isUnlocked = 1 AND s.unlockedAt >= :start AND s.unlockedAt < :end
          AND (:gameId IS NULL OR s.gameId = :gameId)
          AND (g.igdbId IS NULL OR g.igdbId NOT IN (:hiddenIgdbIds)) AND s.gameId NOT IN (:hiddenGameIds)
        ORDER BY s.unlockedAt ASC, s.title ASC
        """
    )
    suspend fun getUnlocksBetween(
        steamId: Long,
        start: Long,
        end: Long,
        gameId: Long?,
        hiddenIgdbIds: List<Long>,
        hiddenGameIds: List<Long>
    ): List<SteamUnlockRow>

    data class SteamUnlockRow(
        val gameId: Long,
        val apiName: String,
        val title: String,
        val description: String?,
        val iconUrl: String?,
        val unlockedAt: Long,
        val gameTitle: String
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(achievements: List<SteamAchievementEntity>)

    @Query("DELETE FROM steam_achievements WHERE gameId = :gameId AND steamId = :steamId")
    suspend fun deleteForGame(gameId: Long, steamId: Long)

    @Transaction
    suspend fun replaceForGame(gameId: Long, steamId: Long, achievements: List<SteamAchievementEntity>) {
        deleteForGame(gameId, steamId)
        insertAll(achievements)
    }

    @Query("DELETE FROM steam_achievements")
    suspend fun deleteAll()

    @Query("UPDATE games SET achievementCount = :total, earnedAchievementCount = :earned WHERE id = :gameId AND source = 'STEAM'")
    suspend fun setCounts(gameId: Long, total: Int, earned: Int)

    @Query(
        "UPDATE games SET achievementCount = 0, earnedAchievementCount = 0, achievementsFetchedAt = NULL " +
            "WHERE source = 'STEAM'"
    )
    suspend fun clearCounts()

    @Transaction
    suspend fun forgetAll() {
        deleteAll()
        clearCounts()
    }
}
