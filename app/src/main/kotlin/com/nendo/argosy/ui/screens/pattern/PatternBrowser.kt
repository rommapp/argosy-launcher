package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ReadyMadePatterns
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.domain.model.ReadyMadePattern
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private class Block(val first: Int, val size: Int, val columns: Int) {
    val lastRow: Int get() = (size - 1) / columns
}

/**
 * The player's own patterns in a grid after the tile that starts a new one, then the switch for the
 * ready-made ones and a grid of those while it is on. [deleting] is the one the player is asked about.
 */
data class PatternBrowserState(
    val patterns: List<RetroPattern> = emptyList(),
    val readyMade: List<ReadyMadePattern> = emptyList(),
    val usesReadyMade: Boolean = true,
    val focusedIndex: Int = 0,
    val columns: Int = 1,
    val deleting: RetroPattern? = null
) {
    val focused: RetroPattern? get() = patterns.getOrNull(focusedIndex - 1)

    val switchIndex: Int get() = patterns.size + 1

    val shownReadyMade: List<ReadyMadePattern> get() = if (usesReadyMade) readyMade else emptyList()

    val focusedReadyMade: ReadyMadePattern? get() = shownReadyMade.getOrNull(focusedIndex - switchIndex - 1)

    val lastIndex: Int get() = switchIndex + shownReadyMade.size

    private val blocks: List<Block>
        get() = listOf(
            Block(0, switchIndex, columns),
            Block(switchIndex, 1, 1),
            Block(switchIndex + 1, shownReadyMade.size, columns)
        ).filter { it.size > 0 }

    /**
     * The tile [dx] and [dy] away, or null past the edges of the page.
     */
    fun beside(dx: Int, dy: Int): Int? {
        val at = blocks.indexOfLast { focusedIndex >= it.first }
        val block = blocks[at]
        val place = focusedIndex - block.first
        val column = place % block.columns
        if (column + dx !in 0 until block.columns) return null
        val next = place + dx + dy * block.columns
        return when {
            next in 0 until block.size -> block.first + next
            dy > 0 && place / block.columns < block.lastRow -> block.first + block.size - 1
            dy > 0 -> blocks.getOrNull(at + 1)?.let { it.first + column.coerceAtMost(minOf(it.size, it.columns) - 1) }
            dy < 0 -> blocks.getOrNull(at - 1)?.let { it.first + (it.lastRow * it.columns + column).coerceAtMost(it.size - 1) }
            else -> null
        }
    }
}

/**
 * Lists the patterns and opens the editor on them.
 */
class PatternBrowser @Inject constructor(
    private val repository: RetroPatternsRepository,
    private val readyMade: ReadyMadePatterns
) {
    private val _state = MutableStateFlow(PatternBrowserState())
    val state: StateFlow<PatternBrowserState> = _state.asStateFlow()

    private val _routes = Channel<String>(Channel.BUFFERED)

    /**
     * The editor's route each time one is to open.
     */
    val routes = _routes.receiveAsFlow()

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(repository.patterns, readyMade.all, repository.usesReadyMade) { own, ready, isOn ->
                Triple(own, ready, isOn)
            }.collect { (own, ready, isOn) ->
                _state.update {
                    val next = it.copy(patterns = own, readyMade = ready, usesReadyMade = isOn)
                    next.copy(focusedIndex = it.focusedIndex.coerceAtMost(next.lastIndex))
                }
            }
        }
    }

    fun setColumns(columns: Int) = _state.update { it.copy(columns = columns.coerceAtLeast(1)) }

    fun focus(index: Int) = _state.update { it.copy(focusedIndex = index.coerceIn(0, it.lastIndex)) }

    fun step(dx: Int, dy: Int): Boolean {
        focus(_state.value.beside(dx, dy) ?: return false)
        return true
    }

    fun openFocused() {
        val state = _state.value
        val ready = state.focusedReadyMade
        _routes.trySend(Screen.PatternEditor.createRoute(patternId = ready?.id ?: state.focused?.id, copy = ready != null))
    }

    fun setUsesReadyMade(scope: CoroutineScope, isOn: Boolean) {
        scope.launch { repository.setUsesReadyMade(isOn) }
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

class PatternBrowserInput(
    private val browser: PatternBrowser,
    private val onUseReadyMade: (Boolean) -> Unit
) : InputHandler {
    override fun onUp(): InputResult = move(0, -1)

    override fun onDown(): InputResult = move(0, 1)

    override fun onLeft(): InputResult = if (browser.step(-1, 0)) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onRight(): InputResult = move(1, 0)

    private fun move(dx: Int, dy: Int): InputResult =
        if (browser.step(dx, dy)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onConfirm(): InputResult {
        val state = browser.state.value
        if (state.focusedIndex == state.switchIndex) {
            onUseReadyMade(!state.usesReadyMade)
            return InputResult.toggled(!state.usesReadyMade)
        }
        browser.openFocused()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult = heard(browser.duplicateFocused())

    override fun onSecondaryAction(): InputResult = heard(browser.askToDelete())

    private fun heard(done: Boolean): InputResult =
        if (done) InputResult.HANDLED else InputResult.handled(SoundType.SILENT)
}
