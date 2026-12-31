package com.nendo.argosy.ui.common.savechannel.snapshot

import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotChannels
import com.nendo.argosy.data.sync.snapshot.SnapshotSaveSource
import com.nendo.argosy.ui.common.savechannel.SaveChannelStateHolder
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TEXT_ENTRY_CONFIRM_BUTTON
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusEvent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Inject

/**
 * Focus, overlays and confirm routing for the snapshot channel view. Every gamepad button and
 * every tap lands here; server work goes through [SnapshotActionRunner].
 */
class SnapshotViewDelegate @Inject constructor(
    private val holder: SaveChannelStateHolder,
    private val runner: SnapshotActionRunner
) {
    private val snapshot: SnapshotViewState? get() = holder.state.value.snapshot

    suspend fun isAvailable(version: SaveVersion): Boolean = runner.isAvailable(version)

    fun start(scope: CoroutineScope, showsTimeline: Boolean = false, versionName: String? = null) =
        runner.start(scope, showsTimeline, versionName)

    fun clear() = runner.clear()

    fun moveVertical(delta: Int) {
        val state = snapshot ?: return
        when {
            state.confirm != null -> Unit
            state.labelEntry != null -> updateLabelFocus { it.copy(row = if (delta < 0) TextEntryRow.FIELD else TextEntryRow.BUTTONS) }
            state.hasOverlay -> holder.updateSnapshot { SnapshotFocus.moveOverlay(it, delta) }
            else -> moveFocus { SnapshotFocus.moveVertical(it, delta) }
        }
    }

    private fun moveFocus(transform: (SnapshotViewState) -> SnapshotViewState) {
        holder.updateSnapshot(transform)
        runner.onFocusMoved()
    }

    /**
     * Fetches the next older saves of the open list when the cursor is near its end, or at once
     * when [isAtEnd] says a finger scrolled there.
     */
    fun loadOlderPastSaves(scope: CoroutineScope, isAtEnd: Boolean = false) {
        val open = snapshot?.pastSaves?.takeIf { it.canLoadOlder } ?: return
        if (isAtEnd || open.focusIndex >= open.cards.size - LOAD_AHEAD) runner.loadOlderPastSaves(scope)
    }

    fun moveHorizontal(delta: Int) {
        val state = snapshot ?: return
        when {
            state.confirm != null -> Unit
            state.labelEntry != null -> updateLabelFocus { focus ->
                if (focus.row != TextEntryRow.BUTTONS) focus
                else focus.copy(buttonIndex = if (delta < 0) TEXT_ENTRY_CANCEL_BUTTON else TEXT_ENTRY_CONFIRM_BUTTON)
            }
            state.hasOverlay -> holder.updateSnapshot { SnapshotFocus.moveDetailColumn(it, delta) }
            else -> holder.updateSnapshot { SnapshotFocus.moveHorizontal(it, delta) }
        }
    }

    fun confirm(scope: CoroutineScope, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val state = snapshot ?: return
        if (state.isBusy || state.confirm != null) return
        when {
            state.labelEntry != null -> when {
                state.labelEntry.focus.row == TextEntryRow.FIELD -> updateLabelFocus { it.requestKeyboard() }
                state.labelEntry.focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> dismissLabel()
                else -> confirmLabel(scope)
            }
            state.copyPicker != null -> confirmCopyTarget(scope, onSaveStatusChanged)
            state.channelMenu != null -> runChannelAction(scope, onSaveStatusChanged)
            state.pastSaves != null -> confirmPastSave(scope, state.pastSaves)
            state.detail != null -> runDetailAction(scope, onSaveStatusChanged)
            state.stop == SnapshotStop.PanelButton -> runPanelButton(scope, state, onSaveStatusChanged)
            else -> confirmStop(scope, state)
        }
    }

    /**
     * Opens the list of [channelId]'s saves, for a view that shows a channel as its saves.
     */
    fun openChannel(scope: CoroutineScope, channelId: String) {
        if (snapshot?.pastSaves?.channelId == channelId) return
        holder.updateSnapshot { SnapshotFocus.focusChannel(it.copy(pastSaves = null), channelId) }
        runner.openPastSaves(scope, channelId, focusKey = null)
    }

    /**
     * Puts [snapshotId] of [channelId] on this device. [onSaveStatusChanged] is told once it is.
     */
    fun useSave(
        scope: CoroutineScope,
        channelId: String,
        snapshotId: Long,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit
    ) = runner.useOnDevice(scope, channelId, onSaveStatusChanged, snapshotId)

    /**
     * Puts a save this device keeps back into play, on the channel it belongs to.
     */
    fun useDeviceSave(scope: CoroutineScope, cacheId: Long, onSaveStatusChanged: (SaveStatusEvent) -> Unit) =
        runner.useLocalCopy(scope, cacheId, onSaveStatusChanged, keepsItsChannel = true)

    fun canPin(channelId: String): Boolean = runner.entryOf(channelId)?.channel?.let { it.isOwn || it.isPublic } == true

    fun setPinned(scope: CoroutineScope, channelId: String, snapshotId: Long, pinned: Boolean) =
        runner.setPinned(scope, channelId, snapshotId, pinned)

    private fun confirmPastSave(scope: CoroutineScope, open: SnapshotPastSavesUi) {
        val fork = open.fork?.takeIf { open.isForkFocused }
        val card = open.focusedCard
        when {
            fork != null -> runner.openPastSaves(scope, fork.channelId, fork.card.key)
            card != null -> moveFocus { SnapshotFocus.pick(it, open.channelId, card) }
        }
    }

    private fun runPanelButton(scope: CoroutineScope, state: SnapshotViewState, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val panel = state.panel ?: return
        val card = panel.card
        when {
            card.isActive -> Unit
            card.snapshotId != null -> runner.useOnDevice(scope, panel.channelId, onSaveStatusChanged, card.snapshotId)
            else -> makeSnapshot(scope, panel.channelId, card)
        }
    }

    private fun makeSnapshot(scope: CoroutineScope, channelId: String, card: SnapshotCardUi) {
        val channel = runner.entryOf(channelId)?.channel?.takeIf { it.isOwn } ?: return
        runner.push(scope, SnapshotPush.MakeSnapshot(channel, SnapshotSaveSource.ServerSave(card.saveId ?: return)))
    }

    /**
     * Closes the topmost open layer and returns true, or returns false when only the base
     * view is showing.
     */
    fun back(): Boolean {
        val state = snapshot ?: return false
        when {
            state.confirm != null -> dismissConfirm()
            state.labelEntry != null -> holder.updateSnapshot { it.copy(labelEntry = null) }
            state.copyPicker != null -> holder.updateSnapshot { it.copy(copyPicker = null) }
            state.channelMenu != null -> holder.updateSnapshot { it.copy(channelMenu = null) }
            state.pastSaves != null -> holder.updateSnapshot { it.copy(pastSaves = null) }
            state.detail != null -> holder.updateSnapshot { it.copy(detail = null) }
            state.stop == SnapshotStop.PanelButton -> holder.updateSnapshot(SnapshotFocus::leavePanel)
            else -> return false
        }
        return true
    }

    val mapper: SnapshotUiMapper get() = runner.mapper

    /**
     * Opens the options of the focused channel and of the save the panel shows for it.
     */
    fun openOptions() {
        val state = snapshot ?: return
        if (state.hasOverlay) return
        val tile = state.focusedTile ?: return
        openChannelMenu(tile, state.panel?.takeIf { it.channelId == tile.channelId }?.card, canUse = !tile.hasSnapshot)
    }

    fun openChannelActions(channelId: String) {
        val state = snapshot ?: return
        if (state.hasOverlay) return
        state.tile(channelId)?.let { openChannelMenu(it, card = null, canUse = true) }
    }

    private fun saveActions(channelId: String, card: SnapshotCardUi): List<SnapshotChannelAction> {
        val channel = runner.entryOf(channelId)?.channel ?: return emptyList()
        if (card.isOlderClient) return emptyList()
        return buildList {
            if (runner.romFileIdFor(channel) != null) add(SnapshotChannelAction.FORK_SAVE)
            if (runner.copyTargets(channel).isNotEmpty()) add(SnapshotChannelAction.COPY_SAVE)
            if (channel.isOwn || channel.isPublic) {
                add(if (card.isPinned) SnapshotChannelAction.UNPIN_SAVE else SnapshotChannelAction.PIN_SAVE)
            }
        }
    }

    private fun openChannelMenu(tile: SnapshotTileUi, card: SnapshotCardUi?, canUse: Boolean) {
        val actions = buildList {
            card?.let { addAll(saveActions(tile.channelId, it)) }
            if (canUse && !tile.isDeviceChannel) add(SnapshotChannelAction.USE_ON_DEVICE)
            if (tile.isOwn) {
                if (!SnapshotChannels.isDefaultLabel(tile.label)) add(SnapshotChannelAction.RENAME)
                add(if (tile.isShared) SnapshotChannelAction.STOP_SHARING else SnapshotChannelAction.SHARE)
                add(SnapshotChannelAction.DELETE)
            }
        }
        if (actions.isEmpty()) return
        holder.updateSnapshot { it.copy(channelMenu = SnapshotChannelMenuUi(tile.channelId, tile.label, actions, card)) }
    }

    /**
     * Closes every overlay and points the view at [channelId]'s tile, so the view shows that
     * channel when it is next on screen. A null or unknown [channelId] keeps the current focus.
     */
    fun returnToChannel(channelId: String?) {
        runner.dropPending()
        holder.updateSnapshot { state ->
            val closed = state.copy(
                isBusy = false,
                detail = null,
                channelMenu = null,
                copyPicker = null,
                labelEntry = null,
                confirm = null,
                pastSaves = null
            )
            if (channelId == null) closed else SnapshotFocus.focusChannel(closed, channelId)
        }
        runner.refreshPanel()
    }

    fun tapNewChannel() {
        val state = snapshot ?: return
        if (state.isStopFocused(SnapshotStop.NewChannel)) openLabelEntry()
        else focusStop(SnapshotStop.NewChannel)
    }

    fun tapTile(scope: CoroutineScope, isMine: Boolean, index: Int) {
        val state = snapshot ?: return
        val stop = if (isMine) SnapshotStop.MineTiles else SnapshotStop.CommunityTiles
        val focusedIndex = if (isMine) state.mineIndex else state.communityIndex
        if (state.isStopFocused(stop) && focusedIndex == index) {
            confirmStop(scope, state)
            return
        }
        moveFocus { SnapshotFocus.focusRow(it, stop, index) }
    }

    fun longPressTile(isMine: Boolean, index: Int) {
        val stop = if (isMine) SnapshotStop.MineTiles else SnapshotStop.CommunityTiles
        moveFocus { SnapshotFocus.focusRow(it, stop, index) }
        openOptions()
    }

    fun tapPanelButton(scope: CoroutineScope, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val state = snapshot ?: return
        if (state.hasOverlay || state.isBusy) return
        val focused = if (state.stop == SnapshotStop.PanelButton) state else SnapshotFocus.enterPanel(state)
        holder.updateSnapshot { focused }
        runPanelButton(scope, focused, onSaveStatusChanged)
    }

    fun tapPastSave(scope: CoroutineScope, index: Int) {
        val state = snapshot ?: return
        val open = state.pastSaves?.copy(focusIndex = index) ?: return
        holder.updateSnapshot { it.copy(pastSaves = it.pastSaves?.copy(focusIndex = index)) }
        confirmPastSave(scope, open)
    }

    fun tapBackup(index: Int) {
        val state = snapshot ?: return
        val stop = SnapshotStop.Backup(index)
        if (state.isStopFocused(stop)) openBackupCopy(index)
        else focusStop(stop)
    }

    fun tapOverlayRow(scope: CoroutineScope, index: Int, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val state = snapshot ?: return
        val focused = state.copyPicker?.focusIndex ?: state.channelMenu?.focusIndex ?: state.detail?.focusIndex
        if (focused == index) {
            confirm(scope, onSaveStatusChanged)
            return
        }
        holder.updateSnapshot {
            when {
                it.copyPicker != null -> it.copy(copyPicker = it.copyPicker.copy(focusIndex = index))
                it.channelMenu != null -> it.copy(channelMenu = it.channelMenu.copy(focusIndex = index))
                it.detail != null -> it.copy(detail = it.detail.copy(focusIndex = index))
                else -> it
            }
        }
    }

    fun updateLabelText(text: String) {
        holder.updateSnapshot { state -> state.copy(labelEntry = state.labelEntry?.copy(text = text, error = null)) }
    }

    fun confirmLabel(scope: CoroutineScope) {
        val state = snapshot ?: return
        val entry = state.labelEntry ?: return
        val label = entry.text.trim()
        if (label.isEmpty() || state.isBusy) return
        if (SnapshotChannels.isReservedLabel(label)) {
            holder.updateSnapshot { it.copy(labelEntry = it.labelEntry?.copy(error = R.string.save_channels_label_error_reserved)) }
            return
        }
        when (entry.mode) {
            SnapshotLabelMode.NEW_CHANNEL -> runner.newChannel(scope, label, entry.backup)
            SnapshotLabelMode.RENAME -> entry.channelId?.let { runner.rename(scope, it, label) }
            SnapshotLabelMode.FORK -> {
                val romFileId = entry.romFileId ?: return
                val snapshotId = entry.snapshotId ?: return
                runner.push(scope, SnapshotPush.Fork(romFileId, snapshotId, label))
            }
        }
    }

    fun dismissLabel() {
        holder.updateSnapshot { it.copy(labelEntry = null) }
    }

    private fun updateLabelFocus(transform: (TextEntryFocus) -> TextEntryFocus) {
        holder.updateSnapshot { state ->
            state.copy(labelEntry = state.labelEntry?.let { it.copy(focus = transform(it.focus)) })
        }
    }

    fun confirmShare(scope: CoroutineScope) {
        val target = snapshot?.confirm as? SnapshotConfirmUi.Share ?: return
        holder.updateSnapshot { it.copy(confirm = null) }
        runner.setShared(scope, target.channelId, shared = true)
    }

    fun confirmDelete(scope: CoroutineScope) {
        val target = snapshot?.confirm as? SnapshotConfirmUi.Delete ?: return
        holder.updateSnapshot { it.copy(confirm = null) }
        runner.delete(scope, target.channelId)
    }

    fun confirmHardcore(scope: CoroutineScope) {
        if (snapshot?.confirm != SnapshotConfirmUi.HardcoreDowngrade) return
        holder.updateSnapshot { it.copy(confirm = null) }
        runner.approvePending(scope)
    }

    fun dismissConfirm() {
        runner.dropPending()
        holder.updateSnapshot { it.copy(confirm = null) }
    }

    private fun focusStop(stop: SnapshotStop) {
        if (snapshot?.hasOverlay != false) return
        moveFocus { SnapshotFocus.focusRow(it, stop) }
    }

    private fun confirmStop(scope: CoroutineScope, state: SnapshotViewState) {
        when (val stop = state.stop) {
            SnapshotStop.Version, SnapshotStop.Timeline, SnapshotStop.PanelButton -> Unit
            SnapshotStop.NewChannel -> openLabelEntry()
            SnapshotStop.MineTiles, SnapshotStop.CommunityTiles -> state.focusedTile?.let { tile ->
                runner.openPastSaves(scope, tile.channelId, state.picked?.cardKey)
            }
            is SnapshotStop.Backup -> openBackupCopy(stop.index)
        }
    }

    fun openDetail(channelId: String, card: SnapshotCardUi) {
        if (snapshot?.hasOverlay != false) return
        val entry = runner.entryOf(channelId) ?: return
        val channel = entry.channel
        val snapshotData = card.snapshotId?.let { id ->
            holder.snapshotHistories.value[channelId]?.firstOrNull { it.id == id }
        }
        val canWrite = channel.isOwn || channel.isPublic
        val actions = if (card.isOlderClient) {
            listOfNotNull(SnapshotDetailAction.MAKE_SNAPSHOT.takeIf { channel.isOwn })
        } else {
            buildList {
                if (card.snapshotId != null && !card.isActive) add(SnapshotDetailAction.ACTIVATE)
                if (runner.romFileIdFor(channel) != null) add(SnapshotDetailAction.FORK)
                if (runner.copyTargets(channel).isNotEmpty()) add(SnapshotDetailAction.COPY_OVER)
                if (canWrite) add(if (card.isPinned) SnapshotDetailAction.UNPIN else SnapshotDetailAction.PIN)
            }
        }
        holder.updateSnapshot {
            it.copy(
                detail = SnapshotDetailUi(
                    channelId = channelId,
                    channelLabel = channel.label,
                    card = card,
                    parentId = snapshotData?.parentSnapshotId,
                    states = snapshotData?.let(runner.mapper::states).orEmpty(),
                    actions = actions
                )
            )
        }
    }

    private fun runDetailAction(scope: CoroutineScope, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val detail = snapshot?.detail ?: return
        val channel = runner.entryOf(detail.channelId)?.channel ?: return
        val snapshotId = detail.card.snapshotId
        when (detail.focusedAction ?: return) {
            SnapshotDetailAction.ACTIVATE ->
                runner.useOnDevice(scope, detail.channelId, onSaveStatusChanged, snapshotId)
            SnapshotDetailAction.FORK -> openFork(channel, snapshotId ?: return)
            SnapshotDetailAction.COPY_OVER -> openCopy(channel, snapshotId ?: return)
            SnapshotDetailAction.PIN -> runner.setPinned(scope, detail.channelId, snapshotId ?: return, pinned = true)
            SnapshotDetailAction.UNPIN -> runner.setPinned(scope, detail.channelId, snapshotId ?: return, pinned = false)
            SnapshotDetailAction.SHARE -> runner.setPublic(scope, detail.channelId, snapshotId ?: return, public = true)
            SnapshotDetailAction.UNSHARE -> runner.setPublic(scope, detail.channelId, snapshotId ?: return, public = false)
            SnapshotDetailAction.MAKE_SNAPSHOT -> makeSnapshot(scope, detail.channelId, detail.card)
        }
    }

    private fun openFork(channel: RomMChannel, snapshotId: Long) = holder.updateSnapshot {
        it.copy(
            labelEntry = SnapshotLabelEntryUi(
                mode = SnapshotLabelMode.FORK,
                snapshotId = snapshotId,
                romFileId = runner.romFileIdFor(channel)
            )
        )
    }

    private fun openCopy(channel: RomMChannel, snapshotId: Long) = holder.updateSnapshot {
        it.copy(
            copyPicker = SnapshotCopyPickerUi(
                source = SnapshotCopySource.Snapshot(snapshotId),
                targets = runner.copyTargets(channel).map { target -> SnapshotPickTargetUi(target.id, target.label) }
            )
        )
    }

    private fun confirmCopyTarget(scope: CoroutineScope, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val picker = snapshot?.copyPicker ?: return
        val source = picker.source
        val backup = (source as? SnapshotCopySource.Backup)?.save
        when (picker.focusedLeadingRow) {
            SnapshotCopyRow.THIS_DEVICE -> {
                (backup as? SnapshotSaveSource.LocalCopy)?.let { runner.useLocalCopy(scope, it.cacheId, onSaveStatusChanged) }
                return
            }
            SnapshotCopyRow.NEW_CHANNEL -> {
                holder.updateSnapshot {
                    it.copy(
                        copyPicker = null,
                        labelEntry = SnapshotLabelEntryUi(mode = SnapshotLabelMode.NEW_CHANNEL, backup = backup)
                    )
                }
                return
            }
            null -> Unit
        }
        val target = picker.focusedTarget?.let { runner.entryOf(it.channelId)?.channel } ?: return
        when (source) {
            is SnapshotCopySource.Snapshot -> runner.push(scope, SnapshotPush.CopyOver(source.snapshotId, target))
            is SnapshotCopySource.Backup -> runner.push(scope, SnapshotPush.MakeSnapshot(target, source.save))
        }
    }

    private fun runChannelAction(scope: CoroutineScope, onSaveStatusChanged: (SaveStatusEvent) -> Unit) {
        val menu = snapshot?.channelMenu ?: return
        val channel = runner.entryOf(menu.channelId)?.channel ?: return
        val snapshotId = menu.card?.snapshotId
        when (menu.focusedAction ?: return) {
            SnapshotChannelAction.FORK_SAVE -> openFork(channel, snapshotId ?: return)
            SnapshotChannelAction.COPY_SAVE -> openCopy(channel, snapshotId ?: return)
            SnapshotChannelAction.PIN_SAVE -> runner.setPinned(scope, menu.channelId, snapshotId ?: return, pinned = true)
            SnapshotChannelAction.UNPIN_SAVE -> runner.setPinned(scope, menu.channelId, snapshotId ?: return, pinned = false)
            SnapshotChannelAction.USE_ON_DEVICE -> runner.useOnDevice(scope, menu.channelId, onSaveStatusChanged)
            SnapshotChannelAction.RENAME -> holder.updateSnapshot {
                it.copy(
                    labelEntry = SnapshotLabelEntryUi(
                        mode = SnapshotLabelMode.RENAME,
                        text = menu.label,
                        channelId = menu.channelId
                    )
                )
            }
            SnapshotChannelAction.SHARE -> holder.updateSnapshot {
                it.copy(confirm = SnapshotConfirmUi.Share(menu.channelId))
            }
            SnapshotChannelAction.STOP_SHARING -> runner.setShared(scope, menu.channelId, shared = false)
            SnapshotChannelAction.DELETE -> {
                val entry = runner.entryOf(menu.channelId) ?: return
                val pinned = holder.snapshotHistories.value[menu.channelId].orEmpty().count { it.isPinned }
                holder.updateSnapshot {
                    it.copy(
                        confirm = SnapshotConfirmUi.Delete(
                            channelId = menu.channelId,
                            label = menu.label,
                            pinnedCount = pinned,
                            olderSaveCount = entry.olderClientSaves.size
                        )
                    )
                }
            }
        }
    }

    private fun openLabelEntry() {
        val state = snapshot ?: return
        if (!state.canCreateChannel) return
        holder.updateSnapshot { it.copy(labelEntry = SnapshotLabelEntryUi(mode = SnapshotLabelMode.NEW_CHANNEL)) }
    }

    private fun openBackupCopy(index: Int) {
        val state = snapshot ?: return
        val backup = state.backups.getOrNull(index) ?: return
        val picker = SnapshotCopyPickerUi(
            source = SnapshotCopySource.Backup(backup.source),
            targets = runner.ownChannels().map { SnapshotPickTargetUi(it.id, it.label) },
            canCreateChannel = state.canCreateChannel,
            uncertainWith = backup.uncertainWith
        )
        if (picker.rowCount == 0) return
        holder.updateSnapshot { it.copy(copyPicker = picker) }
    }

    private companion object {
        const val LOAD_AHEAD = 5
    }
}
