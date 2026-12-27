package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.MediaSearchStatus
import com.nendo.argosy.ui.screens.media.MediaSearchUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Search on the media library: films and shows by title. [find] is asked once typing rests, and at
 * once when the query is submitted.
 */
class MediaSearchDelegate(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<MediaLibraryUiState>,
    private val find: suspend (String) -> List<MediaItemUi>
) {
    private var searchJob: Job? = null

    fun open() {
        searchJob?.cancel()
        state.update { it.copy(search = MediaSearchUi()) }
    }

    fun close() {
        searchJob?.cancel()
        state.update { it.copy(search = null) }
    }

    fun setDraft(text: String) {
        val before = state.value.search ?: return
        update { it.copy(draft = text) }
        val query = text.trim()
        when (query) {
            before.draft.trim() -> Unit
            "" -> clearResults()
            else -> look(query, afterMs = TYPING_REST_MS)
        }
    }

    fun openKeyboard() = update { it.copy(onField = true, keyboardOpen = true) }

    fun closeKeyboard() = update { it.copy(keyboardOpen = false) }

    fun focus(index: Int) = update { it.copy(onField = false, focusedIndex = index) }

    /**
     * Closes the keyboard and moves onto the results, once there are any.
     */
    fun submit() {
        val query = state.value.search?.draft?.trim() ?: return
        closeKeyboard()
        if (query.isEmpty()) clearResults() else look(query, afterMs = 0, entersResults = true)
    }

    /**
     * Reads the results in view again, keeping focus where it is.
     */
    fun refresh() {
        val query = state.value.search?.query?.takeIf { it.isNotEmpty() } ?: return
        searchJob?.cancel()
        searchJob = scope.launch {
            val items = find(query)
            update { search ->
                val last = (items.size - 1).coerceAtLeast(0)
                if (search.query != query) search
                else search.copy(items = items, focusedIndex = search.focusedIndex.coerceIn(0, last))
            }
        }
    }

    fun move(direction: GamesViewDirection): Boolean {
        val current = state.value
        val next = current.search?.moved(direction, current.columnsCount) ?: return false
        update { next }
        return true
    }

    private fun clearResults() {
        searchJob?.cancel()
        update { MediaSearchUi(draft = it.draft, keyboardOpen = it.keyboardOpen) }
    }

    private fun look(query: String, afterMs: Long, entersResults: Boolean = false) {
        searchJob?.cancel()
        searchJob = scope.launch {
            delay(afterMs)
            update {
                it.copy(
                    query = query,
                    status = if (it.items.isEmpty()) MediaSearchStatus.LOADING else MediaSearchStatus.READY
                )
            }
            val items = find(query)
            update {
                it.copy(
                    items = items,
                    status = MediaSearchStatus.READY,
                    focusedIndex = 0,
                    onField = items.isEmpty() || (it.onField && !entersResults)
                )
            }
        }
    }

    private fun update(transform: (MediaSearchUi) -> MediaSearchUi) {
        state.update { current -> current.copy(search = current.search?.let(transform)) }
    }

    private companion object {
        const val TYPING_REST_MS = 250L
    }
}
