package com.nendo.argosy.data.sync

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.util.Logger
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.isLaunchableVariantOf
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.snapshot.HeldSnapshots
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SaveSyncDownloadObserver"

@Singleton
class SaveSyncDownloadObserver @Inject constructor(
    private val downloadManager: DownloadManager,
    private val saveSyncRepository: dagger.Lazy<SaveSyncRepository>,
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val emulatorResolver: EmulatorResolver,
    private val heldSnapshots: HeldSnapshots,
    private val saveNameRepair: SaveNameRepair,
    private val stateCoreNaming: BuiltinStateCoreNaming,
    private val accountSwitchMarkerStore: com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "SaveSyncDownloadObserver")

    fun start() {
        heldSnapshots.removeExpired()
        scope.launch { stateCoreNaming.run() }
        scope.launch { saveNameRepair.repairOnce() }
        scope.launch {
            downloadManager.completionEvents.collect { event ->
                handleDownloadCompletion(event)
            }
        }
        Logger.debug(TAG, "Started observing download completions")
    }

    private suspend fun handleDownloadCompletion(
        event: com.nendo.argosy.data.download.DownloadCompletionEvent
    ) {
        if (event.isDiscDownload) {
            Logger.debug(TAG, "handleDownloadCompletion: skipped - disc download for game ${event.gameId}")
            return
        }

        if (accountSwitchMarkerStore.isSwitching()) {
            Logger.info(TAG, "handleDownloadCompletion: skipped - account switch in progress for game ${event.gameId}")
            return
        }

        val game = gameDao.getById(event.gameId)
        if (game == null) {
            Logger.error(TAG, "handleDownloadCompletion: game ${event.gameId} not found")
            return
        }

        if (gameFileDao.getByLocalPath(event.localPath)?.isLaunchableVariantOf(game) == true) {
            Logger.debug(TAG, "handleDownloadCompletion: another version of game ${event.gameId}, the main version's saves stay as they are")
            heldSnapshots.push(event.gameId)
            return
        }

        val emulatorId = emulatorResolver.getEmulatorIdForGame(event.gameId, game.platformId, game.platformSlug)
        if (emulatorId == null) {
            Logger.debug(TAG, "handleDownloadCompletion: no emulator for platform ${game.platformSlug}")
            return
        }

        Logger.debug(TAG, "handleDownloadCompletion: triggering save sync for game ${event.gameId} with emulator $emulatorId")
        try {
            saveNameRepair.repair(event.gameId)
            heldSnapshots.push(event.gameId)
            saveSyncRepository.get().syncSavesForNewDownload(SaveVersionKeys.mainOf(event.gameId), event.rommId, emulatorId)
        } catch (e: Exception) {
            Logger.error(TAG, "handleDownloadCompletion: save sync failed", e)
        }
    }
}
