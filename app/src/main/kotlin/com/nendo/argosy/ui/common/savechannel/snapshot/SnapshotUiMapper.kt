package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotDevice
import com.nendo.argosy.data.sync.snapshot.CachedSave
import com.nendo.argosy.data.sync.snapshot.LocalSaveCopy
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelEntry
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
import com.nendo.argosy.data.sync.snapshot.SnapshotStates
import com.nendo.argosy.data.sync.snapshot.StateBanks
import java.io.File
import kotlin.math.abs

private const val FRAME_WITHIN_MS = 10 * 60_000L

class SnapshotUiMapper(
    private val mediaUrl: (String?) -> String?,
    private val localThumb: (Long) -> String? = { null }
) {

    private fun snapshotThumb(snapshot: RomMSnapshot?, serverPath: String?): String? =
        snapshot?.id?.let(localThumb) ?: mediaUrl(serverPath)

    fun tile(entry: SnapshotChannelEntry, deviceChannelId: String?): SnapshotTileUi {
        val channel = entry.channel
        val current = channel.current
        val newestOlder = entry.olderClientSaves.firstOrNull()
        return SnapshotTileUi(
            channelId = channel.id,
            label = channel.label,
            thumbnailUrl = snapshotThumb(
                current,
                current?.thumbnail?.downloadPath
                    ?: current?.save?.screenshot?.downloadPath
                    ?: newestOlder?.screenshot?.downloadPath
            ),
            isOwn = channel.isOwn,
            isHardcore = channel.isHardcore,
            isShared = channel.isPublic,
            ownerName = channel.ownerUsername,
            hasOnlyOlderSaves = current == null && entry.olderClientSaves.isNotEmpty(),
            isDeviceChannel = channel.id == deviceChannelId,
            savedAt = current?.createdAt ?: newestOlder?.updatedAt,
            device = current?.let { device(it.device) },
            saveCount = maxOf(channel.snapshotCount, if (current == null) 0 else 1) + entry.olderClientSaves.size,
            hasSnapshot = current != null
        )
    }

    fun backup(save: RomMSave): SnapshotBackupUi =
        SnapshotBackupUi(
            source = SnapshotSaveSource.ServerSave(save.id),
            fileName = save.fileName,
            savedAt = save.updatedAt,
            thumbnailUrl = mediaUrl(save.screenshot?.downloadPath)
        )

    private fun localBackup(copy: LocalSaveCopy): SnapshotBackupUi =
        SnapshotBackupUi(
            source = SnapshotSaveSource.LocalCopy(copy.cacheId),
            fileName = copy.fileName,
            savedAt = copy.cachedAt.toString(),
            thumbnailUrl = null,
            uncertainWith = copy.uncertainWith
        )

    fun snapshotCard(snapshot: RomMSnapshot, channel: RomMChannel, activeSnapshotId: Long? = null): SnapshotCardUi =
        SnapshotCardUi(
            key = "s-${snapshot.id}",
            snapshotId = snapshot.id,
            saveId = null,
            savedAt = snapshot.createdAt,
            device = device(snapshot.device),
            fileName = snapshot.save?.fileName,
            thumbnailUrl = snapshotThumb(snapshot, snapshot.thumbnail?.downloadPath ?: snapshot.save?.screenshot?.downloadPath),
            isCurrent = snapshot.id == channel.currentSnapshotId,
            isBranch = snapshot.isBranch,
            isPinned = snapshot.isPinned,
            isHardcore = snapshot.isHardcore,
            isArchival = snapshot.isArchival,
            isPublic = snapshot.isPublic,
            isActive = snapshot.id == activeSnapshotId,
            serverSaveId = snapshot.save?.id,
            contentHash = snapshot.save?.contentHash
        )

    fun olderSaveCard(save: RomMSave): SnapshotCardUi =
        SnapshotCardUi(
            key = "l-${save.id}",
            snapshotId = null,
            saveId = save.id,
            savedAt = save.updatedAt,
            device = null,
            fileName = save.fileName,
            thumbnailUrl = mediaUrl(save.screenshot?.downloadPath),
            isCurrent = false,
            isBranch = false,
            isPinned = false,
            isHardcore = false,
            contentHash = save.contentHash
        )

    /**
     * [saves] as the view shows them. [frame] is the picture taken as the save in play was written.
     */
    fun onDevice(saves: List<CachedSave>, frame: File?): List<SnapshotDeviceSaveUi> = saves.map { save ->
        SnapshotDeviceSaveUi(
            cacheId = save.cacheId,
            channelLabel = save.channelLabel,
            savedAt = save.cachedAt,
            thumbnailUrl = frame?.takeIf { save.isActive && isFrameOf(save, it) }?.absolutePath,
            contentHash = save.contentHash,
            serverSaveId = save.serverSaveId,
            isActive = save.isActive,
            isHardcore = save.isHardcore,
            isOnServer = save.isOnServer
        )
    }

    private fun isFrameOf(save: CachedSave, frame: File): Boolean =
        frame.isFile && abs(frame.lastModified() - save.cachedAt.toEpochMilli()) < FRAME_WITHIN_MS

    fun cards(entry: SnapshotChannelEntry, history: List<RomMSnapshot>, activeSnapshotId: Long? = null): List<SnapshotCardUi> =
        history.map { snapshotCard(it, entry.channel, activeSnapshotId) } + entry.olderClientSaves.map(::olderSaveCard)

    /**
     * The states [snapshot] holds with their pictures, each core's automatic one first.
     */
    fun stateThumbs(snapshot: RomMSnapshot): List<SnapshotStateUi> =
        StateBanks.allOf(snapshot).entries.sortedBy { it.key }.flatMap { (core, slots) ->
            slots.entries
                .sortedWith(compareBy({ it.key != SnapshotStates.AUTO_SLOT }, { it.key.toIntOrNull() ?: Int.MAX_VALUE }))
                .map { (slot, state) -> SnapshotStateUi(core, slot, mediaUrl(state.screenshot?.downloadPath)) }
        }

    fun states(snapshot: RomMSnapshot): List<SnapshotCoreStatesUi> =
        StateBanks.allOf(snapshot).entries
            .sortedBy { it.key }
            .map { (core, slots) -> SnapshotCoreStatesUi(core, slots.keys.toList()) }

    fun applyLibrary(
        state: SnapshotViewState,
        library: SnapshotLibrary,
        localCopies: List<LocalSaveCopy> = emptyList()
    ): SnapshotViewState {
        val mine = library.mine.map { tile(it, library.deviceChannelId) }
        val community = library.community.map { tile(it, library.deviceChannelId) }
        val channelIds = (mine + community).map { it.channelId }.toSet()
        val next = state.copy(
            isLoading = false,
            loadFailed = false,
            hasNoMatchingFile = false,
            canCreateChannel = true,
            mine = mine,
            backups = localCopies.map(::localBackup) + library.backups.map(::backup),
            community = community,
            pastSaves = state.pastSaves?.takeIf { it.channelId in channelIds },
            picked = state.picked?.takeIf { it.channelId in channelIds },
            mineIndex = state.mineIndex.coerceIn(0, (mine.size - 1).coerceAtLeast(0)),
            communityIndex = state.communityIndex.coerceIn(0, (community.size - 1).coerceAtLeast(0))
        )
        return next.copy(stop = SnapshotFocus.clampStop(next, state.stop))
    }

    private fun device(device: RomMSnapshotDevice?): SnapshotDeviceUi {
        if (device == null) return SnapshotDeviceUi.Unknown
        if (!device.isOwn) return SnapshotDeviceUi.OtherUser
        return (device.name ?: device.client)?.let { SnapshotDeviceUi.Named(it) } ?: SnapshotDeviceUi.Unknown
    }
}
