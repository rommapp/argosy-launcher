package com.nendo.argosy.ui.screens.media.delegates

import com.nendo.argosy.ui.components.filter.FilterPanelOutcome
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import com.nendo.argosy.ui.screens.media.MediaFilterCategory
import com.nendo.argosy.ui.screens.media.MediaFilterPanel
import com.nendo.argosy.ui.screens.media.MediaFilters
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.mediaGenresOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The filters last left on each media library, for the life of the process.
 */
@Singleton
class MediaFilterMemory @Inject constructor() {
    private val byLibrary = ConcurrentHashMap<String, MediaFilters>()

    fun filtersFor(libraryId: String): MediaFilters = byLibrary[libraryId] ?: MediaFilters()

    fun remember(libraryId: String, filters: MediaFilters) {
        byLibrary[libraryId] = filters
    }
}

data class MediaFilterUi(
    val libraryId: String? = null,
    val panel: MediaFilterPanel = MediaFilterPanel(),
    val isOpen: Boolean = false
)

/**
 * The media library's filter drawer and the filters of the library in view.
 */
class MediaFilterDelegate @Inject constructor(private val memory: MediaFilterMemory) {
    private val _state = MutableStateFlow(MediaFilterUi())
    val state: StateFlow<MediaFilterUi> = _state.asStateFlow()

    fun showLibrary(libraryId: String?) {
        _state.update { current ->
            if (current.libraryId == libraryId) return@update current
            val filters = libraryId?.let(memory::filtersFor) ?: MediaFilters()
            MediaFilterUi(libraryId = libraryId, panel = MediaFilterPanel(filters = filters))
        }
    }

    fun setLibraryItems(items: List<MediaItemUi>) {
        val genres = mediaGenresOf(items)
        val isSeriesLibrary = items.any { it.isSeries }
        _state.update { it.copy(panel = it.panel.copy(genres = genres, isSeriesLibrary = isSeriesLibrary)) }
    }

    fun open(): Boolean {
        if (_state.value.libraryId == null) return false
        _state.update {
            it.copy(panel = it.panel.withCategory(MediaFilterCategory.SORT).withFocus(inOptions = false), isOpen = true)
        }
        return true
    }

    fun close() = _state.update { it.copy(isOpen = false) }

    /**
     * Routes one press to the open drawer. False when the press moved nothing.
     */
    fun press(press: FilterPanelPress): Boolean {
        val panel = _state.value.panel
        when (val outcome = panel.pressed(press)) {
            is FilterPanelOutcome.Moved -> {
                change { outcome.panel }
                return outcome.panel != panel
            }
            FilterPanelOutcome.Confirm -> change { it.confirmed() }
            FilterPanelOutcome.ClearAll -> clearAll()
            FilterPanelOutcome.Close -> close()
        }
        return true
    }

    fun selectCategory(category: MediaFilterCategory) =
        change { it.withCategory(category).withFocus(inOptions = false) }

    fun selectOption(index: Int) = change { it.copy(optionIndex = index, inOptions = true).confirmed() }

    fun resetCategory() = change { it.categoryReset() }

    fun clearAll() = change { it.copy(filters = MediaFilters(), onClearAll = false) }

    private fun change(transform: (MediaFilterPanel) -> MediaFilterPanel) {
        _state.update { it.copy(panel = transform(it.panel)) }
        val current = _state.value
        current.libraryId?.let { memory.remember(it, current.panel.filters) }
    }
}
