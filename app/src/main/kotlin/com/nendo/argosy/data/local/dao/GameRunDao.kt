package com.nendo.argosy.data.local.dao

import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nendo.argosy.data.local.entity.GameRunEntity
import com.nendo.argosy.data.local.entity.LOCAL_GAME_IDS_SQL
import java.time.Instant

/**
 * The game_runs half of [PlaySessionDao], whose own functions keep both tables in step.
 */
interface GameRunDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRun(run: GameRunEntity)

    /**
     * The end of the latest run of [gameId] that started after [after], null when every later play
     * has its own session.
     */
    @Query("SELECT MAX(endTime) FROM game_runs WHERE gameId = :gameId AND ownerUserId IS :ownerUserId AND startTime > :after")
    suspend fun getLatestRunEndAfter(gameId: Long, ownerUserId: Long?, after: Instant): Instant?

    @Query("UPDATE OR IGNORE game_runs SET gameId = :toGameId WHERE gameId = :fromGameId")
    suspend fun moveRunsToGame(fromGameId: Long, toGameId: Long)

    @Query("DELETE FROM game_runs WHERE gameId IN (SELECT id FROM games WHERE source IN (:sourceNames))")
    suspend fun deleteRunsByGameSources(sourceNames: List<String>)

    @Query("DELETE FROM game_runs WHERE ownerUserId = :ownerUserId AND gameId NOT IN ($LOCAL_GAME_IDS_SQL)")
    suspend fun deleteRunsByOwner(ownerUserId: Long)

    @Query("UPDATE game_runs SET ownerUserId = :ownerUserId WHERE ownerUserId IS NULL")
    suspend fun adoptUnownedRuns(ownerUserId: Long)

    @Query("""
        UPDATE OR IGNORE game_runs SET gameId = (
            SELECT g.id FROM games g
            WHERE g.igdbId = game_runs.igdbId AND g.platformSlug = game_runs.platformSlug
        )
        WHERE ownerUserId IS :ownerUserId
          AND igdbId IS NOT NULL
          AND NOT EXISTS (SELECT 1 FROM games WHERE games.id = game_runs.gameId)
          AND (
            SELECT COUNT(*) FROM games g
            WHERE g.igdbId = game_runs.igdbId AND g.platformSlug = game_runs.platformSlug
          ) = 1
    """)
    suspend fun relinkOrphanRuns(ownerUserId: Long?)
}
