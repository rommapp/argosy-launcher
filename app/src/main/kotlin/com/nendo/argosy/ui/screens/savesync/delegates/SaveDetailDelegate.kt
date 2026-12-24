package com.nendo.argosy.ui.screens.savesync.delegates

import android.util.Log
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.QuickNavigationSource
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.savesync.ACTIVITY_DEBOUNCE_MS
import com.nendo.argosy.ui.screens.savesync.GameSaveRow
import com.nendo.argosy.ui.screens.savesync.SaveDetailUi
import com.nendo.argosy.ui.screens.savesync.SaveSyncRow
import com.nendo.argosy.ui.screens.savesync.SaveSyncUiState
import com.nendo.argosy.ui.screens.savesync.hasPlaythroughChoice
import com.nendo.argosy.ui.screens.savesync.playthroughHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

private const val TAG = "SaveDetailDelegate"

class SaveDetailDelegate(
    scope: CoroutineScope,
    private val uiState: StateFlow<SaveSyncUiState>,
    private val getUnifiedSaves: GetUnifiedSavesUseCase,
    private val quickNavigation: QuickNavigationSource
) {
    private val _detailFocus = MutableStateFlow<Int?>(null)
    private val _playthroughIndex = MutableStateFlow(0)
    private val _playthroughPickerRequest = MutableStateFlow(0)

    @Volatile private var paneShown = true

    val paneVisible: Boolean get() = paneShown

    val isOpen: Boolean get() = _detailFocus.value != null

    private fun focusedGameRow(): GameSaveRow? = uiState.value.focusedRow as? GameSaveRow

    private fun choiceOffset(): Int =
        if (focusedGameRow()?.let(::hasPlaythroughChoice) == true) 1 else 0

    private fun playthroughFocused(): Boolean = _detailFocus.value == 0 && choiceOffset() == 1

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    private val focusedVersionSaves = combine(uiState, _playthroughIndex) { state, index ->
        val row = state.focusedRow as? GameSaveRow
        row?.let { SaveVersionKeys.ofRecord(it.gameId, it.slots.getOrNull(index)?.romFileId ?: SaveVersionKeys.MAIN_FILE) to it.lastSyncedAt }
    }
        .distinctUntilChanged()
        .debounce(ACTIVITY_DEBOUNCE_MS)
        .mapLatest { key -> key?.let { (version, _) -> version to loadSaves(version) } }

    /**
     * The focused game's detail. The saves are the shown playthrough's version's, from the same
     * history the game's saves drawer reads, loaded when focus settles.
     */
    val saveDetail: StateFlow<SaveDetailUi> = combine(
        uiState,
        _playthroughIndex,
        focusedVersionSaves.onStart { emit(null) },
        _detailFocus,
        _playthroughPickerRequest
    ) { state, playthroughIndex, versionSaves, focus, pickerRequest ->
        val row = state.focusedRow as? GameSaveRow ?: return@combine SaveDetailUi()
        val slot = row.slots.getOrNull(playthroughIndex)
        val version = SaveVersionKeys.ofRecord(row.gameId, slot?.romFileId ?: SaveVersionKeys.MAIN_FILE)
        val entries = versionSaves?.takeIf { it.first == version }?.second.orEmpty()
        val offset = if (hasPlaythroughChoice(row)) 1 else 0
        SaveDetailUi(
            gameId = row.gameId,
            playthroughIndex = playthroughIndex,
            history = slot?.let { playthroughHistory(entries, it) }.orEmpty(),
            playthroughFocused = offset == 1 && focus == 0,
            focusedEntry = focus?.minus(offset)?.takeIf { it >= 0 },
            pickerRequest = pickerRequest
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000), SaveDetailUi())

    private suspend fun loadSaves(version: SaveVersion): List<UnifiedSaveEntry> = withContext(Dispatchers.IO) {
        try {
            getUnifiedSaves(version)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Save history load failed for $version", e)
            emptyList()
        }
    }

    fun setPaneVisible(visible: Boolean) {
        paneShown = visible
    }

    fun reset() {
        _playthroughIndex.value = 0
        _detailFocus.value = null
    }

    fun close() {
        _detailFocus.value = null
    }

    fun open(): Boolean {
        val row = focusedGameRow() ?: return false
        if (row.slots.isEmpty() && paneVisible) return false
        _detailFocus.value = 0
        return true
    }

    fun selectPlaythrough(index: Int) {
        val row = focusedGameRow() ?: return
        val next = index.coerceIn(0, (row.slots.size - 1).coerceAtLeast(0))
        if (next == _playthroughIndex.value) return
        _playthroughIndex.value = next
        if (_detailFocus.value != null && !playthroughFocused()) _detailFocus.value = choiceOffset()
    }

    fun moveFocus(delta: Int): InputResult {
        val count = choiceOffset() + saveDetail.value.history.size.coerceAtLeast(1)
        var moved = false
        _detailFocus.update { current ->
            val next = current?.let { (it + delta).coerceIn(0, count - 1) }
            moved = next != null && next != current
            next
        }
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    fun onLeft(): InputResult? = when {
        playthroughFocused() -> stepPlaythrough(-1)
        isOpen -> {
            if (paneVisible) close()
            InputResult.HANDLED
        }
        else -> null
    }

    fun onRight(): InputResult? = when {
        playthroughFocused() -> stepPlaythrough(1)
        isOpen -> InputResult.HANDLED
        else -> null
    }

    fun onConfirm(row: SaveSyncRow?): Boolean {
        if (!isOpen && row is GameSaveRow && open()) return true
        if (!playthroughFocused()) return false
        _playthroughPickerRequest.update { it + 1 }
        return true
    }

    fun shoulderStep(direction: Int): InputResult {
        val drawerOpen = !paneVisible && isOpen
        return when {
            !paneVisible && !drawerOpen -> InputResult.UNHANDLED
            quickNavigation.enabled.value && !drawerOpen -> InputResult.UNHANDLED
            focusedGameRow()?.let(::hasPlaythroughChoice) != true ->
                if (drawerOpen) InputResult.handled(SoundType.BOUNDARY) else InputResult.UNHANDLED
            else -> stepPlaythrough(direction)
        }
    }

    private fun stepPlaythrough(direction: Int): InputResult {
        val row = focusedGameRow() ?: return InputResult.UNHANDLED
        if (row.slots.size < 2) return InputResult.handled(SoundType.BOUNDARY)
        val before = _playthroughIndex.value
        selectPlaythrough(before + direction)
        return if (_playthroughIndex.value != before) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }
}
