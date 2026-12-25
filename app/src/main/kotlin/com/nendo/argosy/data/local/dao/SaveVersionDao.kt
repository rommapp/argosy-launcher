package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.nendo.argosy.data.local.entity.GameFileEntity

data class MainRomFile(
    val localPath: String,
    val romFileId: Long
)

data class GameVersionRow(
    val gameId: Long,
    val romFileId: Long
)

/**
 * Keeps `games.mainRomFileId` and the file every save and state record of a game belongs to.
 */
@Dao
interface SaveVersionDao : VersionRecordMoves {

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

    @Query("""
        SELECT * FROM game_files
        WHERE gameId = :gameId AND (
            rommFileId IS NULL
            OR (:isComplete AND rommFileId NOT IN (:listedIds)
                AND (romId IN (:romId, 0) OR romId NOT IN (SELECT rommId FROM games WHERE rommId IS NOT NULL)))
        )
    """)
    suspend fun filesWithoutListedId(
        gameId: Long,
        romId: Long,
        listedIds: List<Long>,
        isComplete: Boolean
    ): List<GameFileEntity>

    @Query("UPDATE game_files SET rommFileId = :rommFileId WHERE id = :fileRowId")
    suspend fun setRommFileId(fileRowId: Long, rommFileId: Long)

    /**
     * Records [romFileId] as the RomM file at [localPath], unless the game's own path is another
     * one. Records still waiting for the main file's ID take it, and so do those of an earlier main
     * file that is gone from the game.
     */
    @Transaction
    suspend fun recordMainFile(gameId: Long, localPath: String, romFileId: Long) {
        val known = mainFileAt(gameId, localPath) ?: return
        if (known != romFileId) setMainFile(gameId, romFileId)
        moveRecordsOfReplacedMainFile(gameId, before = known, after = romFileId)
        if (known != 0L && known != romFileId) return
        moveRecords(gameId, from = 0L, to = romFileId)
    }

    /**
     * Gives file row [fileRowId], whose records name [from], the RomM ID [rommFileId], together with
     * its records and `games.mainRomFileId`.
     */
    @Transaction
    suspend fun renumberFile(gameId: Long, fileRowId: Long, from: Long, rommFileId: Long) {
        setRommFileId(fileRowId, rommFileId)
        moveRecords(gameId, from, rommFileId)
        if (mainFileOf(gameId) == from) setMainFile(gameId, rommFileId)
    }
}
