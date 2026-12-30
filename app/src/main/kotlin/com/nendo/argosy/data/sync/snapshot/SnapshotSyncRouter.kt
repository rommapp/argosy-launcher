package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.PreLaunchSyncResult
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncFailure
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveNameRepair
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.util.Logger
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands every save to [SnapshotSyncEngine] when the server speaks the snapshot API, translating
 * the outcome into what the save sync facade returns. Each call answers null when the server
 * doesn't, or has no file for the version.
 */
@Singleton
class SnapshotSyncRouter @Inject constructor(
    private val engine: SnapshotSyncEngine,
    private val activeSaveRepository: ActiveSaveRepository,
    private val heldSnapshots: HeldSnapshots,
    private val saveNameRepair: SaveNameRepair
) {
    /**
     * Settles what earlier sessions left on this device for the whole library. A sync of many games
     * runs it before it reads a save; a launch settles only its own game.
     */
    suspend fun settleSaves() = saveNameRepair.repairOnce()

    suspend fun pushHeld() = heldSnapshots.pushAll()

    suspend fun handles(version: SaveVersion): Boolean = engine.isEligible(version)

    suspend fun cacheCurrent(version: SaveVersion, channelName: String?): Boolean = engine.cacheCurrent(version, channelName)

    /**
     * Whether the version's live states under [emulatorId] come from its snapshot.
     */
    suspend fun placesStates(version: SaveVersion, emulatorId: String?): Boolean =
        emulatorId == EmulatorRegistry.BUILTIN_ID && engine.isEligible(version)

    suspend fun swapStatesToRunningCore(version: SaveVersion, emulatorId: String, channelName: String?) =
        engine.swapStatesToRunningCore(version, emulatorId, channelName)

    /**
     * The channel a play session's saves belong to. Older servers keep hardcore saves outside any
     * channel; on a snapshot server hardcore is a property of the snapshot, so the channel stays.
     */
    suspend fun sessionChannel(version: SaveVersion, isHardcore: Boolean, activeChannel: String?): String? =
        if (isHardcore && !handles(version)) null else activeChannel

    /**
     * The channel a launch syncs: the one asked for, else on a snapshot server the version's active
     * channel, since every channel syncs there. Older servers keep syncing autosave at launch.
     */
    suspend fun launchChannel(version: SaveVersion, requested: String?): String? =
        if (requested != null || !engine.isEligible(version)) requested
        else activeSaveRepository.getActiveChannel(version)

    suspend fun preLaunch(version: SaveVersion, emulatorId: String, channelName: String?): PreLaunchSyncResult? {
        val gameId = version.gameId
        if (!engine.isEligible(version)) return null
        return when (val result = engine.sync(version, emulatorId, channelName, pushesStates = false)) {
            SnapshotSyncResult.NotEligible, SnapshotSyncResult.Empty -> null
            SnapshotSyncResult.NoConnection -> PreLaunchSyncResult.NoConnection
            SnapshotSyncResult.NotMatched -> {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | RomM has no file for $version, launching the local save")
                PreLaunchSyncResult.LocalIsNewer
            }
            is SnapshotSyncResult.Conflict -> PreLaunchSyncResult.LocalModified(
                localSavePath = result.localSavePath.orEmpty(),
                serverTimestamp = timestampOf(result),
                channelName = channelName,
                snapshotConflict = true
            )
            is SnapshotSyncResult.Failed -> if (result.failure == SnapshotFailure.NOT_PLACED) {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | the server's save was not placed, asking how to launch | ${result.reason}")
                PreLaunchSyncResult.LocalModified(
                    localSavePath = "",
                    serverTimestamp = Instant.now(),
                    channelName = channelName,
                    restoreFailed = true
                )
            } else {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | pre-launch sync failed, launching the local save | ${result.reason}")
                PreLaunchSyncResult.LocalIsNewer
            }
            SnapshotSyncResult.UpToDate, is SnapshotSyncResult.Pushed, is SnapshotSyncResult.Applied,
            is SnapshotSyncResult.Branched, is SnapshotSyncResult.HardcoreDowngrade -> PreLaunchSyncResult.SnapshotSettled
        }
    }

    /**
     * Brings one channel in step both ways at the player's request, never choosing between two
     * saves that both changed.
     */
    suspend fun syncNow(version: SaveVersion, emulatorId: String, channelName: String?): SnapshotSyncResult =
        engine.sync(version, emulatorId, channelName)

    suspend fun upload(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        keepLocal: Boolean,
        isHardcore: Boolean
    ): SaveSyncResult? {
        if (!engine.isEligible(version)) return null
        val result = if (keepLocal) {
            engine.keepLocal(version, emulatorId, channelName, isHardcore)
        } else {
            engine.sync(version, emulatorId, channelName, isHardcore, placesServerSave = false)
        }
        return toSaveSyncResult(version, result)
    }

    /**
     * Sends states that changed without a save changing, including those of a game with no save.
     */
    suspend fun uploadStates(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): SaveSyncResult? {
        if (!engine.isEligible(version)) return null
        return toSaveSyncResult(version, engine.syncStates(version, emulatorId, channelName, isHardcore))
    }

    suspend fun approveHardcoreDowngrade(version: SaveVersion, emulatorId: String, channelName: String?): SaveSyncResult? {
        if (!engine.isEligible(version)) return null
        return toSaveSyncResult(version, engine.keepLocal(version, emulatorId, channelName, approveHardcoreDowngrade = true))
    }

    suspend fun uploadCached(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        cacheFile: File,
        onTopOfCurrent: Boolean,
        cacheId: Long?,
        approveHardcoreDowngrade: Boolean = false
    ): SaveSyncResult? {
        if (!engine.isEligible(version)) return null
        val pushed = engine.pushCached(
            version, emulatorId, channelName, cacheFile, onTopOfCurrent, cacheId,
            approveHardcoreDowngrade = approveHardcoreDowngrade
        )
        return toSaveSyncResult(version, pushed)
    }

    suspend fun download(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        placeOutsideChannel: Boolean = false
    ): SaveSyncResult? {
        if (!engine.isEligible(version)) return null
        val kept = engine.keepServer(version, emulatorId, channelName)
        if (kept == SnapshotSyncResult.Empty && placeOutsideChannel) return null
        return toSaveSyncResult(version, kept)
    }

    private fun toSaveSyncResult(version: SaveVersion, result: SnapshotSyncResult): SaveSyncResult? = when (result) {
        SnapshotSyncResult.NotEligible -> null
        SnapshotSyncResult.NoConnection -> SaveSyncResult.Error(SERVER_UNREACHABLE, SaveSyncFailure.SERVER_UNREACHABLE)
        SnapshotSyncResult.NotMatched -> SaveSyncResult.Error(NO_MATCHING_FILE, SaveSyncFailure.NO_MATCHING_FILE)
        SnapshotSyncResult.UpToDate, SnapshotSyncResult.Empty -> SaveSyncResult.Success(noOp = true)
        is SnapshotSyncResult.Pushed -> SaveSyncResult.Success()
        is SnapshotSyncResult.Branched -> SaveSyncResult.Success()
        is SnapshotSyncResult.Applied -> SaveSyncResult.Success()
        is SnapshotSyncResult.Conflict -> SaveSyncResult.Conflict(
            gameId = version.gameId,
            localTimestamp = Instant.now(),
            serverTimestamp = timestampOf(result),
            serverDeviceName = result.current?.device?.takeIf { it.isOwn }?.name
        )
        is SnapshotSyncResult.HardcoreDowngrade -> SaveSyncResult.Conflict(
            gameId = version.gameId,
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
        const val NO_MATCHING_FILE = "RomM has no file that matches this one"
    }
}
