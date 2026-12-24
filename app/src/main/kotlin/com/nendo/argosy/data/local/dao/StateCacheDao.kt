package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.nendo.argosy.data.local.entity.LOCAL_GAME_IDS_SQL
import com.nendo.argosy.data.local.entity.MAIN_ROM_FILE_ID_SQL
import com.nendo.argosy.data.local.entity.SERVER_BACKED_GAME_IDS_SQL
import com.nendo.argosy.data.local.entity.SERVER_BACKED_SQL
import com.nendo.argosy.data.local.entity.StateCacheEntity
import kotlinx.coroutines.flow.Flow

private const val SAME_CHANNEL_SQL =
    "IFNULL(NULLIF(channelName, 'autosave'), '') = IFNULL(NULLIF(:channelName, 'autosave'), '')"

private const val LOADS_IN_CORE_SQL = "(coreId IS :coreId OR coreId IS NULL OR coreId = emulatorId)"

/**
 * Owner scoping here is deliberately tolerant: a null `ownerUserId` is a row written before the
 * schema had accounts, so it stays reachable for whoever is signed in instead of being orphaned.
 * Single-row resolvers order the signed-in account's row ahead of an unattributed one, because
 * both can now match where the unique index previously allowed only one.
 */
@Dao
interface StateCacheDao {

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC
    """)
    fun observeByGame(gameId: Long, ownerUserId: Long?): Flow<List<StateCacheEntity>>

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC
    """)
    suspend fun getByGame(gameId: Long, ownerUserId: Long?): List<StateCacheEntity>

    /**
     * Every owner's rows for a game, for teardown only. Deleting the game removes it for the whole
     * device, so rows belonging to another account describe cached files for a game that account
     * can no longer reach either. Never use this to display or restore anything.
     */
    @Query("SELECT * FROM state_cache WHERE gameId = :gameId")
    suspend fun getAllByGameForTeardown(gameId: Long): List<StateCacheEntity>

    @Query("SELECT * FROM state_cache WHERE id = :id")
    suspend fun getById(id: Long): StateCacheEntity?

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND emulatorId = :emulatorId AND slotNumber = :slotNumber
        AND $SAME_CHANNEL_SQL
        AND coreId IS :coreId
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY (ownerUserId IS NULL) ASC, (channelName IS :channelName) DESC, id DESC
        LIMIT 1
    """)
    suspend fun getBySlotAndCore(
        gameId: Long,
        emulatorId: String,
        slotNumber: Int,
        channelName: String?,
        coreId: String?,
        ownerUserId: Long?
    ): StateCacheEntity?

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND $SAME_CHANNEL_SQL
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC
    """)
    suspend fun getByChannel(gameId: Long, channelName: String?, ownerUserId: Long?): List<StateCacheEntity>

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND emulatorId = :emulatorId
        AND $SAME_CHANNEL_SQL
        AND $LOADS_IN_CORE_SQL
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC, (ownerUserId IS NULL) DESC, (coreId IS :coreId) ASC, cachedAt ASC
    """)
    suspend fun getByChannelAndCore(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        coreId: String?,
        ownerUserId: Long?
    ): List<StateCacheEntity>

    @Query("""
        SELECT COUNT(*) FROM state_cache
        WHERE gameId = :gameId AND IFNULL(ownerUserId, -1) = IFNULL(:ownerUserId, -1)
    """)
    suspend fun countByGameAndOwner(gameId: Long, ownerUserId: Long?): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(entity: StateCacheEntity): Long

    @Query("""
        UPDATE OR IGNORE state_cache SET romFileId = :romFileId
        WHERE gameId = :gameId AND emulatorId = :emulatorId AND slotNumber = :slotNumber
          AND channelName = :channelName AND coreId = :coreId AND ownerUserId = :ownerUserId
          AND romFileId != :romFileId
    """)
    suspend fun rekeySlotFile(
        gameId: Long,
        emulatorId: String,
        slotNumber: Int,
        channelName: String?,
        coreId: String?,
        ownerUserId: Long?,
        romFileId: Long
    )

    /**
     * Writes the one state a game, emulator, slot, channel, core and account have, whichever RomM
     * file the stored one names.
     */
    @Transaction
    suspend fun upsert(entity: StateCacheEntity): Long {
        rekeySlotFile(
            entity.gameId, entity.emulatorId, entity.slotNumber,
            entity.channelName, entity.coreId, entity.ownerUserId, entity.romFileId
        )
        return replace(entity)
    }

    @Insert
    suspend fun insert(entity: StateCacheEntity): Long

    @Update
    suspend fun update(entity: StateCacheEntity)

    @Query("DELETE FROM state_cache WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("""
        DELETE FROM state_cache
        WHERE gameId = :gameId AND (ownerUserId IS NULL OR ownerUserId = :ownerUserId)
    """)
    suspend fun deleteByGame(gameId: Long, ownerUserId: Long?)

    @Query("DELETE FROM state_cache WHERE gameId IN (SELECT id FROM games WHERE source IN (:sourceNames))")
    suspend fun deleteByGameSources(sourceNames: List<String>)

    /**
     * Cache budget is per account: one account filling its slots must not evict another's states
     * for the same rom. A null [ownerUserId] is its own bucket of unattributed legacy rows rather
     * than a wildcard, which is why these use strict equality where the read paths are tolerant.
     */
    @Query("""
        SELECT COUNT(*) FROM state_cache
        WHERE gameId = :gameId AND isLocked = 1
          AND IFNULL(ownerUserId, -1) = IFNULL(:ownerUserId, -1)
    """)
    suspend fun countLockedByGameAndOwner(gameId: Long, ownerUserId: Long?): Int

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND isLocked = 0
          AND IFNULL(ownerUserId, -1) = IFNULL(:ownerUserId, -1)
        ORDER BY cachedAt ASC
        LIMIT :count
    """)
    suspend fun getOldestUnlockedForOwner(gameId: Long, ownerUserId: Long?, count: Int): List<StateCacheEntity>

    @Query("DELETE FROM state_cache WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("""
        SELECT * FROM state_cache
        WHERE rommSaveId = :rommSaveId AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY (ownerUserId IS NULL) ASC, id DESC
        LIMIT 1
    """)
    suspend fun getByRommSaveId(rommSaveId: Long, ownerUserId: Long?): StateCacheEntity?

    /**
     * Ordered so that the row a caller should prefer for a slot comes LAST: callers reduce this
     * with `associateBy`, which keeps the final entry. Attributed rows therefore follow
     * unattributed ones and the newest follows the oldest.
     */
    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND emulatorId = :emulatorId
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC, (ownerUserId IS NULL) DESC, id ASC
    """)
    suspend fun getByGameAndEmulator(gameId: Long, emulatorId: String, ownerUserId: Long?): List<StateCacheEntity>

    @Query("""
        SELECT * FROM state_cache
        WHERE syncStatus IN ('PENDING_UPLOAD', 'LOCAL_NEWER')
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY cachedAt ASC
    """)
    suspend fun getPendingUploads(ownerUserId: Long?): List<StateCacheEntity>

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND syncStatus IN ('PENDING_UPLOAD', 'LOCAL_NEWER')
        AND (ownerUserId IS NULL OR ownerUserId IS :ownerUserId)
        ORDER BY slotNumber ASC
    """)
    suspend fun getPendingUploadsByGame(gameId: Long, ownerUserId: Long?): List<StateCacheEntity>

    @Query("""
        UPDATE state_cache
        SET rommSaveId = :rommSaveId,
            syncStatus = :syncStatus,
            serverUpdatedAt = :serverUpdatedAt,
            lastUploadedHash = :lastUploadedHash
        WHERE id = :id
    """)
    suspend fun updateSyncState(
        id: Long,
        rommSaveId: Long?,
        syncStatus: String?,
        serverUpdatedAt: Long?,
        lastUploadedHash: String?
    )

    @Query("UPDATE state_cache SET syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, syncStatus: String?)

    @Query("DELETE FROM state_cache WHERE gameId IN (SELECT id FROM games WHERE platformId = :platformId AND $SERVER_BACKED_SQL)")
    suspend fun deleteByPlatform(platformId: Long)

    @Query("DELETE FROM state_cache WHERE ownerUserId = :ownerUserId AND gameId NOT IN ($LOCAL_GAME_IDS_SQL)")
    suspend fun deleteByOwner(ownerUserId: Long)

    @Query("SELECT COUNT(*) FROM state_cache WHERE rommSaveId IS NULL AND gameId NOT IN ($SERVER_BACKED_GAME_IDS_SQL)")
    suspend fun countLocalHistory(): Int

    @Query("SELECT * FROM state_cache WHERE ownerUserId IS NOT NULL AND gameId IN ($LOCAL_GAME_IDS_SQL)")
    suspend fun getOwnedLocalRows(): List<StateCacheEntity>

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND emulatorId = :emulatorId AND slotNumber = :slotNumber
        AND (channelName = :channelName OR (channelName IS NULL AND :channelName IS NULL))
        AND (coreId = :coreId OR (coreId IS NULL AND :coreId IS NULL))
        AND ownerUserId IS NULL
        AND id != :excludeId
    """)
    suspend fun getDeviceScopedSlotRows(
        gameId: Long,
        emulatorId: String,
        slotNumber: Int,
        channelName: String?,
        coreId: String?,
        excludeId: Long
    ): List<StateCacheEntity>

    @Query("SELECT COUNT(*) FROM state_cache WHERE cachePath LIKE :pathPattern OR screenshotPath LIKE :pathPattern")
    suspend fun countReferencingPathPrefix(pathPattern: String): Int

    @Query("UPDATE state_cache SET cachePath = :cachePath, screenshotPath = :screenshotPath, ownerUserId = NULL WHERE id = :id")
    suspend fun moveToDeviceScope(id: Long, cachePath: String, screenshotPath: String?): Int

    @Query("""
        UPDATE state_cache SET syncStatus = NULL
        WHERE syncStatus IN ('PENDING_UPLOAD', 'LOCAL_NEWER') AND gameId NOT IN ($SERVER_BACKED_GAME_IDS_SQL)
    """)
    suspend fun clearPendingOffServer(): Int

    /**
     * Attributes a row to [ownerUserId], and only a row that is either unattributed or already
     * that account's. Matching on the id alone would let a cache id from one account be re-owned
     * by another, which moves the row out of reach of the account whose files it describes; the
     * archive paths that call this always target a row they just wrote under the same account, so
     * the tolerant predicate covers every legitimate case and is a no-op for the rest.
     */
    @Query("""
        UPDATE state_cache SET ownerUserId = :ownerUserId
        WHERE id = :id AND (ownerUserId IS NULL OR ownerUserId = :ownerUserId)
    """)
    suspend fun updateOwner(id: Long, ownerUserId: Long?)

    /**
     * Distinct games the account holds a cached state for. Strict owner equality, unlike the
     * tolerant read paths: an account switch places what this account owns, and an unattributed
     * legacy row belongs to nobody in particular.
     */
    @Query("SELECT DISTINCT gameId FROM state_cache WHERE ownerUserId = :ownerUserId")
    suspend fun getGameIdsForOwner(ownerUserId: Long): List<Long>

    @Query("""
        SELECT * FROM state_cache
        WHERE gameId = :gameId AND ownerUserId = :ownerUserId
        ORDER BY cachedAt DESC
    """)
    suspend fun getAllForOwnerAndGame(gameId: Long, ownerUserId: Long): List<StateCacheEntity>

    @Query("DELETE FROM state_cache")
    suspend fun deleteAll()

    @Query("SELECT * FROM state_cache")
    suspend fun getAll(): List<StateCacheEntity>

    @Query("SELECT COUNT(*) FROM state_cache")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM state_cache WHERE ownerUserId IS NULL")
    suspend fun countUnowned(): Int

    @Query("UPDATE state_cache SET ownerUserId = :ownerUserId WHERE ownerUserId IS NULL AND gameId NOT IN ($LOCAL_GAME_IDS_SQL)")
    suspend fun adoptUnowned(ownerUserId: Long)

    @Query("SELECT DISTINCT gameId FROM state_cache WHERE emulatorId = :emulatorId AND coreId = emulatorId")
    suspend fun getGameIdsWithoutCore(emulatorId: String): List<Long>

    @Query("""
        UPDATE OR IGNORE state_cache SET coreId = :coreId
        WHERE gameId = :gameId AND emulatorId = :emulatorId AND coreId = emulatorId
          AND NOT EXISTS (
            SELECT 1 FROM state_cache kept
            WHERE kept.id != state_cache.id AND kept.gameId = state_cache.gameId
              AND kept.emulatorId = state_cache.emulatorId AND kept.slotNumber = state_cache.slotNumber
              AND kept.channelName = state_cache.channelName AND kept.ownerUserId = state_cache.ownerUserId
              AND kept.coreId = :coreId
          )
    """)
    suspend fun nameCore(gameId: Long, emulatorId: String, coreId: String)

    @Query("SELECT * FROM state_cache WHERE channelName IS NOT NULL")
    suspend fun getRowsWithChannel(): List<StateCacheEntity>

    @Query("""
        UPDATE OR IGNORE state_cache SET gameId = :gameId, channelName = :channelName, romFileId = $MAIN_ROM_FILE_ID_SQL
        WHERE id = :id
          AND NOT EXISTS (
            SELECT 1 FROM state_cache kept
            WHERE kept.id != :id AND kept.gameId = :gameId AND kept.channelName = :channelName
              AND kept.emulatorId = state_cache.emulatorId AND kept.slotNumber = state_cache.slotNumber
              AND kept.coreId = state_cache.coreId AND kept.ownerUserId = state_cache.ownerUserId
          )
    """)
    suspend fun moveToGame(id: Long, gameId: Long, channelName: String?): Int

    /**
     * Takes a row off its game without deleting it or its file. The negated game id matches no
     * game-scoped read and keeps the original game recoverable from the row.
     */
    @Query("UPDATE OR IGNORE state_cache SET gameId = -gameId WHERE id = :id AND gameId > 0")
    suspend fun detachFromGame(id: Long): Int
}
