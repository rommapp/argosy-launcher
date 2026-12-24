package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.domain.usecase.savechannel.SaveChannelContextResolver
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "LaunchStates"

/**
 * [fromSnapshot] marks a game whose states the snapshot sync places, all but those of a core that
 * was just switched to.
 */
data class LaunchStates(
    val version: SaveVersion,
    val emulatorId: String,
    val emulatorPackage: String,
    val coreId: String?,
    val channelName: String?,
    val fromSnapshot: Boolean
) {
    val gameId: Long get() = version.gameId
}

/**
 * Gives a version the states its channel holds for the core it is about to run with: [prepare],
 * [download] while the server answers, then [place].
 */
class LaunchStatesUseCase @Inject constructor(
    private val contextResolver: SaveChannelContextResolver,
    private val activeSaveRepository: ActiveSaveRepository,
    private val syncStates: SyncStatesOnSessionEndUseCase,
    private val downloadStates: PreLaunchStateSyncUseCase,
    private val restoreCachedStates: RestoreCachedStatesUseCase,
    private val snapshotRouter: dagger.Lazy<SnapshotSyncRouter>
) {
    /**
     * Caches the live states that aren't cached yet. Null when that failed or the game has none,
     * and the live states stay as they are.
     */
    suspend fun prepare(version: SaveVersion, channelName: String?): LaunchStates? = runCatchingCancellable {
        val context = contextResolver.resolve(version.gameId)
        val emulatorId = context.emulatorId ?: return@runCatchingCancellable null
        val emulatorPackage = context.emulatorPackage.takeIf { context.movesStates } ?: return@runCatchingCancellable null
        val kept = syncStates.adoptOffSessionStates(version, emulatorPackage, queueUploads = false)
        val isSafe = kept is StateSyncResult.Cached || kept is StateSyncResult.NoStatesFound
        if (!isSafe) return@runCatchingCancellable null
        LaunchStates(
            version = version,
            emulatorId = emulatorId,
            emulatorPackage = emulatorPackage,
            coreId = context.coreId,
            channelName = channelName ?: activeSaveRepository.getActiveChannel(version),
            fromSnapshot = snapshotRouter.get().placesStates(version, emulatorId)
        )
    }.onFailure {
        Logger.error(TAG, "Could not cache the live states of gameId=${version.gameId}, they stay as they are", it)
    }.getOrNull()

    suspend fun download(states: LaunchStates) {
        if (states.fromSnapshot) return
        runCatchingCancellable { downloadStates(states.version, states.emulatorPackage, states.channelName) }
            .onFailure { Logger.error(TAG, "Pre-launch state sync failed for gameId=${states.gameId}", it) }
    }

    suspend fun place(states: LaunchStates) {
        withContext(NonCancellable) {
            runCatching {
                if (states.fromSnapshot) {
                    snapshotRouter.get().swapStatesToRunningCore(states.version, states.emulatorId, states.channelName)
                } else {
                    val placed = restoreCachedStates(
                        version = states.version,
                        channelName = states.channelName,
                        emulatorPackage = states.emulatorPackage,
                        coreId = states.coreId,
                        keepsRemovedAutoState = true
                    )
                    Logger.info(TAG, "[SaveSync] PRE_LAUNCH gameId=${states.gameId} channel=${states.channelName} core=${states.coreId} | states placed: $placed")
                }
            }.onFailure { Logger.error(TAG, "Could not place the states of gameId=${states.gameId}", it) }
        }
    }
}
