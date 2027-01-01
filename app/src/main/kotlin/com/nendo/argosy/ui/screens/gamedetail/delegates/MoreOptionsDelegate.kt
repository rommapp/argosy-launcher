package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.screens.pattern.PatternChooser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class MoreOptionsState(
    val showMoreOptions: Boolean = false,
    val launchDisplayIndex: Int = 0
)

class MoreOptionsDelegate @Inject constructor(
    private val soundManager: SoundFeedbackManager,
    val linkPlay: LinkPlayDelegate,
    val rename: RenameGameDelegate,
    val pattern: PatternChooser,
    val downloadAs: DownloadAsDelegate
) {
    private val _state = MutableStateFlow(MoreOptionsState())
    val state: StateFlow<MoreOptionsState> = _state.asStateFlow()

    val options = GameOptionsController()

    fun reset() {
        options.close()
        _state.value = MoreOptionsState()
    }

    fun toggleMoreOptions(focusIndex: Int = 0) {
        val wasShowing = _state.value.showMoreOptions
        if (wasShowing) options.close() else options.open(focusIndex)
        _state.update { it.copy(showMoreOptions = !wasShowing) }
        if (!wasShowing) {
            soundManager.play(SoundType.OPEN_MODAL)
        } else {
            soundManager.play(SoundType.CLOSE_MODAL)
        }
    }

    fun cycleLaunchDisplay(delta: Int, displayCount: Int) {
        if (displayCount <= 1) return
        _state.update { it.copy(launchDisplayIndex = (it.launchDisplayIndex + delta).mod(displayCount)) }
        soundManager.play(SoundType.NAVIGATE)
    }
}
