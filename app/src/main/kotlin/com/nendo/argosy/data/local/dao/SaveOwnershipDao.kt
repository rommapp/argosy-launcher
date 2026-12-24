package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.LOCAL_GAME_IDS_SQL
import com.nendo.argosy.data.local.entity.OF_VERSION_SQL
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SaveOwnershipDao : VersionedRecordDao {

    @Query("SELECT * FROM save_ownership WHERE savePath = :savePath AND emulatorId = :emulatorId LIMIT 1")
    suspend fun get(savePath: String, emulatorId: String): SaveOwnershipEntity?

    @Query("SELECT * FROM save_ownership WHERE savePath = :savePath ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestByPath(savePath: String): SaveOwnershipEntity?

    @Query("SELECT * FROM save_ownership WHERE id = :id")
    suspend fun getById(id: Long): SaveOwnershipEntity?

    @Query("SELECT * FROM save_ownership WHERE ownerUserId = :ownerUserId")
    suspend fun getByOwner(ownerUserId: Long): List<SaveOwnershipEntity>

    @Query("SELECT * FROM save_ownership WHERE transitionState != :stableState")
    suspend fun getInTransition(stableState: String = SaveOwnershipEntity.STATE_STABLE): List<SaveOwnershipEntity>

    @Query("SELECT * FROM save_ownership WHERE needsSync = 1")
    fun observeNeedingSync(): Flow<List<SaveOwnershipEntity>>

    @Upsert
    suspend fun upsertRow(entity: SaveOwnershipEntity)

    @Transaction
    suspend fun upsert(entity: SaveOwnershipEntity) {
        val romFileId = entity.gameId?.let { storedFileOf(it, entity.romFileId) } ?: entity.romFileId
        upsertRow(entity.copy(romFileId = romFileId))
    }

    @Query("DELETE FROM save_ownership WHERE savePath = :savePath AND emulatorId = :emulatorId")
    suspend fun delete(savePath: String, emulatorId: String)

    @Query("""
        UPDATE save_ownership SET savePath = :newPrefix || SUBSTR(savePath, LENGTH(:oldPrefix) + 1)
        WHERE savePath = :oldPrefix OR SUBSTR(savePath, 1, LENGTH(:oldPrefix) + 1) = :oldPrefix || '/'
    """)
    suspend fun relocateSavePaths(oldPrefix: String, newPrefix: String)

    @Query("""
        UPDATE OR IGNORE save_ownership SET savePath = :folder || SUBSTR(savePath, LENGTH(:root) + 1)
        WHERE gameId IN (SELECT id FROM games WHERE platformId = :platformId)
        AND (savePath = :root OR SUBSTR(savePath, 1, LENGTH(:root) + 1) = :root || '/')
        AND savePath != :folder AND SUBSTR(savePath, 1, LENGTH(:folder) + 1) != :folder || '/'
    """)
    suspend fun repointPlatform(platformId: Long, root: String, folder: String)

    @Query("DELETE FROM save_ownership WHERE ownerUserId = :ownerUserId AND (gameId IS NULL OR gameId NOT IN ($LOCAL_GAME_IDS_SQL))")
    suspend fun deleteByOwner(ownerUserId: Long)

    @Query("""
        UPDATE save_ownership SET ownerUserId = NULL
        WHERE ownerUserId IS NOT NULL AND transitionState = :stableState AND gameId IN ($LOCAL_GAME_IDS_SQL)
    """)
    suspend fun releaseLocalToDevice(stableState: String = SaveOwnershipEntity.STATE_STABLE): Int

    @Query("""
        UPDATE save_ownership SET channelName = NULL
        WHERE $OF_VERSION_SQL AND channelName = :channelName AND ownerUserId = :ownerUserId
    """)
    suspend fun detachChannel(gameId: Long, romFileId: Long, channelName: String, ownerUserId: Long): Int
}
