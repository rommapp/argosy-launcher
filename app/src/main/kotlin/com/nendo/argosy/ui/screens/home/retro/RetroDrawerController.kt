package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.data.local.entity.inDisplayOrder
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.common.savechannel.SaveChannelState
import com.nendo.argosy.ui.screens.gamedetail.delegates.SaveManagementDelegate
import com.nendo.argosy.ui.screens.home.HomeGameUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The drawer under the 16-bit Home's games. Its saves are the save manager's own, opened for the
 * game while the drawer is, so every action here is the one the game page has.
 */
class RetroDrawerController @Inject constructor(
    private val saves: SaveManagementDelegate,
    private val gameRepository: GameRepository,
    private val counts: RetroSaveCounts
) {
    private val channels get() = saves.saveChannelDelegate
    private val _drawer = MutableStateFlow<RetroDrawer?>(null)
    val drawer: StateFlow<RetroDrawer?> = _drawer.asStateFlow()

    /**
     * How many saves each game's channel holds, for the games asked about.
     */
    val saveCounts: StateFlow<Map<Long, Int>> get() = counts.counts

    private var watchJob: Job? = null
    private var shotsJob: Job? = null

    fun countSaves(scope: CoroutineScope, gameIds: List<Long>) = counts.request(scope, gameIds)

    fun recountSaves() = counts.forgetAll()

    /**
     * Opens on [game]'s saves. A game with none, or one that isn't [showsSaves], opens on its preview.
     */
    fun open(scope: CoroutineScope, game: HomeGameUi, showsSaves: Boolean) {
        close()
        val page = if (showsSaves) RetroDrawerPage.LOADING else RetroDrawerPage.PREVIEW
        _drawer.value = RetroDrawer(gameId = game.id, page = page)
        shotsJob = scope.launch { loadPreview(game.id) }
        if (!showsSaves) return
        watchJob = scope.launch {
            saves.showSaveCacheDialog(this, game.id, activeChannel = null) { showPage(RetroDrawerPage.PREVIEW) }
            channels.state.collect { state -> if (state.gameId == game.id && state.isVisible) follow(scope, state) }
        }
    }

    private suspend fun loadPreview(gameId: Long) {
        val (shots, size) = withContext(Dispatchers.IO) {
            val rows = gameRepository.getScreenshotsWithGallery(gameId).inDisplayOrder()
            rows.map { it.cachedPath ?: it.sourceUrl } to gameRepository.getById(gameId)?.fileSizeBytes
        }
        _drawer.update { it?.takeIf { open -> open.gameId == gameId }?.copy(shots = shots, sizeBytes = size) ?: it }
    }

    private fun showPage(page: RetroDrawerPage) = _drawer.update { it?.copy(page = page) }

    private fun follow(scope: CoroutineScope, state: SaveChannelState) {
        val view = state.snapshot
        val inPlay = view?.let(::localChannels)?.firstOrNull { local -> view.onDevice.any { it.isActive && it.channelLabel == local.label } }
        if (_drawer.value?.saves?.channels?.isEmpty() == true && inPlay != null) {
            _drawer.update { it?.copy(localChannel = inPlay.key) }
        }
        val next = retroSaves(state, _drawer.value?.localChannel)
        val first = next.channel
        if (view != null && !view.isLoading && !view.isBusy && view.pastSaves == null && first?.isLocalOnly == false) {
            channels.snapshotDelegate.openChannel(scope, first.key)
            return
        }
        _drawer.update { it?.showing(next) }
    }

    fun close() {
        watchJob?.cancel()
        shotsJob?.cancel()
        val open = _drawer.value ?: return
        _drawer.value = null
        channels.closeFor(open.gameId)
        counts.forget(open.gameId)
    }

    /**
     * Moves along the saves, or the screenshots on the preview. False at either end.
     */
    fun move(scope: CoroutineScope, delta: Int): Boolean {
        val open = _drawer.value ?: return false
        if (open.asksToReplace) return false
        val onPreview = open.page == RetroDrawerPage.PREVIEW
        val target = (if (onPreview) open.shotIndex else open.saveIndex) + delta
        val last = if (onPreview) open.shots.lastIndex else open.saves.saves.lastIndex
        if (target !in 0..last) return false
        _drawer.value = if (onPreview) open.copy(shotIndex = target) else open.copy(saveIndex = target)
        if (!onPreview && target >= last - LOAD_AHEAD) channels.snapshotDelegate.loadOlderPastSaves(scope, isAtEnd = true)
        return true
    }

    /**
     * Puts the cursor on [place] for a tap. True when it was there already.
     */
    fun focus(scope: CoroutineScope, place: Int): Boolean {
        val open = _drawer.value ?: return false
        val from = if (open.page == RetroDrawerPage.PREVIEW) open.shotIndex else open.saveIndex
        if (place != from) move(scope, place - from)
        return place == from && open.page == RetroDrawerPage.SAVES
    }

    fun turnChannel(scope: CoroutineScope, delta: Int): Boolean {
        val open = _drawer.value ?: return false
        val all = open.saves.channels
        if (open.page != RetroDrawerPage.SAVES || open.asksToReplace || open.saves.isBusy || all.size < 2) return false
        val index = (open.saves.channelIndex + delta).mod(all.size)
        val target = all[index]
        _drawer.value = open.copy(saveIndex = 0, localChannel = target.key.takeIf { target.isLocalOnly })
        if (target.isLocalOnly) {
            follow(scope, channels.state.value)
        } else if (open.saves.usesSnapshots) {
            channels.snapshotDelegate.openChannel(scope, target.key)
            follow(scope, channels.state.value)
        } else {
            channels.setSlotIndex(retroSlotIndexes(channels.state.value)[index])
        }
        return true
    }

    /**
     * Goes on from the save under the cursor. [play] runs once it is the one on this device, unless
     * the drawer was closed by then. False when that save can't be used from here.
     */
    fun carryOn(scope: CoroutineScope, play: () -> Unit): Boolean {
        val open = _drawer.value ?: return false
        val onReady = { if (_drawer.value?.gameId == open.gameId) play() }
        val save = open.save?.takeIf { open.page == RetroDrawerPage.SAVES && !open.saves.isBusy } ?: return false
        val channel = open.saves.channel ?: return false
        when {
            save.isActive -> onReady()
            save.snapshotId != null -> channels.snapshotDelegate.useSave(scope, channel.key, save.snapshotId) { onReady() }
            save.cacheId != null -> channels.snapshotDelegate.useDeviceSave(scope, save.cacheId) { onReady() }
            save.historyIndex == null || open.saves.usesSnapshots -> return false
            !open.asksToReplace -> _drawer.value = open.copy(asksToReplace = true)
            else -> return restore(scope, save.historyIndex, onReady)
        }
        return true
    }

    private fun restore(scope: CoroutineScope, index: Int, onReady: () -> Unit): Boolean {
        val emulatorId = channels.state.value.emulatorId ?: return false
        channels.focusHistoryColumn()
        channels.setHistoryIndex(index)
        channels.confirmSelection(scope, emulatorId, onSaveStatusChanged = {})
        val picked = channels.state.value.restoreSelectedEntry
        if (picked == null || picked.uncertainWith != null) {
            channels.dismissRestoreConfirmation()
            return false
        }
        _drawer.update { it?.copy(asksToReplace = false) }
        channels.restoreSave(scope, emulatorId, syncToServer = false, onSaveStatusChanged = {}, onRestored = onReady)
        return true
    }

    /**
     * Leaves the question about replacing a save. False when there is none.
     */
    fun keepSave(): Boolean {
        val open = _drawer.value?.takeIf { it.asksToReplace } ?: return false
        _drawer.value = open.copy(asksToReplace = false)
        return true
    }

    fun canPin(open: RetroDrawer): Boolean =
        open.page == RetroDrawerPage.SAVES && open.save?.snapshotId != null &&
            open.saves.channel?.let { channels.snapshotDelegate.canPin(it.key) } == true

    fun togglePin(scope: CoroutineScope): Boolean {
        val open = _drawer.value?.takeIf(::canPin) ?: return false
        val save = open.save ?: return false
        val channel = open.saves.channel ?: return false
        channels.snapshotDelegate.setPinned(scope, channel.key, save.snapshotId ?: return false, !save.isPinned)
        return true
    }

    private companion object {
        const val LOAD_AHEAD = 5
    }
}

/**
 * This drawer with [next] as its saves. The cursor stays on its save, and starts on the one this
 * device has when a channel's saves arrive.
 */
fun RetroDrawer.showing(next: RetroSaves): RetroDrawer {
    val nextPage = when {
        next.isEmpty -> RetroDrawerPage.PREVIEW
        next.hasFailed && next.channels.isEmpty() -> RetroDrawerPage.FAILED
        next.channels.isEmpty() -> RetroDrawerPage.LOADING
        else -> RetroDrawerPage.SAVES
    }
    val isSameChannel = next.channel?.key == saves.channel?.key && saves.saves.isNotEmpty() && !saves.isLoading
    val index = if (isSameChannel) {
        next.saves.indexOfFirst { it.key == save?.key }.takeIf { it >= 0 } ?: saveIndex
    } else {
        next.saves.indexOfFirst { it.isActive }
    }
    return copy(
        page = nextPage,
        saves = next,
        saveIndex = index.coerceIn(0, (next.saves.size - 1).coerceAtLeast(0)),
        asksToReplace = asksToReplace && isSameChannel
    )
}
