package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SigilSyncStateEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveNameRepair
import com.nendo.argosy.data.sync.SharedVersionSaves
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps a deleted game's latest unsynced progress, per version, and uploads it when the server can
 * take it.
 */
@Singleton
class HeldSnapshots @Inject constructor(
    private val engine: SnapshotSyncEngine,
    private val store: HeldSnapshotStore,
    private val emulatorResolver: EmulatorResolver,
    private val activeSaveRepository: ActiveSaveRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val saveNameRepair: SaveNameRepair,
    private val versionFiles: VersionFileResolver,
    private val sharedSaves: SharedVersionSaves
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "HeldSnapshots")

    /**
     * Keeps what every downloaded version of [game] has on this device. A failure is logged and
     * never thrown.
     */
    suspend fun hold(game: GameEntity) {
        runCatchingCancellable {
            if (!syncPreferencesRepository.preferences.first().saveSyncEnabled) return
            saveNameRepair.repairOnce()
            val emulatorId = emulatorResolver.getEmulatorIdForGame(game.id, game.platformId, game.platformSlug) ?: return
            hold(VersionFile.ofMain(game), emulatorId)
            versionFiles.downloadedVersions(game.id).filterNot { it.isMain }.forEach { hold(it, emulatorId) }
        }.onFailure { Logger.warn(TAG, "Could not hold the progress of game ${game.id}: ${it.message}") }
    }

    private suspend fun hold(file: VersionFile, emulatorId: String) {
        runCatchingCancellable {
            val held = engine.collectHeld(
                file = file,
                emulatorId = emulatorId,
                channelName = activeSaveRepository.getActiveChannel(file.version),
                isHardcore = activeSaveRepository.getActiveRow(file.version)?.isHardcore == true,
                ownsSave = sharedSaves.ownsSave(file.version, emulatorId)
            ) ?: return
            try {
                withContext(Dispatchers.IO) { store.keep(held) }
            } finally {
                held.save?.bytes?.release()
            }
        }.onFailure { Logger.warn(TAG, "Could not hold the progress of ${file.version}: ${it.message}") }
    }

    fun pushInBackground(gameId: Long) {
        scope.launch { push(gameId) }
    }

    /**
     * Sends what is held for every version of the game.
     */
    suspend fun push(gameId: Long): Unit = withContext(Dispatchers.IO) {
        store.removeExpired()
        store.heldOf(owner(), gameId).forEach { held ->
            val isSynced = runCatchingCancellable { engine.pushHeld(held.copy(version = versionFiles.withKnownId(held.version))) }
                .onFailure { Logger.warn(TAG, "Held snapshot of game $gameId was not sent: ${it.message}") }
                .getOrDefault(false)
            if (isSynced) store.release(held)
        }
    }

    suspend fun pushAll() {
        withContext(Dispatchers.IO) { store.gamesOf(owner()) }.forEach { push(it) }
    }

    fun removeExpired() {
        scope.launch { store.removeExpired() }
    }

    private suspend fun owner(): Long = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER

    private companion object {
        const val TAG = "HeldSnapshots"
    }
}
