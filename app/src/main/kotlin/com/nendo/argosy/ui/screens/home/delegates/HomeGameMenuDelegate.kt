package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.home.retro.RetroDrawerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GameMenuState(
    val showGameMenu: Boolean = false
)

class HomeGameMenuDelegate @Inject constructor(
    private val gameActions: GameActionsDelegate,
    private val gameRepository: GameRepository,
    private val soundManager: SoundFeedbackManager,
    val retroDrawer: RetroDrawerController
) {
    private val _state = MutableStateFlow(GameMenuState())
    val state: StateFlow<GameMenuState> = _state.asStateFlow()

    val options = GameOptionsController()

    fun openGameMenu(focusIndex: Int) {
        if (_state.value.showGameMenu) return
        options.open(focusIndex)
        _state.update { it.copy(showGameMenu = true) }
        soundManager.play(SoundType.OPEN_MODAL)
    }

    fun closeGameMenu() {
        if (!_state.value.showGameMenu) return
        resetMenu()
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun resetMenu() {
        options.close()
        _state.update { it.copy(showGameMenu = false) }
    }

    fun toggleFavorite(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            gameActions.toggleFavorite(gameId)
            onComplete()
        }
    }

    fun hideGame(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            gameActions.hideGame(gameId)
            onComplete()
        }
    }

    fun removeFromHome(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            val game = gameRepository.getById(gameId)
            if (game != null && game.source == GameSource.ANDROID_APP) {
                gameRepository.delete(game)
                onComplete()
                soundManager.play(SoundType.UNFAVORITE)
            }
        }
    }

    fun removeFromLibrary(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            if (gameActions.removal.removeFromLibrary(gameId)) onComplete()
        }
    }

    fun refreshData(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            if (gameActions.refreshData(gameId)) onComplete()
            closeGameMenu()
        }
    }
}
