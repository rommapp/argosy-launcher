package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.SyncQueueState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SaveSyncEntityManager @Inject constructor(
    private val saveSyncDao: SaveSyncDao,
    private val saveCacheDao: SaveCacheDao,
    private val syncQueueManager: SyncQueueManager,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val gameDao: GameDao
) {
    val syncQueueState: StateFlow<SyncQueueState> = syncQueueManager.state

    fun clearCompletedOperations() = syncQueueManager.clearCompletedOperations()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeNewSavesCount(): Flow<Int> = syncPreferencesRepository.preferences
        .map { it.rommUserId }
        .distinctUntilChanged()
        .flatMapLatest { saveSyncDao.observeNewSavesCount(it) }

    fun observePendingCount(): Flow<Int> = saveCacheDao.observeNeedingRemoteSyncCount()

    fun observeSaveCountsByPlatform(): Flow<Map<Long, Int>> = syncPreferencesRepository.preferences
        .map { it.rommUserId }
        .distinctUntilChanged()
        .flatMapLatest { saveSyncDao.observeSaveCountsByPlatform(it) }
        .map { rows -> rows.associate { it.platformId to it.gameCount } }

    suspend fun clearDirtyFlags(version: SaveVersion) =
        saveCacheDao.clearAllDirtyFlags(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())

    private suspend fun syncRow(version: SaveVersion, emulatorId: String, channelName: String?, ownerUserId: Long?) =
        saveSyncDao.getByGameEmulatorAndChannel(
            version.gameId, version.romFileId, emulatorId, SaveSyncApiClient.syncKeyOf(channelName), ownerUserId
        )

    private suspend fun newRowFileId(version: SaveVersion): Long =
        if (version.romFileId != SaveVersionKeys.MAIN_FILE) version.romFileId
        else SaveVersionKeys.ofMainFile(gameDao.getById(version.gameId))

    suspend fun getSyncStatus(version: SaveVersion, emulatorId: String): SaveSyncEntity? =
        syncRow(version, emulatorId, null, syncPreferencesRepository.getRommUserId())

    suspend fun updateSyncEntity(
        version: SaveVersion,
        emulatorId: String,
        localPath: String?,
        localUpdatedAt: Instant?
    ) {
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val existing = syncRow(version, emulatorId, null, ownerUserId)
        if (existing != null) {
            saveSyncDao.upsert(
                existing.copy(
                    localSavePath = localPath ?: existing.localSavePath,
                    localUpdatedAt = localUpdatedAt ?: existing.localUpdatedAt
                )
            )
        }
    }

    suspend fun markRestored(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        channelName: String?,
        localPath: String,
        rommSaveId: Long?,
        serverTimestamp: Instant?,
        contentHash: String? = null
    ) {
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val existing = syncRow(version, emulatorId, channelName, ownerUserId)
        val now = Instant.now()
        saveSyncDao.upsert(
            SaveSyncEntity(
                id = existing?.id ?: 0,
                gameId = version.gameId,
                romFileId = existing?.romFileId ?: newRowFileId(version),
                rommId = rommId,
                emulatorId = emulatorId,
                channelName = SaveSyncApiClient.syncKeyOf(channelName),
                rommSaveId = rommSaveId ?: existing?.rommSaveId,
                localSavePath = localPath,
                localUpdatedAt = now,
                serverUpdatedAt = serverTimestamp ?: existing?.serverUpdatedAt,
                lastSyncedAt = now,
                lastUploadedHash = existing?.lastUploadedHash,
                localContentHash = contentHash ?: existing?.localContentHash,
                localIdentityHash = if (contentHash != null) null else existing?.localIdentityHash,
                syncStatus = SaveSyncEntity.STATUS_SYNCED,
                userSelectedRestorePoint = existing?.userSelectedRestorePoint ?: false,
                userSelectedRestorePointAt = existing?.userSelectedRestorePointAt,
                ownerUserId = existing?.ownerUserId ?: ownerUserId
            )
        )
    }

    suspend fun markUserSelectedRestorePoint(version: SaveVersion, emulatorId: String, channelName: String?) {
        val row = syncRow(version, emulatorId, channelName, syncPreferencesRepository.getRommUserId())
        if (row != null) {
            saveSyncDao.setUserSelectedRestorePoint(row.id, Instant.now().toEpochMilli())
        }
    }

    suspend fun clearUserSelectedRestorePointForGame(version: SaveVersion) {
        saveSyncDao.clearUserSelectedRestorePointForGame(version.gameId, version.romFileId)
    }

    suspend fun createOrUpdateSyncEntity(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        localPath: String?,
        localUpdatedAt: Instant?,
        channelName: String? = null
    ): SaveSyncEntity {
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val existing = syncRow(version, emulatorId, channelName, ownerUserId)
        val entity = SaveSyncEntity(
            id = existing?.id ?: 0,
            gameId = version.gameId,
            romFileId = existing?.romFileId ?: newRowFileId(version),
            rommId = rommId,
            emulatorId = emulatorId,
            channelName = SaveSyncApiClient.syncKeyOf(channelName),
            rommSaveId = existing?.rommSaveId,
            localSavePath = localPath ?: existing?.localSavePath,
            localUpdatedAt = localUpdatedAt ?: existing?.localUpdatedAt,
            serverUpdatedAt = existing?.serverUpdatedAt,
            lastSyncedAt = existing?.lastSyncedAt,
            lastUploadedHash = existing?.lastUploadedHash,
            localContentHash = existing?.localContentHash,
            localIdentityHash = existing?.localIdentityHash,
            syncStatus = existing?.syncStatus ?: SaveSyncEntity.STATUS_PENDING_UPLOAD,
            lastSyncDeviceId = existing?.lastSyncDeviceId,
            lastSyncDeviceName = existing?.lastSyncDeviceName,
            userSelectedRestorePoint = existing?.userSelectedRestorePoint ?: false,
            userSelectedRestorePointAt = existing?.userSelectedRestorePointAt,
            ownerUserId = existing?.ownerUserId ?: ownerUserId
        )
        saveSyncDao.upsert(entity)
        return entity
    }
}
