package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.remote.romm.AccountApi
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.ForceSyncResult
import com.nendo.argosy.data.repository.HardcoreResolutionChoice
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveDownloader
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncConflictResolver
import com.nendo.argosy.data.repository.SaveSyncEntityManager
import com.nendo.argosy.data.repository.SaveSyncOrchestrator
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.repository.SaveUploader
import com.nendo.argosy.data.repository.ServerSaveGate
import com.nendo.argosy.data.repository.ServerSaveHold
import com.nendo.argosy.data.repository.SyncAnalysis
import com.nendo.argosy.data.sync.ConflictInfo
import com.nendo.argosy.data.sync.SaveOwnershipTracker
import com.nendo.argosy.data.sync.SaveVersionKeys.Companion.mainOf
import com.nendo.argosy.data.sync.VersionFile
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.Instant

suspend fun ActiveSaveRepository.getActiveRow(gameId: Long): SaveCacheEntity? = getActiveRow(mainOf(gameId))

suspend fun ActiveSaveRepository.getActiveChannel(gameId: Long): String? = getActiveChannel(mainOf(gameId))

suspend fun ActiveSaveRepository.getActiveTimestamp(gameId: Long): Long? = getActiveTimestamp(mainOf(gameId))

suspend fun ActiveSaveRepository.isActiveSaveApplied(gameId: Long): Boolean = isActiveSaveApplied(mainOf(gameId))

suspend fun ActiveSaveRepository.getPendingDeviceSyncSaveId(gameId: Long): Long? = getPendingDeviceSyncSaveId(mainOf(gameId))

suspend fun ActiveSaveRepository.setPendingDeviceSyncSaveId(gameId: Long, saveId: Long?) =
    setPendingDeviceSyncSaveId(mainOf(gameId), saveId)

fun ActiveSaveRepository.observeActiveRow(gameId: Long): Flow<SaveCacheEntity?> = observeActiveRow(mainOf(gameId))

suspend fun ActiveSaveRepository.activateCache(gameId: Long, cacheId: Long): Boolean = activateCache(mainOf(gameId), cacheId)

suspend fun ActiveSaveRepository.activateChannel(gameId: Long, channelName: String?): Boolean =
    activateChannel(mainOf(gameId), channelName)

suspend fun ActiveSaveRepository.createChannel(gameId: Long, channelName: String) = createChannel(mainOf(gameId), channelName)

suspend fun ActiveSaveRepository.registerChannel(gameId: Long, channelName: String) = registerChannel(mainOf(gameId), channelName)

suspend fun ActiveSaveRepository.registeredChannels(gameId: Long): List<String> = registeredChannels(mainOf(gameId))

suspend fun ActiveSaveRepository.forgetChannel(gameId: Long, channelName: String) = forgetChannel(mainOf(gameId), channelName)

suspend fun ActiveSaveRepository.clearActive(gameId: Long) = clearActive(mainOf(gameId))

suspend fun ActiveSaveRepository.setActiveSaveApplied(gameId: Long, applied: Boolean) =
    setActiveSaveApplied(mainOf(gameId), applied)

suspend fun SaveCacheManager.cacheCurrentSave(
    gameId: Long,
    emulatorId: String,
    savePath: String,
    channelName: String? = null,
    isLocked: Boolean = false,
    cheatsUsed: Boolean = false,
    isHardcore: Boolean = false,
    slotName: String? = null,
    skipDuplicateCheck: Boolean = false,
    needsRemoteSync: Boolean = false,
    precomputedContentHash: String? = null,
    coreName: String? = null,
    claimNewSaves: Boolean = false
): SaveCacheManager.CacheResult = cacheCurrentSave(
    mainOf(gameId), emulatorId, savePath, channelName, isLocked, cheatsUsed, isHardcore, slotName,
    skipDuplicateCheck, needsRemoteSync, precomputedContentHash, coreName, claimNewSaves
)

suspend fun SaveCacheManager.cacheServerDownload(
    gameId: Long,
    emulatorId: String,
    downloadedFile: File,
    savedName: String,
    channelName: String?,
    activate: Boolean,
    serverTimestamp: Instant? = null,
    isLocked: Boolean = false,
    needsRemoteSync: Boolean = false,
    rommSaveId: Long? = null
): SaveCacheManager.CacheResult = cacheServerDownload(
    mainOf(gameId), emulatorId, downloadedFile, savedName, channelName, activate, serverTimestamp, isLocked,
    needsRemoteSync, rommSaveId
)

suspend fun SaveCacheManager.cacheArchive(gameId: Long, emulatorId: String, archive: File, fileName: String): SaveCacheManager.CacheResult =
    cacheArchive(mainOf(gameId), emulatorId, archive, fileName)

suspend fun SaveCacheManager.unitMemberPaths(gameId: Long, emulatorId: String, savePath: String): List<String> =
    unitMemberPaths(mainOf(gameId), emulatorId, savePath)

suspend fun SaveCacheManager.protectBeforeOverwrite(gameId: Long, emulatorId: String, savePath: String): Boolean =
    protectBeforeOverwrite(mainOf(gameId), emulatorId, savePath)

suspend fun SaveCacheManager.cacheAsRollback(gameId: Long, emulatorId: String, savePath: String): SaveCacheManager.CacheResult =
    cacheAsRollback(mainOf(gameId), emulatorId, savePath)

suspend fun SaveCacheManager.findCachedByHash(gameId: Long, contentHash: String): SaveCacheEntity? =
    findCachedByHash(mainOf(gameId), contentHash)

suspend fun SaveCacheManager.renameChannel(gameId: Long, oldName: String, newName: String) =
    renameChannel(mainOf(gameId), oldName, newName)

suspend fun SaveCacheManager.getSavesInChannel(gameId: Long, channelName: String): List<SaveCacheEntity> =
    getSavesInChannel(mainOf(gameId), channelName)

suspend fun SaveCacheManager.channelExists(gameId: Long, channelName: String): Boolean = channelExists(mainOf(gameId), channelName)

suspend fun SaveCacheManager.channelsHoldingHash(gameId: Long, contentHash: String): Set<String> =
    channelsHoldingHash(mainOf(gameId), contentHash)

fun SaveCacheManager.getCachesForGame(gameId: Long): Flow<List<SaveCacheEntity>> = getCachesForGame(mainOf(gameId))

suspend fun SaveCacheManager.getCachesForGameOnce(gameId: Long, ownerUserId: Long?): List<SaveCacheEntity> =
    getCachesForGameOnce(mainOf(gameId), ownerUserId)

suspend fun SaveCacheManager.pruneOldCaches(gameId: Long, ownerUserId: Long?) = pruneOldCaches(mainOf(gameId), ownerUserId)

suspend fun SaveCacheManager.getLatestHardcoreSave(gameId: Long): SaveCacheEntity? = getLatestHardcoreSave(mainOf(gameId))

suspend fun SaveCacheManager.hasHardcoreSave(gameId: Long): Boolean = hasHardcoreSave(mainOf(gameId))

suspend fun SaveCacheManager.getMostRecentSave(gameId: Long): SaveCacheEntity? = getMostRecentSave(mainOf(gameId))

suspend fun SaveCacheManager.getMostRecentInChannel(gameId: Long, channelName: String): SaveCacheEntity? =
    getMostRecentInChannel(mainOf(gameId), channelName)

suspend fun SaveCacheManager.getByGameAndHash(gameId: Long, hash: String): SaveCacheEntity? = getByGameAndHash(mainOf(gameId), hash)

suspend fun SaveCacheManager.isUnchangedServerPlacement(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    savePath: String
): Boolean = isUnchangedServerPlacement(mainOf(gameId), emulatorId, channelName, savePath)

suspend fun SaveCacheManager.calculateLocalSaveIdentity(savePath: String, gameId: Long, emulatorId: String): String? =
    calculateLocalSaveIdentity(savePath, mainOf(gameId), emulatorId)

suspend fun SaveCacheManager.calculateLocalSaveHash(savePath: String, gameId: Long, emulatorId: String? = null): String? =
    calculateLocalSaveHash(savePath, mainOf(gameId), emulatorId)

suspend fun SaveCacheManager.probeLocalSave(
    savePath: String,
    gameId: Long,
    emulatorId: String? = null
): SaveCacheManager.LocalSaveProbe = probeLocalSave(savePath, mainOf(gameId), emulatorId)

suspend fun SaveSyncEntityManager.clearDirtyFlags(gameId: Long) = clearDirtyFlags(mainOf(gameId))

suspend fun SaveSyncEntityManager.markRestored(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    channelName: String?,
    localPath: String,
    rommSaveId: Long?,
    serverTimestamp: Instant?,
    contentHash: String? = null
) = markRestored(mainOf(gameId), rommId, emulatorId, channelName, localPath, rommSaveId, serverTimestamp, contentHash)

suspend fun SaveSyncEntityManager.markUserSelectedRestorePoint(gameId: Long, emulatorId: String, channelName: String?) =
    markUserSelectedRestorePoint(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncEntityManager.clearUserSelectedRestorePointForGame(gameId: Long) =
    clearUserSelectedRestorePointForGame(mainOf(gameId))

suspend fun SaveSyncEntityManager.createOrUpdateSyncEntity(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    localPath: String?,
    localUpdatedAt: Instant?,
    channelName: String? = null
): SaveSyncEntity = createOrUpdateSyncEntity(mainOf(gameId), rommId, emulatorId, localPath, localUpdatedAt, channelName)

suspend fun ServerSaveGate.holdFor(gameId: Long, romPath: String?, channelName: String?, serverTime: Instant?): ServerSaveHold? =
    holdFor(mainOf(gameId), romPath, channelName, serverTime)

suspend fun SaveOwnershipTracker.record(
    savePath: String,
    emulatorId: String,
    contentHash: String?,
    gameId: Long,
    channelName: String? = null,
    deviceScoped: Boolean = false
) = record(savePath, emulatorId, contentHash, mainOf(gameId), channelName, deviceScoped)

suspend fun SaveOwnershipTracker.otherGameAt(savePath: String, emulatorId: String, gameId: Long): Long? =
    otherGameAt(savePath, emulatorId, mainOf(gameId))

suspend fun SaveSyncApiClient.checkSavesForGame(gameId: Long, rommId: Long): List<RomMSave> = checkSavesForGame(mainOf(gameId), rommId)

suspend fun SaveSyncApiClient.checkSavesForGame(gameId: Long, rommId: Long, account: AccountApi): List<RomMSave> =
    checkSavesForGame(mainOf(gameId), rommId, account)

suspend fun SaveSyncApiClient.uploadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    forceOverwrite: Boolean = false,
    isHardcore: Boolean = false,
    uploadedCacheId: Long? = null
): SaveSyncResult = uploadSave(mainOf(gameId), emulatorId, channelName, forceOverwrite, isHardcore, uploadedCacheId)

suspend fun SaveSyncApiClient.uploadCacheEntry(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    channelName: String,
    cacheFile: File,
    contentHash: String?,
    overwrite: Boolean = false,
    uploadedCacheId: Long? = null,
    ownerApi: AccountApi? = null,
    approveHardcoreDowngrade: Boolean = false
): SaveSyncResult = uploadCacheEntry(
    mainOf(gameId), rommId, emulatorId, channelName, cacheFile, contentHash, overwrite, uploadedCacheId, ownerApi,
    approveHardcoreDowngrade
)

suspend fun SaveSyncApiClient.downloadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    skipBackup: Boolean = false,
    knownServerSaveId: Long? = null,
    placeOutsideChannel: Boolean = false
): SaveSyncResult = downloadSave(mainOf(gameId), emulatorId, channelName, skipBackup, knownServerSaveId, placeOutsideChannel)

suspend fun SaveSyncApiClient.downloadToCache(serverSaveId: Long, gameId: Long, channelName: String?): Long? =
    downloadToCache(serverSaveId, mainOf(gameId), channelName)

suspend fun SaveSyncApiClient.flushPendingDeviceSync(gameId: Long) = flushPendingDeviceSync(mainOf(gameId))

suspend fun SaveSyncApiClient.clearSaveAtPath(targetPath: String, gameId: Long, emulatorId: String?): Boolean =
    clearSaveAtPath(targetPath, mainOf(gameId), emulatorId)

suspend fun SaveSyncApiClient.clearSavesForTitle(
    targetPath: String,
    platformSlug: String,
    titleId: String?,
    gameId: Long,
    emulatorId: String?
): Boolean = clearSavesForTitle(targetPath, platformSlug, titleId, mainOf(gameId), emulatorId)

suspend fun SaveSyncApiClient.clearSavesBeforeRestore(
    targetPath: String,
    platformSlug: String,
    titleId: String?,
    archiveRoots: Set<String>?,
    gameId: Long,
    emulatorId: String?
): Boolean = clearSavesBeforeRestore(targetPath, platformSlug, titleId, archiveRoots, mainOf(gameId), emulatorId)

suspend fun SaveSyncConflictResolver.checkForConflict(gameId: Long, emulatorId: String, channelName: String?): ConflictInfo? =
    checkForConflict(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncConflictResolver.analyzeChannel(gameId: Long, emulatorId: String, channelName: String?): SyncAnalysis =
    analyzeChannel(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncConflictResolver.resolveHardcoreConflict(
    resolution: SaveSyncResult.NeedsHardcoreResolution,
    choice: HardcoreResolutionChoice
): SaveSyncResult = resolveHardcoreConflict(mainOf(resolution.gameId), resolution, choice)

suspend fun SaveUploader.uploadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    forceOverwrite: Boolean = false,
    isHardcore: Boolean = false,
    uploadedCacheId: Long? = null
): SaveSyncResult = uploadSave(mainOf(gameId), emulatorId, channelName, forceOverwrite, isHardcore, uploadedCacheId)

suspend fun SaveUploader.uploadCacheEntry(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    channelName: String,
    cacheFile: File,
    contentHash: String?,
    overwrite: Boolean = false,
    uploadedCacheId: Long? = null,
    ownerApi: AccountApi? = null
): SaveSyncResult = uploadCacheEntry(
    mainOf(gameId), rommId, emulatorId, channelName, cacheFile, contentHash, overwrite, uploadedCacheId, ownerApi
)

suspend fun SaveDownloader.downloadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    skipBackup: Boolean = false,
    knownServerSaveId: Long? = null,
    fromSnapshot: Boolean = false
): SaveSyncResult = downloadSave(mainOf(gameId), emulatorId, channelName, skipBackup, knownServerSaveId, fromSnapshot)

suspend fun SaveDownloader.downloadSaveAsChannel(
    gameId: Long,
    serverSaveId: Long,
    channelName: String,
    emulatorId: String?,
    skipDeviceId: Boolean = false
): Boolean = downloadSaveAsChannel(mainOf(gameId), serverSaveId, channelName, emulatorId, skipDeviceId)

suspend fun SaveDownloader.downloadAndCacheSave(serverSaveId: Long, gameId: Long, channelName: String?, activate: Boolean): Boolean =
    downloadAndCacheSave(serverSaveId, mainOf(gameId), channelName, activate)

suspend fun SaveDownloader.downloadToCache(serverSaveId: Long, gameId: Long, channelName: String?, activate: Boolean): Long? =
    downloadToCache(serverSaveId, mainOf(gameId), channelName, activate)

suspend fun SaveDownloader.confirmOrQueueDeviceSync(gameId: Long, saveId: Long) = confirmOrQueueDeviceSync(mainOf(gameId), saveId)

suspend fun SaveDownloader.flushPendingDeviceSync(gameId: Long) = flushPendingDeviceSync(mainOf(gameId))

suspend fun SaveSyncOrchestrator.queueUpload(gameId: Long, emulatorId: String, localPath: String, channelName: String? = null) =
    queueUpload(mainOf(gameId), emulatorId, localPath, channelName)

suspend fun SaveSyncOrchestrator.markUploadPending(gameId: Long, emulatorId: String, channelName: String?) =
    markUploadPending(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncOrchestrator.refreshCacheFromSystem(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    ownerUserId: Long?
): SaveSyncOrchestrator.RefreshOutcome = refreshCacheFromSystem(mainOf(gameId), emulatorId, channelName, ownerUserId)

suspend fun SaveSyncOrchestrator.refreshCacheFromSystem(
    game: GameEntity,
    emulatorId: String,
    channelName: String?,
    ownerUserId: Long?,
    processedWholePaths: MutableSet<String>? = null
): SaveSyncOrchestrator.RefreshOutcome =
    refreshCacheFromSystem(VersionFile.ofMain(game), emulatorId, channelName, ownerUserId, processedWholePaths)

suspend fun SaveSyncOrchestrator.checkDiskAgainstActive(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    secureSaves: Boolean,
    ownerUserId: Long?
): SaveSyncOrchestrator.DiskCheck = checkDiskAgainstActive(mainOf(gameId), emulatorId, channelName, secureSaves, ownerUserId)

suspend fun SaveSyncOrchestrator.checkDiskAgainstActive(
    game: GameEntity,
    emulatorId: String,
    channelName: String?,
    secureSaves: Boolean,
    ownerUserId: Long?
): SaveSyncOrchestrator.DiskCheck =
    checkDiskAgainstActive(VersionFile.ofMain(game), emulatorId, channelName, secureSaves, ownerUserId)

suspend fun SaveSyncOrchestrator.reconcileDisk(
    game: GameEntity,
    emulatorId: String,
    channelName: String?,
    active: SaveCacheEntity?,
    secureSaves: Boolean,
    ownerUserId: Long?,
    expectedExtension: String?
): SaveSyncOrchestrator.DiskCheck =
    reconcileDisk(VersionFile.ofMain(game), emulatorId, channelName, active, secureSaves, ownerUserId, expectedExtension)

suspend fun SaveSyncOrchestrator.syncSavesForNewDownload(gameId: Long, rommId: Long, emulatorId: String) =
    syncSavesForNewDownload(mainOf(gameId), rommId, emulatorId)

suspend fun SaveSyncRepository.clearDirtyFlags(gameId: Long) = clearDirtyFlags(mainOf(gameId))

suspend fun SaveSyncRepository.getSyncStatus(gameId: Long, emulatorId: String): SaveSyncEntity? =
    getSyncStatus(mainOf(gameId), emulatorId)

suspend fun SaveSyncRepository.getSaveRowsForGame(gameId: Long): List<SaveSyncEntity> = getSaveRowsForGame(mainOf(gameId))

suspend fun SaveSyncRepository.observeSaveRowsForGame(gameId: Long): Flow<List<SaveSyncEntity>> = observeSaveRowsForGame(mainOf(gameId))

suspend fun SaveSyncRepository.checkSavesForGame(gameId: Long, rommId: Long): List<RomMSave> = checkSavesForGame(mainOf(gameId), rommId)

suspend fun SaveSyncRepository.uploadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    forceOverwrite: Boolean = false,
    isHardcore: Boolean = false,
    uploadedCacheId: Long? = null
): SaveSyncResult = uploadSave(mainOf(gameId), emulatorId, channelName, forceOverwrite, isHardcore, uploadedCacheId)

suspend fun SaveSyncRepository.uploadStates(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean
): SaveSyncResult? = uploadStates(mainOf(gameId), emulatorId, channelName, isHardcore)

suspend fun SaveSyncRepository.approveHardcoreDowngrade(gameId: Long, emulatorId: String, channelName: String?): SaveSyncResult =
    approveHardcoreDowngrade(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncRepository.uploadCacheEntry(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    channelName: String,
    cacheFile: File,
    contentHash: String?,
    overwrite: Boolean = false,
    uploadedCacheId: Long? = null,
    ownerApi: AccountApi? = null,
    approveHardcoreDowngrade: Boolean = false
): SaveSyncResult = uploadCacheEntry(
    mainOf(gameId), rommId, emulatorId, channelName, cacheFile, contentHash, overwrite, uploadedCacheId, ownerApi,
    approveHardcoreDowngrade
)

suspend fun SaveSyncRepository.downloadSave(
    gameId: Long,
    emulatorId: String,
    channelName: String? = null,
    skipBackup: Boolean = false,
    knownServerSaveId: Long? = null,
    placeOutsideChannel: Boolean = false
): SaveSyncResult = downloadSave(mainOf(gameId), emulatorId, channelName, skipBackup, knownServerSaveId, placeOutsideChannel)

suspend fun SaveSyncRepository.downloadToCache(serverSaveId: Long, gameId: Long, channelName: String?): Long? =
    downloadToCache(serverSaveId, mainOf(gameId), channelName)

suspend fun SaveSyncRepository.createOrUpdateSyncEntity(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    localPath: String?,
    localUpdatedAt: Instant?,
    channelName: String? = null
): SaveSyncEntity = createOrUpdateSyncEntity(mainOf(gameId), rommId, emulatorId, localPath, localUpdatedAt, channelName)

suspend fun SaveSyncRepository.downloadSaveAsChannel(
    gameId: Long,
    serverSaveId: Long,
    channelName: String,
    emulatorId: String?,
    skipDeviceId: Boolean = false
): Boolean = downloadSaveAsChannel(mainOf(gameId), serverSaveId, channelName, emulatorId, skipDeviceId)

suspend fun SaveSyncRepository.downloadAndCacheSave(
    serverSaveId: Long,
    gameId: Long,
    channelName: String?,
    activate: Boolean
): Boolean = downloadAndCacheSave(serverSaveId, mainOf(gameId), channelName, activate)

suspend fun SaveSyncRepository.queueUpload(gameId: Long, emulatorId: String, localPath: String, channelName: String? = null) =
    queueUpload(mainOf(gameId), emulatorId, localPath, channelName)

suspend fun SaveSyncRepository.markUploadPending(gameId: Long, emulatorId: String, channelName: String?) =
    markUploadPending(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncRepository.checkDiskBeforeLaunch(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    secureSaves: Boolean
): SaveSyncOrchestrator.DiskCheck = checkDiskBeforeLaunch(mainOf(gameId), emulatorId, channelName, secureSaves)

suspend fun SaveSyncRepository.preLaunchSyncForGame(
    gameId: Long,
    rommId: Long,
    emulatorId: String,
    channelName: String?,
    secureSaves: Boolean
): PreLaunchSyncResult = preLaunchSyncForGame(mainOf(gameId), rommId, emulatorId, channelName, secureSaves)

suspend fun SaveSyncRepository.markUserSelectedRestorePoint(gameId: Long, emulatorId: String, channelName: String?) =
    markUserSelectedRestorePoint(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncRepository.clearUserSelectedRestorePointForGame(gameId: Long) =
    clearUserSelectedRestorePointForGame(mainOf(gameId))

suspend fun SaveSyncRepository.checkForConflict(gameId: Long, emulatorId: String, channelName: String?): ConflictInfo? =
    checkForConflict(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncRepository.forceSyncChannel(gameId: Long, emulatorId: String, channelName: String?): ForceSyncResult =
    forceSyncChannel(mainOf(gameId), emulatorId, channelName)

suspend fun SaveSyncRepository.resolveHardcoreConflict(
    resolution: SaveSyncResult.NeedsHardcoreResolution,
    choice: HardcoreResolutionChoice
): SaveSyncResult = resolveHardcoreConflict(mainOf(resolution.gameId), resolution, choice)

suspend fun SaveSyncRepository.clearSaveAtPath(targetPath: String, gameId: Long, emulatorId: String?): Boolean =
    clearSaveAtPath(targetPath, mainOf(gameId), emulatorId)

suspend fun SaveSyncRepository.clearSavesBeforeRestore(
    targetPath: String,
    platformSlug: String,
    titleId: String?,
    archiveRoots: Set<String>?,
    gameId: Long,
    emulatorId: String?
): Boolean = clearSavesBeforeRestore(targetPath, platformSlug, titleId, archiveRoots, mainOf(gameId), emulatorId)

suspend fun SaveSyncRepository.flushPendingDeviceSync(gameId: Long) = flushPendingDeviceSync(mainOf(gameId))
