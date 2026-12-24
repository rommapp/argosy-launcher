package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncEngine
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncResult
import com.nendo.argosy.util.Logger
import javax.inject.Inject

class UseSnapshotChannelOnDeviceUseCase @Inject constructor(
    private val activeSaveRepository: ActiveSaveRepository,
    private val activateSaveChannel: ActivateSaveChannelUseCase,
    private val channelService: SnapshotChannelService,
    private val engine: SnapshotSyncEngine
) {
    suspend operator fun invoke(
        version: SaveVersion,
        emulatorId: String,
        romFileId: Long,
        channel: RomMChannel,
        snapshotId: Long? = null
    ): SnapshotActionResult {
        val gameId = version.gameId
        val previous = activeSaveRepository.getActiveChannel(version)
        when (val synced = engine.sync(version, emulatorId, previous)) {
            is SnapshotSyncResult.Conflict -> return SnapshotActionResult.Stale
            is SnapshotSyncResult.HardcoreDowngrade -> return SnapshotActionResult.HardcoreDowngrade
            is SnapshotSyncResult.Failed -> return failed(gameId, "sync of the previous channel", synced.reason)
            else -> Unit
        }
        val argosyChannel = channelService.argosyChannelOf(channel)
        if (argosyChannel != previous) {
            activateSaveChannel(version, argosyChannel)
            channelService.rememberDeviceChannel(version, argosyChannel, channel.id, romFileId)
        }
        val applied = if (snapshotId != null) {
            engine.restoreLocally(version, emulatorId, argosyChannel, snapshotId)
        } else {
            engine.keepServer(version, emulatorId, argosyChannel)
        }
        return when (applied) {
            is SnapshotSyncResult.Failed -> failed(gameId, "apply of ${snapshotId ?: channel.id}", applied.reason)
            else -> SnapshotActionResult.Done
        }
    }

    private fun failed(gameId: Long, step: String, reason: String): SnapshotActionResult {
        Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | $step failed: $reason")
        return SnapshotActionResult.Failed(SnapshotFailure.UNKNOWN)
    }

    private companion object {
        const val TAG = "UseSnapshotChannelOnDevice"
    }
}
