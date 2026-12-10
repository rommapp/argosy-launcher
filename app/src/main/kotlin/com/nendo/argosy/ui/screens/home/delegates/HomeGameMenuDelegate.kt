package com.nendo.argosy.ui.screens.home.delegates

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.common.RefreshAndroidResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GameMenuState(
    val showGameMenu: Boolean = false
)

class HomeGameMenuDelegate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameActions: GameActionsDelegate,
    private val gameRepository: GameRepository,
    private val soundManager: SoundFeedbackManager,
    private val notificationManager: NotificationManager
) {
    private val _state = MutableStateFlow(GameMenuState())
    val state: StateFlow<GameMenuState> = _state.asStateFlow()

    private val _uninstallIntent = MutableSharedFlow<Intent>()
    val uninstallIntent: SharedFlow<Intent> = _uninstallIntent.asSharedFlow()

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
            if (gameActions.removeFromLibrary(gameId)) {
                notificationManager.showSuccess(
                    NotificationText.Res(R.string.home_notice_removed_from_library)
                )
                onComplete()
            } else {
                notificationManager.showError(
                    NotificationText.Res(R.string.home_notice_remove_failed)
                )
            }
        }
    }

    fun refreshGameData(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            when (val result = gameActions.refreshGameData(gameId)) {
                is RomMResult.Success -> {
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.home_notice_game_data_refreshed)
                    )
                    onComplete()
                }
                is RomMResult.Error -> {
                    notificationManager.showError(NotificationText.Raw(result.message))
                }
            }
            closeGameMenu()
        }
    }

    fun refreshAndroidGameData(scope: CoroutineScope, gameId: Long, onComplete: suspend () -> Unit) {
        scope.launch {
            when (val result = gameActions.refreshAndroidGameData(gameId)) {
                is RefreshAndroidResult.Success -> {
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.home_notice_android_data_refreshed)
                    )
                    onComplete()
                }
                is RefreshAndroidResult.Error -> {
                    notificationManager.showError(NotificationText.Raw(result.message))
                }
            }
            closeGameMenu()
        }
    }
}
