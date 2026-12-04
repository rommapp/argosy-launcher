package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.repository.MissingLocalGamesRepository
import com.nendo.argosy.data.repository.MissingRomSearch
import com.nendo.argosy.ui.screens.settings.MissingRomAction
import com.nendo.argosy.ui.screens.settings.MissingRomChoice
import com.nendo.argosy.ui.screens.settings.MissingRomsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The missing games page: the list, the device search the repository runs, and deletion of game
 * rows. Focus inside its modals lives here.
 */
class MissingRomsSettingsDelegate @Inject constructor(
    private val repository: MissingLocalGamesRepository
) {
    private val _state = MutableStateFlow(MissingRomsState())
    val state: StateFlow<MissingRomsState> = _state.asStateFlow()

    fun initialize(scope: CoroutineScope) {
        scope.launch {
            repository.observe().collect { games ->
                val ids = games.map { it.id }.toSet()
                _state.update { state ->
                    state.copy(
                        games = games,
                        actionsFor = state.actionsFor?.takeIf { it in ids },
                        confirmDeleteId = state.confirmDeleteId?.takeIf { it in ids },
                        confirmDeleteAll = state.confirmDeleteAll && games.isNotEmpty()
                    )
                }
            }
        }
        scope.launch {
            repository.search.collect { search -> _state.update { it.withSearch(search) } }
        }
    }

    fun findAll() {
        val state = _state.value
        if (state.searching) return
        repository.startSearch(state.games)
    }

    fun requestDeleteAll() {
        _state.update { if (it.searching || it.games.isEmpty()) it else it.copy(confirmDeleteAll = true) }
    }

    fun openActions(gameId: Long) {
        _state.update { if (it.searching) it else it.copy(actionsFor = gameId, actionsFocus = 0) }
    }

    fun closeActions() {
        _state.update { it.copy(actionsFor = null) }
    }

    fun moveActions(delta: Int) {
        _state.update { it.copy(actionsFocus = (it.actionsFocus + delta).mod(MissingRomAction.entries.size)) }
    }

    fun confirmActions() {
        runAction(MissingRomAction.entries[_state.value.actionsFocus])
    }

    fun runAction(action: MissingRomAction) {
        val game = _state.value.actionsGame ?: return
        _state.update { it.copy(actionsFor = null) }
        when (action) {
            MissingRomAction.FIND -> repository.startSearch(listOf(game), singleGameId = game.id)
            MissingRomAction.DELETE -> _state.update { it.copy(confirmDeleteId = game.id) }
        }
    }

    fun confirmDelete(scope: CoroutineScope) {
        val state = _state.value
        val targets = if (state.confirmDeleteAll) state.games else listOfNotNull(state.confirmDeleteGame)
        _state.update { it.copy(confirmDeleteId = null, confirmDeleteAll = false) }
        if (targets.isEmpty()) return
        scope.launch { repository.delete(targets) }
    }

    fun dismissDelete() {
        _state.update { it.copy(confirmDeleteId = null, confirmDeleteAll = false) }
    }

    fun moveChoice(delta: Int) {
        _state.update { state ->
            val size = state.choices.firstOrNull()?.paths?.size ?: return@update state
            state.copy(choiceFocus = (state.choiceFocus + delta).mod(size))
        }
    }

    fun confirmChoice() {
        pickChoice(_state.value.choiceFocus)
    }

    fun pickChoice(index: Int) {
        val choice = _state.value.choices.firstOrNull() ?: return
        val path = choice.paths.getOrNull(index) ?: return
        _state.update { it.copy(choiceFocus = 0) }
        repository.pickChoice(choice.gameId, path)
    }

    fun skipChoice() {
        _state.update { it.copy(choiceFocus = 0) }
        repository.skipChoice()
    }

    private fun MissingRomsState.withSearch(search: MissingRomSearch): MissingRomsState = copy(
        searching = search.running,
        searchingGameId = search.singleGameId,
        scannedFiles = search.scannedFiles,
        notFoundIds = search.notFoundIds,
        lastFound = search.lastFound,
        lastSearched = search.lastSearched,
        choices = search.choices.map { MissingRomChoice(it.gameId, it.title, it.paths) }
    )
}
