package com.nendo.argosy.ui.common.savechannel

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.ui.common.savechannel.snapshot.SnapshotViewDelegate
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class SaveChannelDelegate @Inject constructor(
    private val holder: SaveChannelStateHolder,
    val savesDelegate: SaveChannelSavesDelegate,
    val statesDelegate: SaveChannelStatesDelegate,
    val snapshotDelegate: SnapshotViewDelegate,
    val versionDelegate: SaveVersionDelegate,
    private val saveSyncRepository: SaveSyncRepository,
    private val activeSaveRepository: ActiveSaveRepository,
    private val soundManager: SoundFeedbackManager
) {
    val state: StateFlow<SaveChannelState> = holder.state.asStateFlow()

    val saveStatusEvents: SharedFlow<SaveStatusEvent> = holder.saveStatusEvents.asSharedFlow()

    private val _state get() = holder.state

    /**
     * Opens the save manager on the tab this game has something on. A null [savePath] is an
     * emulator with no known save location, whose states can still be managed. [activeChannel] is
     * shown until the active version's own channel is read.
     */
    fun show(
        scope: CoroutineScope,
        gameId: Long,
        activeChannel: String?,
        savePath: String? = null,
        emulatorId: String? = null,
        emulatorPackage: String? = null,
        currentCoreId: String? = null
    ) {
        holder.currentVersion = SaveVersionKeys.mainOf(gameId)
        _state.update {
            it.copy(
                gameId = gameId,
                isVisible = true,
                activeChannel = activeChannel,
                savePath = savePath,
                emulatorId = emulatorId,
                emulatorPackage = emulatorPackage,
                currentCoreId = currentCoreId,
                versions = emptyList(),
                versionPickerIndex = null
            )
        }
        soundManager.play(SoundType.OPEN_MODAL)
        load(scope, gameId)
    }

    /**
     * Switches the save manager and Play to the version at [index] of the list.
     */
    fun chooseVersion(scope: CoroutineScope, index: Int) {
        val gameId = holder.currentGameId
        scope.launch {
            if (versionDelegate.choose(index)) load(scope, gameId)
        }
    }

    private fun load(scope: CoroutineScope, gameId: Long) {
        val isDeviceAware = saveSyncRepository.getDeviceId() != null
        val savePath = _state.value.savePath
        val emulatorId = _state.value.emulatorId
        val currentCoreId = _state.value.currentCoreId
        snapshotDelegate.clear()
        _state.update {
            it.copy(
                isLoading = true,
                selectedSlotIndex = 0,
                selectedHistoryIndex = 0,
                saveFocusColumn = SaveFocusColumn.SLOTS,
                focusIndex = 0,
                isDeviceAwareMode = isDeviceAware,
                snapshot = null
            )
        }

        holder.loadJob?.cancel()
        holder.loadJob = scope.launch {
            val version = versionDelegate.load(gameId)
            val activeChannel = activeSaveRepository.getActiveChannel(version)
            _state.update { it.copy(activeChannel = activeChannel) }
            val snapshotMode = snapshotDelegate.isAvailable(version)
            if (snapshotMode) {
                snapshotDelegate.start(scope, showsTimeline = true, versionName = _state.value.versionName)
                _state.update { it.copy(isLoading = false, selectedTab = SaveTab.SAVES) }
            }
            val activeRow = activeSaveRepository.getActiveRow(version)
            val activeSaveTimestamp = activeRow?.cachedAt?.toEpochMilli()
            val activeSaveCacheId = activeRow?.id
            val activeSaveServerId = activeRow?.rommSaveId
            val registeredChannels = activeSaveRepository.registeredChannels(version)
            val localEntries = savesDelegate.loadLocalEntries()
            val localSlots = savesDelegate.buildSaveSlots(
                localEntries,
                activeChannel,
                isDeviceAware,
                registeredChannels
            )

            val states = statesDelegate.loadInitialStates(
                emulatorId = emulatorId,
                channelName = activeChannel,
                currentCoreId = currentCoreId
            )
            val stateConfigExists = statesDelegate.supportsStatesFor(emulatorId)

            _state.update {
                it.copy(
                    saveSlots = localSlots,
                    statesEntries = states,
                    supportsStates = stateConfigExists,
                    selectedTab = if (snapshotMode) {
                        it.selectedTab
                    } else if (savePath == null && stateConfigExists && it.snapshot == null) {
                        SaveTab.STATES
                    } else {
                        SaveTab.SAVES
                    },
                    selectedSlotIndex = 0,
                    selectedHistoryIndex = 0,
                    saveFocusColumn = SaveFocusColumn.SLOTS,
                    focusIndex = 0,
                    activeSaveTimestamp = activeSaveTimestamp,
                    activeSaveCacheId = activeSaveCacheId,
                    activeSaveServerId = activeSaveServerId,
                    isLoading = false,
                    isLoadingServer = !snapshotMode
                )
            }
            savesDelegate.updateHistoryForFocusedSlot()
            if (snapshotMode) return@launch

            val fullEntries = savesDelegate.loadInitialEntries()
            val fullSlots = savesDelegate.buildSaveSlots(
                fullEntries,
                activeChannel,
                isDeviceAware,
                registeredChannels
            )
            val focusedKey = _state.value.saveSlots.getOrNull(_state.value.selectedSlotIndex)?.slotKey
            val restoredIndex = fullSlots.indexOfFirst { it.slotKey == focusedKey }
                .takeIf { it >= 0 }
                ?: _state.value.selectedSlotIndex.coerceIn(0, (fullSlots.size - 1).coerceAtLeast(0))

            _state.update {
                it.copy(
                    saveSlots = fullSlots,
                    selectedSlotIndex = restoredIndex,
                    isLoadingServer = false
                )
            }
            savesDelegate.updateHistoryForFocusedSlot()
        }
    }

    fun dismiss() {
        close()
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    /**
     * Closes the save manager without a sound when it is open on [gameId].
     */
    fun closeFor(gameId: Long) {
        val open = _state.value
        if (open.isVisible && open.gameId == gameId) close()
    }

    private fun close() {
        holder.loadJob?.cancel()
        holder.rawEntries = emptyList()
        snapshotDelegate.clear()
        _state.update {
            SaveChannelState(gameId = it.gameId, activeChannel = it.activeChannel, savePath = it.savePath)
        }
    }

    fun switchTab(tab: SaveTab) {
        val state = _state.value
        if (state.showSlotPicker) return
        if (tab == SaveTab.STATES && !state.showsStatesTab) return
        if (tab == state.selectedTab) return

        _state.update {
            it.copy(
                selectedTab = tab,
                isVersionFocused = false,
                saveFocusColumn = SaveFocusColumn.SLOTS,
                focusIndex = 0
            )
        }
    }

    fun focusSlotsColumn() {
        if (_state.value.showSlotPicker) return
        savesDelegate.focusSlotsColumn()
    }

    fun focusHistoryColumn() {
        if (_state.value.showSlotPicker || _state.value.isVersionFocused) return
        savesDelegate.focusHistoryColumn()
    }

    fun setSlotIndex(index: Int) {
        focusVersion(isFocused = false)
        savesDelegate.setSlotIndex(index)
    }

    fun setHistoryIndex(index: Int) {
        focusVersion(isFocused = false)
        savesDelegate.setHistoryIndex(index)
    }

    private fun focusVersion(isFocused: Boolean) = _state.update { it.copy(isVersionFocused = isFocused) }

    fun setFocusIndex(index: Int) = statesDelegate.setFocusIndex(index)

    fun moveFocus(delta: Int) {
        val state = _state.value
        if (state.showSlotPicker) {
            savesDelegate.moveSlotPickerFocus(delta)
            return
        }
        when (state.selectedTab) {
            SaveTab.SAVES -> {
                when (state.saveFocusColumn) {
                    SaveFocusColumn.SLOTS -> moveSlotOrVersion(state, delta)
                    SaveFocusColumn.HISTORY -> savesDelegate.moveHistorySelection(delta)
                }
            }
            SaveTab.STATES -> statesDelegate.moveStateFocus(delta)
        }
    }

    private fun moveSlotOrVersion(state: SaveChannelState, delta: Int) = when {
        state.isVersionFocused -> focusVersion(isFocused = delta < 0)
        delta < 0 && state.selectedSlotIndex == 0 && state.versionName != null -> focusVersion(isFocused = true)
        else -> savesDelegate.moveSlotSelection(delta)
    }

    fun handleLongPress(scope: CoroutineScope, index: Int) {
        val state = _state.value
        if (state.showSlotPicker) return
        when (state.selectedTab) {
            SaveTab.SAVES -> {
                when (state.saveFocusColumn) {
                    SaveFocusColumn.SLOTS -> {
                        savesDelegate.setSlotIndex(index)
                        savesDelegate.showRenameSlotDialog()
                    }
                    SaveFocusColumn.HISTORY -> {
                        savesDelegate.setHistoryIndex(index)
                        savesDelegate.showSlotPicker(scope)
                    }
                }
            }
            SaveTab.STATES -> {}
        }
    }

    fun confirmSelection(
        scope: CoroutineScope,
        emulatorId: String,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit,
        onRestored: () -> Unit = {}
    ) {
        val state = _state.value
        if (state.isVersionFocused && state.selectedTab == SaveTab.SAVES) {
            versionDelegate.open()
            return
        }
        if (state.showSlotPicker) {
            savesDelegate.confirmSlotPicker(
                scope, emulatorId, onSaveStatusChanged, refreshingStates(scope, onRestored)
            )
            return
        }
        val uncertain = uncertainSaveOfSlot(state)
        if (uncertain != null) {
            _state.update { it.copy(showRestoreConfirmation = true, restoreSelectedEntry = uncertain) }
            return
        }
        when (state.selectedTab) {
            SaveTab.SAVES -> savesDelegate.confirmSlotOrHistory(
                scope, emulatorId, onSaveStatusChanged, refreshingStates(scope, onRestored)
            )
            SaveTab.STATES -> statesDelegate.confirmFocusedState(scope)
        }
    }

    private fun uncertainSaveOfSlot(state: SaveChannelState): UnifiedSaveEntry? {
        if (state.selectedTab != SaveTab.SAVES || state.saveFocusColumn != SaveFocusColumn.SLOTS) return null
        val slot = state.focusedSlot?.takeUnless { it.isMigrationCandidate } ?: return null
        val channel = slot.channelName ?: return null
        return holder.rawEntries.filter { it.channelName == channel }.maxByOrNull { it.timestamp }?.takeIf { it.uncertainWith != null }
    }

    /**
     * The states tab shows the active channel, so a save action that changes which channel is
     * active leaves it displaying the channel before it, and that channel's server states are the
     * only ones ever asked for. Refreshing as the action finishes is what fetches the states of the
     * channel now in force, rather than leaving them until the modal is next opened.
     */
    private fun refreshingStates(scope: CoroutineScope, onRestored: () -> Unit): () -> Unit = {
        scope.launch { statesDelegate.refreshStates() }
        onRestored()
    }

    fun dismissRestoreConfirmation() = savesDelegate.dismissRestoreConfirmation()

    fun restoreSave(
        scope: CoroutineScope,
        emulatorId: String,
        syncToServer: Boolean,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit,
        onRestored: () -> Unit = {}
    ) = savesDelegate.restoreSave(
        scope, emulatorId, syncToServer, onSaveStatusChanged, refreshingStates(scope, onRestored)
    )

    fun dismissRenameDialog() = savesDelegate.dismissRenameDialog()

    fun updateRenameText(text: String) = savesDelegate.updateRenameText(text)

    fun confirmRename(scope: CoroutineScope) = savesDelegate.confirmRename(scope)

    fun moveRenameRow(row: TextEntryRow) = savesDelegate.moveRenameRow(row)

    fun moveRenameButton(buttonIndex: Int) = savesDelegate.moveRenameButton(buttonIndex)

    fun confirmRenameFocus(scope: CoroutineScope) = savesDelegate.confirmRenameFocus(scope)

    fun dismissDeleteConfirmation() = savesDelegate.dismissDeleteConfirmation()

    fun confirmDelete(
        scope: CoroutineScope,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit
    ) = savesDelegate.confirmDelete(scope, onSaveStatusChanged)

    fun dismissMigrateConfirmation() = savesDelegate.dismissMigrateConfirmation()

    fun confirmMigrateChannel(
        scope: CoroutineScope,
        emulatorId: String,
        onSaveStatusChanged: (SaveStatusEvent) -> Unit,
        onRestored: () -> Unit = {}
    ) = savesDelegate.confirmMigrateChannel(scope, emulatorId, onSaveStatusChanged, onRestored)

    fun dismissDeleteLegacyConfirmation() = savesDelegate.dismissDeleteLegacyConfirmation()

    fun confirmDeleteLegacyChannel(scope: CoroutineScope) =
        savesDelegate.confirmDeleteLegacyChannel(scope)

    fun syncServerSaves(scope: CoroutineScope) = savesDelegate.syncServerSaves(scope)

    fun dismissStateDeleteConfirmation() = statesDelegate.dismissStateDeleteConfirmation()

    fun confirmDeleteState(scope: CoroutineScope) = statesDelegate.confirmDeleteState(scope)

    fun dismissScreenshotPreview() = statesDelegate.dismissScreenshotPreview()

    fun dismissStateReplaceAutoConfirmation() =
        statesDelegate.dismissStateReplaceAutoConfirmation()

    fun confirmReplaceAutoWithSlot(scope: CoroutineScope) =
        statesDelegate.confirmReplaceAutoWithSlot(scope)

    fun secondaryAction() {
        val state = _state.value
        if (state.showSlotPicker || state.isVersionFocused) return
        if (state.showRestoreConfirmation || state.showRenameDialog ||
            state.showDeleteConfirmation || state.showMigrateConfirmation ||
            state.showDeleteLegacyConfirmation ||
            state.showStateDeleteConfirmation ||
            state.showStateReplaceAutoConfirmation) return

        when (state.selectedTab) {
            SaveTab.SAVES -> {
                when (state.saveFocusColumn) {
                    SaveFocusColumn.SLOTS -> {
                        val slot = state.focusedSlot
                        if (slot?.isMigrationCandidate == true) {
                            savesDelegate.showDeleteLegacyConfirmation()
                        } else {
                            savesDelegate.showDeleteConfirmation()
                        }
                    }
                    SaveFocusColumn.HISTORY -> savesDelegate.showDeleteVersionConfirmation()
                }
            }
            SaveTab.STATES -> statesDelegate.showStateDeleteConfirmation()
        }
    }

    fun dismissSlotPicker() = savesDelegate.dismissSlotPicker()

    fun setSlotPickerIndex(index: Int) = savesDelegate.setSlotPickerIndex(index)

    fun tertiaryAction(scope: CoroutineScope) {
        val state = _state.value
        if (state.showSlotPicker || state.isVersionFocused) return
        if (state.showRestoreConfirmation || state.showRenameDialog ||
            state.showDeleteConfirmation || state.showMigrateConfirmation ||
            state.showDeleteLegacyConfirmation ||
            state.showStateReplaceAutoConfirmation) return

        when (state.selectedTab) {
            SaveTab.SAVES -> {
                when (state.saveFocusColumn) {
                    SaveFocusColumn.SLOTS -> savesDelegate.showRenameSlotDialog()
                    SaveFocusColumn.HISTORY -> savesDelegate.showSlotPicker(scope)
                }
            }
            SaveTab.STATES -> {
                val entry = state.focusedStateEntry
                if (entry?.screenshotPath != null) {
                    statesDelegate.showScreenshotPreview()
                }
            }
        }
    }
}
