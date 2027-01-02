package com.nendo.argosy.ui.screens.downloads

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloadGroup(val items: List<DownloadProgress>) {
    val primary: DownloadProgress
        get() = items.maxByOrNull { it.totalBytes } ?: items.first()

    val isGroup: Boolean get() = items.size > 1

    val isSideDownload: Boolean get() = primary.isSideDownload

    val state: DownloadState
        get() = when {
            !isGroup -> primary.state
            items.any { it.state == DownloadState.DOWNLOADING } -> DownloadState.DOWNLOADING
            items.any { it.state == DownloadState.CONVERTING } -> DownloadState.CONVERTING
            items.any { it.state == DownloadState.RETRYING } -> DownloadState.RETRYING
            items.any { it.state == DownloadState.WAITING_FOR_NETWORK } -> DownloadState.WAITING_FOR_NETWORK
            items.any { it.state == DownloadState.EXTRACTING } -> DownloadState.EXTRACTING
            items.any { it.state == DownloadState.MOVING } -> DownloadState.MOVING
            items.any { it.state == DownloadState.QUEUED } -> DownloadState.QUEUED
            items.any { it.state == DownloadState.PAUSED } -> DownloadState.PAUSED
            items.any { it.state == DownloadState.WAITING_FOR_STORAGE } -> DownloadState.WAITING_FOR_STORAGE
            items.any { it.state == DownloadState.FAILED } -> DownloadState.FAILED
            else -> DownloadState.COMPLETED
        }

    /**
     * One synthesized record per game: summed bytes, dominant state, n-of-m label.
     */
    fun aggregate(context: Context): DownloadProgress {
        if (!isGroup) return primary
        val done = items.count { it.state == DownloadState.COMPLETED }
        return primary.copy(
            bytesDownloaded = items.sumOf { it.bytesDownloaded },
            totalBytes = items.sumOf { it.totalBytes },
            bytesPerSecond = items.sumOf { it.bytesPerSecond },
            state = state,
            statusMessage = context.resources.getQuantityString(
                R.plurals.downloads_group_progress,
                items.size,
                done,
                items.size
            )
        )
    }
}

data class DownloadsUiState(
    val downloadState: DownloadQueueState = DownloadQueueState(),
    val focusedDownloadId: Long? = null,
    val maxActiveSlots: Int = 1,
    val focusArea: DownloadsFocusArea = DownloadsFocusArea.ROW,
    val pendingCancelId: Long? = null,
    val isLoaded: Boolean = false,
    val isTouchMode: Boolean = false
) {
    val activeItems: List<DownloadProgress>
        get() = buildList {
            addAll(downloadState.activeDownloads)
            val remainingSlots = maxActiveSlots - size
            if (remainingSlots > 0) {
                val pausedItems = downloadState.queue.filter { it.state == DownloadState.PAUSED }
                addAll(pausedItems.take(remainingSlots))
            }
        }

    private val activeDownloadIds: Set<Long>
        get() = activeItems.map { it.id }.toSet()

    val queuedItems: List<DownloadProgress>
        get() = downloadState.queue.filter { it.id !in activeDownloadIds }

    val completedItems: List<DownloadProgress>
        get() = downloadState.completed

    val allItems: List<DownloadProgress>
        get() = activeItems + queuedItems + completedItems

    val allGroups: List<DownloadGroup>
        get() {
            val byKey = LinkedHashMap<Long, MutableList<DownloadProgress>>()
            allItems.forEach { p ->
                byKey.getOrPut(if (p.gameId > 0) p.gameId else -p.id) { mutableListOf() }.add(p)
            }
            return byKey.values.map { DownloadGroup(it.toList()) }
        }

    val activeGroups: List<DownloadGroup>
        get() = allGroups.filter { g -> g.items.any { it.id in activeDownloadIds } }

    val queuedGroups: List<DownloadGroup>
        get() {
            val queuedIds = queuedItems.map { it.id }.toSet()
            return allGroups.filter { g ->
                g.items.none { it.id in activeDownloadIds } && g.items.any { it.id in queuedIds }
            }
        }

    val completedGroups: List<DownloadGroup>
        get() {
            val shown = (activeGroups + queuedGroups).toSet()
            return allGroups.filter { it !in shown }
        }

    val orderedGroups: List<DownloadGroup>
        get() = activeGroups + queuedGroups + completedGroups

    val focusedGroup: DownloadGroup?
        get() = orderedGroups.firstOrNull { g -> g.items.any { it.id == focusedDownloadId } }
            ?: orderedGroups.firstOrNull()

    val canStartAll: Boolean
        get() = downloadState.hasPaused

    val focusLayout: DownloadsFocusLayout
        get() = DownloadsFocusLayout(
            activeIds = activeGroups.map { it.primary.id },
            queuedIds = queuedGroups.map { it.primary.id },
            finishedIds = completedGroups.map { it.primary.id },
            hasStartAll = canStartAll
        )

    /**
     * The stop that holds focus. A header button that has left the screen hands focus back to the
     * focused download's row.
     */
    val focusedStop: DownloadsStop?
        get() {
            val header = when (focusArea) {
                DownloadsFocusArea.START_ALL -> DownloadsStop.StartAll
                DownloadsFocusArea.CLEAR_FINISHED -> DownloadsStop.ClearFinished
                DownloadsFocusArea.ROW, DownloadsFocusArea.ROW_CANCEL -> null
            }
            if (header != null && focusLayout.has(header)) return header
            return focusedGroup?.let { DownloadsStop.Row(it.primary.id) }
        }

    val focusedRowId: Long?
        get() = (focusedStop as? DownloadsStop.Row)?.id

    val isCancelFocused: Boolean
        get() = focusArea == DownloadsFocusArea.ROW_CANCEL && focusedRowId != null

    val focusedListIndex: Int
        get() = focusedStop?.let { focusLayout.listIndexOf(it) } ?: 0

    /**
     * The download whose cancel is waiting on its confirmation. Null once that download has finished.
     */
    val pendingCancelGroup: DownloadGroup?
        get() = pendingCancelId?.let { groupOf(it) }?.takeUnless { isFinished(it) }

    fun groupOf(rowId: Long): DownloadGroup? =
        orderedGroups.firstOrNull { g -> g.items.any { it.id == rowId } }

    fun isFinished(group: DownloadGroup): Boolean = group in completedGroups
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadManager: DownloadManager,
    private val storagePreferencesRepository: StoragePreferencesRepository,
    private val sideDownloads: SideDownloadRows
) : ViewModel() {

    private val _uiState = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                downloadManager.state,
                storagePreferencesRepository.preferences.map { it.maxConcurrentDownloads },
                sideDownloads.rows.onStart { emit(emptyList()) }
            ) { downloadState, maxActive, sideRows ->
                downloadState.with(sideRows) to maxActive
            }.collect { (merged, maxActive) ->
                val allItems = buildList {
                    addAll(merged.activeDownloads)
                    addAll(merged.queue)
                    addAll(merged.completed)
                }

                _uiState.update { current ->
                    val currentFocusedId = current.focusedDownloadId
                    val newFocusedId = when {
                        allItems.isEmpty() -> null
                        currentFocusedId != null && allItems.any { it.id == currentFocusedId } -> currentFocusedId
                        else -> allItems.firstOrNull()?.id
                    }
                    current.copy(
                        downloadState = merged,
                        focusedDownloadId = newFocusedId,
                        maxActiveSlots = maxActive,
                        isLoaded = true,
                        isTouchMode = current.isTouchMode && newFocusedId == currentFocusedId
                    )
                }
            }
        }
    }

    private fun focus(stop: DownloadsStop, area: DownloadsFocusArea? = null, touch: Boolean = false) {
        _uiState.update { state ->
            when (stop) {
                DownloadsStop.StartAll ->
                    state.copy(focusArea = DownloadsFocusArea.START_ALL, isTouchMode = touch)
                DownloadsStop.ClearFinished ->
                    state.copy(focusArea = DownloadsFocusArea.CLEAR_FINISHED, isTouchMode = touch)
                is DownloadsStop.Row -> state.copy(
                    focusedDownloadId = stop.id,
                    focusArea = area ?: DownloadsFocusArea.ROW,
                    isTouchMode = touch
                )
            }
        }
    }

    private fun moveFocus(delta: Int): Boolean {
        val state = _uiState.value
        val from = state.focusedStop ?: return false
        val next = state.focusLayout.step(from, delta) ?: return false
        focus(next)
        return true
    }

    private fun moveToCancel(): Boolean {
        val state = _uiState.value
        val rowId = state.focusedRowId ?: return false
        if (state.focusArea != DownloadsFocusArea.ROW) return false
        focus(DownloadsStop.Row(rowId), area = DownloadsFocusArea.ROW_CANCEL)
        return true
    }

    private fun moveToRow(): Boolean {
        val state = _uiState.value
        val rowId = state.focusedRowId ?: return false
        if (!state.isCancelFocused) return false
        focus(DownloadsStop.Row(rowId))
        return true
    }

    private fun returnFocusToRow() {
        _uiState.update { it.copy(focusArea = DownloadsFocusArea.ROW) }
    }

    private fun exitTouchMode() {
        if (_uiState.value.isTouchMode) {
            _uiState.update { it.copy(isTouchMode = false) }
        }
    }

    fun tapRow(rowId: Long, onNavigateToGame: (Long) -> Unit, onFreeSpace: () -> Unit) {
        focus(DownloadsStop.Row(rowId), touch = true)
        activateRow(rowId, onNavigateToGame, onFreeSpace)
    }

    fun tapCancel(rowId: Long) {
        focus(DownloadsStop.Row(rowId), area = DownloadsFocusArea.ROW_CANCEL, touch = true)
        requestCancel(rowId)
    }

    /**
     * Runs the main action of the row's state. False when that state has none.
     */
    fun activateRow(rowId: Long, onNavigateToGame: (Long) -> Unit, onFreeSpace: () -> Unit): Boolean {
        val state = _uiState.value
        val group = state.groupOf(rowId) ?: return false
        when (downloadMainAction(group.state, state.isFinished(group), group.isSideDownload)) {
            DownloadMainAction.PAUSE,
            DownloadMainAction.RESUME,
            DownloadMainAction.RETRY -> toggleGroup(group)
            DownloadMainAction.FREE_SPACE -> onFreeSpace()
            DownloadMainAction.VIEW -> onNavigateToGame(group.primary.gameId)
            DownloadMainAction.NONE -> return false
        }
        return true
    }

    private fun toggleGroup(group: DownloadGroup) {
        for (item in group.items) {
            if (group.isSideDownload) {
                sideDownloads.toggle(item)
                continue
            }
            when (item.state) {
                DownloadState.CONVERTING, DownloadState.DOWNLOADING, DownloadState.RETRYING,
                DownloadState.WAITING_FOR_NETWORK -> downloadManager.pauseDownload(item.rommId)
                DownloadState.PAUSED, DownloadState.WAITING_FOR_STORAGE ->
                    downloadManager.resumeDownload(item.gameId)
                DownloadState.FAILED -> downloadManager.retryDownload(item.id)
                DownloadState.QUEUED -> downloadManager.pauseDownload(item.rommId)
                else -> {}
            }
        }
    }

    /**
     * The row's trash button. A finished row leaves the list, a download with nothing fetched is
     * cancelled at once, and any other cancel waits on [confirmCancel].
     */
    fun requestCancel(rowId: Long) {
        val state = _uiState.value
        val group = state.groupOf(rowId) ?: return
        when {
            state.isFinished(group) -> group.items.forEach(::removeFromCompleted)
            cancelNeedsConfirmation(group.items) -> _uiState.update { it.copy(pendingCancelId = rowId) }
            else -> cancelGroup(group)
        }
    }

    fun confirmCancel() {
        val group = _uiState.value.pendingCancelGroup
        _uiState.update { it.copy(pendingCancelId = null) }
        group?.let { cancelGroup(it) }
    }

    fun dismissCancel() {
        _uiState.update { it.copy(pendingCancelId = null) }
    }

    private fun cancelGroup(group: DownloadGroup) {
        for (item in group.items) {
            if (group.isSideDownload) sideDownloads.cancel(item.id) else downloadManager.cancelDownload(item.rommId)
        }
    }

    fun clearFinished() {
        downloadManager.clearFinished()
        sideDownloads.clearFinished()
    }

    private fun removeFromCompleted(download: DownloadProgress) {
        if (download.isSideDownload) sideDownloads.dismiss(download) else downloadManager.removeFromCompleted(download.id)
    }

    fun startAllPaused() {
        downloadManager.resumeAllPaused()
    }

    fun createInputHandler(
        onBack: () -> Unit,
        onNavigateToGame: (Long) -> Unit,
        onFreeSpace: () -> Unit
    ): InputHandler = object : InputHandler {
        override fun onUp(): InputResult {
            exitTouchMode()
            return if (moveFocus(-1)) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onDown(): InputResult {
            exitTouchMode()
            return if (moveFocus(1)) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onLeft(): InputResult {
            exitTouchMode()
            return if (moveToRow()) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onRight(): InputResult {
            exitTouchMode()
            return if (moveToCancel()) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onConfirm(): InputResult {
            exitTouchMode()
            val state = _uiState.value
            return when (val stop = state.focusedStop) {
                null -> InputResult.UNHANDLED
                DownloadsStop.StartAll -> {
                    startAllPaused()
                    returnFocusToRow()
                    InputResult.HANDLED
                }
                DownloadsStop.ClearFinished -> {
                    clearFinished()
                    returnFocusToRow()
                    InputResult.HANDLED
                }
                is DownloadsStop.Row -> when {
                    state.isCancelFocused -> {
                        requestCancel(stop.id)
                        InputResult.HANDLED
                    }
                    activateRow(stop.id, onNavigateToGame, onFreeSpace) -> InputResult.HANDLED
                    else -> InputResult.UNHANDLED
                }
            }
        }

        override fun onBack(): InputResult {
            exitTouchMode()
            onBack()
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult {
            exitTouchMode()
            return InputResult.UNHANDLED
        }

        override fun onContextMenu(): InputResult {
            exitTouchMode()
            val rowId = _uiState.value.focusedRowId ?: return InputResult.UNHANDLED
            requestCancel(rowId)
            return InputResult.HANDLED
        }
    }
}
