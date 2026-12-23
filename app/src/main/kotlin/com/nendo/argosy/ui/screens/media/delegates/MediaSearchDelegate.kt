package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaLibraryUiState
import com.nendo.argosy.ui.screens.media.MediaSearchStatus
import com.nendo.argosy.ui.screens.media.MediaSearchUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Search on the media library: films and shows by title. [find] is asked once per submitted query,
 * never while typing.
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

    fun setDraft(text: String) = update { it.copy(draft = text) }

    fun openKeyboard() = update { it.copy(onField = true, keyboardOpen = true) }

    fun closeKeyboard() = update { it.copy(keyboardOpen = false) }

    fun focus(index: Int) = update { it.copy(onField = false, focusedIndex = index) }

    fun submit() {
        val query = state.value.search?.draft?.trim() ?: return
        if (query.isEmpty()) {
            searchJob?.cancel()
            update { MediaSearchUi(keyboardOpen = false) }
            return
        }
        update {
            MediaSearchUi(draft = it.draft, query = query, status = MediaSearchStatus.LOADING, keyboardOpen = false)
        }
        run(query) { search, items ->
            search.copy(items = items, status = MediaSearchStatus.READY, onField = items.isEmpty())
        }
    }

    /**
     * Reads the results in view again, keeping focus where it is.
     */
    fun refresh() {
        val query = state.value.search?.query?.takeIf { it.isNotEmpty() } ?: return
        run(query) { search, items ->
            search.copy(
                items = items,
                status = MediaSearchStatus.READY,
                focusedIndex = search.focusedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            )
        }
    }

    fun move(direction: GamesViewDirection): Boolean {
        val current = state.value
        val next = current.search?.moved(direction, current.columnsCount) ?: return false
        update { next }
        return true
    }

    private fun run(query: String, apply: (MediaSearchUi, List<MediaItemUi>) -> MediaSearchUi) {
        searchJob?.cancel()
        searchJob = scope.launch {
            val items = find(query)
            update { if (it.query == query) apply(it, items) else it }
        }
    }

    private fun update(transform: (MediaSearchUi) -> MediaSearchUi) {
        state.update { current -> current.copy(search = current.search?.let(transform)) }
    }
}
