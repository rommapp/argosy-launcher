package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.usecase.home.HomeSectionsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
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

    /**
     * Starts editing with the cursor on [focusOn], or on the first section.
     */
    fun open(scope: CoroutineScope, focusOn: HomeSectionKey? = null) {
        this.scope = scope
        source?.cancel()
        _state.value = HomeSectionsEditorState()
        source = scope.launch {
            val layout = displayPreferences.preferences.first().homeLayout
            _state.value = HomeSectionsEditorState(layout = layout.selected, sections = layout.sections)
            homeSections.offered(layout.selected).collectIndexed { emission, offered ->
                _state.update { before ->
                    val next = before.withSource(offered)
                    if (emission > 0 || focusOn == null) next else next.focusing(next.indexOf(focusOn))
                }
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

    fun stepOnGrid(direction: GridDirection2D, columns: Int): Boolean = change { it.gridStepped(direction, columns) }

    fun moveHeldTo(shown: Boolean, index: Int): Boolean = change { it.heldAt(shown, index) }

    /**
     * Takes the lifted section to [itemIndex] of a list or grid that draws a heading, the shown
     * part, another heading and the hidden part.
     */
    fun dragHeldTo(itemIndex: Int) {
        val now = _state.value
        val held = now.held ?: return
        val hiddenHeading = now.shown.size + 1
        val lastShown = if (held.shown) hiddenHeading - 1 else hiddenHeading
        if (itemIndex <= lastShown) {
            moveHeldTo(shown = true, index = itemIndex - 1)
        } else {
            moveHeldTo(shown = false, index = itemIndex - lastShown - 1)
        }
    }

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
