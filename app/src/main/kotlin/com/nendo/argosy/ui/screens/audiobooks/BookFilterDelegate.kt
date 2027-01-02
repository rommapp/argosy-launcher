package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.ui.components.filter.FilterPanelOutcome
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BookFilterUi(val panel: BookFilterPanel = BookFilterPanel(), val isOpen: Boolean = false)

/**
 * The Audiobooks page's filter drawer and the filters it holds.
 */
class BookFilterDelegate {
    private val _state = MutableStateFlow(BookFilterUi())
    val state: StateFlow<BookFilterUi> = _state.asStateFlow()

    fun setGenres(genres: List<String>) = _state.update { it.copy(panel = it.panel.copy(genres = genres)) }

    fun setServers(servers: List<BookServerUi>) = change { it.withServers(servers) }

    fun open() = _state.update {
        it.copy(panel = it.panel.withCategory(BookFilterCategory.SORT).withFocus(inOptions = false), isOpen = true)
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

    fun selectCategory(category: BookFilterCategory) =
        change { it.withCategory(category).withFocus(inOptions = false) }

    fun selectOption(index: Int) = change { it.copy(optionIndex = index, inOptions = true).confirmed() }

    fun resetCategory() = change { it.categoryReset() }

    fun clearAll() = change { it.copy(filters = BookFilters(), onClearAll = false) }

    private fun change(transform: (BookFilterPanel) -> BookFilterPanel) =
        _state.update { it.copy(panel = transform(it.panel)) }
}
