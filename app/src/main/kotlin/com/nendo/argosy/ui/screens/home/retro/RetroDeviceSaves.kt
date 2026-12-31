package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotDeviceSaveUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotPastSavesUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import java.time.Instant

private const val LOCAL_KEY = "local:"

/**
 * Whether this names a channel that only this device has.
 */
val RetroChannel.isLocalOnly: Boolean get() = key.startsWith(LOCAL_KEY)

private fun localKey(label: String) = LOCAL_KEY + label.lowercase()

/**
 * The channels this device keeps saves of that RomM doesn't list, the one in play first.
 */
fun localChannels(view: SnapshotViewState): List<RetroChannel> {
    if (view.isLoading) return emptyList()
    val known = view.mine.filter { it.hasSaves }.map { it.label.lowercase() }
    return view.onDevice
        .filter { it.channelLabel.lowercase() !in known }
        .sortedByDescending { it.isActive }
        .distinctBy { it.channelLabel.lowercase() }
        .map { RetroChannel(localKey(it.channelLabel), it.channelLabel) }
}

/**
 * The saves of [channel], newest first: the ones RomM listed in [open], and the ones only this
 * device has among them. A save RomM has but hasn't listed is held back until its list ends or
 * can't be reached.
 */
fun savesOf(channel: RetroChannel, open: SnapshotPastSavesUi?, onDevice: List<SnapshotDeviceSaveUi>): List<RetroSave> {
    val listed = open?.cards.orEmpty()
    val listIsWhole = channel.isLocalOnly || (open != null && !open.isLoading && (!open.hasMore || open.hasOlderFailed))
    val extra = onDevice.filter { save ->
        save.channelLabel.equals(channel.label, ignoreCase = true) && (!save.isOnServer || listIsWhole) && listed.none(save::isSameAs)
    }
    val playsExtra = extra.any { it.isActive }
    val merged = listed.map(::snapshotSave).toMutableList()
    extra.sortedByDescending { it.savedAt }.forEach { save ->
        val older = merged.indexOfFirst { (it.savedAt ?: Instant.MAX) < save.savedAt }
        merged.add(if (older < 0) merged.size else older, deviceSave(save))
    }
    val newestUnsent = merged.indexOfFirst { it.cacheId != null && !it.isOnServer }
    return merged.mapIndexed { index, save ->
        save.copy(
            isActive = save.isActive && (save.cacheId != null || !playsExtra),
            isLatest = save.isLatest && (newestUnsent < 0 || index < newestUnsent)
        )
    }
}

private fun deviceSave(save: SnapshotDeviceSaveUi) = RetroSave(
    key = "d-${save.cacheId}",
    picture = save.thumbnailUrl,
    savedAt = save.savedAt,
    isActive = save.isActive,
    isHardcore = save.isHardcore,
    cacheId = save.cacheId,
    isOnServer = save.isOnServer
)
