package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncOrchestrator
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.util.Logger
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "StuckUploadRepair"

/**
 * Settles save records that wait to upload while no cached save or queue row is left to send them.
 * Covers games on a snapshot server. The active slot's save on disk goes through the snapshot
 * decide table; any other slot settles when its newest cached save already reached the server.
 */
@Singleton
class StuckUploadRepair @Inject constructor(
    private val saveSyncDao: SaveSyncDao,
    private val saveCacheDao: SaveCacheDao,
    private val pendingConflictDao: PendingConflictDao,
    private val gameDao: GameDao,
    private val activeSaveRepository: ActiveSaveRepository,
    private val orchestrator: SaveSyncOrchestrator,
    private val saveSyncRepository: Lazy<SaveSyncRepository>,
    private val snapshotRouter: Lazy<SnapshotSyncRouter>,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val sessionPreferences: SessionPreferencesRepository,
    private val accountSwitchMarkerStore: AccountSwitchMarkerStore,
    private val saveCacheManager: Lazy<SaveCacheManager>
) {
    /**
     * The count of records settled, uploads included.
     */
    suspend fun run(): Int = withContext(Dispatchers.IO) {
        if (accountSwitchMarkerStore.isSwitching()) return@withContext 0
        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.saveSyncEnabled) return@withContext 0
        val inPlay = sessionPreferences.activeSessionFlow.first()?.gameId
        val stuck = saveSyncDao.getStuckUploads(prefs.rommUserId).filterNot { it.gameId == inPlay }
        var settled = 0
        for (record in stuck) {
            try {
                if (repair(record, prefs.rommUserId, readsDisk = !prefs.secureSaves)) settled++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "[SaveSync] REPAIR gameId=${record.gameId} channel=${record.channelName} | failed", e)
            }
        }
        if (stuck.isNotEmpty()) {
            Logger.info(TAG, "[SaveSync] REPAIR | settled $settled of ${stuck.size} records with nothing queued")
        }
        settled
    }

    private suspend fun repair(record: SaveSyncEntity, ownerUserId: Long?, readsDisk: Boolean): Boolean {
        val game = gameDao.getById(record.gameId) ?: return false
        if (!game.runsOnThisDevice || !snapshotRouter.get().handles(record.version)) return false
        if (orchestrator.isUnusedArchivedSlot(record)) {
            saveSyncDao.deleteById(record.id)
            Logger.info(TAG, "[SaveSync] REPAIR gameId=${game.id} channel=${record.channelName} | archived save, not a slot; dropped its sync record")
            return true
        }
        val channelKey = SaveSyncApiClient.syncKeyOf(record.channelName)
        val isActive = record.romFileId == SaveVersionKeys.ofMainFile(game) &&
            SaveSyncApiClient.syncKeyOf(activeSaveRepository.getActiveChannel(record.version)) == channelKey
        return if (isActive && readsDisk) {
            syncDisk(record, game, ownerUserId)
        } else {
            settleSentCache(record, channelKey, ownerUserId)
        }
    }

    private suspend fun settleSentCache(record: SaveSyncEntity, channelKey: String, ownerUserId: Long?): Boolean {
        val newest = saveCacheDao.getNewestIdInChannelForOwner(
            record.gameId, record.romFileId, ownerUserId, SaveSyncApiClient.namedChannelOrNull(record.channelName)
        )?.let { saveCacheDao.getById(it) }
        if (newest == null || (newest.rommSaveId == null && newest.lastSyncedAt == null)) {
            Logger.info(TAG, "[SaveSync] REPAIR gameId=${record.gameId} channel=$channelKey | newest cached save ${newest?.id} never reached the server, left waiting")
            return false
        }
        saveSyncDao.markInStep(
            record.gameId, record.romFileId, record.emulatorId, channelKey, ownerUserId, syncedAt = null
        )
        Logger.info(TAG, "[SaveSync] REPAIR gameId=${record.gameId} channel=$channelKey | cached save ${newest.id} already reached the server, settled")
        return true
    }

    private suspend fun syncDisk(record: SaveSyncEntity, game: GameEntity, ownerUserId: Long?): Boolean {
        val emulatorId = saveSyncRepository.get().resolveEmulatorForGame(game)
        if (emulatorId != record.emulatorId) return false
        val version = record.version
        val lookup = orchestrator.lookupSystemSave(VersionFile.ofMain(game), emulatorId)
        if (lookup !is SaveLookup.Found) {
            Logger.info(TAG, "[SaveSync] REPAIR gameId=${game.id} channel=${record.channelName} | no readable save on disk, left waiting | $lookup")
            return false
        }
        if (saveOwnershipTracker.claim(lookup.path, emulatorId) is SaveClaim.Foreign ||
            saveOwnershipTracker.otherGameAt(lookup.path, emulatorId, version) != null
        ) {
            Logger.info(TAG, "[SaveSync] REPAIR gameId=${game.id} channel=${record.channelName} | save on disk belongs to another account or game, left waiting")
            return false
        }
        if (isAlreadyAsked(record, ownerUserId)) return false

        val activeRow = activeSaveRepository.getActiveRow(version)
        val isHardcore = activeRow?.isHardcore == true
        if (isHardcore) {
            val diskHash = saveCacheManager.get().calculateLocalSaveHash(lookup.path, version, emulatorId)
            if (diskHash == null || diskHash != activeRow?.contentHash) {
                Logger.info(TAG, "[SaveSync] REPAIR gameId=${game.id} channel=${record.channelName} | save on disk differs from the active hardcore save ${activeRow?.id}, left waiting")
                return false
            }
        }
        val result = saveSyncRepository.get().uploadSave(
            version = version,
            emulatorId = emulatorId,
            channelName = record.channelName,
            isHardcore = isHardcore
        )
        Logger.info(TAG, "[SaveSync] REPAIR gameId=${game.id} channel=${record.channelName} | synced the save on disk | $result")
        if (result is SaveSyncResult.Conflict) {
            pendingConflictDao.record(
                result.toPendingConflict(
                    fileName = record.channelName ?: game.title,
                    slot = record.channelName,
                    emulatorId = emulatorId,
                    localUpdatedAt = record.localUpdatedAt,
                    ownerUserId = ownerUserId ?: PendingConflictEntity.UNATTRIBUTED,
                    romFileId = record.romFileId
                )
            )
        }
        return result is SaveSyncResult.Success
    }

    private suspend fun isAlreadyAsked(record: SaveSyncEntity, ownerUserId: Long?): Boolean {
        val channelKey = SaveSyncApiClient.syncKeyOf(record.channelName)
        val savedAt = record.localUpdatedAt
        return pendingConflictDao.getByGame(record.gameId, record.romFileId, PendingConflictEntity.ownerScope(ownerUserId))
            .filter { SaveSyncApiClient.syncKeyOf(it.slot) == channelKey }
            .any { !it.dismissed || savedAt == null || !it.discoveredAt.isBefore(savedAt) }
    }
}
