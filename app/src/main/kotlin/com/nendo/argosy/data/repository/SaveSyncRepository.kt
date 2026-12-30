package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveCountByDevice
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.remote.romm.AccountApi
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.sync.ConflictInfo
import com.nendo.argosy.data.sync.ConflictResolution
import com.nendo.argosy.data.sync.LiveSavePath
import com.nendo.argosy.data.sync.NegotiateInventory
import com.nendo.argosy.data.sync.SaveNameRepair
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncResult
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.data.sync.strategy.NegotiatorSaveSyncStrategy
import com.nendo.argosy.data.sync.strategy.ReconcileAction
import com.nendo.argosy.data.sync.strategy.SaveSyncStrategySelector
import com.nendo.argosy.data.sync.SyncQueueState
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.domain.model.SaveSlotClassifier
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

sealed class SaveSyncResult {
    data class Success(
        val rommSaveId: Long? = null,
        val serverTimestamp: Instant? = null,
        val noOp: Boolean = false
    ) : SaveSyncResult()
    data class Conflict(
        val gameId: Long,
        val localTimestamp: Instant,
        val serverTimestamp: Instant,
        val serverDeviceName: String? = null,
        val serverSaveId: Long? = null,
        val localContentHash: String? = null,
        val serverContentHash: String? = null,
        val isHardcoreDowngrade: Boolean = false
    ) : SaveSyncResult()
    data class NeedsHardcoreResolution(
        val tempFilePath: String,
        val unitName: String?,
        val gameId: Long,
        val gameName: String,
        val emulatorId: String,
        val targetPath: String,
        val isFolderBased: Boolean,
        val channelName: String?
    ) : SaveSyncResult()
    data class Error(val message: String, val reason: SaveSyncFailure? = null) : SaveSyncResult()
    data object NoSaveFound : SaveSyncResult()
    data object NotConfigured : SaveSyncResult()

    /**
     * The save is cached here and marked unsent, on a server that has no place for its version.
     */
    data object KeptOnDevice : SaveSyncResult()
}

sealed class PreLaunchSyncResult {
    data object NoConnection : PreLaunchSyncResult()
    data object TimedOut : PreLaunchSyncResult()
    data object NoServerSave : PreLaunchSyncResult()
    data object LocalIsNewer : PreLaunchSyncResult()
    data object SnapshotSettled : PreLaunchSyncResult()
    data class ServerIsNewer(
        val serverTimestamp: Instant,
        val channelName: String?,
        val serverSaveId: Long? = null
    ) : PreLaunchSyncResult()
    data class LocalModified(
        val localSavePath: String,
        val serverTimestamp: Instant,
        val channelName: String?,
        val serverSaveId: Long? = null,
        val restoreFailed: Boolean = false,
        val noEmulatorUser: Boolean = false,
        val snapshotConflict: Boolean = false
    ) : PreLaunchSyncResult()
}

sealed class SyncAnalysis {
    data object NoConnection : SyncAnalysis()
    data object NoServerSave : SyncAnalysis()
    data object NoLocalSave : SyncAnalysis()
    data object InSync : SyncAnalysis()
    data class LocalNewer(
        val localSavePath: String,
        val channelName: String?
    ) : SyncAnalysis()
    data class ServerNewer(
        val serverSaveId: Long,
        val serverTimestamp: Instant,
        val channelName: String?
    ) : SyncAnalysis()
    data class Conflict(val info: ConflictInfo) : SyncAnalysis()
}

sealed class ForceSyncResult {
    data object AlreadyInSync : ForceSyncResult()
    data class Uploaded(val rommSaveId: Long?) : ForceSyncResult()
    data class Downloaded(val channelName: String?) : ForceSyncResult()
    data object SkippedByUser : ForceSyncResult()
    data class Error(val message: String, val reason: SaveSyncFailure? = null) : ForceSyncResult()
}

/**
 * The sync failures the app has words for. Any other carries only its untranslated text.
 */
enum class SaveSyncFailure { SERVER_UNREACHABLE, NO_MATCHING_FILE }

enum class HardcoreResolutionChoice {
    KEEP_HARDCORE,
    DOWNGRADE_TO_CASUAL,
    KEEP_LOCAL
}

@Singleton
class SaveSyncRepository @Inject constructor(
    private val apiClient: SaveSyncApiClient,
    private val conflictResolver: SaveSyncConflictResolver,
    private val orchestrator: SaveSyncOrchestrator,
    private val entityManager: SaveSyncEntityManager,
    private val stateCacheManager: StateCacheManager,
    private val syncQueueManager: SyncQueueManager,
    private val saveSyncDao: SaveSyncDao,
    private val saveCacheDao: SaveCacheDao,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val strategySelector: SaveSyncStrategySelector,
    private val negotiateInventory: NegotiateInventory,
    private val saveRecoveryGate: com.nendo.argosy.data.sync.SaveRecoveryGate,
    private val snapshotRouter: dagger.Lazy<com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter>,
    private val liveSavePath: LiveSavePath,
    private val stuckUploadRepair: dagger.Lazy<com.nendo.argosy.data.sync.StuckUploadRepair>,
    private val versionFiles: VersionFileResolver,
    private val saveNameRepair: dagger.Lazy<SaveNameRepair>
) {
    private val PRE_LAUNCH_TAG = "SaveSyncRepository"
    val syncQueueState: StateFlow<SyncQueueState> = entityManager.syncQueueState

    fun setApi(api: RomMApi?) = apiClient.setApi(api)

    fun getApi(): RomMApi? = apiClient.getApi()

    fun setDeviceId(id: String?) = apiClient.setDeviceId(id)

    fun getDeviceId(): String? = apiClient.getDeviceId()

    fun setCapabilities(caps: RomMCapabilities) = apiClient.setCapabilities(caps)

    fun getCapabilities(): RomMCapabilities = apiClient.getCapabilities()

    suspend fun resolveEmulatorForGame(game: com.nendo.argosy.data.local.entity.GameEntity): String? =
        apiClient.resolveEmulatorForGame(game)

    suspend fun deleteServerSaves(saveIds: List<Long>): Boolean =
        apiClient.deleteServerSaves(saveIds)

    fun clearCompletedOperations() = entityManager.clearCompletedOperations()

    fun observeNewSavesCount(): Flow<Int> = entityManager.observeNewSavesCount()

    fun observePendingCount(): Flow<Int> = entityManager.observePendingCount()

    fun observeSaveCountsByPlatform(): Flow<Map<Long, Int>> =
        entityManager.observeSaveCountsByPlatform()

    fun observeSaveRows(ownerUserId: Long?): Flow<List<SaveSyncEntity>> =
        saveSyncDao.observeAll(ownerUserId)

    fun observeSaveCountsByDevice(ownerUserId: Long?): Flow<List<SaveCountByDevice>> =
        saveSyncDao.observeSaveCountsByDevice(ownerUserId)

    suspend fun clearDirtyFlags(version: SaveVersion) = entityManager.clearDirtyFlags(version)

    suspend fun discoverSavePathChecked(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        emulatorPackage: String? = null
    ): com.nendo.argosy.data.sync.SaveLookup =
        apiClient.discoverSavePathChecked(file, emulatorId, coreName, emulatorPackage)

    suspend fun discoverSavePath(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        emulatorPackage: String? = null
    ): String? = apiClient.discoverSavePath(file, emulatorId, coreName, emulatorPackage)

    suspend fun constructSavePath(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        folderShaped: Boolean? = null,
        emulatorPackage: String? = null
    ): String? = apiClient.constructSavePath(file, emulatorId, coreName, folderShaped, emulatorPackage)

    suspend fun predictFolderSavePath(
        file: VersionFile,
        emulatorId: String,
        emulatorPackage: String? = null
    ): String? = apiClient.predictFolderSavePath(file, emulatorId, emulatorPackage)

    suspend fun switchWatchFolders(
        file: VersionFile,
        savePath: String?,
        emulatorId: String,
        emulatorPackage: String?
    ): List<String> = apiClient.switchWatchFolders(file, savePath, emulatorId, emulatorPackage)

    suspend fun folderWatchFolders(
        file: VersionFile,
        savePath: String?,
        emulatorId: String,
        emulatorPackage: String?
    ): List<String> = apiClient.folderWatchFolders(file, savePath, emulatorId, emulatorPackage)

    suspend fun resolveCoreForGame(gameId: Long): String? =
        apiClient.resolveCoreForGame(gameId)

    suspend fun rekeySaveSyncToLocalEmulators(): Int =
        apiClient.rekeySaveSyncToLocalEmulators()

    suspend fun getSyncStatus(version: SaveVersion, emulatorId: String): SaveSyncEntity? =
        entityManager.getSyncStatus(version, emulatorId)

    suspend fun getSaveRowsForGame(version: SaveVersion): List<SaveSyncEntity> = withContext(Dispatchers.IO) {
        saveSyncDao.getByGame(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())
    }

    suspend fun observeSaveRowsForGame(version: SaveVersion): Flow<List<SaveSyncEntity>> =
        saveSyncDao.observeByGame(version.gameId, version.romFileId, syncPreferencesRepository.getRommUserId())
            .distinctUntilChanged()

    suspend fun checkForAllServerUpdates(): List<SaveSyncEntity> =
        apiClient.checkForAllServerUpdates()

    suspend fun checkForServerUpdates(platformId: Long): List<SaveSyncEntity> =
        apiClient.checkForServerUpdates(platformId)

    suspend fun checkSavesForGame(version: SaveVersion, rommId: Long): List<RomMSave> {
        val saves = apiClient.checkSavesForGame(version, rommId)
        val api = apiClient.getApi()
        if (api != null && saves.any { it.slot?.startsWith("state_") == true }) {
            stateCacheManager.migrateStatesFromSaves(rommId, api, saves)
        }
        return saves.filter { it.slot?.startsWith("state_") != true }
    }

    private val uploadMutexes = ConcurrentHashMap<Pair<Long, String?>, Mutex>()

    suspend fun uploadSave(
        version: SaveVersion,
        emulatorId: String,
        channelName: String? = null,
        forceOverwrite: Boolean = false,
        isHardcore: Boolean = false,
        uploadedCacheId: Long? = null
    ): SaveSyncResult = uploadMutexes.computeIfAbsent(version.gameId to channelName) { Mutex() }.withLock {
        apiClient.uploadSave(version, emulatorId, channelName, forceOverwrite, isHardcore, uploadedCacheId)
    }

    /**
     * Sends a version's states to its channel when no save goes with them. Null on a server without
     * snapshots, where states upload on their own.
     */
    suspend fun uploadStates(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): SaveSyncResult? = uploadMutexes.computeIfAbsent(version.gameId to channelName) { Mutex() }.withLock {
        snapshotRouter.get().uploadStates(version, emulatorId, channelName, isHardcore)
    }

    suspend fun approveHardcoreDowngrade(version: SaveVersion, emulatorId: String, channelName: String?): SaveSyncResult =
        snapshotRouter.get().approveHardcoreDowngrade(version, emulatorId, channelName)
            ?: SaveSyncResult.NotConfigured

    suspend fun uploadCacheEntry(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        channelName: String,
        cacheFile: File,
        contentHash: String?,
        overwrite: Boolean = false,
        uploadedCacheId: Long? = null,
        ownerApi: AccountApi? = null,
        approveHardcoreDowngrade: Boolean = false
    ): SaveSyncResult =
        apiClient.uploadCacheEntry(
            version, rommId, emulatorId, channelName, cacheFile, contentHash, overwrite, uploadedCacheId, ownerApi,
            approveHardcoreDowngrade
        )

    suspend fun downloadSave(
        version: SaveVersion,
        emulatorId: String,
        channelName: String? = null,
        skipBackup: Boolean = false,
        knownServerSaveId: Long? = null,
        placeOutsideChannel: Boolean = false
    ): SaveSyncResult =
        apiClient.downloadSave(version, emulatorId, channelName, skipBackup, knownServerSaveId, placeOutsideChannel)

    suspend fun downloadToCache(serverSaveId: Long, version: SaveVersion, channelName: String?): Long? =
        apiClient.downloadToCache(serverSaveId, version, channelName)

    suspend fun downloadSaveAsChannel(
        version: SaveVersion,
        serverSaveId: Long,
        channelName: String,
        emulatorId: String?,
        skipDeviceId: Boolean = false
    ): Boolean = apiClient.downloadSaveAsChannel(version, serverSaveId, channelName, emulatorId, skipDeviceId)

    /**
     * Pulls one server save into the cache. [activate] true makes it the version's active save, as
     * an explicit restore intends; false files it as history only.
     */
    suspend fun downloadAndCacheSave(
        serverSaveId: Long,
        version: SaveVersion,
        channelName: String?,
        activate: Boolean
    ): Boolean = apiClient.downloadAndCacheSave(serverSaveId, version, channelName, activate)

    suspend fun queueUpload(
        version: SaveVersion,
        emulatorId: String,
        localPath: String,
        channelName: String? = null
    ) = orchestrator.queueUpload(version, emulatorId, localPath, channelName)

    suspend fun markUploadPending(version: SaveVersion, emulatorId: String, channelName: String?) =
        orchestrator.markUploadPending(version, emulatorId, channelName)

    suspend fun scanAndQueueLocalChanges(secureSaves: Boolean): Int = orchestrator.scanAndQueueLocalChanges(secureSaves)

    suspend fun downloadPendingServerSaves(): Int = orchestrator.downloadPendingServerSaves()

    suspend fun repairStuckUploads(): Int = stuckUploadRepair.get().run()

    suspend fun forceSaveCheck(): SaveSyncOrchestrator.ForceSaveCheckResult = orchestrator.forceSaveCheck()

    suspend fun updateSyncEntity(
        version: SaveVersion,
        emulatorId: String,
        localPath: String?,
        localUpdatedAt: Instant?
    ) = entityManager.updateSyncEntity(version, emulatorId, localPath, localUpdatedAt)

    suspend fun createOrUpdateSyncEntity(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        localPath: String?,
        localUpdatedAt: Instant?,
        channelName: String? = null
    ): SaveSyncEntity = entityManager.createOrUpdateSyncEntity(version, rommId, emulatorId, localPath, localUpdatedAt, channelName)

    suspend fun markRestored(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        channelName: String?,
        localPath: String,
        rommSaveId: Long?,
        serverTimestamp: Instant?,
        contentHash: String? = null
    ) = entityManager.markRestored(version, rommId, emulatorId, channelName, localPath, rommSaveId, serverTimestamp, contentHash)

    /**
     * The server-free half of pre-launch: waits for save recovery, then holds the disk against the
     * active version exactly as [preLaunchSyncForGame] does, so running both is idempotent.
     */
    suspend fun checkDiskBeforeLaunch(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        secureSaves: Boolean
    ): SaveSyncOrchestrator.DiskCheck = withContext(Dispatchers.IO) {
        saveNameRepair.get().repair(version.gameId)
        val syncChannel = snapshotRouter.get().launchChannel(version, channelName)
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        saveRecoveryGate.awaitSettled()
        orchestrator.checkDiskAgainstActive(version, emulatorId, syncChannel, secureSaves, ownerUserId)
    }

    suspend fun preLaunchSyncForGame(
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        channelName: String?,
        secureSaves: Boolean
    ): PreLaunchSyncResult = withContext(Dispatchers.IO) {
        val (gameId, romFileId) = version
        saveNameRepair.get().repair(gameId)
        val syncChannel = snapshotRouter.get().launchChannel(version, channelName)
        val myDeviceId = apiClient.getDeviceId() ?: run {
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | No deviceId (pre-4.7 server or sync disabled) | decision=NoConnection")
            return@withContext PreLaunchSyncResult.NoConnection
        }
        val effectiveChannel = SaveSyncApiClient.syncKeyOf(syncChannel)

        val ownerUserId = syncPreferencesRepository.getRommUserId()
        saveRecoveryGate.awaitSettled()
        val disk = orchestrator.checkDiskAgainstActive(version, emulatorId, syncChannel, secureSaves, ownerUserId)
        Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId channel=$effectiveChannel | disk=${disk::class.simpleName}")
        if (disk is SaveSyncOrchestrator.DiskCheck.Unreadable) {
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | save folder unreadable; skipping sync decision | decision=LocalIsNewer")
            return@withContext PreLaunchSyncResult.LocalIsNewer
        }

        val existing = saveSyncDao.getByGameEmulatorAndChannel(
            gameId, romFileId,
            emulatorId,
            effectiveChannel,
            ownerUserId
        )
        val livePath = liveSavePath.currentLocalSavePath(existing)
        if (disk is SaveSyncOrchestrator.DiskCheck.Failed || disk is SaveSyncOrchestrator.DiskCheck.NoEmulatorUser) {
            val noEmulatorUser = disk is SaveSyncOrchestrator.DiskCheck.NoEmulatorUser
            if (existing == null || livePath == null) {
                Logger.warn(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | active save could not be restored and no local path is known | noEmulatorUser=$noEmulatorUser, decision=LocalIsNewer")
                return@withContext PreLaunchSyncResult.LocalIsNewer
            }
            Logger.warn(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | active save could not be restored; asking how to launch | noEmulatorUser=$noEmulatorUser, decision=LocalModified(restoreFailed)")
            return@withContext PreLaunchSyncResult.LocalModified(
                localSavePath = livePath,
                serverTimestamp = Instant.now(),
                channelName = effectiveChannel,
                serverSaveId = existing.rommSaveId,
                restoreFailed = true,
                noEmulatorUser = noEmulatorUser
            )
        }
        if (existing?.userSelectedRestorePoint == true) {
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId channel=$effectiveChannel | userSelectedRestorePoint=true | decision=LocalIsNewer")
            return@withContext PreLaunchSyncResult.LocalIsNewer
        }

        snapshotRouter.get().preLaunch(version, emulatorId, syncChannel)?.let { decision ->
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | snapshot sync | decision=${decision::class.simpleName}")
            return@withContext decision
        }
        if (!versionFiles.olderEndpointsCarry(version)) {
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | the server has nothing for $version | decision=NoServerSave")
            return@withContext PreLaunchSyncResult.NoServerSave
        }

        if (disk is SaveSyncOrchestrator.DiskCheck.OnAnotherCard) {
            Logger.info(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | the save here is on another memory card; asking which to keep | decision=LocalModified")
            return@withContext PreLaunchSyncResult.LocalModified(
                localSavePath = livePath.orEmpty(),
                serverTimestamp = existing?.serverUpdatedAt ?: Instant.now(),
                channelName = effectiveChannel,
                serverSaveId = existing?.rommSaveId
            )
        }

        apiClient.flushPendingDeviceSync(version)

        val negotiator = strategySelector.current() as? NegotiatorSaveSyncStrategy
        if (negotiator != null) {
            return@withContext negotiatePreLaunch(negotiator, version, rommId, emulatorId, effectiveChannel, secureSaves, existing, livePath)
        }

        val serverSaves = try {
            apiClient.checkSavesForGame(version, rommId)
                .filterNot { SaveSyncApiClient.isStateShapedSave(it) }
        } catch (e: Exception) {
            Logger.warn(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId | checkSavesForGame failed; decision=NoConnection", e)
            return@withContext PreLaunchSyncResult.NoConnection
        }

        val active = serverSaves
            .filter { save -> save.slot != null && SaveSyncApiClient.equalsNormalized(save.slot, effectiveChannel) }
            .maxByOrNull { SaveSyncApiClient.parseTimestamp(it.updatedAt) }
        val localDirty = SaveSlotClassifier.storedChannelsFor(effectiveChannel)
            .any { stored -> saveCacheDao.hasNeedingRemoteSync(gameId, romFileId, ownerUserId, stored) }

        if (active == null) {
            val decision = if (localDirty) PreLaunchSyncResult.LocalIsNewer else PreLaunchSyncResult.NoServerSave
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId channel=$effectiveChannel | no server save for slot | localDirty=$localDirty | decision=${decision::class.simpleName}")
            return@withContext decision
        }

        val ourSync = active.deviceSyncs?.firstOrNull { it.deviceId == myDeviceId }
        val serverHash = active.contentHash?.takeIf { apiClient.getCapabilities().trustsServerHash }
        val contentMatchesLastSync = serverHash != null &&
            existing?.lastUploadedHash != null &&
            serverHash == existing.lastUploadedHash
        val serverHasNewer = !contentMatchesLastSync && ourSync?.isCurrent != true

        val decision: PreLaunchSyncResult = when {
            !serverHasNewer -> PreLaunchSyncResult.LocalIsNewer
            !localDirty -> PreLaunchSyncResult.ServerIsNewer(
                serverTimestamp = SaveSyncApiClient.parseTimestamp(active.updatedAt),
                channelName = effectiveChannel,
                serverSaveId = active.id
            )
            else -> PreLaunchSyncResult.LocalModified(
                localSavePath = livePath ?: "",
                serverTimestamp = SaveSyncApiClient.parseTimestamp(active.updatedAt),
                channelName = effectiveChannel,
                serverSaveId = active.id
            )
        }

        Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId channel=$effectiveChannel | serverIsCurrent=${ourSync?.isCurrent == true} contentMatchesLastSync=$contentMatchesLastSync serverHasNewer=$serverHasNewer localDirty=$localDirty | decision=${decision::class.simpleName} serverSaveId=${active.id}")
        decision
    }

    private suspend fun negotiatePreLaunch(
        negotiator: NegotiatorSaveSyncStrategy,
        version: SaveVersion,
        rommId: Long,
        emulatorId: String,
        slot: String,
        secureSaves: Boolean,
        existing: SaveSyncEntity?,
        livePath: String?
    ): PreLaunchSyncResult {
        val gameId = version.gameId
        val inventory = negotiateInventory.build(secureSaves, gameId)
        val plan = negotiator.planForGame(inventory, rommId) ?: run {
            Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId slot=$slot | negotiate unavailable | decision=NoConnection")
            return PreLaunchSyncResult.NoConnection
        }
        val op = plan.operations.firstOrNull { SaveSyncApiClient.syncKeyOf(it.slot) == slot }
        val serverTimestamp = op?.serverUpdatedAt?.let { SaveSyncApiClient.parseTimestamp(it) } ?: Instant.now()
        val flaggedConflict = existing?.syncStatus == SaveSyncEntity.STATUS_CONFLICT
        val decision = when (op?.action) {
            ReconcileAction.DOWNLOAD -> if (flaggedConflict) {
                PreLaunchSyncResult.LocalModified(
                    localSavePath = livePath.orEmpty(),
                    serverTimestamp = serverTimestamp,
                    channelName = slot,
                    serverSaveId = op.saveId
                )
            } else {
                PreLaunchSyncResult.ServerIsNewer(serverTimestamp, slot, op.saveId)
            }
            ReconcileAction.CONFLICT -> PreLaunchSyncResult.LocalModified(
                localSavePath = livePath.orEmpty(),
                serverTimestamp = serverTimestamp,
                channelName = slot,
                serverSaveId = op.saveId
            )
            ReconcileAction.UPLOAD -> {
                livePath?.let { orchestrator.queueUpload(version, emulatorId, it, slot) }
                PreLaunchSyncResult.LocalIsNewer
            }
            ReconcileAction.NO_OP, null -> PreLaunchSyncResult.LocalIsNewer
        }
        Logger.debug(PRE_LAUNCH_TAG, "[SaveSync] PRE_LAUNCH gameId=$gameId slot=$slot | negotiate session=${plan.sessionId} action=${op?.action} reason=${op?.reason} saveId=${op?.saveId} | decision=${decision::class.simpleName}")
        return decision
    }

    suspend fun markUserSelectedRestorePoint(version: SaveVersion, emulatorId: String, channelName: String?) =
        entityManager.markUserSelectedRestorePoint(version, emulatorId, channelName)

    suspend fun clearUserSelectedRestorePointForGame(version: SaveVersion) =
        entityManager.clearUserSelectedRestorePointForGame(version)

    suspend fun checkForConflict(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?
    ): ConflictInfo? = conflictResolver.checkForConflict(version, emulatorId, channelName)


    suspend fun analyzeChannel(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?
    ): SyncAnalysis = conflictResolver.analyzeChannel(version, emulatorId, channelName)

    /**
     * Brings one channel in step at the player's request. A version that is not the main file goes
     * through its snapshot channel, or is left alone on a server without snapshots.
     */
    suspend fun forceSyncChannel(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?
    ): ForceSyncResult = withContext(Dispatchers.IO) {
        if (!versionFiles.olderEndpointsCarry(version)) {
            return@withContext uploadAndMap(version, emulatorId, channelName, forceOverwrite = false)
        }
        val router = snapshotRouter.get()
        if (router.handles(version)) return@withContext syncSnapshotChannel(router, version, emulatorId, channelName)
        when (val analysis = conflictResolver.analyzeChannel(version, emulatorId, channelName)) {
            SyncAnalysis.NoConnection -> ForceSyncResult.Error("Not connected to RomM")
            SyncAnalysis.NoLocalSave,
            SyncAnalysis.NoServerSave -> ForceSyncResult.Error("Nothing to sync")
            SyncAnalysis.InSync -> ForceSyncResult.AlreadyInSync
            is SyncAnalysis.LocalNewer -> uploadAndMap(version, emulatorId, channelName, forceOverwrite = true)
            is SyncAnalysis.ServerNewer -> downloadAndMap(version, emulatorId, analysis.channelName, analysis.serverSaveId)
            is SyncAnalysis.Conflict -> resolveConflictAndApply(version, analysis.info, emulatorId)
        }
    }

    private suspend fun syncSnapshotChannel(
        router: SnapshotSyncRouter,
        version: SaveVersion,
        emulatorId: String,
        channelName: String?
    ): ForceSyncResult = when (val result = router.syncNow(version, emulatorId, channelName)) {
        SnapshotSyncResult.UpToDate -> ForceSyncResult.AlreadyInSync
        SnapshotSyncResult.Empty -> ForceSyncResult.Error("Nothing to sync")
        is SnapshotSyncResult.Pushed, is SnapshotSyncResult.Branched -> ForceSyncResult.Uploaded(null)
        is SnapshotSyncResult.Applied -> ForceSyncResult.Downloaded(channelName)
        is SnapshotSyncResult.Conflict -> resolveConflictAndApply(version, conflictInfoOf(version, channelName, result), emulatorId)
        is SnapshotSyncResult.HardcoreDowngrade -> ForceSyncResult.Error("Hardcore save requires resolution")
        is SnapshotSyncResult.Failed -> ForceSyncResult.Error(result.reason)
        SnapshotSyncResult.NoConnection ->
            ForceSyncResult.Error("the server could not be reached", SaveSyncFailure.SERVER_UNREACHABLE)
        SnapshotSyncResult.NotMatched, SnapshotSyncResult.NotEligible ->
            ForceSyncResult.Error("RomM has no file that matches this one", SaveSyncFailure.NO_MATCHING_FILE)
    }

    private suspend fun conflictInfoOf(
        version: SaveVersion,
        channelName: String?,
        conflict: SnapshotSyncResult.Conflict
    ) = ConflictInfo(
        version = version,
        gameName = versionFiles.resolve(version)?.game?.title.orEmpty(),
        channelName = channelName,
        localTimestamp = Instant.now(),
        serverTimestamp = conflict.current?.createdAt?.let(SaveSyncApiClient::parseTimestamp) ?: Instant.now(),
        isHashConflict = true,
        serverDeviceName = conflict.current?.device?.takeIf { it.isOwn }?.name
    )

    private suspend fun uploadAndMap(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        forceOverwrite: Boolean
    ): ForceSyncResult = when (val result = apiClient.uploadSave(version, emulatorId, channelName, forceOverwrite)) {
        is SaveSyncResult.Success -> ForceSyncResult.Uploaded(result.rommSaveId)
        is SaveSyncResult.Conflict -> ForceSyncResult.Error("Server changed during sync - try again")
        is SaveSyncResult.Error -> ForceSyncResult.Error(result.message, result.reason)
        is SaveSyncResult.NeedsHardcoreResolution -> ForceSyncResult.Error("Hardcore save requires resolution")
        SaveSyncResult.NoSaveFound -> ForceSyncResult.Error("No local save to upload")
        SaveSyncResult.NotConfigured -> ForceSyncResult.Error("Save sync not configured")
        SaveSyncResult.KeptOnDevice -> ForceSyncResult.SkippedByUser
    }

    private suspend fun downloadAndMap(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        knownServerSaveId: Long? = null
    ): ForceSyncResult = when (val result = apiClient.downloadSave(version, emulatorId, channelName, knownServerSaveId = knownServerSaveId)) {
        is SaveSyncResult.Success -> ForceSyncResult.Downloaded(channelName)
        is SaveSyncResult.NeedsHardcoreResolution -> ForceSyncResult.Error("Hardcore save requires resolution")
        is SaveSyncResult.Error -> ForceSyncResult.Error(result.message, result.reason)
        is SaveSyncResult.Conflict -> ForceSyncResult.Error("Conflict during download")
        SaveSyncResult.NoSaveFound -> ForceSyncResult.Error("Nothing to download")
        SaveSyncResult.NotConfigured -> ForceSyncResult.Error("Save sync not configured")
        SaveSyncResult.KeptOnDevice -> ForceSyncResult.SkippedByUser
    }

    private suspend fun resolveConflictAndApply(
        version: SaveVersion,
        info: ConflictInfo,
        emulatorId: String
    ): ForceSyncResult {
        syncQueueManager.addConflict(info)
        return when (syncQueueManager.awaitResolution(info.gameId)) {
            ConflictResolution.KEEP_LOCAL -> uploadAndMap(version, emulatorId, info.channelName, forceOverwrite = true)
            ConflictResolution.KEEP_SERVER -> downloadAndMap(version, emulatorId, info.channelName, info.serverSaveId)
            ConflictResolution.SKIP -> ForceSyncResult.SkippedByUser
        }
    }

    suspend fun resolveHardcoreConflict(
        version: SaveVersion,
        resolution: SaveSyncResult.NeedsHardcoreResolution,
        choice: HardcoreResolutionChoice
    ): SaveSyncResult = conflictResolver.resolveHardcoreConflict(version, resolution, choice)

    suspend fun syncSavesForNewDownload(version: SaveVersion, rommId: Long, emulatorId: String) =
        orchestrator.syncSavesForNewDownload(version, rommId, emulatorId)

    suspend fun clearSaveAtPath(targetPath: String, version: SaveVersion?, emulatorId: String?): Boolean =
        apiClient.clearSaveAtPath(targetPath, version, emulatorId)

    suspend fun clearSavesForTitle(
        targetPath: String,
        platformSlug: String,
        titleId: String?,
        version: SaveVersion?,
        emulatorId: String?
    ): Boolean = apiClient.clearSavesForTitle(targetPath, platformSlug, titleId, version, emulatorId)

    suspend fun clearSavesBeforeRestore(
        targetPath: String,
        platformSlug: String,
        titleId: String?,
        archiveRoots: Set<String>?,
        version: SaveVersion?,
        emulatorId: String?
    ): Boolean = apiClient.clearSavesBeforeRestore(targetPath, platformSlug, titleId, archiveRoots, version, emulatorId)

    suspend fun flushPendingDeviceSync(version: SaveVersion) =
        apiClient.flushPendingDeviceSync(version)

    suspend fun confirmOrQueueDeviceSync(version: SaveVersion, saveId: Long) =
        apiClient.confirmOrQueueDeviceSync(version, saveId)
}

