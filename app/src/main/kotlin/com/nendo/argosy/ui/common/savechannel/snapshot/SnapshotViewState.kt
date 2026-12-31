package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.annotation.StringRes
import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
import com.nendo.argosy.ui.components.TextEntryFocus
import java.time.Instant

sealed interface SnapshotDeviceUi {
    data object Unknown : SnapshotDeviceUi
    data object OtherUser : SnapshotDeviceUi
    data class Named(val name: String) : SnapshotDeviceUi
}

data class SnapshotTileUi(
    val channelId: String,
    val label: String,
    val thumbnailUrl: String?,
    val isOwn: Boolean,
    val isHardcore: Boolean,
    val isShared: Boolean,
    val ownerName: String?,
    val hasOnlyOlderSaves: Boolean,
    val isDeviceChannel: Boolean,
    val savedAt: String?,
    val device: SnapshotDeviceUi?,
    val saveCount: Int = 0,
    val hasSnapshot: Boolean = false
) {
    val hasSaves: Boolean get() = hasSnapshot || hasOnlyOlderSaves
    val holdsActiveSave: Boolean get() = isDeviceChannel && hasSaves
}

data class SnapshotCardUi(
    val key: String,
    val snapshotId: Long?,
    val saveId: Long?,
    val savedAt: String?,
    val device: SnapshotDeviceUi?,
    val fileName: String?,
    val thumbnailUrl: String?,
    val isCurrent: Boolean,
    val isBranch: Boolean,
    val isPinned: Boolean,
    val isHardcore: Boolean,
    val isArchival: Boolean = false,
    val isPublic: Boolean = false,
    val isActive: Boolean = false,
    val serverSaveId: Long? = saveId,
    val contentHash: String? = null
) {
    val isOlderClient: Boolean get() = snapshotId == null
}

/**
 * A save this device keeps, in the channel labelled [channelLabel]. [isOnServer] is false for one
 * RomM doesn't have.
 */
data class SnapshotDeviceSaveUi(
    val cacheId: Long,
    val channelLabel: String,
    val savedAt: Instant,
    val thumbnailUrl: String?,
    val contentHash: String?,
    val serverSaveId: Long?,
    val isActive: Boolean,
    val isHardcore: Boolean,
    val isOnServer: Boolean
) {
    fun isSameAs(card: SnapshotCardUi): Boolean =
        (serverSaveId != null && serverSaveId == card.serverSaveId) || (contentHash != null && contentHash == card.contentHash)
}

/**
 * The save in another channel that a channel started from.
 */
data class SnapshotForkUi(val channelId: String, val channelLabel: String, val card: SnapshotCardUi)

/**
 * The open list of a channel's saves, latest first. A fork row follows the first save once every
 * save is loaded.
 */
data class SnapshotPastSavesUi(
    val channelId: String,
    val label: String,
    val versionName: String? = null,
    val saveCount: Int = 0,
    val cards: List<SnapshotCardUi> = emptyList(),
    val fork: SnapshotForkUi? = null,
    val isLoading: Boolean = true,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasOlderFailed: Boolean = false,
    val focusIndex: Int = 0
) {
    val rowCount: Int get() = cards.size + if (fork != null) 1 else 0
    val focusedCard: SnapshotCardUi? get() = cards.getOrNull(focusIndex)
    val isForkFocused: Boolean get() = fork != null && focusIndex == cards.size
    val canLoadOlder: Boolean get() = hasMore && !isLoading && !isLoadingMore && !hasOlderFailed
}

data class SnapshotPickUi(val channelId: String, val cardKey: String)

sealed interface SnapshotOriginUi {
    val card: SnapshotCardUi

    data class Continues(override val card: SnapshotCardUi) : SnapshotOriginUi
    data class Forked(val channelLabel: String, override val card: SnapshotCardUi) : SnapshotOriginUi
}

data class SnapshotStateUi(val core: String, val slot: String, val thumbnailUrl: String?)

/**
 * One save in the panel beside the channels. [latest] is the channel's latest save when this is
 * another one, and [behindLatest] how many of the channel's own saves are newer.
 */
data class SnapshotPanelUi(
    val channelId: String,
    val card: SnapshotCardUi,
    val core: String? = null,
    val latest: SnapshotCardUi? = null,
    val behindLatest: Int = 0,
    val origin: SnapshotOriginUi? = null,
    val states: List<SnapshotStateUi> = emptyList()
)

data class SnapshotBackupUi(
    val source: SnapshotSaveSource,
    val fileName: String,
    val savedAt: String?,
    val thumbnailUrl: String?,
    val uncertainWith: String? = null
) {
    val key: String
        get() = when (source) {
            is SnapshotSaveSource.ServerSave -> "server_${source.saveId}"
            is SnapshotSaveSource.LocalCopy -> "local_${source.cacheId}"
        }
    val isOnDevice: Boolean get() = source is SnapshotSaveSource.LocalCopy
}

data class SnapshotCoreStatesUi(val core: String, val slots: List<String>)

enum class SnapshotDetailAction { ACTIVATE, FORK, COPY_OVER, PIN, UNPIN, SHARE, UNSHARE, MAKE_SNAPSHOT }

data class SnapshotDetailUi(
    val channelId: String,
    val channelLabel: String,
    val card: SnapshotCardUi,
    val parentId: Long?,
    val states: List<SnapshotCoreStatesUi>,
    val actions: List<SnapshotDetailAction>,
    val focusIndex: Int = 0
) {
    val focusedAction: SnapshotDetailAction? get() = actions.getOrNull(focusIndex)
    val hasActivate: Boolean get() = actions.firstOrNull() == SnapshotDetailAction.ACTIVATE
}

enum class SnapshotChannelAction(val isForSave: Boolean = false) {
    FORK_SAVE(isForSave = true),
    COPY_SAVE(isForSave = true),
    PIN_SAVE(isForSave = true),
    UNPIN_SAVE(isForSave = true),
    USE_ON_DEVICE,
    RENAME,
    SHARE,
    STOP_SHARING,
    DELETE
}

/**
 * The options of a channel, and of its save [card] when the menu was opened on one.
 */
data class SnapshotChannelMenuUi(
    val channelId: String,
    val label: String,
    val actions: List<SnapshotChannelAction>,
    val card: SnapshotCardUi? = null,
    val focusIndex: Int = 0
) {
    val focusedAction: SnapshotChannelAction? get() = actions.getOrNull(focusIndex)
}

data class SnapshotPickTargetUi(val channelId: String, val label: String)

sealed interface SnapshotCopySource {
    data class Snapshot(val snapshotId: Long) : SnapshotCopySource
    data class Backup(val save: SnapshotSaveSource) : SnapshotCopySource
}

enum class SnapshotCopyRow { THIS_DEVICE, NEW_CHANNEL }

data class SnapshotCopyPickerUi(
    val source: SnapshotCopySource,
    val targets: List<SnapshotPickTargetUi>,
    val canCreateChannel: Boolean = true,
    val focusIndex: Int = 0,
    val uncertainWith: String? = null
) {
    val leadingRows: List<SnapshotCopyRow>
        get() = buildList {
            if (source !is SnapshotCopySource.Backup) return@buildList
            if (source.save is SnapshotSaveSource.LocalCopy) add(SnapshotCopyRow.THIS_DEVICE)
            if (canCreateChannel) add(SnapshotCopyRow.NEW_CHANNEL)
        }
    val rowCount: Int get() = targets.size + leadingRows.size
    val focusedLeadingRow: SnapshotCopyRow? get() = leadingRows.getOrNull(focusIndex)
    val focusedTarget: SnapshotPickTargetUi? get() = targets.getOrNull(focusIndex - leadingRows.size)
}

enum class SnapshotLabelMode { NEW_CHANNEL, RENAME, FORK }

data class SnapshotLabelEntryUi(
    val mode: SnapshotLabelMode,
    val text: String = "",
    val channelId: String? = null,
    val snapshotId: Long? = null,
    val romFileId: Long? = null,
    val backup: SnapshotSaveSource? = null,
    @StringRes val error: Int? = null,
    val focus: TextEntryFocus = TextEntryFocus()
)

sealed interface SnapshotConfirmUi {
    data class Share(val channelId: String) : SnapshotConfirmUi
    data class Delete(
        val channelId: String,
        val label: String,
        val pinnedCount: Int,
        val olderSaveCount: Int
    ) : SnapshotConfirmUi
    data object HardcoreDowngrade : SnapshotConfirmUi
}

sealed interface SnapshotStop {
    data object Version : SnapshotStop
    data object Timeline : SnapshotStop
    data object NewChannel : SnapshotStop
    data object MineTiles : SnapshotStop
    data class Backup(val index: Int) : SnapshotStop
    data object CommunityTiles : SnapshotStop
    data object PanelButton : SnapshotStop
}

/**
 * [versionName] is set while the game has more than one version to choose from. With the panel's
 * button in focus, [panelStop] names the list its channel is in.
 */
data class SnapshotViewState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val hasNoMatchingFile: Boolean = false,
    val versionName: String? = null,
    val isBusy: Boolean = false,
    val showsTimeline: Boolean = false,
    val canCreateChannel: Boolean = false,
    val mine: List<SnapshotTileUi> = emptyList(),
    val backups: List<SnapshotBackupUi> = emptyList(),
    val community: List<SnapshotTileUi> = emptyList(),
    val onDevice: List<SnapshotDeviceSaveUi> = emptyList(),
    val stop:SnapshotStop = SnapshotStop.MineTiles,
    val panelStop: SnapshotStop = SnapshotStop.MineTiles,
    val panel: SnapshotPanelUi? = null,
    val picked: SnapshotPickUi? = null,
    val pastSaves: SnapshotPastSavesUi? = null,
    val mineIndex: Int = 0,
    val communityIndex: Int = 0,
    val detail: SnapshotDetailUi? = null,
    val channelMenu: SnapshotChannelMenuUi? = null,
    val copyPicker: SnapshotCopyPickerUi? = null,
    val labelEntry: SnapshotLabelEntryUi? = null,
    val confirm: SnapshotConfirmUi? = null
) {
    val stops: List<SnapshotStop>
        get() = buildList {
            if (versionName != null) add(SnapshotStop.Version)
            if (showsTimeline) add(SnapshotStop.Timeline)
            if (mine.isNotEmpty()) add(SnapshotStop.MineTiles)
            if (canCreateChannel) add(SnapshotStop.NewChannel)
            backups.indices.forEach { add(SnapshotStop.Backup(it)) }
            if (community.isNotEmpty()) add(SnapshotStop.CommunityTiles)
        }

    val hasOverlay: Boolean
        get() = detail != null || channelMenu != null || copyPicker != null ||
            labelEntry != null || confirm != null || pastSaves != null

    /**
     * The stop the list is on, which with the panel's button in focus is the channel behind it.
     */
    val listStop: SnapshotStop get() = if (stop == SnapshotStop.PanelButton) panelStop else stop

    val focusedTile: SnapshotTileUi?
        get() = when (listStop) {
            SnapshotStop.MineTiles -> mine.getOrNull(mineIndex)
            SnapshotStop.CommunityTiles -> community.getOrNull(communityIndex)
            else -> null
        }

    fun tile(channelId: String): SnapshotTileUi? =
        mine.firstOrNull { it.channelId == channelId } ?: community.firstOrNull { it.channelId == channelId }

    fun isStopFocused(candidate: SnapshotStop): Boolean = !hasOverlay && stop == candidate
}
