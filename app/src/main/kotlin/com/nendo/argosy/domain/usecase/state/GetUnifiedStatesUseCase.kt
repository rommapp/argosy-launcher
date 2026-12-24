package com.nendo.argosy.domain.usecase.state

import android.util.Log
import com.nendo.argosy.data.emulator.CoreVersionExtractor
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.ServerStateLabels
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.remote.romm.RomMState
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.domain.model.UnifiedStateEntry
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

private const val TAG = "GetUnifiedStates"

internal fun supersededServerStates(
    states: List<RomMState>,
    slotOf: (RomMState) -> Int,
    writtenAt: (RomMState) -> Instant?
): List<Long> =
    states.groupBy { it.emulator.orEmpty() to slotOf(it) }
        .values
        .filter { it.size > 1 }
        .flatMap { group ->
            val canonical = group.maxBy { writtenAt(it) ?: Instant.EPOCH }
            group.filter { it.id != canonical.id }.map { it.id }
        }

/**
 * The states one channel holds for the core the game runs with, server and device together.
 */
class GetUnifiedStatesUseCase @Inject constructor(
    private val stateCacheManager: StateCacheManager,
    private val saveSyncRepository: SaveSyncRepository,
    private val versionFiles: VersionFileResolver,
    private val coreVersionExtractor: CoreVersionExtractor,
    private val emulatorResolver: EmulatorResolver
) {
    suspend operator fun invoke(
        version: SaveVersion,
        emulatorId: String? = null,
        channelName: String? = null,
        currentCoreId: String? = null
    ): List<UnifiedStateEntry> {
        val gameId = version.gameId
        val game = versionFiles.resolve(version)?.game ?: return emptyList()

        val effectiveEmulatorId = emulatorId
            ?: emulatorResolver.getEmulatorIdForGame(gameId, game.platformId, game.platformSlug)
        if (effectiveEmulatorId == null) {
            Log.w(TAG, "No emulator resolved for gameId=$gameId (${game.platformSlug}), no states")
            return emptyList()
        }
        val coreId = currentCoreId ?: coreVersionExtractor.getCoreIdForEmulator(effectiveEmulatorId, game)

        val remoteOnlyStates = if (versionFiles.olderEndpointsCarry(version)) {
            syncServerStates(version, game, effectiveEmulatorId, channelName, coreId)
        } else {
            emptyList()
        }
        val localStates = stateCacheManager.getStatesForCore(version, effectiveEmulatorId, channelName, coreId)

        return buildSlotList(
            localStates = localStates,
            remoteOnlyStates = remoteOnlyStates,
            maxSlots = StatePathRegistry.getConfig(effectiveEmulatorId)?.maxSlots ?: 10,
            channelName = channelName
        )
    }

    private suspend fun syncServerStates(
        version: SaveVersion,
        game: GameEntity,
        emulatorId: String,
        channelName: String?,
        coreId: String?
    ): List<RomMState> {
        val rommId = game.rommId ?: return emptyList()
        val api = saveSyncRepository.getApi() ?: return emptyList()

        runCatching { saveSyncRepository.checkSavesForGame(version, rommId) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        val serverStates = stateCacheManager.checkServerStates(rommId, api)

        val matching = serverStates.filter { serverState ->
            belongsToChannel(stateCacheManager.parseStateFileName(serverState.fileName).channelName, channelName) &&
                ServerStateLabels.matches(serverState.emulator, emulatorId, coreId)
        }

        supersededServerStates(
            states = matching,
            slotOf = { stateCacheManager.parseStateFileName(it.fileName).slotNumber },
            writtenAt = { stateCacheManager.serverStateWrittenAt(it) }
        ).forEach { stateCacheManager.tombstoneServerState(game.id, it) }

        stateCacheManager.pruneStateTombstones(game.id, serverStates.map { it.id })
        val tombstoned = stateCacheManager.getStateTombstones(game.id)

        stateCacheManager.getByGameAndEmulator(version, emulatorId)
            .filter { it.rommSaveId != null && it.rommSaveId in tombstoned }
            .forEach { stateCacheManager.clearServerLink(it.id) }

        val localByRommId = stateCacheManager.getByGameAndEmulator(version, emulatorId)
            .filter { it.rommSaveId != null }.associateBy { it.rommSaveId }

        val toFetch = matching.filter { serverState ->
            serverState.id !in tombstoned && localByRommId[serverState.id] == null
        }

        if (toFetch.isNotEmpty()) {
            val runningCore = stateCacheManager.runningCore(game.id, emulatorId)
            val gate = Semaphore(MAX_PARALLEL_STATE_DOWNLOADS)
            coroutineScope {
                toFetch.map { serverState ->
                    async {
                        gate.withPermit {
                            stateCacheManager.downloadStateFromRomM(
                                rommStateId = serverState.id,
                                fileName = serverState.fileName,
                                api = api,
                                version = version,
                                platformSlug = game.platformSlug,
                                emulatorId = emulatorId,
                                coreId = coreId,
                                serverState = serverState,
                                readableByCore = runningCore
                            )
                        }
                    }
                }.awaitAll()
            }
        }

        return matching.filter { it.id in tombstoned }
    }

    private fun buildSlotList(
        localStates: List<StateCacheEntity>,
        remoteOnlyStates: List<RomMState>,
        maxSlots: Int,
        channelName: String?
    ): List<UnifiedStateEntry> {
        val statesBySlot = localStates.associateBy { it.slotNumber }
        val remoteBySlot = remoteOnlyStates
            .groupBy { stateCacheManager.parseStateFileName(it.fileName).slotNumber }
            .mapValues { (_, states) ->
                states.maxByOrNull { stateCacheManager.serverStateWrittenAt(it) ?: Instant.EPOCH }!!
            }
            .filterKeys { statesBySlot[it] == null }
        val slotsToShow = if (maxSlots < 0) {
            (localStates.map { it.slotNumber } + remoteBySlot.keys)
                .filter { it >= 0 }.maxOrNull()?.plus(1) ?: 10
        } else {
            maxSlots
        }

        return (AUTO_SLOT until slotsToShow).map { slot ->
            statesBySlot[slot]?.let { createEntry(it, channelName) }
                ?: remoteBySlot[slot]?.let { createServerOnlyEntry(it, slot, channelName) }
                ?: UnifiedStateEntry.empty(slot)
        }
    }

    private fun createServerOnlyEntry(
        state: RomMState,
        slot: Int,
        channelName: String?
    ): UnifiedStateEntry {
        val parsed = stateCacheManager.parseStateFileName(state.fileName)
        return UnifiedStateEntry(
            localCacheId = null,
            serverStateId = state.id,
            slotNumber = slot,
            timestamp = SaveSyncApiClient.parseTimestampOrNull(state.updatedAt) ?: Instant.EPOCH,
            size = state.fileSizeBytes,
            channelName = channelName ?: parsed.channelName,
            screenshotPath = null,
            source = UnifiedStateEntry.Source.SERVER,
            isActive = false,
            isLocked = false,
            syncStatus = UnifiedStateEntry.SyncStatus.SERVER_ONLY
        )
    }

    private fun createEntry(cache: StateCacheEntity, channelName: String?): UnifiedStateEntry {
        val syncStatus = when {
            cache.rommSaveId != null && cache.syncStatus == StateCacheEntity.STATUS_SYNCED ->
                UnifiedStateEntry.SyncStatus.SYNCED
            cache.syncStatus == StateCacheEntity.STATUS_PENDING_UPLOAD ||
            cache.syncStatus == StateCacheEntity.STATUS_LOCAL_NEWER ->
                UnifiedStateEntry.SyncStatus.PENDING_UPLOAD
            else ->
                UnifiedStateEntry.SyncStatus.LOCAL_ONLY
        }

        return UnifiedStateEntry(
            localCacheId = cache.id,
            serverStateId = cache.rommSaveId,
            slotNumber = cache.slotNumber,
            timestamp = cache.cachedAt,
            size = cache.stateSize,
            channelName = channelName,
            screenshotPath = stateCacheManager.getScreenshotPath(cache),
            source = if (cache.rommSaveId != null) UnifiedStateEntry.Source.BOTH else UnifiedStateEntry.Source.LOCAL,
            isActive = false,
            isLocked = cache.isLocked,
            syncStatus = syncStatus
        )
    }

    private companion object {
        const val AUTO_SLOT = -1
        const val MAX_PARALLEL_STATE_DOWNLOADS = 4
    }
}
