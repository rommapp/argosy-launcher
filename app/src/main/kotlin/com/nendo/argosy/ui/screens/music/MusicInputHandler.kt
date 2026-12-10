package com.nendo.argosy.ui.screens.music

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

class MusicInputHandler(
    private val viewModel: MusicViewModel,
    private val onExit: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenListening: () -> Unit
) : InputHandler {

    private val state: MusicUiState get() = viewModel.uiState.value

    private val boundary: InputResult get() = InputResult.handled(SoundType.BOUNDARY)

    private fun result(moved: Boolean): InputResult = if (moved) InputResult.HANDLED else boundary

    private val searching: Boolean get() = state.search != null

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private fun horizontal(delta: Int): InputResult {
        val current = state
        val contents = current.contents
        return when {
            current.search != null -> result(viewModel.search.move(delta, 0))
            contents?.actionFocus != null -> result(viewModel.moveContentsAction(delta))
            contents != null -> result(viewModel.moveAlbum(delta))
            current.zone == MusicZone.HEADER -> result(viewModel.moveHeaderButton(delta))
            current.zone == MusicZone.TABS -> result(viewModel.stepGrouping(delta))
            else -> result(viewModel.moveColumnFocus(delta))
        }
    }

    override fun onUp(): InputResult = vertical(-1)

    override fun onDown(): InputResult = vertical(1)

    private fun vertical(delta: Int): InputResult {
        val current = state
        val contents = current.contents
        return when {
            current.search != null -> result(viewModel.search.move(0, delta))
            contents != null && contents.isMoving -> result(viewModel.playlistActions.moveFocused(delta))
            contents != null -> result(viewModel.moveTrack(delta))
            current.zone != MusicZone.COLUMNS -> result(viewModel.moveZone(delta))
            delta < 0 && (current.focusedStack?.index ?: 0) == 0 -> result(viewModel.moveZone(delta))
            else -> result(viewModel.moveStack(delta))
        }
    }

    private val moving: Boolean get() = state.contents?.isMoving == true

    override fun onConfirm(): InputResult {
        val current = state
        val contents = current.contents
        val action = contents?.actionFocus
        if (current.search != null) {
            viewModel.search.confirm()
            return InputResult.HANDLED
        }
        if (moving) {
            viewModel.playlistActions.endMove()
            return InputResult.HANDLED
        }
        return when {
            contents != null && contents.loadFailed -> {
                viewModel.retryContents()
                InputResult.HANDLED
            }
            action != null -> {
                viewModel.confirmContentsAction(action)
                InputResult.HANDLED
            }
            contents != null -> if (contents.focusedTrack != null) {
                viewModel.playFocusedTrack()
                InputResult.HANDLED
            } else {
                boundary
            }
            current.zone == MusicZone.HEADER -> {
                when (current.headerButton) {
                    MusicHeaderButton.SEARCH -> viewModel.search.open()
                    MusicHeaderButton.LISTENING -> onOpenListening()
                }
                InputResult.HANDLED
            }
            current.zone == MusicZone.TABS -> {
                viewModel.focusColumns()
                InputResult.HANDLED
            }
            current.hasNoSources -> {
                onOpenSettings()
                InputResult.HANDLED
            }
            current.loadFailed -> {
                viewModel.retry()
                InputResult.HANDLED
            }
            current.focusedColumn != null -> {
                viewModel.openContents()
                InputResult.HANDLED
            }
            else -> boundary
        }
    }

    override fun onBack(): InputResult {
        val current = state
        when {
            current.search != null -> viewModel.search.close()
            moving -> viewModel.playlistActions.endMove()
            current.contents != null -> viewModel.closeContents()
            current.zone != MusicZone.COLUMNS -> viewModel.focusColumns()
            else -> onExit()
        }
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult {
        val current = state
        val contents = current.contents
        return when {
            searching || moving -> boundary
            contents != null -> if (contents.tracks.isNotEmpty()) {
                viewModel.playContentsAlbum()
                InputResult.HANDLED
            } else {
                boundary
            }
            current.focusedColumn != null -> {
                viewModel.playFocusedColumn()
                InputResult.HANDLED
            }
            else -> boundary
        }
    }

    override fun onContextMenu(): InputResult {
        val current = state
        val contents = current.contents
        if (searching) return boundary
        if (contents != null) {
            val plays = !contents.isMoving && contents.canPlayColumn && viewModel.playContentsColumn()
            return if (plays) InputResult.HANDLED else boundary
        }
        if (current.hasNoSources || current.sources == null) return boundary
        viewModel.actions.openFilter()
        return InputResult.HANDLED
    }

    override fun onSelect(): InputResult {
        if (moving || searching) return boundary
        if (selectSwapsRoles()) return InputResult.UNHANDLED
        return openOptions()
    }

    override fun onLongConfirm(): InputResult = if (moving || searching) boundary else openOptions()

    override fun onLongSelect(): InputResult = if (moving) InputResult.HANDLED else InputResult.UNHANDLED

    private fun openOptions(): InputResult {
        val current = state
        val contents = current.contents
        return when {
            contents != null -> if (contents.actionFocus == null && contents.focusedTrack != null) {
                viewModel.openFocusedTrackOptions()
                InputResult.HANDLED
            } else {
                boundary
            }
            current.zone == MusicZone.COLUMNS && current.focusedColumn != null -> {
                viewModel.openFocusedColumnOptions()
                InputResult.HANDLED
            }
            else -> boundary
        }
    }

    private val quickNavigation: Boolean get() = viewModel.quickNavigationEnabled.value

    override fun onPrevSection(): InputResult = shoulder(-1)

    override fun onNextSection(): InputResult = shoulder(1)

    private fun shoulder(delta: Int): InputResult =
        if (quickNavigation) InputResult.UNHANDLED else stepSection(delta)

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    private fun trigger(delta: Int): InputResult =
        if (quickNavigation) stepSection(delta) else jump(delta)

    private fun stepSection(delta: Int): InputResult {
        val current = state
        if (current.search != null) return result(viewModel.search.stepKind(delta))
        if (current.contents != null || !current.showsChrome) return boundary
        viewModel.cycleGrouping(delta)
        return InputResult.HANDLED
    }

    private fun jump(delta: Int): InputResult =
        if (searching) boundary else result(viewModel.jumpSection(delta))

    override fun onRightStickUp(): InputResult = jump(-1)

    override fun onRightStickDown(): InputResult = jump(1)

    override fun onRightStickLeft(): InputResult = jump(-1)

    override fun onRightStickRight(): InputResult = jump(1)
}
