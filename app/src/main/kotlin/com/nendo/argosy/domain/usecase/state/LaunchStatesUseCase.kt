package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.domain.usecase.savechannel.SaveChannelContextResolver
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "LaunchStates"

data class LaunchStates(
    val gameId: Long,
    val emulatorPackage: String,
    val coreId: String?,
    val channelName: String?
)

/**
 * Gives a game the states its channel holds for the core it is about to run with: [prepare],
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
     * Caches the live states that aren't cached yet. Null when the live states have to stay as they
     * are: caching them failed, or they come from the game's snapshot.
     */
    suspend fun prepare(gameId: Long, channelName: String?): LaunchStates? = runCatchingCancellable {
        val context = contextResolver.resolve(gameId)
        val emulatorPackage = context.emulatorPackage.takeIf { context.movesStates } ?: return@runCatchingCancellable null
        val kept = syncStates.adoptOffSessionStates(gameId, emulatorPackage, queueUploads = false)
        val isSafe = kept is StateSyncResult.Cached || kept is StateSyncResult.NoStatesFound
        if (!isSafe || snapshotRouter.get().placesStates(gameId, context.emulatorId)) return@runCatchingCancellable null
        LaunchStates(gameId, emulatorPackage, context.coreId, channelName ?: activeSaveRepository.getActiveChannel(gameId))
    }.onFailure {
        Logger.error(TAG, "Could not cache the live states of gameId=$gameId, they stay as they are", it)
    }.getOrNull()

    suspend fun download(states: LaunchStates) {
        runCatchingCancellable { downloadStates(states.gameId, states.emulatorPackage, states.channelName) }
            .onFailure { Logger.error(TAG, "Pre-launch state sync failed for gameId=${states.gameId}", it) }
    }

    suspend fun place(states: LaunchStates) {
        val placed = withContext(NonCancellable) {
            restoreCachedStates(
                gameId = states.gameId,
                channelName = states.channelName,
                emulatorPackage = states.emulatorPackage,
                coreId = states.coreId,
                keepsRemovedAutoState = true
            )
        }
        Logger.info(TAG, "[SaveSync] PRE_LAUNCH gameId=${states.gameId} channel=${states.channelName} core=${states.coreId} | states placed: $placed")
    }
}
