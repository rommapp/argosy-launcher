package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The player's own patterns in a grid, after the tile that starts a new one. [deleting] is the one the
 * player is asked about.
 */
data class PatternBrowserState(
    val patterns: List<RetroPattern> = emptyList(),
    val focusedIndex: Int = 0,
    val columns: Int = 1,
    val deleting: RetroPattern? = null
) {
    val focused: RetroPattern? get() = patterns.getOrNull(focusedIndex - 1)

    /**
     * The tile [dx] and [dy] away, or null past the edges of the grid.
     */
    fun beside(dx: Int, dy: Int): Int? {
        if (focusedIndex % columns + dx !in 0 until columns) return null
        val next = focusedIndex + dx + dy * columns
        val last = patterns.size
        return when {
            next in 0..last -> next
            dy > 0 && focusedIndex / columns < last / columns -> last
            else -> null
        }
    }
}

/**
 * Lists the player's patterns and opens the editor on them.
 */
class PatternBrowser @Inject constructor(private val repository: RetroPatternsRepository) {
    private val _state = MutableStateFlow(PatternBrowserState())
    val state: StateFlow<PatternBrowserState> = _state.asStateFlow()

    private val _routes = Channel<String>(Channel.BUFFERED)

    /**
     * The editor's route each time one is to open.
     */
    val routes = _routes.receiveAsFlow()

    fun start(scope: CoroutineScope) {
        scope.launch {
            repository.patterns.collect { patterns ->
                _state.update { it.copy(patterns = patterns, focusedIndex = it.focusedIndex.coerceAtMost(patterns.size)) }
            }
        }
    }

    fun setColumns(columns: Int) = _state.update { it.copy(columns = columns.coerceAtLeast(1)) }

    fun focus(index: Int) = _state.update { it.copy(focusedIndex = index.coerceIn(0, it.patterns.size)) }

    fun step(dx: Int, dy: Int): Boolean {
        focus(_state.value.beside(dx, dy) ?: return false)
        return true
    }

    fun openFocused() {
        _routes.trySend(Screen.PatternEditor.createRoute(patternId = _state.value.focused?.id))
    }

    fun duplicateFocused(): Boolean {
        val pattern = _state.value.focused ?: return false
        _routes.trySend(Screen.PatternEditor.createRoute(patternId = pattern.id, copy = true))
        return true
    }

    fun askToDelete(): Boolean {
        val pattern = _state.value.focused ?: return false
        _state.update { it.copy(deleting = pattern) }
        return true
    }

    fun keep() = _state.update { it.copy(deleting = null) }

    fun delete(scope: CoroutineScope) {
        val pattern = _state.value.deleting ?: return
        keep()
        scope.launch { repository.delete(pattern.id) }
    }
}

class PatternBrowserInput(private val browser: PatternBrowser) : InputHandler {
    override fun onUp(): InputResult = move(0, -1)

    override fun onDown(): InputResult = move(0, 1)

    override fun onLeft(): InputResult = if (browser.step(-1, 0)) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onRight(): InputResult = move(1, 0)

    private fun move(dx: Int, dy: Int): InputResult =
        if (browser.step(dx, dy)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onConfirm(): InputResult {
        browser.openFocused()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult = heard(browser.duplicateFocused())

    override fun onSecondaryAction(): InputResult = heard(browser.askToDelete())

    private fun heard(done: Boolean): InputResult =
        if (done) InputResult.HANDLED else InputResult.handled(SoundType.SILENT)
}
