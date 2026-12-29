package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.domain.usecase.home.HomeSectionsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Edits the sections of the Home layout in use. Every finished change is stored right away.
 */
class HomeSectionsEditor @Inject constructor(
    private val homeSections: HomeSectionsUseCase,
    private val displayPreferences: DisplayPreferencesRepository
) {
    private val _state = MutableStateFlow(HomeSectionsEditorState())
    val state: StateFlow<HomeSectionsEditorState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var source: Job? = null

    fun open(scope: CoroutineScope) {
        this.scope = scope
        source?.cancel()
        source = scope.launch {
            val layout = displayPreferences.preferences.first().homeLayout
            _state.value = HomeSectionsEditorState(layout = layout.selected, sections = layout.sections)
            homeSections.offered(layout.selected).collect { offered ->
                _state.update { it.withSource(offered) }
            }
        }
    }

    fun close() {
        source?.cancel()
        source = null
        putBack()
    }

    fun focus(index: Int): Boolean = change { it.focusing(index) }

    fun jumpToPart(shown: Boolean): Boolean = change { it.jumpedToPart(shown) }

    fun swapFocused(wholeKind: Boolean = false): Boolean = change { it.swapped(wholeKind = wholeKind) }

    fun swapAt(index: Int): Boolean = change { it.swapped(index) }

    fun lift(index: Int = _state.value.focusedIndex): Boolean = change { it.lifted(index) }

    fun moveHeldBy(delta: Int): Boolean = change { it.heldMovedBy(delta) }

    fun moveHeldTo(shown: Boolean, index: Int): Boolean = change { it.heldAt(shown, index) }

    fun drop(): Boolean = change { it.dropped() }

    fun putBack(): Boolean = change { it.putBack() }

    private fun change(transform: (HomeSectionsEditorState) -> HomeSectionsEditorState?): Boolean {
        val before = _state.value
        val after = transform(before) ?: return false
        _state.value = after
        if (after.sections != before.sections) scope?.launch { homeSections.save(after.sections) }
        return after != before
    }
}
