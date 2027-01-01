package com.nendo.argosy.ui.components.musicplayer

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Input for the quick panel's music page. [onOpenMusic] and [onOpenNowPlaying] are null where the
 * panel cannot open an Argosy screen; their controls then answer with the boundary sound.
 */
class MusicPlayerInputHandler(
    private val viewModel: MusicPlayerViewModel,
    private val onOpenMusic: (() -> Unit)?,
    private val onOpenNowPlaying: (() -> Unit)? = null
) : InputHandler {

    private val addTracks: MusicAddTracksUi? get() = viewModel.uiState.value.addTracks

    private val books get() = viewModel.books.takeIf { it.state.value.isShown }

    private val boundary: InputResult get() = InputResult.handled(SoundType.BOUNDARY)

    override fun onUp(): InputResult = vertical(-1)

    override fun onDown(): InputResult = vertical(1)

    private fun vertical(delta: Int): InputResult {
        books?.let { return if (it.move(delta)) InputResult.HANDLED else boundary }
        val moved = if (addTracks != null) viewModel.moveAddTracks(0, delta) else viewModel.moveRow(delta)
        return if (moved) InputResult.HANDLED else boundary
    }

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private val volumeFocused: Boolean
        get() = viewModel.uiState.value.focusedRow == MusicPlayerRow.VOLUME

    private fun horizontal(delta: Int): InputResult {
        books?.let {
            return when {
                it.step(delta) -> InputResult.HANDLED
                it.takesSteps -> boundary
                else -> InputResult.UNHANDLED
            }
        }
        if (addTracks != null) {
            return if (viewModel.moveAddTracks(delta, 0)) InputResult.HANDLED else boundary
        }
        val moved = viewModel.moveHorizontal(delta)
        return when {
            moved -> InputResult.HANDLED
            volumeFocused -> boundary
            else -> InputResult.UNHANDLED
        }
    }

    override fun onConfirm(): InputResult {
        books?.let {
            val pressed = it.confirm(onBackground = viewModel::togglePlayInBackground)
            return if (pressed) InputResult.HANDLED else boundary
        }
        val view = addTracks
        if (view != null) return confirmAddTracks(view)
        if (volumeFocused) return InputResult.toggled(viewModel.toggleMusicEnabled())
        if (viewModel.uiState.value.focusedRow == MusicPlayerRow.NOW_PLAYING) {
            val open = onOpenNowPlaying ?: return boundary
            open()
            return InputResult.HANDLED
        }
        return if (viewModel.confirmRow()) InputResult.HANDLED else boundary
    }

    private fun confirmAddTracks(view: MusicAddTracksUi): InputResult {
        if (viewModel.confirmAddTracks()) return InputResult.HANDLED
        if (view.focus.index == MusicAddTracksUi.HEADER_BACK) {
            viewModel.closeAddTracks()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        val open = onOpenMusic ?: return boundary
        open()
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        books?.let { return if (it.back()) InputResult.handled(SoundType.CLOSE_MODAL) else InputResult.UNHANDLED }
        if (addTracks == null) {
            return if (viewModel.leaveTrackList()) InputResult.HANDLED else InputResult.UNHANDLED
        }
        viewModel.closeAddTracks()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }
}
