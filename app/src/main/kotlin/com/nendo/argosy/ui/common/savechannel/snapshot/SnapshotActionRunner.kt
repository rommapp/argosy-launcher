package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotActionResult
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelEntry
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import com.nendo.argosy.data.sync.snapshot.SnapshotChannels
import com.nendo.argosy.data.sync.snapshot.SnapshotLibrary
import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
import com.nendo.argosy.domain.usecase.savechannel.UseLocalSaveCopyUseCase
import com.nendo.argosy.domain.usecase.savechannel.UseSnapshotChannelOnDeviceUseCase
import com.nendo.argosy.hardware.SaveScreenshotCapture
import com.nendo.argosy.ui.common.savechannel.SaveChannelStateHolder
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal fun SaveChannelStateHolder.updateSnapshot(transform: (SnapshotViewState) -> SnapshotViewState) {
    state.update { it.copy(snapshot = it.snapshot?.let(transform)) }
}

sealed class SnapshotPush(val done: NotificationText) {
    class Fork(val romFileId: Long, val snapshotId: Long, val label: String) :
        SnapshotPush(NotificationText.Res(R.string.save_channels_notice_forked))
    class CopyOver(val snapshotId: Long, val target: RomMChannel) :
        SnapshotPush(NotificationText.Res(R.string.save_channels_notice_copied))
    class MakeSnapshot(val channel: RomMChannel, val source: SnapshotSaveSource) :
        SnapshotPush(NotificationText.Res(R.string.save_channels_notice_made_snapshot))
}

/**
 * Server side of the snapshot channel view: loads the library and channel history into
 * [SaveChannelStateHolder], runs channel actions, and reports their results the way RomM's
 * channel panel does.
 */
class SnapshotActionRunner @Inject constructor(
    private val holder: SaveChannelStateHolder,
    private val service: SnapshotChannelService,
    private val useChannelOnDevice: UseSnapshotChannelOnDeviceUseCase,
    private val useLocalSaveCopy: UseLocalSaveCopyUseCase,
    romMRepository: RomMRepository,
    private val saveScreenshots: SaveScreenshotCapture,
    private val notificationManager: NotificationManager
) {
    val mapper = SnapshotUiMapper(romMRepository::buildMediaUrlPublic) { snapshotId ->
        saveScreenshots.snapshotThumbFor(snapshotId)?.absolutePath
    }
    private var pending: SnapshotPush? = null
    private var viewScope: CoroutineScope? = null
    private var viewJob: Job? = null
    private var panelJob: Job? = null
    private val parents = MutableStateFlow<Map<Long, RomMSnapshot?>>(emptyMap())
    private val fullyLoaded = MutableStateFlow<Set<String>>(emptySet())

    suspend fun isAvailable(version: SaveVersion): Boolean =
        withContext(Dispatchers.IO) { runCatching { service.isAvailable(version) }.getOrDefault(false) }

    /**
     * Loads the view for the version the holder names. [versionName] is what its row says, null
     * when there is no other version to choose.
     */
    fun start(scope: CoroutineScope, showsTimeline: Boolean = false, versionName: String? = null) {
        clear()
        viewScope = scope
        focusDeviceChannel = true
        holder.state.update { it.copy(snapshot = SnapshotViewState(showsTimeline = showsTimeline, versionName = versionName)) }
        viewJob = scope.launch {
            val version = holder.currentVersion
            service.cached(version)?.let { show(it, version) }
            reload()
        }
    }

    private var focusDeviceChannel = false

    private suspend fun savesOnDevice(version: SaveVersion, library: SnapshotLibrary?): List<SnapshotDeviceSaveUi> =
        mapper.onDevice(service.cachedSaves(version, library), saveScreenshots.fileFor(version))

    private suspend fun show(library: SnapshotLibrary, version: SaveVersion) {
        val localCopies = service.localCopies(version, library)
        val onDevice = savesOnDevice(version, library)
        if (holder.currentVersion != version) return
        holder.snapshotLibrary.value = library
        holder.updateSnapshot { state ->
            val applied = mapper.applyLibrary(state, library, localCopies).copy(onDevice = onDevice)
            if (!focusDeviceChannel) return@updateSnapshot applied
            val index = applied.mine.indexOfFirst { it.channelId == library.deviceChannelId }
            if (index < 0) applied else SnapshotFocus.focusRow(applied, SnapshotStop.MineTiles, index)
        }
        if (library.deviceChannelId != null) focusDeviceChannel = false
        onFocusMoved()
    }

    fun clear() {
        viewJob?.cancel()
        panelJob?.cancel()
        holder.snapshotHistories.value = emptyMap()
        holder.snapshotLibrary.value = null
        parents.value = emptyMap()
        fullyLoaded.value = emptySet()
        pending = null
    }

    private fun lineage(): SnapshotLineage? = holder.snapshotLibrary.value?.let { library ->
        SnapshotLineage(mapper, library, holder.snapshotHistories.value, parents.value)
    }

    fun refreshPanel() {
        val lineage = lineage()
        holder.updateSnapshot { state ->
            state.copy(panel = state.focusedTile?.let { lineage?.panel(it, state.picked?.cardKey) })
        }
    }

    /**
     * Shows the focused channel's save in the panel, and fetches what the panel still lacks once
     * focus has rested on the channel.
     */
    fun onFocusMoved() {
        refreshPanel()
        panelJob?.cancel()
        val state = holder.state.value.snapshot?.takeIf { it.showsTimeline } ?: return
        val channelId = state.focusedTile?.takeIf { it.hasSnapshot }?.channelId ?: return
        panelJob = viewScope?.launch {
            delay(PANEL_SETTLE_MS)
            if (holder.snapshotHistories.value[channelId] == null) fetchHistory(channelId, more = false, isQuiet = true)
            val panel = holder.state.value.snapshot?.panel ?: return@launch
            val shown = holder.snapshotHistories.value[panel.channelId]?.firstOrNull { it.id == panel.card.snapshotId }
            fetchParent(shown?.parentSnapshotId)
            refreshPanel()
        }
    }

    private suspend fun fetchParent(snapshotId: Long?) {
        if (snapshotId == null || lineage()?.isKnown(snapshotId) != false) return
        val parent = service.snapshot(snapshotId)
        parents.update { it + (snapshotId to parent) }
    }

    /**
     * Opens the list of a channel's past saves on [focusKey], loading as far back as that save is.
     */
    fun openPastSaves(scope: CoroutineScope, channelId: String, focusKey: String?) {
        val tile = holder.state.value.snapshot?.tile(channelId) ?: return
        holder.updateSnapshot {
            it.copy(pastSaves = SnapshotPastSavesUi(channelId, tile.label, it.versionName, tile.saveCount))
        }
        showPastSaves(channelId, focusKey)
        scope.launch {
            val isReached = holder.snapshotHistories.value[channelId] != null || fetchHistory(channelId, more = false)
            while (focusKey != null && isMissing(channelId, focusKey) && hasMore(channelId)) {
                if (!fetchHistory(channelId, more = true)) break
            }
            showPastSaves(channelId, focusKey, isLoaded = true, hasOlderFailed = !isReached)
            if (isReached) showFork(channelId)
        }
    }

    private fun isMissing(channelId: String, cardKey: String): Boolean {
        val lineage = lineage() ?: return false
        return lineage.entryOf(channelId)?.let { entry -> lineage.cards(entry).none { it.key == cardKey } } == true
    }

    private fun hasMore(channelId: String): Boolean =
        channelId !in fullyLoaded.value && holder.snapshotHistories.value[channelId].orEmpty().isNotEmpty()

    fun loadOlderPastSaves(scope: CoroutineScope) {
        val open = holder.state.value.snapshot?.pastSaves?.takeIf { it.canLoadOlder } ?: return
        holder.updateSnapshot { it.copy(pastSaves = it.pastSaves?.copy(isLoadingMore = true)) }
        scope.launch {
            val isLoaded = fetchHistory(open.channelId, more = true)
            showPastSaves(open.channelId, focusKey = null, isLoaded = true, hasOlderFailed = !isLoaded)
            showFork(open.channelId)
        }
    }

    private suspend fun showFork(channelId: String) {
        if (hasMore(channelId)) return
        fetchParent(holder.snapshotHistories.value[channelId]?.lastOrNull()?.parentSnapshotId)
        showPastSaves(channelId, focusKey = null, isLoaded = true)
    }

    private fun showPastSaves(channelId: String, focusKey: String?, isLoaded: Boolean = false, hasOlderFailed: Boolean = false) {
        val lineage = lineage() ?: return
        val entry = lineage.entryOf(channelId) ?: return
        val isEveryLoaded = !hasMore(channelId)
        val isReady = isLoaded || channelId in holder.snapshotHistories.value || entry.channel.current == null
        val cards = lineage.cards(entry).filter { isEveryLoaded || !it.isOlderClient }
        val fork = if (isEveryLoaded && isReady) lineage.forkOf(entry) else null
        holder.updateSnapshot { state ->
            val open = state.pastSaves?.takeIf { it.channelId == channelId } ?: return@updateSnapshot state
            val focused = cards.indexOfFirst { it.key == focusKey }.takeIf { it >= 0 } ?: open.focusIndex
            val next = open.copy(
                cards = if (isReady) cards else emptyList(),
                fork = fork,
                isLoading = !isReady,
                hasMore = !isEveryLoaded,
                isLoadingMore = false,
                hasOlderFailed = hasOlderFailed
            )
            state.copy(pastSaves = next.copy(focusIndex = focused.coerceIn(0, (next.rowCount - 1).coerceAtLeast(0))))
        }
    }

    fun entryOf(channelId: String): SnapshotChannelEntry? {
        val library = holder.snapshotLibrary.value ?: return null
        return (library.mine + library.community).firstOrNull { it.channel.id == channelId }
    }

    fun ownChannels(): List<RomMChannel> {
        val library = holder.snapshotLibrary.value ?: return emptyList()
        return library.mine.map { it.channel }.filter { (it.romFileId ?: library.romFileId) == library.romFileId }
    }

    fun copyTargets(from: RomMChannel): List<RomMChannel> =
        holder.snapshotLibrary.value?.mine.orEmpty().map { it.channel }.filter {
            it.id != from.id && it.romFileId != null && it.romFileId == from.romFileId
        }

    fun romFileIdFor(channel: RomMChannel?): Long? = channel?.romFileId ?: holder.snapshotLibrary.value?.romFileId

    fun push(scope: CoroutineScope, push: SnapshotPush, approve: Boolean = false) {
        if (!beginBusy()) return
        scope.launch {
            val result = execute(push, approve)
            settle(result, push.done, push)
        }
    }

    fun approvePending(scope: CoroutineScope) {
        val retry = pending ?: return
        pending = null
        push(scope, retry, approve = true)
    }

    fun dropPending() {
        pending = null
    }

    fun newChannel(scope: CoroutineScope, label: String, from: SnapshotSaveSource?) {
        val romFileId = holder.snapshotLibrary.value?.romFileId ?: return
        call(scope, NotificationText.Res(R.string.save_channels_notice_created)) {
            service.newChannel(romFileId, label, from)
        }
    }

    fun rename(scope: CoroutineScope, channelId: String, label: String) =
        call(scope, NotificationText.Res(R.string.save_channels_notice_renamed)) { service.rename(channelId, label) }

    fun setShared(scope: CoroutineScope, channelId: String, shared: Boolean) =
        call(
            scope,
            NotificationText.Res(if (shared) R.string.save_channels_notice_shared else R.string.save_channels_notice_unshared)
        ) { service.setShared(channelId, shared) }

    fun delete(scope: CoroutineScope, channelId: String) =
        call(scope, NotificationText.Res(R.string.save_channels_notice_deleted)) { service.delete(channelId) }

    fun setPinned(scope: CoroutineScope, channelId: String, snapshotId: Long, pinned: Boolean) =
        updateFlag(
            scope, channelId, snapshotId,
            request = { service.setPinned(snapshotId, pinned) },
            applyToSnapshot = { it.copy(isPinned = pinned) },
            toggled = if (pinned) SnapshotDetailAction.UNPIN else SnapshotDetailAction.PIN,
            pair = setOf(SnapshotDetailAction.PIN, SnapshotDetailAction.UNPIN)
        )

    fun setPublic(scope: CoroutineScope, channelId: String, snapshotId: Long, public: Boolean) =
        updateFlag(
            scope, channelId, snapshotId,
            request = { service.setPublic(snapshotId, public) },
            applyToSnapshot = { it.copy(isPublic = public) },
            toggled = if (public) SnapshotDetailAction.UNSHARE else SnapshotDetailAction.SHARE,
            pair = setOf(SnapshotDetailAction.SHARE, SnapshotDetailAction.UNSHARE)
        )

    private fun updateFlag(
        scope: CoroutineScope,
        channelId: String,
        snapshotId: Long,
        request: suspend () -> SnapshotActionResult,
        applyToSnapshot: (RomMSnapshot) -> RomMSnapshot,
        toggled: SnapshotDetailAction,
        pair: Set<SnapshotDetailAction>
    ) {
        if (!beginBusy()) return
        scope.launch {
            val result = request()
            holder.updateSnapshot { it.copy(isBusy = false) }
            if (result != SnapshotActionResult.Done) {
                report(result, retry = null)
                return@launch
            }
            val entry = entryOf(channelId) ?: return@launch
            val saves = holder.snapshotHistories.value[channelId] ?: listOfNotNull(entry.channel.current)
            val history = saves.map { if (it.id == snapshotId) applyToSnapshot(it) else it }
            holder.snapshotHistories.update { it + (channelId to history) }
            refreshPanel()
            showPastSaves(channelId, focusKey = null, isLoaded = true)
            holder.updateSnapshot { state ->
                val cards = mapper.cards(entry, history, holder.snapshotLibrary.value?.deviceSnapshotId)
                state.copy(
                    channelMenu = null,
                    detail = state.detail?.takeIf { it.card.snapshotId == snapshotId }?.let { detail ->
                        detail.copy(
                            card = cards.firstOrNull { it.snapshotId == snapshotId } ?: detail.card,
                            actions = detail.actions.map { action -> if (action in pair) toggled else action }
                        )
                    } ?: state.detail
                )
            }
        }
    }

    fun useOnDevice(
        scope: CoroutineScope,
        channelId: String,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit,
        snapshotId: Long? = null
    ) {
        val channel = entryOf(channelId)?.channel ?: return
        val emulatorId = holder.state.value.emulatorId ?: return
        val romFileId = romFileIdFor(channel) ?: return
        if (!beginBusy()) return
        scope.launch {
            val result = useChannelOnDevice(holder.currentVersion, emulatorId, romFileId, channel, snapshotId)
            if (result == SnapshotActionResult.Done) {
                val argosyChannel = service.argosyChannelOf(channel)
                holder.state.update { it.copy(activeChannel = argosyChannel) }
                onSaveStatusChanged(SaveStatusEvent(channelName = argosyChannel, timestamp = null))
            }
            settle(
                result,
                NotificationText.Res(R.string.save_channels_notice_used_on_device, listOf(channel.label)),
                retry = null
            )
        }
    }

    fun useLocalCopy(
        scope: CoroutineScope,
        cacheId: Long,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit,
        keepsItsChannel: Boolean = false
    ) {
        val emulatorId = holder.state.value.emulatorId ?: return
        val label = holder.state.value.snapshot?.onDevice?.firstOrNull { it.cacheId == cacheId }?.channelLabel
        val channel = if (keepsItsChannel && label != null) SnapshotChannels.argosyChannelOf(label) else holder.state.value.activeChannel
        call(scope, NotificationText.Res(R.string.ui_save_channel_notice_restored)) {
            useLocalSaveCopy(holder.currentVersion, emulatorId, cacheId, keepsItsChannel).also { result ->
                if (result == SnapshotActionResult.Done) onSaveStatusChanged(SaveStatusEvent(channelName = channel, timestamp = null))
            }
        }
    }

    private fun call(
        scope: CoroutineScope,
        done: NotificationText,
        block: suspend () -> SnapshotActionResult
    ) {
        if (!beginBusy()) return
        scope.launch { settle(block(), done, retry = null) }
    }

    private fun beginBusy(): Boolean {
        val snapshot = holder.state.value.snapshot ?: return false
        if (snapshot.isBusy) return false
        holder.updateSnapshot { it.copy(isBusy = true) }
        return true
    }

    private suspend fun execute(push: SnapshotPush, approve: Boolean): SnapshotActionResult =
        when (push) {
            is SnapshotPush.Fork -> service.fork(push.romFileId, push.snapshotId, push.label, approve)
            is SnapshotPush.CopyOver -> romFileIdFor(push.target)
                ?.let { service.copyOver(push.snapshotId, push.target, it, approve) }
                ?: SnapshotActionResult.Failed(SnapshotFailure.NOT_FOUND)
            is SnapshotPush.MakeSnapshot -> romFileIdFor(push.channel)
                ?.let { service.makeSnapshot(push.channel, push.source, it, approve) }
                ?: SnapshotActionResult.Failed(SnapshotFailure.NOT_FOUND)
        }

    private suspend fun settle(result: SnapshotActionResult, done: NotificationText, retry: SnapshotPush?) {
        holder.updateSnapshot { it.copy(isBusy = false) }
        when (result) {
            SnapshotActionResult.Done -> {
                notificationManager.showSuccess(done)
                holder.updateSnapshot {
                    it.copy(
                        detail = null, channelMenu = null, copyPicker = null, labelEntry = null, confirm = null, pastSaves = null
                    )
                }
                reload()
            }
            SnapshotActionResult.Stale -> {
                notificationManager.show(
                    title = NotificationText.Res(R.string.save_channels_notice_stale),
                    type = NotificationType.WARNING,
                    duration = NotificationDuration.MEDIUM
                )
                reload()
            }
            else -> report(result, retry)
        }
    }

    private fun report(result: SnapshotActionResult, retry: SnapshotPush?) {
        when (result) {
            SnapshotActionResult.HardcoreDowngrade ->
                if (retry != null) {
                    pending = retry
                    holder.updateSnapshot { it.copy(confirm = SnapshotConfirmUi.HardcoreDowngrade) }
                } else {
                    notificationManager.showError(NotificationText.Res(R.string.save_channels_notice_hardcore_kept))
                }
            SnapshotActionResult.Offline ->
                notificationManager.showError(NotificationText.Res(R.string.save_channels_notice_offline))
            is SnapshotActionResult.Failed ->
                notificationManager.showError(NotificationText.Res(result.failure.messageRes))
            SnapshotActionResult.Done, SnapshotActionResult.Stale -> Unit
        }
    }

    private suspend fun reload() {
        val version = holder.currentVersion
        val library = service.load(version)
        if (holder.currentVersion != version) return
        if (library == null) {
            val isUnmatched = service.isMissingOnServer(version)
            val onDevice = savesOnDevice(version, holder.snapshotLibrary.value)
            if (holder.currentVersion != version) return
            holder.updateSnapshot { state ->
                if (state.mine.isEmpty() && state.community.isEmpty()) {
                    val failed = state.copy(
                        isLoading = false, loadFailed = true, hasNoMatchingFile = isUnmatched, onDevice = onDevice
                    )
                    if (state.versionName == null) failed else failed.copy(stop = SnapshotStop.Version)
                } else {
                    state.copy(isLoading = false)
                }
            }
            return
        }
        dropChangedHistories(library)
        show(library, version)
        holder.state.value.snapshot?.pastSaves?.takeUnless { it.isLoading }?.let { refreshPastSaves(it.channelId) }
    }

    private suspend fun refreshPastSaves(channelId: String) {
        val isReached = holder.snapshotHistories.value[channelId] != null || fetchHistory(channelId, more = false, isQuiet = true)
        showPastSaves(channelId, focusKey = null, isLoaded = true, hasOlderFailed = !isReached)
    }

    private fun dropChangedHistories(library: SnapshotLibrary) {
        val currentIds = (library.mine + library.community).associate { it.channel.id to (it.channel.currentSnapshotId ?: it.channel.current?.id) }
        holder.snapshotHistories.update { histories ->
            histories.filter { (channelId, history) -> history.any { it.id == currentIds[channelId] } }
        }
        fullyLoaded.update { it intersect holder.snapshotHistories.value.keys }
        parents.update { known -> known.filterValues { it != null } }
    }

    private suspend fun fetchHistory(channelId: String, more: Boolean, isQuiet: Boolean = false): Boolean {
        if (entryOf(channelId)?.channel?.current == null) return true
        val loaded = holder.snapshotHistories.value[channelId].orEmpty()
        val page = service.history(channelId, if (more) loaded.lastOrNull()?.id else null)
        if (page == null) {
            if (!isQuiet) notificationManager.showError(NotificationText.Res(R.string.save_channels_notice_history_failed))
            return false
        }
        fullyLoaded.update { if (page.size < SnapshotChannelService.HISTORY_PAGE) it + channelId else it - channelId }
        holder.snapshotHistories.update { it + (channelId to if (more) it[channelId].orEmpty() + page else page) }
        return true
    }

    private companion object {
        const val PANEL_SETTLE_MS = 250L
    }
}
