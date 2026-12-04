package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.metadata.MetadataApplyResult
import com.nendo.argosy.data.metadata.MetadataMatchSearch
import com.nendo.argosy.data.metadata.MetadataSearchResult
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class MatchPhase { LOADING, RESULTS, EMPTY, ERROR, NEEDS_IGDB }

data class MatchCandidateUi(
    val igdbId: Long,
    val title: String,
    val releaseYear: Int?,
    val coverUrl: String?
)

/**
 * The "Match a different game" search. [focusIndex] 0 is the search field; 1 and up are rows of
 * [results].
 */
data class MetadataMatchState(
    val visible: Boolean = false,
    val query: String = "",
    val phase: MatchPhase = MatchPhase.LOADING,
    val results: List<MatchCandidateUi> = emptyList(),
    val focusIndex: Int = 0,
    val keyboardOpen: Boolean = false,
    val applying: Boolean = false,
    val applyFailed: Boolean = false
) {
    val searchFocused: Boolean get() = focusIndex == 0
    val focusedResult: MatchCandidateUi? get() = results.getOrNull(focusIndex - 1)
}

class MetadataMatchDelegate @Inject constructor(
    private val matchSearch: MetadataMatchSearch
) {
    private val _state = MutableStateFlow(MetadataMatchState())
    val state: StateFlow<MetadataMatchState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var gameId: Long = -1L
    private var onApplied: () -> Unit = {}
    private var job: Job? = null

    fun open(scope: CoroutineScope, gameId: Long, title: String, onApplied: () -> Unit) {
        this.scope = scope
        this.gameId = gameId
        this.onApplied = onApplied
        _state.value = MetadataMatchState(visible = true, query = title)
        search()
    }

    fun dismiss() {
        if (_state.value.applying) return
        job?.cancel()
        _state.value = MetadataMatchState()
    }

    fun setQuery(text: String) {
        _state.update { it.copy(query = text) }
    }

    fun openKeyboard() {
        _state.update { it.copy(focusIndex = 0, keyboardOpen = true) }
    }

    fun closeKeyboard() {
        _state.update { it.copy(keyboardOpen = false) }
    }

    fun moveFocus(delta: Int) {
        _state.update { state ->
            if (state.applying) state
            else state.copy(focusIndex = (state.focusIndex + delta).mod(state.results.size + 1), applyFailed = false)
        }
    }

    fun confirmFocused() {
        val state = _state.value
        val result = state.focusedResult
        if (result == null) openKeyboard() else select(result)
    }

    fun select(candidate: MatchCandidateUi) {
        val launchScope = scope ?: return
        if (_state.value.applying) return
        _state.update { state ->
            state.copy(focusIndex = state.results.indexOf(candidate) + 1, applying = true, applyFailed = false)
        }
        job?.cancel()
        job = launchScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { matchSearch.applyMatch(gameId, candidate.igdbId) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "applying match ${candidate.igdbId} to game $gameId failed", e)
                MetadataApplyResult.Failed
            }
            when (result) {
                MetadataApplyResult.Applied -> {
                    _state.value = MetadataMatchState()
                    onApplied()
                }
                MetadataApplyResult.NotConfigured -> _state.update {
                    it.copy(applying = false, phase = MatchPhase.NEEDS_IGDB, results = emptyList(), focusIndex = 0)
                }
                MetadataApplyResult.Failed -> _state.update { it.copy(applying = false, applyFailed = true) }
            }
        }
    }

    fun search() {
        val launchScope = scope ?: return
        val query = _state.value.query.trim()
        _state.update {
            it.copy(phase = MatchPhase.LOADING, results = emptyList(), focusIndex = 0, keyboardOpen = false, applyFailed = false)
        }
        job?.cancel()
        job = launchScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { matchSearch.search(gameId, query) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "match search for game $gameId failed", e)
                MetadataSearchResult.Failed
            }
            _state.update { it.withSearchResult(result) }
        }
    }

    private companion object {
        const val TAG = "MetadataMatch"
    }
}

internal fun MetadataMatchState.withSearchResult(result: MetadataSearchResult): MetadataMatchState = when (result) {
    MetadataSearchResult.NotConfigured -> copy(phase = MatchPhase.NEEDS_IGDB)
    MetadataSearchResult.Failed -> copy(phase = MatchPhase.ERROR)
    is MetadataSearchResult.Found -> if (result.candidates.isEmpty()) {
        copy(phase = MatchPhase.EMPTY)
    } else {
        copy(
            phase = MatchPhase.RESULTS,
            results = result.candidates.map { MatchCandidateUi(it.igdbId, it.title, it.releaseYear, it.coverUrl) },
            focusIndex = 1
        )
    }
}
