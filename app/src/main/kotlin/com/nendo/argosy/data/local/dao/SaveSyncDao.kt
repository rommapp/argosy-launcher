package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.nendo.argosy.data.local.entity.MAIN_ROM_FILE_ID_SQL
import com.nendo.argosy.data.local.entity.OF_VERSION_SQL
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Owner scoping here is deliberately tolerant: a null `ownerUserId` is a row written before the
 * schema had accounts, so it stays reachable for whoever is signed in instead of being orphaned.
 * Single-row resolvers order the signed-in account's row ahead of an unattributed one, because
 * both can now match where the unique index previously allowed only one.
 */
@Dao
interface SaveSyncDao : VersionedRecordDao {

    @Query("""
        SELECT * FROM save_sync
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId AND channelName = :channelName
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY (ownerUserId IS NULL) ASC, id DESC
        LIMIT 1
    """)
    suspend fun getByGameEmulatorAndChannel(
        gameId: Long, romFileId: Long,
        emulatorId: String,
        channelName: String,
        ownerUserId: Long?
    ): SaveSyncEntity?

    @Query("""
        DELETE FROM save_sync
        WHERE id NOT IN (
            SELECT MAX(id) FROM save_sync
            GROUP BY gameId, romFileId, emulatorId, IFNULL(channelName, '__null__'), IFNULL(ownerUserId, -1)
        )
    """)
    suspend fun deleteDuplicateRows(): Int

    @Query("""
        SELECT * FROM save_sync
        WHERE $OF_VERSION_SQL AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun getByGame(gameId: Long, romFileId: Long, ownerUserId: Long?): List<SaveSyncEntity>

    @Query("""
        SELECT * FROM save_sync
        WHERE gameId = :gameId AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun getForEveryVersion(gameId: Long, ownerUserId: Long?): List<SaveSyncEntity>

    @Query("""
        SELECT * FROM save_sync
        WHERE $OF_VERSION_SQL AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY id
    """)
    fun observeByGame(gameId: Long, romFileId: Long, ownerUserId: Long?): Flow<List<SaveSyncEntity>>

    @Query("""
        SELECT * FROM save_sync
        WHERE (syncStatus = 'SERVER_NEWER' OR syncStatus = 'CONFLICT')
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun getPendingDownloads(ownerUserId: Long?): List<SaveSyncEntity>

    @Query("""
        SELECT * FROM save_sync
        WHERE syncStatus = 'SERVER_NEWER' AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    fun observeGamesWithNewerServerSaves(ownerUserId: Long?): Flow<List<SaveSyncEntity>>

    @Query("""
        SELECT COUNT(*) FROM save_sync
        WHERE syncStatus = 'SERVER_NEWER' AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    fun observeNewSavesCount(ownerUserId: Long?): Flow<Int>

    @Query("SELECT COUNT(*) FROM save_sync WHERE syncStatus = :status")
    suspend fun countByStatus(status: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(entity: SaveSyncEntity): Long

    /**
     * Writes the one record a version, emulator, channel and account have.
     */
    @Transaction
    suspend fun upsert(entity: SaveSyncEntity): Long =
        replace(entity.copy(romFileId = storedFileOf(entity.gameId, entity.romFileId)))

    @Query("""
        UPDATE save_sync
        SET corruptZipTimestamp = :serverTimestamp,
            lastSyncError = :error
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId
          AND (:channelName IS NULL OR channelName = :channelName)
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun markCorruptZip(
        gameId: Long, romFileId: Long,
        emulatorId: String,
        channelName: String?,
        ownerUserId: Long?,
        serverTimestamp: String,
        error: String
    )

    @Query("""
        SELECT corruptZipTimestamp FROM save_sync
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId
          AND (:channelName IS NULL OR channelName = :channelName)
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY (ownerUserId IS NULL) ASC, id DESC
        LIMIT 1
    """)
    suspend fun getCorruptZipTimestamp(
        gameId: Long, romFileId: Long,
        emulatorId: String,
        channelName: String?,
        ownerUserId: Long?
    ): String?

    @Query("""
        UPDATE save_sync SET corruptZipTimestamp = NULL
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId
          AND (:channelName IS NULL OR channelName = :channelName)
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun clearCorruptZip(gameId: Long, romFileId: Long, emulatorId: String, channelName: String?, ownerUserId: Long?)

    @Query("DELETE FROM save_sync WHERE gameId = :gameId AND ownerUserId IS :ownerUserId")
    suspend fun deleteByGameForOwner(gameId: Long, ownerUserId: Long?)

    @Query("""
        DELETE FROM save_sync
        WHERE $OF_VERSION_SQL AND channelName = :channelName
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun deleteByGameAndChannel(gameId: Long, romFileId: Long, channelName: String, ownerUserId: Long?): Int

    @Query("DELETE FROM save_sync WHERE gameId = :gameId")
    suspend fun deleteByGame(gameId: Long)

    /**
     * Points a game's sync rows at the rom id it was renumbered to. The server save ids go
     * with them: they identify saves belonging to the rom that was replaced, so the next
     * negotiate has to establish them again against the new one.
     */
    @Query("""
        UPDATE save_sync
        SET rommId = :newRommId, rommSaveId = NULL, lastUploadedHash = NULL
        WHERE gameId = :gameId
          AND (ownerUserId IS NULL OR ownerUserId = :ownerUserId)
    """)
    suspend fun realignToRommId(gameId: Long, ownerUserId: Long?, newRommId: Long)

    @Query("DELETE FROM save_sync WHERE gameId IN (SELECT id FROM games WHERE source IN (:sourceNames))")
    suspend fun deleteByGameSources(sourceNames: List<String>)

    @Query("""
        SELECT s.* FROM save_sync s
        INNER JOIN games g ON g.id = s.gameId
        WHERE g.rommId IS NULL OR g.rommId != s.rommId
    """)
    suspend fun getRowsKeyedToAnotherRom(): List<SaveSyncEntity>

    @Query("UPDATE OR IGNORE save_sync SET gameId = :gameId, channelName = :channelName, romFileId = $MAIN_ROM_FILE_ID_SQL WHERE id = :id")
    suspend fun moveToGame(id: Long, gameId: Long, channelName: String?): Int

    @Query("SELECT COUNT(*) FROM save_sync WHERE gameId = :gameId")
    suspend fun countForGame(gameId: Long): Int

    @Query("UPDATE save_sync SET lastUploadedHash = :hash WHERE id = :id")
    suspend fun updateLastUploadedHash(id: Long, hash: String)

    @Query("UPDATE save_sync SET localContentHash = :hash, localIdentityHash = :identityHash WHERE id = :id")
    suspend fun updateLocalContentHash(id: Long, hash: String, identityHash: String? = null)

    @Query("""
        UPDATE save_sync
        SET syncStatus = '${SaveSyncEntity.STATUS_SYNCED}',
            lastSyncedAt = COALESCE(:syncedAt, lastSyncedAt),
            lastSyncError = NULL
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId AND channelName = :channelName
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun markInStep(
        gameId: Long, romFileId: Long,
        emulatorId: String,
        channelName: String,
        ownerUserId: Long?,
        syncedAt: Instant?
    )

    @Query("""
        UPDATE save_sync
        SET syncStatus = '${SaveSyncEntity.STATUS_PENDING_UPLOAD}'
        WHERE $OF_VERSION_SQL AND emulatorId = :emulatorId AND channelName = :channelName
          AND syncStatus = '${SaveSyncEntity.STATUS_SYNCED}'
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
    """)
    suspend fun markUploadPending(gameId: Long, romFileId: Long, emulatorId: String, channelName: String, ownerUserId: Long?)

    @Query("""
        UPDATE save_sync
        SET syncStatus = '${SaveSyncEntity.STATUS_SYNCED}'
        WHERE syncStatus = '${SaveSyncEntity.STATUS_PENDING_UPLOAD}'
          AND EXISTS (
            SELECT 1 FROM snapshot_channels held
            INNER JOIN save_cache sent ON sent.id = (
                SELECT newest.id FROM save_cache newest
                WHERE newest.gameId = save_sync.gameId AND newest.romFileId = save_sync.romFileId
                  AND IFNULL(newest.channelName, 'autosave') = save_sync.channelName
                  AND newest.isRollback = 0
                  AND (newest.ownerUserId IS NULL OR newest.ownerUserId = save_sync.ownerUserId)
                ORDER BY newest.cachedAt DESC LIMIT 1
            )
            WHERE held.gameId = save_sync.gameId
              AND (held.romFileId = save_sync.romFileId OR save_sync.romFileId = 0 AND NOT EXISTS (
                SELECT 1 FROM snapshot_channels other
                WHERE other.gameId = held.gameId AND other.ownerUserId = held.ownerUserId
                  AND other.romFileId != held.romFileId
              ))
              AND held.ownerUserId = save_sync.ownerUserId
              AND held.label = CASE save_sync.channelName WHEN 'autosave' THEN 'default' ELSE save_sync.channelName END
                  COLLATE NOCASE
              AND held.heldSnapshotId IS NOT NULL
              AND sent.contentHash = held.heldSaveHash
              AND MAX(held.updatedAt, IFNULL(sent.lastSyncedAt, 0)) >= save_sync.localUpdatedAt
          )
          AND NOT EXISTS (
            SELECT 1 FROM save_cache unsent
            WHERE unsent.gameId = save_sync.gameId AND unsent.romFileId = save_sync.romFileId
              AND IFNULL(unsent.channelName, 'autosave') = save_sync.channelName
              AND unsent.needsRemoteSync = 1
          )
    """)
    suspend fun settleRecordsHeldAsSnapshots(): Int

    @Query("""
        SELECT * FROM save_sync
        WHERE syncStatus IN ('${SaveSyncEntity.STATUS_PENDING_UPLOAD}', '${SaveSyncEntity.STATUS_LOCAL_NEWER}')
          AND channelName IS NOT NULL
          AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
          AND NOT EXISTS (
            SELECT 1 FROM save_cache unsent
            WHERE unsent.gameId = save_sync.gameId AND unsent.romFileId = save_sync.romFileId
              AND IFNULL(unsent.channelName, 'autosave') = save_sync.channelName
              AND unsent.needsRemoteSync = 1
          )
          AND NOT EXISTS (
            SELECT 1 FROM pending_sync_queue queued
            WHERE queued.gameId = save_sync.gameId AND queued.romFileId = save_sync.romFileId
              AND queued.syncType = 'SAVE_FILE'
              AND queued.status IN ('PENDING', 'IN_PROGRESS')
          )
        ORDER BY id
    """)
    suspend fun getStuckUploads(ownerUserId: Long?): List<SaveSyncEntity>

    @Query("UPDATE save_sync SET userSelectedRestorePoint = 1, userSelectedRestorePointAt = :nowMs WHERE id = :id")
    suspend fun setUserSelectedRestorePoint(id: Long, nowMs: Long)

    @Query("UPDATE save_sync SET userSelectedRestorePoint = 0, userSelectedRestorePointAt = NULL WHERE id = :id AND userSelectedRestorePoint = 1")
    suspend fun clearUserSelectedRestorePoint(id: Long)

    @Query("UPDATE save_sync SET userSelectedRestorePoint = 0, userSelectedRestorePointAt = NULL WHERE $OF_VERSION_SQL AND userSelectedRestorePoint = 1")
    suspend fun clearUserSelectedRestorePointForGame(gameId: Long, romFileId: Long)

    @Query("DELETE FROM save_sync WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT DISTINCT gameId FROM save_sync")
    suspend fun getAllGameIds(): List<Long>

    @Query("""
        SELECT * FROM save_sync
        WHERE localSavePath IS NOT NULL
          AND (ownerUserId IS NULL OR ownerUserId = :ownerUserId)
    """)
    suspend fun getAllWithLocalPath(ownerUserId: Long?): List<SaveSyncEntity>

    /**
     * UPDATE OR REPLACE: rewriting emulatorId can collide with an existing row on the unique
     * (gameId, romFileId, emulatorId, channelName, ownerUserId) index, and SQLite drops the conflicting row
     * instead of aborting - without it the migration crash-loops on a game holding rows for both
     * the old and the new emulator in one channel. Scoped by owner because the dropped row would
     * otherwise be another account's, and the caller only cleans up its own stale rows.
     */
    @Query("""
        UPDATE OR REPLACE save_sync SET emulatorId = :newEmulatorId
        WHERE gameId = :gameId
          AND emulatorId != :newEmulatorId
          AND (ownerUserId IS NULL OR ownerUserId = :ownerUserId)
    """)
    suspend fun rekeyEmulatorForGame(gameId: Long, ownerUserId: Long?, newEmulatorId: String): Int

    @Query("SELECT * FROM save_sync WHERE emulatorId = 'default' OR emulatorId = ''")
    suspend fun getStaleDefaultEmulatorRows(): List<SaveSyncEntity>

    @Query("DELETE FROM save_sync WHERE gameId IN (SELECT id FROM games WHERE platformId = :platformId)")
    suspend fun deleteByPlatform(platformId: Long)

    @Query("DELETE FROM save_sync WHERE channelName LIKE '%state%' OR channelName LIKE 'state_%'")
    suspend fun deleteStaleStateEntries(): Int

    @Query("UPDATE save_sync SET localSavePath = NULL")
    suspend fun clearAllPaths()

    @Query("UPDATE save_sync SET localSavePath = NULL WHERE gameId = :gameId")
    suspend fun clearLocalPathsForGame(gameId: Long)

    @Query("SELECT COUNT(*) FROM save_sync WHERE localSavePath IS NOT NULL")
    suspend fun countWithPaths(): Int

    @Query("""
        UPDATE save_sync SET localSavePath = :newPrefix || SUBSTR(localSavePath, LENGTH(:oldPrefix) + 1)
        WHERE localSavePath = :oldPrefix OR SUBSTR(localSavePath, 1, LENGTH(:oldPrefix) + 1) = :oldPrefix || '/'
    """)
    suspend fun relocateLocalSavePaths(oldPrefix: String, newPrefix: String)

    @Query("""
        UPDATE save_sync SET localSavePath = :folder || SUBSTR(localSavePath, LENGTH(:root) + 1)
        WHERE gameId IN (SELECT id FROM games WHERE platformId = :platformId)
        AND (localSavePath = :root OR SUBSTR(localSavePath, 1, LENGTH(:root) + 1) = :root || '/')
        AND localSavePath != :folder AND SUBSTR(localSavePath, 1, LENGTH(:folder) + 1) != :folder || '/'
    """)
    suspend fun repointPlatform(platformId: Long, root: String, folder: String)

    @Query("""
        SELECT * FROM save_sync
        WHERE ownerUserId IS NULL OR ownerUserId IS :ownerUserId
        ORDER BY lastSyncedAt DESC, gameId ASC
    """)
    fun observeAll(ownerUserId: Long?): Flow<List<SaveSyncEntity>>

    @Query("DELETE FROM save_sync WHERE ownerUserId = :ownerUserId")
    suspend fun deleteByOwner(ownerUserId: Long)

    @Query("""
        SELECT lastSyncDeviceId AS deviceId,
               lastSyncDeviceName AS deviceName,
               COUNT(DISTINCT gameId) AS saveCount,
               MAX(lastSyncedAt) AS latestSyncAt
        FROM save_sync
        WHERE ownerUserId IS NULL OR ownerUserId IS :ownerUserId
        GROUP BY lastSyncDeviceId
    """)
    fun observeSaveCountsByDevice(ownerUserId: Long?): Flow<List<SaveCountByDevice>>

    /**
     * Games with at least one save, per platform. Counts games rather than rows because a save
     * record exists per emulator and channel, which is not what a person means by "with saves".
     */
    @Query("""
        SELECT g.platformId AS platformId, COUNT(DISTINCT s.gameId) AS gameCount
        FROM save_sync s
        JOIN games g ON g.id = s.gameId
        WHERE s.ownerUserId IS NULL OR s.ownerUserId IS :ownerUserId
        GROUP BY g.platformId
    """)
    fun observeSaveCountsByPlatform(ownerUserId: Long?): Flow<List<PlatformSaveCount>>

    @Query("SELECT COUNT(*) FROM save_sync WHERE ownerUserId IS NULL")
    suspend fun countUnowned(): Int

    @Query("UPDATE save_sync SET ownerUserId = :ownerUserId WHERE ownerUserId IS NULL")
    suspend fun adoptUnowned(ownerUserId: Long)

    @Query("""
        SELECT gameId, syncStatus FROM save_sync
        WHERE ownerUserId IS NULL OR ownerUserId IS :ownerUserId
        GROUP BY gameId, syncStatus
        UNION
        SELECT gameId, '${SaveSyncEntity.STATUS_CONFLICT}' AS syncStatus FROM pending_conflicts
        WHERE dismissed = 0 AND ownerUserId IN (:conflictOwners)
        GROUP BY gameId
    """)
    fun observeGameSyncStatuses(
        ownerUserId: Long?,
        conflictOwners: List<Long>
    ): Flow<List<GameSyncStatusRow>>
}

data class GameSyncStatusRow(
    val gameId: Long,
    val syncStatus: String
)

data class SaveCountByDevice(
    val deviceId: String?,
    val deviceName: String?,
    val saveCount: Int,
    val latestSyncAt: java.time.Instant?
)

data class PlatformSaveCount(
    val platformId: Long,
    val gameCount: Int
)
