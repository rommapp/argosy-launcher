package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveVersionKeys.Companion.mainOf
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.snapshot.HeldSnapshot
import com.nendo.argosy.data.sync.snapshot.LocalSaveCopies
import com.nendo.argosy.data.sync.snapshot.LocalSaveCopy
import com.nendo.argosy.data.sync.snapshot.ServerSaveKeys
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncEngine
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncResult
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.data.sync.snapshot.SnapshotTarget
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.domain.model.UnifiedStateEntry
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.game.LaunchSaveAnswer
import com.nendo.argosy.domain.usecase.game.LaunchWithSyncUseCase
import com.nendo.argosy.domain.usecase.game.ResolveLaunchSaveConflictUseCase
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.domain.usecase.save.RestoreCachedSaveUseCase
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import com.nendo.argosy.domain.usecase.savechannel.ActivateSaveChannelUseCase
import com.nendo.argosy.domain.usecase.savechannel.CopySaveChannelUseCase
import com.nendo.argosy.domain.usecase.savechannel.CreateSaveChannelUseCase
import com.nendo.argosy.domain.usecase.savechannel.DeleteSaveChannelUseCase
import com.nendo.argosy.domain.usecase.savechannel.RenameSaveChannelUseCase
import com.nendo.argosy.domain.usecase.savechannel.ResolveSnapshotConflictUseCase
import com.nendo.argosy.domain.usecase.savechannel.RestoreSaveChannelPointUseCase
import com.nendo.argosy.domain.usecase.savechannel.UseLocalSaveCopyUseCase
import com.nendo.argosy.domain.usecase.savechannel.UseSnapshotChannelOnDeviceUseCase
import com.nendo.argosy.domain.usecase.state.GetUnifiedStatesUseCase
import com.nendo.argosy.domain.usecase.state.LaunchStates
import com.nendo.argosy.domain.usecase.state.LaunchStatesUseCase
import com.nendo.argosy.domain.usecase.state.PreLaunchStateSyncUseCase
import com.nendo.argosy.domain.usecase.state.StateSyncResult
import com.nendo.argosy.domain.usecase.state.SyncStatesOnSessionEndUseCase
import kotlinx.coroutines.flow.Flow
import java.io.File

suspend fun SnapshotSyncEngine.isEligible(gameId: Long): Boolean = isEligible(mainOf(gameId))

suspend fun SnapshotSyncEngine.sync(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean = false,
    pushesStates: Boolean = true,
    placesServerSave: Boolean = true
): SnapshotSyncResult = sync(mainOf(gameId), emulatorId, channelName, isHardcore, pushesStates, placesServerSave)

suspend fun SnapshotSyncEngine.syncStates(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean = false
): SnapshotSyncResult = syncStates(mainOf(gameId), emulatorId, channelName, isHardcore)

suspend fun SnapshotSyncEngine.keepLocal(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean = false,
    approveHardcoreDowngrade: Boolean = false
): SnapshotSyncResult = keepLocal(mainOf(gameId), emulatorId, channelName, isHardcore, approveHardcoreDowngrade)

suspend fun SnapshotSyncEngine.branch(
    gameId: Long,
    emulatorId: String,
    sourceChannel: String?,
    isHardcore: Boolean = false
): SnapshotSyncResult = branch(mainOf(gameId), emulatorId, sourceChannel, isHardcore)

suspend fun SnapshotSyncEngine.revert(gameId: Long, emulatorId: String, channelName: String?): SnapshotSyncResult =
    revert(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncEngine.pushCached(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    cacheFile: File,
    onTopOfCurrent: Boolean,
    cacheId: Long?,
    isHardcore: Boolean = false,
    approveHardcoreDowngrade: Boolean = false
): SnapshotSyncResult =
    pushCached(mainOf(gameId), emulatorId, channelName, cacheFile, onTopOfCurrent, cacheId, isHardcore, approveHardcoreDowngrade)

suspend fun SnapshotSyncEngine.keepServer(gameId: Long, emulatorId: String, channelName: String?): SnapshotSyncResult =
    keepServer(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncEngine.restoreLocally(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    snapshotId: Long
): SnapshotSyncResult = switchTo(mainOf(gameId), emulatorId, SnapshotTarget(channelName, null, snapshotId)) { true }

suspend fun SnapshotSyncEngine.collectHeld(
    game: GameEntity,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean
): HeldSnapshot? = collectHeld(VersionFile.ofMain(game), emulatorId, channelName, isHardcore)

suspend fun LocalSaveCopies.missingFrom(server: ServerSaveKeys, gameId: Long): List<LocalSaveCopy> =
    missingFrom(server, mainOf(gameId))

suspend fun SnapshotSyncEngine.swapStatesToRunningCore(gameId: Long, emulatorId: String, channelName: String?) =
    swapStatesToRunningCore(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncRouter.handles(gameId: Long): Boolean = handles(mainOf(gameId))

suspend fun SnapshotSyncRouter.placesStates(gameId: Long, emulatorId: String?): Boolean = placesStates(mainOf(gameId), emulatorId)

suspend fun SnapshotSyncRouter.swapStatesToRunningCore(gameId: Long, emulatorId: String, channelName: String?) =
    swapStatesToRunningCore(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncRouter.sessionChannel(gameId: Long, isHardcore: Boolean, activeChannel: String?): String? =
    sessionChannel(mainOf(gameId), isHardcore, activeChannel)

suspend fun SnapshotSyncRouter.launchChannel(gameId: Long, requested: String?): String? = launchChannel(mainOf(gameId), requested)

suspend fun SnapshotSyncRouter.preLaunch(gameId: Long, emulatorId: String, channelName: String?): PreLaunchSyncResult? =
    preLaunch(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncRouter.upload(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    keepLocal: Boolean,
    isHardcore: Boolean
): SaveSyncResult? = upload(mainOf(gameId), emulatorId, channelName, keepLocal, isHardcore)

suspend fun SnapshotSyncRouter.uploadStates(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    isHardcore: Boolean
): SaveSyncResult? = uploadStates(mainOf(gameId), emulatorId, channelName, isHardcore)

suspend fun SnapshotSyncRouter.approveHardcoreDowngrade(gameId: Long, emulatorId: String, channelName: String?): SaveSyncResult? =
    approveHardcoreDowngrade(mainOf(gameId), emulatorId, channelName)

suspend fun SnapshotSyncRouter.uploadCached(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    cacheFile: File,
    onTopOfCurrent: Boolean,
    cacheId: Long?,
    approveHardcoreDowngrade: Boolean = false
): SaveSyncResult? =
    uploadCached(mainOf(gameId), emulatorId, channelName, cacheFile, onTopOfCurrent, cacheId, approveHardcoreDowngrade)

suspend fun SnapshotSyncRouter.download(
    gameId: Long,
    emulatorId: String,
    channelName: String?,
    placeOutsideChannel: Boolean = false
): SaveSyncResult? = download(mainOf(gameId), emulatorId, channelName, placeOutsideChannel)

suspend fun SnapshotChannelService.isAvailable(gameId: Long): Boolean = isAvailable(mainOf(gameId))

suspend fun SnapshotChannelService.cached(gameId: Long): SnapshotLibrary? = cached(mainOf(gameId))

suspend fun SnapshotChannelService.load(gameId: Long): SnapshotLibrary? = load(mainOf(gameId))

suspend fun SnapshotChannelService.localCopies(gameId: Long, library: SnapshotLibrary): List<LocalSaveCopy> =
    localCopies(mainOf(gameId), library)

suspend fun SnapshotChannelService.rememberDeviceChannel(gameId: Long, argosyChannel: String?, channelId: String, romFileId: Long) =
    rememberDeviceChannel(mainOf(gameId), argosyChannel, channelId, romFileId)

suspend operator fun GetUnifiedSavesUseCase.invoke(
    gameId: Long,
    expandHistory: Boolean = false,
    includeServer: Boolean = true
): List<UnifiedSaveEntry> = invoke(mainOf(gameId), expandHistory, includeServer)

suspend fun GetUnifiedSavesUseCase.localOnly(gameId: Long): List<UnifiedSaveEntry> = localOnly(mainOf(gameId))

suspend fun GetUnifiedSavesUseCase.resolveActive(gameId: Long, includeServer: Boolean = true): UnifiedSaveEntry? =
    resolveActive(mainOf(gameId), includeServer)

suspend fun GetUnifiedSavesUseCase.resolveActive(
    gameId: Long,
    activeChannel: String?,
    activeSaveTimestamp: Long?,
    includeServer: Boolean
): UnifiedSaveEntry? = resolveActive(mainOf(gameId), activeChannel, activeSaveTimestamp, includeServer)

suspend operator fun RestoreCachedSaveUseCase.invoke(
    entry: UnifiedSaveEntry,
    gameId: Long,
    emulatorId: String,
    syncToServer: Boolean
): RestoreCachedSaveUseCase.Result = invoke(entry, mainOf(gameId), emulatorId, syncToServer)

suspend fun RestoreCachedSaveUseCase.clearActiveSave(gameId: Long, emulatorId: String): Boolean =
    clearActiveSave(mainOf(gameId), emulatorId)

suspend fun SyncSaveOnSessionEndUseCase.syncStatesOnly(
    gameId: Long,
    emulatorPackage: String,
    isHardcore: Boolean = false,
    channelName: String? = null
): SyncSaveOnSessionEndUseCase.Result = syncStatesOnly(mainOf(gameId), emulatorPackage, isHardcore, channelName)

suspend operator fun SyncSaveOnSessionEndUseCase.invoke(
    gameId: Long,
    emulatorPackage: String,
    sessionStartTime: Long = 0L,
    coreName: String? = null,
    isHardcore: Boolean = false,
    channelName: String? = null
): SyncSaveOnSessionEndUseCase.Result =
    invoke(mainOf(gameId), emulatorPackage, sessionStartTime, coreName, isHardcore, channelName)

suspend operator fun ActivateSaveChannelUseCase.invoke(gameId: Long, channelName: String?, coreId: String? = null): Boolean =
    invoke(mainOf(gameId), channelName, coreId)

suspend operator fun CopySaveChannelUseCase.invoke(
    gameId: Long,
    targetChannel: String,
    localCacheId: Long?,
    serverSaveId: Long?,
    emulatorId: String?
): Boolean = invoke(mainOf(gameId), targetChannel, localCacheId, serverSaveId, emulatorId)

suspend operator fun CreateSaveChannelUseCase.invoke(gameId: Long, channelName: String, coreId: String? = null) =
    invoke(mainOf(gameId), channelName, coreId)

suspend operator fun DeleteSaveChannelUseCase.invoke(gameId: Long, channelName: String): DeleteSaveChannelUseCase.Result =
    invoke(mainOf(gameId), channelName)

suspend operator fun RenameSaveChannelUseCase.invoke(gameId: Long, oldName: String, newName: String) =
    invoke(mainOf(gameId), oldName, newName)

suspend fun ResolveSnapshotConflictUseCase.appliesTo(gameId: Long): Boolean = appliesTo(mainOf(gameId))

suspend operator fun ResolveSnapshotConflictUseCase.invoke(
    gameId: Long,
    emulatorId: String?,
    channelName: String?,
    choice: SnapshotConflictChoice,
    pendingConflictId: Long? = null
): SnapshotSyncResult = invoke(mainOf(gameId), emulatorId, channelName, choice, pendingConflictId)

suspend operator fun RestoreSaveChannelPointUseCase.invoke(
    gameId: Long,
    channelName: String?,
    isLatest: Boolean,
    coreId: String? = null
) = invoke(mainOf(gameId), channelName, isLatest, coreId)

suspend operator fun UseLocalSaveCopyUseCase.invoke(gameId: Long, emulatorId: String, cacheId: Long): SnapshotActionResult =
    invoke(mainOf(gameId), emulatorId, cacheId)

suspend operator fun UseSnapshotChannelOnDeviceUseCase.invoke(
    gameId: Long,
    emulatorId: String,
    romFileId: Long,
    channel: RomMChannel,
    snapshotId: Long? = null
): SnapshotActionResult = invoke(mainOf(gameId), emulatorId, romFileId, channel, snapshotId)

suspend operator fun GetUnifiedStatesUseCase.invoke(
    gameId: Long,
    emulatorId: String? = null,
    channelName: String? = null,
    currentCoreId: String? = null
): List<UnifiedStateEntry> = invoke(mainOf(gameId), emulatorId, channelName, currentCoreId)

fun LaunchWithSyncUseCase.invokeWithProgress(
    gameId: Long,
    channelName: String? = null,
    skipPreLaunchSync: Boolean = false
): Flow<SyncProgress> = invokeWithProgress(mainOf(gameId), channelName, skipPreLaunchSync)

suspend fun LaunchStatesUseCase.prepare(gameId: Long, channelName: String?): LaunchStates? = prepare(mainOf(gameId), channelName)

suspend operator fun SyncStatesOnSessionEndUseCase.invoke(
    gameId: Long,
    emulatorPackage: String,
    queueUploads: Boolean = true
): StateSyncResult = invoke(mainOf(gameId), emulatorPackage, queueUploads)

suspend fun SyncStatesOnSessionEndUseCase.adoptOffSessionStates(
    gameId: Long,
    emulatorPackage: String,
    queueUploads: Boolean
): StateSyncResult = adoptOffSessionStates(mainOf(gameId), emulatorPackage, queueUploads)

suspend operator fun ResolveLaunchSaveConflictUseCase.invoke(gameId: Long, emulatorId: String?, answer: LaunchSaveAnswer) =
    invoke(mainOf(gameId), emulatorId, answer)

suspend operator fun PreLaunchStateSyncUseCase.invoke(
    gameId: Long,
    emulatorPackage: String,
    channelName: String? = null
): PreLaunchStateSyncUseCase.Result = invoke(mainOf(gameId), emulatorPackage, channelName)
