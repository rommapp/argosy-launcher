package com.nendo.argosy.ui.screens.syncmonitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.PlatformSyncRow
import com.nendo.argosy.data.remote.romm.PlatformSyncState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.SyncProgress
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.PlatformSyncQueue
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SyncMonitorViewModel @Inject constructor(
    private val romMRepository: RomMRepository,
    private val platformSyncQueue: PlatformSyncQueue,
    private val platformRepository: PlatformRepository,
    private val gameRepository: GameRepository,
    private val saveSyncRepository: SaveSyncRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncMonitorUiState())
    val uiState: StateFlow<SyncMonitorUiState> = _uiState.asStateFlow()

    private val heldInPlace = MutableStateFlow<Set<Long>>(emptySet())
    private var releaseHeldRows: Job? = null

    private companion object {
        const val ENABLED_ROW_HOLD_MS = 2_500L
    }

    init {
        viewModelScope.launch {
            val library = combine(
                platformRepository.observeAllPlatforms(),
                gameRepository.observeCountsByPlatform(),
                gameRepository.observeDownloadedCountsByPlatform(),
                saveSyncRepository.observeSaveCountsByPlatform(),
                romMRepository.syncProgress
            ) { platforms, games, downloaded, saves, progress ->
                LibrarySnapshot(platforms.filter { it.id >= 0 }, games, downloaded, saves, progress)
            }
            val queue = combine(
                platformSyncQueue.isLibraryBusy,
                platformSyncQueue.busyPlatformIds
            ) { libraryBusy, busyIds -> libraryBusy to busyIds }

            combine(library, queue, heldInPlace) { snapshot, (libraryBusy, busyIds), held ->
                val activity = snapshot.progress.platforms.associateBy { it.platformId }
                val rows = snapshot.platforms.map { platform ->
                    buildRow(platform, snapshot, activity[platform.id], busyIds)
                }
                Triple(syncMonitorSections(rows, held), snapshot.progress.isSyncing, libraryBusy to busyIds)
            }.collect { (sections, isSyncing, queueState) ->
                val (libraryBusy, busyIds) = queueState
                val (enabled, disabled) = sections
                _uiState.update { state ->
                    val ordered = enabled + disabled
                    val active = ordered.indexOfFirst { it.state == PlatformSyncState.SYNCING }
                    state.copy(
                        isSyncing = isSyncing,
                        libraryBusy = libraryBusy,
                        busyPlatformIds = busyIds,
                        enabledRows = enabled,
                        disabledRows = disabled,
                        focusedIndex = resolveSyncMonitorFocus(
                            state.rows, state.focusedIndex, state.followActive, ordered, active
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            syncPreferencesRepository.preferences.collect { prefs ->
                _uiState.update {
                    it.copy(
                        lastSyncedAt = prefs.lastRommSync,
                        isConnected = romMRepository.isConnected()
                    )
                }
            }
        }
    }

    private data class LibrarySnapshot(
        val platforms: List<PlatformEntity>,
        val games: Map<Long, Int>,
        val downloaded: Map<Long, Int>,
        val saves: Map<Long, Int>,
        val progress: SyncProgress
    )

    private fun buildRow(
        platform: PlatformEntity,
        snapshot: LibrarySnapshot,
        activity: PlatformSyncRow?,
        busyIds: Set<Long>
    ): SyncMonitorRow {
        val reported = activity?.state ?: PlatformSyncState.IDLE
        val state = if (reported == PlatformSyncState.IDLE && platform.id in busyIds) {
            PlatformSyncState.QUEUED
        } else {
            reported
        }
        return SyncMonitorRow(
            platformId = platform.id,
            name = platform.name,
            slug = platform.slug,
            syncEnabled = platform.syncEnabled,
            games = snapshot.games[platform.id] ?: 0,
            downloaded = snapshot.downloaded[platform.id] ?: 0,
            withSaves = snapshot.saves[platform.id] ?: 0,
            state = state,
            gamesDone = activity?.gamesDone ?: 0,
            gamesTotal = activity?.gamesTotal ?: 0,
            added = activity?.added ?: 0,
            updated = activity?.updated ?: 0,
            removed = activity?.removed ?: 0,
            error = activity?.error
        )
    }

    private fun moveFocus(delta: Int): Boolean {
        var moved = false
        _uiState.update { state ->
            if (state.rows.isEmpty()) return@update state
            val current = SyncMonitorFocus(onHeader = state.headerFocused, index = state.focusedIndex)
            val next = stepSyncMonitorFocus(current, state.rows.size, delta)
            moved = next != current
            state.copy(
                headerFocused = next.onHeader,
                focusedIndex = next.index,
                followActive = if (next.onHeader) state.followActive else next.index == state.activeIndex
            )
        }
        return moved
    }

    fun focusRow(index: Int) {
        _uiState.update { state ->
            if (index !in state.rows.indices) return@update state
            state.copy(headerFocused = false, focusedIndex = index, followActive = index == state.activeIndex)
        }
    }

    fun syncAll() {
        if (!_uiState.value.canSyncAll) return
        platformSyncQueue.enqueueLibrary()
        _uiState.update { it.copy(followActive = true) }
    }

    /**
     * Syncs one platform, enabling it first when it was excluded. A platform turned back on holds
     * no games until it is synced, so enabling several queues one job each and they run in turn.
     */
    fun activateFocusedRow() {
        val state = _uiState.value
        val row = state.focusedRow ?: return
        if (!row.syncEnabled) {
            holdInPlace(row.platformId)
            viewModelScope.launch {
                platformRepository.updateSyncEnabled(row.platformId, true)
                if (!_uiState.value.isConnected) return@launch
                platformSyncQueue.enqueuePlatformAfterLibrary(row.platformId, row.name)
            }
            return
        }
        if (!state.canSyncFocused) return
        platformSyncQueue.enqueuePlatform(row.platformId, row.name)
    }

    private fun holdInPlace(platformId: Long) {
        heldInPlace.update { it + platformId }
        releaseHeldRows?.cancel()
        releaseHeldRows = viewModelScope.launch {
            delay(ENABLED_ROW_HOLD_MS)
            heldInPlace.value = emptySet()
        }
    }

    /**
     * Tells the screen's input whether a detail pane sits beside the list. Without one, Confirm
     * on a row opens the platform's detail over the list.
     */
    fun setPaneVisible(visible: Boolean) {
        _uiState.update { state ->
            if (state.paneVisible == visible) state
            else state.copy(paneVisible = visible, detailPlatformId = state.detailPlatformId.takeUnless { visible })
        }
    }

    fun openDetail() {
        _uiState.update { state ->
            val row = state.focusedRow
            if (row == null || state.isHeaderFocused || state.paneVisible) state
            else state.copy(detailPlatformId = row.platformId, detailFocus = SyncDetailButton.ACT)
        }
    }

    fun closeDetail() {
        _uiState.update { it.copy(detailPlatformId = null) }
    }

    fun focusDetailButton(button: SyncDetailButton) {
        _uiState.update { it.copy(detailFocus = button) }
    }

    /**
     * Runs the open detail's action on its platform and closes the detail. Returns false, and
     * leaves the detail open, when the platform cannot be synced now.
     */
    fun actOnDetailRow(): Boolean {
        val state = _uiState.value
        val row = state.detailRow ?: return false
        if (!state.canActOn(row)) return false
        focusRow(state.rows.indexOf(row))
        activateFocusedRow()
        closeDetail()
        return true
    }

    val detailInputHandler: InputHandler = object : InputHandler {
        private fun moveButton(delta: Int): InputResult {
            val current = _uiState.value.detailFocus
            val next = stepSyncDetailButton(current, delta)
            if (next == current) return InputResult.handled(SoundType.BOUNDARY)
            focusDetailButton(next)
            return InputResult.HANDLED
        }

        override fun onLeft(): InputResult = moveButton(-1)

        override fun onRight(): InputResult = moveButton(1)

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            val offersAction = state.detailRow?.let(::syncMonitorRowOffersAction) == true
            if (state.detailFocus == SyncDetailButton.CLOSE || !offersAction) {
                closeDetail()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            return if (actOnDetailRow()) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onBack(): InputResult {
            closeDetail()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onUp(): InputResult = InputResult.HANDLED
        override fun onDown(): InputResult = InputResult.HANDLED
        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onLongSelect(): InputResult = InputResult.HANDLED
    }

    fun createInputHandler(onBack: () -> Unit): InputHandler = object : InputHandler {
        override fun onUp(): InputResult =
            if (moveFocus(-1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

        override fun onDown(): InputResult =
            if (moveFocus(1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            if (state.isHeaderFocused) {
                if (!state.canSyncAll) return InputResult.handled(SoundType.BOUNDARY)
                syncAll()
                return InputResult.HANDLED
            }
            val row = state.focusedRow ?: return InputResult.UNHANDLED
            if (!state.paneVisible) {
                openDetail()
                return InputResult.HANDLED
            }
            if (!row.syncEnabled || state.canSyncFocused) {
                activateFocusedRow()
                return InputResult.HANDLED
            }
            return InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onSecondaryAction(): InputResult {
            if (!_uiState.value.canSyncAll) return InputResult.handled(SoundType.BOUNDARY)
            syncAll()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            onBack()
            return InputResult.HANDLED
        }
    }
}
