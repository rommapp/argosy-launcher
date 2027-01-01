package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.RetroPatternsRepository
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.navigation.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The game or platform a pattern is being chosen for.
 */
data class PatternTarget(val use: PatternUse, val platformSlug: String) {
    val gameId: Long? get() = use.key.takeIf { use.kind == PatternUseKind.GAME }?.toLongOrNull()

    /**
     * The editor's route to a new pattern for this.
     */
    val newRoute: String
        get() = gameId?.let { Screen.PatternEditor.createRoute(gameId = it) } ?: Screen.PatternEditor.createRoute(platform = platformSlug)

    companion object {
        fun game(id: Long, title: String, platformSlug: String) =
            PatternTarget(PatternUse(PatternUseKind.GAME, id.toString(), title), platformSlug)

        fun platform(slug: String, name: String) =
            PatternTarget(PatternUse(PatternUseKind.PLATFORM, PlatformDefinitions.getCanonicalSlug(slug), name), slug)
    }
}

/**
 * The rows for [target]: one that starts a new pattern, one that leaves it without its own, then
 * every pattern the player has.
 */
data class PatternChooserState(val target: PatternTarget, val patterns: List<RetroPattern>, val focusIndex: Int = 0) {
    val rowCount: Int get() = patterns.size + FIRST_PATTERN

    val chosenIndex: Int
        get() = patterns.indexOfFirst { it.isFor(target.use) }.let { if (it < 0) DEFAULT else it + FIRST_PATTERN }

    val chosen: RetroPattern? get() = patterns.getOrNull(chosenIndex - FIRST_PATTERN)

    companion object {
        const val NEW = 0
        const val DEFAULT = 1
        const val FIRST_PATTERN = 2
    }
}

private fun RetroPattern.isFor(use: PatternUse): Boolean = uses.any(use::isSameAs)

/**
 * Gives one game or platform a pattern the player already has, or opens the editor on a new one.
 */
class PatternChooser @Inject constructor(private val repository: RetroPatternsRepository) {
    private val _state = MutableStateFlow<PatternChooserState?>(null)

    /**
     * What is being chosen, or null while the menu is closed.
     */
    val state: StateFlow<PatternChooserState?> = _state.asStateFlow()

    private val _routes = Channel<String>(Channel.BUFFERED)

    /**
     * The editor's route each time one is to open.
     */
    val routes = _routes.receiveAsFlow()

    fun open(scope: CoroutineScope, target: PatternTarget) {
        scope.launch {
            val opened = PatternChooserState(target, repository.patterns.first())
            _state.value = opened.copy(focusIndex = opened.chosenIndex)
        }
    }

    fun close() {
        _state.value = null
    }

    fun moveFocus(delta: Int): Boolean {
        val state = _state.value ?: return false
        val next = state.focusIndex + delta
        if (next !in 0 until state.rowCount) return false
        _state.update { it?.copy(focusIndex = next) }
        return true
    }

    fun confirmFocused(scope: CoroutineScope) {
        _state.value?.let { choose(scope, it.focusIndex) }
    }

    /**
     * Takes the row at [index] and closes the menu.
     */
    fun choose(scope: CoroutineScope, index: Int) {
        val state = _state.value ?: return
        val use = state.target.use
        close()
        when (index) {
            PatternChooserState.NEW -> _routes.trySend(state.target.newRoute)
            PatternChooserState.DEFAULT -> state.chosen?.let { chosen ->
                scope.launch { repository.save(chosen.copy(uses = chosen.uses.filterNot(use::isSameAs))) }
            }
            state.chosenIndex -> Unit
            else -> state.patterns.getOrNull(index - PatternChooserState.FIRST_PATTERN)?.let { pattern ->
                scope.launch { repository.save(pattern.copy(uses = pattern.uses + use)) }
            }
        }
    }
}
