package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.EffectiveLibretroSettingsResolver
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.emulator.TitleIdDownloadObserver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.repository.SiblingGroupRepository
import com.nendo.argosy.data.sync.CrossEmulatorSaveMigrator
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.model.SyncState
import com.nendo.argosy.domain.usecase.state.LaunchStatesUseCase
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

private const val TAG = "LaunchWithSync"
private const val PRE_LAUNCH_SYNC_BUDGET_MS = 5_000L

class LaunchWithSyncUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    private val activateSaveChannelUseCase:
        com.nendo.argosy.domain.usecase.savechannel.ActivateSaveChannelUseCase,
    private val emulatorResolver: EmulatorResolver,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val romMRepository: RomMRepository,
    private val saveSyncRepository: SaveSyncRepository,
    private val titleIdDownloadObserver: TitleIdDownloadObserver,
    private val launchStates: LaunchStatesUseCase,
    private val n3dsSaveCaseRepair: com.nendo.argosy.data.sync.N3dsSaveCaseRepair,
    private val siblingGroupRepository: SiblingGroupRepository,
    private val stateCacheManager: StateCacheManager,
    private val effectiveLibretroSettingsResolver: EffectiveLibretroSettingsResolver,
    private val crossEmulatorSaveMigrator: CrossEmulatorSaveMigrator
) {
    private val backgroundScope = SafeCoroutineScope(Dispatchers.IO, TAG)

    @Deprecated("Use invokeWithProgress instead", ReplaceWith("invokeWithProgress(gameId)"))
    fun invoke(gameId: Long): Flow<SyncState> = flow {
        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.saveSyncEnabled) {
            emit(SyncState.Skipped)
            return@flow
        }

        if (!romMRepository.isReachable()) {
            emit(SyncState.Skipped)
            return@flow
        }

        val game = gameDao.getById(gameId)
        if (game == null || game.rommId == null) {
            emit(SyncState.Skipped)
            return@flow
        }

        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        if (emulatorPackage == null) {
            emit(SyncState.Skipped)
            return@flow
        }

        val emulatorId = emulatorResolver.resolveEmulatorId(emulatorPackage)
        if (emulatorId == null) {
            emit(SyncState.Skipped)
            return@flow
        }

        if (!SavePathRegistry.canSyncWithSettings(emulatorId, prefs.saveSyncEnabled, game.platformSlug)) {
            emit(SyncState.Skipped)
            return@flow
        }

        emit(SyncState.CheckingConnection)

        val syncResult = saveSyncRepository.preLaunchSyncForGame(SaveVersionKeys.mainOf(gameId), game.rommId, emulatorId, channelName = null, secureSaves = prefs.secureSaves)

        when (syncResult) {
            is PreLaunchSyncResult.NoConnection, is PreLaunchSyncResult.TimedOut -> {
                emit(SyncState.Skipped)
            }
            is PreLaunchSyncResult.NoServerSave -> {
                emit(SyncState.Complete)
            }
            is PreLaunchSyncResult.LocalIsNewer, is PreLaunchSyncResult.SnapshotSettled -> {
                emit(SyncState.Complete)
            }
            is PreLaunchSyncResult.LocalModified -> {
                emit(SyncState.LocalModified(gameId, syncResult.localSavePath, syncResult.channelName, syncResult.serverSaveId))
            }
            is PreLaunchSyncResult.ServerIsNewer -> {
                emit(SyncState.Downloading)
                val downloadResult = saveSyncRepository.downloadSave(
                    SaveVersionKeys.mainOf(gameId), emulatorId, syncResult.channelName,
                    knownServerSaveId = syncResult.serverSaveId
                )
                when (downloadResult) {
                    is SaveSyncResult.Success -> {
                        emit(SyncState.Complete)
                    }
                    is SaveSyncResult.Error -> {
                        emit(SyncState.Error(downloadResult.message))
                    }
                    is SaveSyncResult.NeedsHardcoreResolution -> {
                        emit(SyncState.HardcoreConflict(downloadResult.gameId, downloadResult.gameName))
                    }
                    else -> {
                        emit(SyncState.Complete)
                    }
                }
            }
        }
    }

    private suspend fun <T> withinConnectionBudget(gameId: Long, block: suspend () -> T): T? = coroutineScope {
        val mark = romMRepository.responseMark()
        val work = async { block() }
        withTimeoutOrNull(PRE_LAUNCH_SYNC_BUDGET_MS) { work.await() } ?: run {
            if (romMRepository.answeredSince(mark)) {
                Logger.info(TAG, "Pre-launch sync for gameId=$gameId passed ${PRE_LAUNCH_SYNC_BUDGET_MS}ms with the server answering; waiting for it to finish")
                work.await()
            } else {
                Logger.warn(TAG, "Pre-launch sync for gameId=$gameId got no server answer in ${PRE_LAUNCH_SYNC_BUDGET_MS}ms, launching with local data")
                work.cancel()
                null
            }
        }
    }

    private suspend fun checkDiskLocally(game: GameEntity, channelName: String?, secureSaves: Boolean) {
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug) ?: return
        val emulatorId = emulatorResolver.resolveEmulatorId(emulatorPackage) ?: return
        try {
            val disk = saveSyncRepository.checkDiskBeforeLaunch(SaveVersionKeys.mainOf(game.id), emulatorId, channelName, secureSaves)
            Logger.debug(TAG, "[SaveSync] PRE_LAUNCH gameId=${game.id} | local disk check=${disk::class.simpleName}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "Local disk check failed for gameId=${game.id}", e)
        }
    }

    private suspend fun dropAutoStatesOlderThanSave(
        game: GameEntity,
        emulatorId: String,
        serverTimestamp: java.time.Instant?
    ) {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID || serverTimestamp == null) return
        if (game.localPath == null) return
        val settings = effectiveLibretroSettingsResolver.getEffectiveSettings(game.platformId, game.platformSlug)
        if (!settings.autoRestoreState || !settings.preferNewerServerSave) return
        val dropped = runCatching {
            stateCacheManager.deleteAutoResumeStatesOlderThan(
                version = VersionFile.ofMain(game),
                emulatorId = emulatorId,
                coreId = null,
                serials = emptySet(),
                cutoff = serverTimestamp
            )
        }.onFailure { Logger.warn(TAG, "Could not drop stale auto states for gameId=${game.id}: ${it.message}") }
            .getOrDefault(false)
        if (dropped) {
            Logger.info(TAG, "[SaveSync] PRE_LAUNCH gameId=${game.id} | Dropped the auto-resume state older than the downloaded save | serverTimestamp=$serverTimestamp")
        }
    }

    private fun refreshMainSiblingInBackground(gameId: Long) {
        backgroundScope.launch {
            runCatching { siblingGroupRepository.refreshRommMainSibling(gameId) }
                .onFailure { Logger.warn(TAG, "Main-sibling refresh failed for gameId=$gameId: ${it.message}") }
        }
    }

    fun invokeWithProgress(
        gameId: Long,
        channelName: String? = null,
        skipPreLaunchSync: Boolean = false
    ): Flow<SyncProgress> = flow {
        val version = SaveVersionKeys.mainOf(gameId)
        if (channelName != null) {
            val currentChannel = activeSaveRepository.getActiveChannel(version)
            if (currentChannel != channelName) {
                activateSaveChannelUseCase(version, channelName)
            }
        }

        crossEmulatorSaveMigrator.migrateMainFileBeforeLaunch(gameId)

        if (skipPreLaunchSync) {
            emit(SyncProgress.Skipped)
            return@flow
        }

        val prefs = syncPreferencesRepository.preferences.first()
        val game = gameDao.getById(gameId)
        if (game != null) checkDiskLocally(game, channelName, prefs.secureSaves)

        val states = game?.let { launchStates.prepare(version, channelName) }

        if (!prefs.saveSyncEnabled || game?.isServerBacked == false) {
            states?.let { launchStates.place(it) }
            emit(SyncProgress.Skipped)
            return@flow
        }

        emit(SyncProgress.PreLaunch.CheckingSave(channelName))

        if (game == null || game.rommId == null) {
            emit(SyncProgress.PreLaunch.CheckingSave(channelName, found = false))
            emit(SyncProgress.Skipped)
            return@flow
        }

        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        if (emulatorPackage == null) {
            emit(SyncProgress.PreLaunch.CheckingSave(channelName, found = false))
            emit(SyncProgress.Skipped)
            return@flow
        }

        val emulatorId = emulatorResolver.resolveEmulatorId(emulatorPackage)
        if (emulatorId == null) {
            emit(SyncProgress.PreLaunch.CheckingSave(channelName, found = false))
            emit(SyncProgress.Skipped)
            return@flow
        }

        if (!SavePathRegistry.canSyncWithSettings(emulatorId, prefs.saveSyncEnabled, game.platformSlug)) {
            if (romMRepository.isReachable()) {
                refreshMainSiblingInBackground(gameId)
                withinConnectionBudget(gameId) { states?.let { launchStates.download(it) } }
            }
            states?.let { launchStates.place(it) }
            emit(SyncProgress.Skipped)
            return@flow
        }

        emit(SyncProgress.PreLaunch.CheckingSave(channelName, found = true))
        emit(SyncProgress.PreLaunch.Connecting(channelName))

        if (!romMRepository.awaitReachable(PRE_LAUNCH_SYNC_BUDGET_MS)) {
            states?.let { launchStates.place(it) }
            emit(SyncProgress.PreLaunch.Connecting(channelName, success = false))
            emit(SyncProgress.Skipped)
            return@flow
        }

        emit(SyncProgress.PreLaunch.Connecting(channelName, success = true))

        refreshMainSiblingInBackground(gameId)

        titleIdDownloadObserver.extractTitleIdForGame(gameId)

        n3dsSaveCaseRepair.repairIfNeeded(gameId, emulatorId, emulatorPackage)

        val syncResult = withinConnectionBudget(gameId) {
            coroutineScope {
                val stateSync = async { states?.let { launchStates.download(it) } }
                val saveSync = saveSyncRepository.preLaunchSyncForGame(SaveVersionKeys.mainOf(gameId), game.rommId, emulatorId, channelName, secureSaves = prefs.secureSaves)
                stateSync.await()
                saveSync
            }
        } ?: PreLaunchSyncResult.TimedOut
        states?.let { launchStates.place(it) }

        when (syncResult) {
            is PreLaunchSyncResult.NoConnection -> {
                emit(SyncProgress.PreLaunch.Connecting(channelName, success = false))
                emit(SyncProgress.Skipped)
            }
            is PreLaunchSyncResult.TimedOut -> {
                emit(SyncProgress.PreLaunch.TimedOut(channelName))
                emit(SyncProgress.Skipped)
            }
            is PreLaunchSyncResult.NoServerSave -> {
                emit(SyncProgress.PreLaunch.Downloading(channelName, success = true))
                emit(SyncProgress.PreLaunch.Launching(channelName))
            }
            is PreLaunchSyncResult.LocalIsNewer, is PreLaunchSyncResult.SnapshotSettled -> {
                emit(SyncProgress.PreLaunch.Downloading(channelName, success = true))
                emit(SyncProgress.PreLaunch.Launching(channelName))
            }
            is PreLaunchSyncResult.LocalModified -> {
                emit(
                    SyncProgress.LocalModified(
                        gameId, syncResult.localSavePath, syncResult.channelName, syncResult.serverSaveId,
                        restoreFailed = syncResult.restoreFailed,
                        noEmulatorUser = syncResult.noEmulatorUser,
                        snapshotConflict = syncResult.snapshotConflict
                    )
                )
            }
            is PreLaunchSyncResult.ServerIsNewer -> {
                emit(SyncProgress.PreLaunch.Downloading(channelName))
                val downloadResult = saveSyncRepository.downloadSave(
                    SaveVersionKeys.mainOf(gameId), emulatorId, syncResult.channelName,
                    knownServerSaveId = syncResult.serverSaveId,
                    placeOutsideChannel = true
                )
                when (downloadResult) {
                    is SaveSyncResult.Success -> {
                        if (!downloadResult.noOp) {
                            dropAutoStatesOlderThanSave(game, emulatorId, downloadResult.serverTimestamp)
                        }
                        emit(SyncProgress.PreLaunch.Downloading(channelName, success = true))
                        emit(SyncProgress.PreLaunch.Writing(channelName))
                        emit(SyncProgress.PreLaunch.Writing(channelName, success = true))
                        emit(SyncProgress.PreLaunch.Launching(channelName))
                    }
                    is SaveSyncResult.Error -> {
                        emit(SyncProgress.PreLaunch.Downloading(channelName, success = false))
                        emit(SyncProgress.Error(downloadResult.message))
                    }
                    is SaveSyncResult.NeedsHardcoreResolution -> {
                        emit(SyncProgress.PreLaunch.Downloading(channelName, success = false))
                        emit(SyncProgress.HardcoreConflict(
                            gameId = downloadResult.gameId,
                            gameName = downloadResult.gameName,
                            tempFilePath = downloadResult.tempFilePath,
                            unitName = downloadResult.unitName,
                            emulatorId = downloadResult.emulatorId,
                            targetPath = downloadResult.targetPath,
                            isFolderBased = downloadResult.isFolderBased,
                            channelName = downloadResult.channelName
                        ))
                    }
                    else -> {
                        emit(SyncProgress.PreLaunch.Downloading(channelName, success = true))
                        emit(SyncProgress.PreLaunch.Launching(channelName))
                    }
                }
            }
        }
    }

}
