package com.nendo.argosy.domain.usecase.state

import android.util.Log
import com.nendo.argosy.data.emulator.CoreVersionExtractor
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.ServerStateLabels
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMState
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject

private const val TAG = "PreLaunchStateSync"
private const val MAX_SLOT_ATTEMPTS = 5

internal data class ReconciledState(
    val state: StateCacheEntity,
    val linkWasDropped: Boolean
)

internal fun stateChannelKey(channel: String?): String =
    SaveSyncApiClient.namedChannelOrNull(channel)?.lowercase().orEmpty()

internal fun belongsToChannel(stateChannel: String?, activeChannel: String?): Boolean =
    stateChannelKey(stateChannel) == stateChannelKey(activeChannel)

internal fun reconcileDeadServerLinks(
    localStates: List<StateCacheEntity>,
    liveServerIds: Set<Long>
): List<ReconciledState> = localStates.map { local ->
    if (local.rommSaveId == null || local.rommSaveId in liveServerIds) {
        ReconciledState(local, linkWasDropped = false)
    } else {
        ReconciledState(
            local.copy(
                rommSaveId = null,
                syncStatus = StateCacheEntity.STATUS_PENDING_UPLOAD,
                serverUpdatedAt = null,
                lastUploadedHash = null
            ),
            linkWasDropped = true
        )
    }
}

/**
 * Brings the server's newer states of a channel, for the core the game runs with, into the cache.
 */
class PreLaunchStateSyncUseCase @Inject constructor(
    private val stateCacheManager: StateCacheManager,
    private val saveSyncRepository: SaveSyncRepository,
    private val versionFiles: VersionFileResolver,
    private val emulatorResolver: EmulatorResolver,
    private val coreVersionExtractor: CoreVersionExtractor,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val stateSerialResolver: StateSerialResolver
) {
    sealed class Result {
        data object Ready : Result()
        data object NoConnection : Result()
        data object NotConfigured : Result()
        data class Downloaded(val count: Int) : Result()
        data class Error(val message: String) : Result()
    }

    suspend operator fun invoke(
        version: SaveVersion,
        emulatorPackage: String,
        channelName: String? = null
    ): Result {
        val gameId = version.gameId
        Log.d(TAG, "Pre-launch state sync check for gameId=$gameId, emulator=$emulatorPackage")

        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.saveSyncEnabled) {
            Log.d(TAG, "Save sync disabled, skipping pre-launch state sync")
            return Result.NotConfigured
        }

        val api = saveSyncRepository.getApi()
        if (api == null) {
            Log.d(TAG, "No API connection, skipping pre-launch state sync")
            return Result.NoConnection
        }

        if (!versionFiles.olderEndpointsCarry(version)) return Result.Ready
        val file = versionFiles.resolve(version) ?: return Result.Ready
        val game = file.game
        val rommId = game.rommId ?: run {
            Log.d(TAG, "Game ${game.title} has no rommId, skipping pre-launch state sync")
            return Result.Ready
        }

        val emulatorId = emulatorResolver.resolveEmulatorId(emulatorPackage)
            ?: run {
                Log.d(TAG, "Cannot resolve emulator for package: $emulatorPackage")
                return Result.Ready
            }

        if (StatePathRegistry.getConfig(emulatorId) == null) {
            Log.d(TAG, "No state config for emulator: $emulatorId")
            return Result.NotConfigured
        }

        val coreId = coreVersionExtractor.getCoreIdForEmulator(emulatorId, game)

        Log.d(TAG, "Checking server states for ${game.title}")

        val serverStates = stateCacheManager.checkServerStates(rommId, api)
        if (serverStates.isEmpty()) {
            Log.d(TAG, "No server states found for ${game.title}")
            return Result.Ready
        }

        Log.d(TAG, "Found ${serverStates.size} server states for ${game.title}")

        stateCacheManager.detachForeignSerialStates(version, stateSerialResolver.serialsFor(file, emulatorId))
        val tombstoned = stateCacheManager.getStateTombstones(gameId)

        val localStates = stateCacheManager.getByGameAndEmulator(version, emulatorId)
        val reconciled = reconcileDeadServerLinks(localStates, serverStates.map { it.id }.toSet())
        reconciled.filter { it.linkWasDropped }.forEach {
            Log.w(
                TAG,
                "Slot ${it.state.slotNumber} points at a server state that no longer exists, " +
                    "dropping the link"
            )
            stateCacheManager.clearServerLink(it.state.id)
        }

        val runningCore = stateCacheManager.runningCore(gameId, emulatorId)
        val usable = reconciled.map { it.state }.filter { state ->
            val writer = state.writerCore
            if (writer != null && writer != coreId) return@filter false
            val unloadable = state.rommSaveId != null && !stateCacheManager.loadableByRunningCore(state, emulatorId)
            if (unloadable) {
                Log.w(TAG, "Slot ${state.slotNumber} holds a state $runningCore cannot load; refilling it from the server")
            }
            !unloadable
        }
        val launch = Launch(api, version, game, emulatorId, coreId, runningCore)
        val localByRommId = usable.filter { it.rommSaveId != null }.associateBy { it.rommSaveId }
        val localBySlot = usable.associateBy { it.slotNumber to stateChannelKey(it.channelName) }

        var downloadedCount = 0
        val candidates = serverStates.filter {
            it.id !in tombstoned &&
                belongsToChannel(stateCacheManager.parseStateFileName(it.fileName).channelName, channelName) &&
                ServerStateLabels.matches(it.emulator, emulatorId, coreId)
        }

        for (slotCandidates in candidatesPerSlot(candidates)) {
            for ((attempt, serverState) in slotCandidates.withIndex()) {
                when (syncSlot(serverState, localByRommId, localBySlot, launch)) {
                    SlotOutcome.DOWNLOADED -> downloadedCount++
                    SlotOutcome.OTHER_CORE -> if (attempt + 1 < MAX_SLOT_ATTEMPTS) continue
                    SlotOutcome.KEPT -> Unit
                }
                break
            }
        }

        return if (downloadedCount > 0) {
            Log.i(TAG, "Downloaded $downloadedCount states for ${game.title}")
            Result.Downloaded(downloadedCount)
        } else {
            Result.Ready
        }
    }

    private class Launch(
        val api: RomMApi,
        val version: SaveVersion,
        val game: GameEntity,
        val emulatorId: String,
        val coreId: String?,
        val runningCore: String?
    )

    private enum class SlotOutcome { DOWNLOADED, OTHER_CORE, KEPT }

    private suspend fun syncSlot(
        serverState: RomMState,
        localByRommId: Map<Long?, StateCacheEntity>,
        localBySlot: Map<Pair<Int, String>, StateCacheEntity>,
        launch: Launch
    ): SlotOutcome {
        val parsed = stateCacheManager.parseStateFileName(serverState.fileName)
        val slotNumber = parsed.slotNumber
        val linked = localByRommId[serverState.id]
        val localState = linked ?: localBySlot[slotNumber to stateChannelKey(parsed.channelName)]
        val serverUpdatedAt = SaveSyncApiClient.parseTimestampOrNull(serverState.updatedAt)

        val shouldDownload = when {
            localState == null -> {
                Log.d(TAG, "Server state ${serverState.fileName} (slot $slotNumber) not cached locally")
                true
            }
            localState.rommSaveId == null ||
                localState.syncStatus == StateCacheEntity.STATUS_PENDING_UPLOAD ||
                localState.syncStatus == StateCacheEntity.STATUS_LOCAL_NEWER -> {
                Log.d(TAG, "Slot $slotNumber has unsent local changes, keeping local over ${serverState.fileName}")
                false
            }
            linked == null -> {
                Log.d(TAG, "Slot $slotNumber is linked to a different server state, skipping ${serverState.fileName}")
                false
            }
            localState.syncStatus == StateCacheEntity.STATUS_SERVER_NEWER -> {
                Log.d(TAG, "Server state ${serverState.fileName} marked as newer")
                true
            }
            serverUpdatedAt == null -> {
                Log.w(TAG, "Server state ${serverState.fileName} has unparseable updated_at, skipping")
                false
            }
            localState.serverUpdatedAt == null || serverUpdatedAt.isAfter(localState.serverUpdatedAt) -> {
                Log.d(TAG, "Server state ${serverState.fileName} updated since last sync (slot $slotNumber)")
                true
            }
            else -> false
        }

        if (!shouldDownload) return SlotOutcome.KEPT

        val result = stateCacheManager.downloadStateFromRomM(
            rommStateId = serverState.id,
            fileName = serverState.fileName,
            api = launch.api,
            version = launch.version,
            platformSlug = launch.game.platformSlug,
            emulatorId = launch.emulatorId,
            coreId = launch.coreId,
            serverState = serverState,
            readableByCore = launch.runningCore
        )

        return when (result) {
            is StateCacheManager.StateCloudResult.Success -> {
                Log.d(TAG, "Downloaded state ${serverState.fileName} for ${launch.game.title}")
                SlotOutcome.DOWNLOADED
            }
            is StateCacheManager.StateCloudResult.OtherCoreFormat -> {
                Log.w(
                    TAG,
                    "Skipping ${serverState.fileName}: written by ${result.writerCore ?: "another core"}, " +
                        "${launch.runningCore} cannot load it; trying the slot's previous state"
                )
                SlotOutcome.OTHER_CORE
            }
            is StateCacheManager.StateCloudResult.Error -> {
                Log.e(TAG, "Failed to download state ${serverState.fileName}: ${result.message}")
                SlotOutcome.KEPT
            }
            else -> {
                Log.w(TAG, "Download result for ${serverState.fileName}: $result")
                SlotOutcome.KEPT
            }
        }
    }

    private fun candidatesPerSlot(serverStates: List<RomMState>): List<List<RomMState>> =
        serverStates
            .groupBy { stateCacheManager.parseStateFileName(it.fileName).slotNumber }
            .map { (_, candidates) ->
                candidates.sortedByDescending { stateCacheManager.serverStateWrittenAt(it) ?: Instant.MIN }
            }
}
