package com.nendo.argosy.ui.screens.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "MusicSearch"

/**
 * Search on the Music screen. The library is read once per submitted query, never while typing.
 * [onOpenHit] receives the result the player confirmed on.
 */
class MusicSearchDelegate(
    private val librarySearch: MusicLibrarySearch,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<MusicUiState>,
    private val onOpenHit: (MusicSearchHit) -> Unit
) {
    private var searchJob: Job? = null

    fun open() {
        searchJob?.cancel()
        state.update { it.copy(search = MusicSearchUiState(), zone = MusicZone.COLUMNS) }
    }

    fun close() {
        searchJob?.cancel()
        state.update { it.copy(search = null) }
    }

    fun setDraft(text: String) = update { it.copy(draft = text) }

    fun openKeyboard() = update { it.copy(zone = MusicSearchZone.FIELD, index = 0, keyboardOpen = true) }

    fun closeKeyboard() = update { it.copy(keyboardOpen = false) }

    fun setColumns(columns: Int) = update { search ->
        if (search.columns == columns) search else search.copy(columns = columns.coerceAtLeast(1))
    }

    fun submit() {
        val query = state.value.search?.draft?.trim() ?: return
        searchJob?.cancel()
        if (query.isEmpty()) {
            update { MusicSearchUiState(keyboardOpen = false, columns = it.columns) }
            return
        }
        update {
            it.copy(
                query = query,
                kind = null,
                hits = emptyList(),
                status = MusicSearchStatus.LOADING,
                zone = MusicSearchZone.FIELD,
                index = 0,
                keyboardOpen = false
            )
        }
        searchJob = scope.launch {
            val hits = musicGuarded(TAG, "search") { librarySearch.search(query) }
            update { search ->
                when {
                    search.query != query -> search
                    hits == null -> search.copy(status = MusicSearchStatus.FAILED, zone = MusicSearchZone.GRID, index = 0)
                    hits.isEmpty() -> search.copy(status = MusicSearchStatus.READY)
                    else -> search.copy(hits = hits, status = MusicSearchStatus.READY, zone = MusicSearchZone.GRID, index = 0)
                }
            }
        }
    }

    fun move(dx: Int, dy: Int): Boolean = change { it.moved(dx, dy) }

    fun stepKind(delta: Int): Boolean = change { it.kindStepped(delta) }

    fun selectKind(kind: MusicSearchKind?) = update { search ->
        search.copy(kind = kind, zone = MusicSearchZone.KINDS, index = search.kinds.indexOf(kind).coerceAtLeast(0))
    }

    fun confirm() {
        val search = state.value.search ?: return
        when (search.zone) {
            MusicSearchZone.FIELD -> openKeyboard()
            MusicSearchZone.KINDS -> Unit
            MusicSearchZone.GRID -> confirmAt(search.index)
        }
    }

    fun confirmAt(index: Int) {
        val search = state.value.search ?: return
        if (search.status == MusicSearchStatus.FAILED) {
            submit()
            return
        }
        search.visibleHits.getOrNull(index)?.let(onOpenHit)
    }

    private fun change(transform: (MusicSearchUiState) -> MusicSearchUiState?): Boolean {
        var changed = false
        state.update { current ->
            val next = current.search?.let(transform)
            changed = next != null
            if (next == null) current else current.copy(search = next)
        }
        return changed
    }

    private fun update(transform: (MusicSearchUiState) -> MusicSearchUiState) {
        state.update { current -> current.copy(search = current.search?.let(transform)) }
    }
}
