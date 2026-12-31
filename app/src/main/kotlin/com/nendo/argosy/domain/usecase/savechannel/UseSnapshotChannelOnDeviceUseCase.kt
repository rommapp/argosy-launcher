package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncEngine
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncResult
import com.nendo.argosy.data.sync.snapshot.SnapshotTarget
import com.nendo.argosy.util.Logger
import javax.inject.Inject

/**
 * Makes one save of a channel the version's active save on this device, the channel's latest when
 * none is named. The save, its states and the channel change together, or nothing does. The save
 * that was active is sent first, or only kept in the history when RomM has moved on without it.
 */
class UseSnapshotChannelOnDeviceUseCase @Inject constructor(
    private val activeSaveRepository: ActiveSaveRepository,
    private val activateSaveChannel: ActivateSaveChannelUseCase,
    private val channelService: SnapshotChannelService,
    private val engine: SnapshotSyncEngine,
    private val versionSaveHandover: VersionSaveHandover
) {
    suspend operator fun invoke(
        version: SaveVersion,
        emulatorId: String,
        romFileId: Long,
        channel: RomMChannel,
        snapshotId: Long? = null
    ): SnapshotActionResult {
        val previous = activeSaveRepository.getActiveChannel(version)
        keepBefore(version, emulatorId, previous)?.let { return it }

        val argosyChannel = channelService.argosyChannelOf(channel)
        val target = SnapshotTarget(argosyChannel, channel.id, snapshotId)
        val applied = engine.switchTo(version, emulatorId, target) { activateSaveChannel.alongsideSnapshot(version, it) }
        if (applied == SnapshotSyncResult.Empty && argosyChannel != previous) {
            activateSaveChannel(version, argosyChannel)
            channelService.rememberDeviceChannel(version, argosyChannel, channel.id, romFileId)
        }
        return outcomeOf(version, "apply of ${snapshotId ?: channel.id}", applied) ?: SnapshotActionResult.Done
    }

    private suspend fun keepBefore(version: SaveVersion, emulatorId: String, previous: String?): SnapshotActionResult? {
        var hasOwnSave = true
        val handedOver = versionSaveHandover.beforeLaunch(version) { _, _ ->
            hasOwnSave = false
            true
        }
        if (handedOver == VersionSaveHandover.Outcome.FAILED) {
            return failed(version, "keeping another version's save", "it could not be cached", SnapshotFailure.UNKNOWN)
        }
        if (!hasOwnSave) return null
        val synced = engine.sync(version, emulatorId, previous, placesServerSave = false)
        val hasNothingToKeep = (synced as? SnapshotSyncResult.Failed)?.failure == SnapshotFailure.NO_SAVE_HERE
        val staysHere = synced is SnapshotSyncResult.Conflict
        if (staysHere) Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${version.gameId} | the save before differs from RomM's, kept on this device only")
        return if (hasNothingToKeep || staysHere) null else outcomeOf(version, "sync of the previous channel", synced)
    }

    private fun outcomeOf(version: SaveVersion, step: String, result: SnapshotSyncResult): SnapshotActionResult? = when (result) {
        is SnapshotSyncResult.Conflict -> SnapshotActionResult.Stale
        is SnapshotSyncResult.HardcoreDowngrade -> SnapshotActionResult.HardcoreDowngrade
        is SnapshotSyncResult.Failed -> failed(version, step, result.reason, result.failure ?: SnapshotFailure.UNKNOWN)
        SnapshotSyncResult.NoConnection -> SnapshotActionResult.Offline
        SnapshotSyncResult.NotMatched, SnapshotSyncResult.NotEligible ->
            failed(version, step, "RomM has no file for the version", SnapshotFailure.NOT_MATCHED)
        SnapshotSyncResult.UpToDate, SnapshotSyncResult.Empty, is SnapshotSyncResult.Pushed,
        is SnapshotSyncResult.Branched, is SnapshotSyncResult.Applied -> null
    }

    private fun failed(version: SaveVersion, step: String, reason: String, failure: SnapshotFailure): SnapshotActionResult {
        Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${version.gameId} | $step failed: $reason")
        return SnapshotActionResult.Failed(failure)
    }

    private companion object {
        const val TAG = "UseSnapshotChannelOnDevice"
    }
}
