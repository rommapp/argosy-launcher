package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.LOCAL_GAME_IDS_SQL
import com.nendo.argosy.data.local.entity.OF_VERSION_SQL
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StateOwnershipDao : VersionedRecordDao {

    @Query("SELECT * FROM state_ownership WHERE statePath = :statePath AND emulatorId = :emulatorId LIMIT 1")
    suspend fun get(statePath: String, emulatorId: String): StateOwnershipEntity?

    @Query("SELECT * FROM state_ownership WHERE id = :id")
    suspend fun getById(id: Long): StateOwnershipEntity?

    @Query("SELECT * FROM state_ownership WHERE ownerUserId = :ownerUserId")
    suspend fun getByOwner(ownerUserId: Long): List<StateOwnershipEntity>

    @Query("SELECT * FROM state_ownership WHERE $OF_VERSION_SQL")
    suspend fun getByGame(gameId: Long, romFileId: Long): List<StateOwnershipEntity>

    @Query("SELECT * FROM state_ownership WHERE transitionState != :stableState")
    suspend fun getInTransition(stableState: String = StateOwnershipEntity.STATE_STABLE): List<StateOwnershipEntity>

    @Query("SELECT * FROM state_ownership WHERE needsSync = 1")
    fun observeNeedingSync(): Flow<List<StateOwnershipEntity>>

    @Query("SELECT DISTINCT gameId FROM state_ownership WHERE emulatorId = :emulatorId AND coreId = emulatorId AND gameId IS NOT NULL")
    suspend fun getGameIdsWithoutCore(emulatorId: String): List<Long>

    @Query("UPDATE state_ownership SET coreId = :coreId WHERE gameId = :gameId AND emulatorId = :emulatorId AND coreId = emulatorId")
    suspend fun nameCore(gameId: Long, emulatorId: String, coreId: String)

    @Upsert
    suspend fun upsertRow(entity: StateOwnershipEntity)

    @Transaction
    suspend fun upsert(entity: StateOwnershipEntity) {
        val romFileId = entity.gameId?.let { storedFileOf(it, entity.romFileId) } ?: entity.romFileId
        upsertRow(entity.copy(romFileId = romFileId))
    }

    @Query("DELETE FROM state_ownership WHERE statePath = :statePath AND emulatorId = :emulatorId")
    suspend fun delete(statePath: String, emulatorId: String)

    @Query("""
        UPDATE state_ownership SET statePath = :newPrefix || SUBSTR(statePath, LENGTH(:oldPrefix) + 1)
        WHERE statePath = :oldPrefix OR SUBSTR(statePath, 1, LENGTH(:oldPrefix) + 1) = :oldPrefix || '/'
    """)
    suspend fun relocateStatePaths(oldPrefix: String, newPrefix: String)

    @Query("DELETE FROM state_ownership WHERE ownerUserId = :ownerUserId AND (gameId IS NULL OR gameId NOT IN ($LOCAL_GAME_IDS_SQL))")
    suspend fun deleteByOwner(ownerUserId: Long)

    @Query("""
        UPDATE state_ownership SET ownerUserId = NULL
        WHERE ownerUserId IS NOT NULL AND transitionState = :stableState AND gameId IN ($LOCAL_GAME_IDS_SQL)
    """)
    suspend fun releaseLocalToDevice(stableState: String = StateOwnershipEntity.STATE_STABLE): Int

    /**
     * Every owner's rows, not just the signed-in one: the game itself is going, so a row belonging
     * to another account describes a state on a device path that no longer has a game behind it.
     */
    @Query("DELETE FROM state_ownership WHERE gameId = :gameId")
    suspend fun deleteByGame(gameId: Long)

    @Query("DELETE FROM state_ownership WHERE gameId IN (SELECT id FROM games WHERE platformId = :platformId)")
    suspend fun deleteByPlatform(platformId: Long)
}
