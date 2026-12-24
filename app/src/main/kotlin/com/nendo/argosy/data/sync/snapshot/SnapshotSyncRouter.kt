package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveNameRepair
import com.nendo.argosy.util.Logger
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands every save to [SnapshotSyncEngine] when the server speaks the snapshot API, translating
 * the outcome into what the save sync facade returns. Each call answers null when the server
 * doesn't, so the legacy endpoints take the save.
 */
@Singleton
class SnapshotSyncRouter @Inject constructor(
    private val engine: SnapshotSyncEngine,
    private val activeSaveRepository: ActiveSaveRepository,
    private val heldSnapshots: HeldSnapshots,
    private val saveNameRepair: SaveNameRepair
) {
    /**
     * Settles what earlier sessions left on this device, which every sync has to run before it
     * reads a save.
     */
    suspend fun settleSaves() = saveNameRepair.repairOnce()

    suspend fun pushHeld() = heldSnapshots.pushAll()

    suspend fun handles(gameId: Long): Boolean = engine.isEligible(gameId)

    /**
     * Whether the game's live states under [emulatorId] come from its snapshot.
     */
    suspend fun placesStates(gameId: Long, emulatorId: String?): Boolean =
        emulatorId == EmulatorRegistry.BUILTIN_ID && engine.isEligible(gameId)

    suspend fun swapStatesToRunningCore(gameId: Long, emulatorId: String, channelName: String?) =
        engine.swapStatesToRunningCore(gameId, emulatorId, channelName)

    /**
     * The channel a play session's saves belong to. Older servers keep hardcore saves outside any
     * channel; on a snapshot server hardcore is a property of the snapshot, so the channel stays.
     */
    suspend fun sessionChannel(gameId: Long, isHardcore: Boolean, activeChannel: String?): String? =
        if (isHardcore && !handles(gameId)) null else activeChannel

    /**
     * The channel a launch syncs: the one asked for, else on a snapshot server the game's active
     * channel, since every channel syncs there. Older servers keep syncing autosave at launch.
     */
    suspend fun launchChannel(gameId: Long, requested: String?): String? =
        if (requested != null || !engine.isEligible(gameId)) requested
        else activeSaveRepository.getActiveChannel(gameId)

    suspend fun preLaunch(gameId: Long, emulatorId: String, channelName: String?): PreLaunchSyncResult? {
        if (!engine.isEligible(gameId)) return null
        return when (val result = engine.sync(gameId, emulatorId, channelName, pushesStates = false)) {
            SnapshotSyncResult.NotEligible, SnapshotSyncResult.Empty -> null
            SnapshotSyncResult.NoConnection -> PreLaunchSyncResult.NoConnection
            is SnapshotSyncResult.Conflict -> PreLaunchSyncResult.LocalModified(
                localSavePath = result.localSavePath.orEmpty(),
                serverTimestamp = timestampOf(result),
                channelName = channelName,
                snapshotConflict = true
            )
            is SnapshotSyncResult.Failed -> {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | pre-launch sync failed, launching the local save | ${result.reason}")
                PreLaunchSyncResult.LocalIsNewer
            }
            SnapshotSyncResult.UpToDate, is SnapshotSyncResult.Pushed, is SnapshotSyncResult.Applied,
            is SnapshotSyncResult.Branched, is SnapshotSyncResult.HardcoreDowngrade -> PreLaunchSyncResult.SnapshotSettled
        }
    }

    suspend fun upload(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        keepLocal: Boolean,
        isHardcore: Boolean
    ): SaveSyncResult? {
        if (!engine.isEligible(gameId)) return null
        val result = if (keepLocal) {
            engine.keepLocal(gameId, emulatorId, channelName, isHardcore)
        } else {
            engine.sync(gameId, emulatorId, channelName, isHardcore, placesServerSave = false)
        }
        return toSaveSyncResult(gameId, result)
    }

    /**
     * Sends states that changed without a save changing, including those of a game with no save.
     */
    suspend fun uploadStates(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): SaveSyncResult? {
        if (!engine.isEligible(gameId)) return null
        return toSaveSyncResult(gameId, engine.syncStates(gameId, emulatorId, channelName, isHardcore))
    }

    suspend fun approveHardcoreDowngrade(gameId: Long, emulatorId: String, channelName: String?): SaveSyncResult? {
        if (!engine.isEligible(gameId)) return null
        return toSaveSyncResult(gameId, engine.keepLocal(gameId, emulatorId, channelName, approveHardcoreDowngrade = true))
    }

    suspend fun uploadCached(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        cacheFile: File,
        onTopOfCurrent: Boolean,
        cacheId: Long?,
        approveHardcoreDowngrade: Boolean = false
    ): SaveSyncResult? {
        if (!engine.isEligible(gameId)) return null
        val pushed = engine.pushCached(
            gameId, emulatorId, channelName, cacheFile, onTopOfCurrent, cacheId,
            approveHardcoreDowngrade = approveHardcoreDowngrade
        )
        return toSaveSyncResult(gameId, pushed)
    }

    suspend fun download(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        placeOutsideChannel: Boolean = false
    ): SaveSyncResult? {
        if (!engine.isEligible(gameId)) return null
        val kept = engine.keepServer(gameId, emulatorId, channelName)
        if (kept == SnapshotSyncResult.Empty && placeOutsideChannel) return null
        return toSaveSyncResult(gameId, kept)
    }

    private fun toSaveSyncResult(gameId: Long, result: SnapshotSyncResult): SaveSyncResult? = when (result) {
        SnapshotSyncResult.NotEligible -> null
        SnapshotSyncResult.NoConnection -> SaveSyncResult.Error(SERVER_UNREACHABLE)
        SnapshotSyncResult.UpToDate, SnapshotSyncResult.Empty -> SaveSyncResult.Success(noOp = true)
        is SnapshotSyncResult.Pushed -> SaveSyncResult.Success()
        is SnapshotSyncResult.Branched -> SaveSyncResult.Success()
        is SnapshotSyncResult.Applied -> SaveSyncResult.Success()
        is SnapshotSyncResult.Conflict -> SaveSyncResult.Conflict(
            gameId = gameId,
            localTimestamp = Instant.now(),
            serverTimestamp = timestampOf(result),
            serverDeviceName = result.current?.device?.takeIf { it.isOwn }?.name
        )
        is SnapshotSyncResult.HardcoreDowngrade -> SaveSyncResult.Conflict(
            gameId = gameId,
            localTimestamp = Instant.now(),
            serverTimestamp = Instant.now(),
            isHardcoreDowngrade = true
        )
        is SnapshotSyncResult.Failed -> SaveSyncResult.Error(result.reason)
    }

    private fun timestampOf(result: SnapshotSyncResult.Conflict): Instant =
        result.current?.createdAt?.let { runCatching { SaveSyncApiClient.parseTimestamp(it) }.getOrNull() } ?: Instant.now()

    private companion object {
        const val TAG = "SnapshotSyncRouter"
        const val SERVER_UNREACHABLE = "the server could not be reached"
    }
}
