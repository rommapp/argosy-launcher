package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.common.savechannel.SaveChannelState
import com.nendo.argosy.ui.common.savechannel.SaveHistoryItem
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotCardUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotDeviceUi
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewState
import com.nendo.argosy.ui.common.savechannel.snapshot.instantOf
import java.time.Instant

/**
 * What the drawer under the games shows: a game's saves, or its screenshots when it has none here.
 */
enum class RetroDrawerPage { LOADING, SAVES, FAILED, PREVIEW }

data class RetroChannel(val key: String, val label: String, val isShared: Boolean = false)

/**
 * One save of a channel. [snapshotId] is null for a save from before channels, and
 * [historyIndex] is its place in the list of a server without them.
 */
data class RetroSave(
    val key: String,
    val picture: String? = null,
    val device: SnapshotDeviceUi? = null,
    val savedAt: Instant? = null,
    val isLatest: Boolean = false,
    val isActive: Boolean = false,
    val isPinned: Boolean = false,
    val isHardcore: Boolean = false,
    val snapshotId: Long? = null,
    val historyIndex: Int? = null
)

data class RetroSaves(
    val channels: List<RetroChannel> = emptyList(),
    val channelIndex: Int = 0,
    val saves: List<RetroSave> = emptyList(),
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val hasFailed: Boolean = false,
    val usesSnapshots: Boolean = false
) {
    val channel: RetroChannel? get() = channels.getOrNull(channelIndex)
    val isEmpty: Boolean get() = !isLoading && !hasFailed && channels.isEmpty()
}

/**
 * The open drawer of game [gameId]. [asksToReplace] is set while it waits for a yes to put an older
 * save on the device.
 */
data class RetroDrawer(
    val gameId: Long,
    val page: RetroDrawerPage = RetroDrawerPage.LOADING,
    val saves: RetroSaves = RetroSaves(),
    val saveIndex: Int = 0,
    val asksToReplace: Boolean = false,
    val shots: List<String> = emptyList(),
    val shotIndex: Int = 0,
    val sizeBytes: Long? = null
) {
    val save: RetroSave? get() = saves.saves.getOrNull(saveIndex)

    /**
     * Whether the save under the cursor can be played from here. One from before channels can only
     * be brought over on the game page.
     */
    val canCarryOn: Boolean
        get() = save?.let { it.isActive || it.snapshotId != null || !saves.usesSnapshots } == true
}

fun retroSaves(state: SaveChannelState): RetroSaves =
    state.snapshot?.let(::snapshotSaves) ?: slotSaves(state)

private fun snapshotSaves(view: SnapshotViewState): RetroSaves {
    val tiles = (view.mine + view.community).filter { it.hasSaves }
    val open = view.pastSaves
    return RetroSaves(
        channels = tiles.map { RetroChannel(it.channelId, it.label, it.isShared || !it.isOwn) },
        channelIndex = tiles.indexOfFirst { it.channelId == (open?.channelId ?: view.focusedTile?.channelId) }.coerceAtLeast(0),
        saves = open?.cards.orEmpty().map(::snapshotSave),
        isLoading = view.isLoading || (tiles.isNotEmpty() && open?.isLoading != false),
        isBusy = view.isBusy,
        hasFailed = view.loadFailed,
        usesSnapshots = true
    )
}

private fun snapshotSave(card: SnapshotCardUi) = RetroSave(
    key = card.key,
    picture = card.thumbnailUrl,
    device = card.device,
    savedAt = card.savedAt?.let(::instantOf),
    isLatest = card.isCurrent,
    isActive = card.isActive,
    isPinned = card.isPinned,
    isHardcore = card.isHardcore,
    snapshotId = card.snapshotId
)

private fun slotSaves(state: SaveChannelState): RetroSaves {
    val slots = retroSlotIndexes(state).map { state.saveSlots[it] }
    val focused = state.focusedSlot
    return RetroSaves(
        channels = slots.map { RetroChannel(it.slotKey, it.displayName) },
        channelIndex = slots.indexOfFirst { it.slotKey == focused?.slotKey }.coerceAtLeast(0),
        saves = state.saveHistory.mapIndexed(::slotSave),
        isLoading = state.isLoading || (slots.isEmpty() && state.isLoadingServer),
        isBusy = state.isSyncing
    )
}

/**
 * The places in the slot list of the slots that hold saves.
 */
fun retroSlotIndexes(state: SaveChannelState): List<Int> = state.saveSlots.indices.filter { index ->
    state.saveSlots[index].let { it.saveCount > 0 && !it.isCreateAction && !it.isMigrationCandidate }
}

private fun slotSave(index: Int, item: SaveHistoryItem) = RetroSave(
    key = item.historyKey,
    savedAt = Instant.ofEpochMilli(item.timestamp),
    isLatest = item.isLatest,
    isActive = item.isActiveRestorePoint,
    isHardcore = item.isHardcore,
    historyIndex = index
)
