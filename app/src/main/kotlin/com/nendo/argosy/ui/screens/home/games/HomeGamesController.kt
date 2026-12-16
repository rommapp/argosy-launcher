package com.nendo.argosy.ui.screens.home.games

import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
import com.nendo.argosy.ui.gamesview.GamesViewCellBounds
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.gamesview.GamesViewNavHost
import com.nendo.argosy.ui.gamesview.GamesViewNavigator
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewSettingsController
import com.nendo.argosy.ui.gamesview.gamesViewAdjacentJumpLabel
import com.nendo.argosy.ui.gamesview.gamesViewLaneMove
import com.nendo.argosy.ui.gamesview.gamesViewMasonryMove
import com.nendo.argosy.ui.screens.home.HomeUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Home's side of the games view on the Games layout: focus travel between the games, the jump
 * list and the door switcher, and the layout's own settings. [onFocusMoved] gets the new focus
 * index after each move.
 */
class HomeGamesController(
    private val uiState: MutableStateFlow<HomeUiState>,
    private val scope: CoroutineScope,
    private val preferences: UserPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    controlsPreferences: ControlsPreferencesRepository,
    private val onFocusMoved: (Int) -> Unit
) {
    val settingsPanel = GamesViewSettingsController()

    val buttonOverrides =
        GameButtonOverridesController(GameButtonView.HOME, scope, preferences, controlsPreferences)

    @Volatile private var lanes = 1

    @Volatile private var masonryCells: List<GamesViewCellBounds> = emptyList()

    private val host = object : GamesViewNavHost {
        override var focus: GamesViewFocus
            get() = uiState.value.gamesFocus
            set(value) {
                uiState.update { it.copy(gamesFocus = value) }
            }
        override val jumpLabels: List<String> get() = homeGamesJumpLabels(uiState.value.gamesSet)
        override val currentJumpLabel: String get() = focusedJumpLabel()
        override val hasSwitcher: Boolean get() = uiState.value.availableRows.size > 1
        override val hasViewButton: Boolean get() = false
        override fun moveGames(direction: GamesViewDirection): Boolean = moveFocus(direction)
        override fun jumpTo(label: String) = this@HomeGamesController.jumpTo(label)
    }

    val navigator = GamesViewNavigator(host)

    fun setLanes(count: Int) {
        lanes = count
    }

    fun setMasonryCells(cells: List<GamesViewCellBounds>) {
        masonryCells = cells
    }

    fun jumpTo(label: String) {
        val index = homeGamesJumpIndex(uiState.value.gamesSet, label)
        if (index >= 0) focusGame(index)
    }

    fun jumpGroup(delta: Int): Boolean {
        val labels = homeGamesJumpLabels(uiState.value.gamesSet)
        val target = gamesViewAdjacentJumpLabel(labels, focusedJumpLabel(), delta) ?: return false
        navigator.focusGames()
        jumpTo(target)
        return true
    }

    fun openSettings() {
        navigator.focusGames()
        settingsPanel.open()
    }

    fun writeSettings(settings: GamesViewSettings) {
        scope.launch {
            val layout = displayPreferences.preferences.first().homeLayout
            displayPreferences.setHomeLayout(layout.copy(autoGrid = settings.toGamesLayoutConfig()))
        }
    }

    private fun focusGame(index: Int) {
        val state = uiState.value
        if (index !in state.gamesSet.items.indices || index == state.focusedGameIndex) return
        uiState.update { it.copy(focusedGameIndex = index) }
        onFocusMoved(index)
    }

    private fun focusedJumpLabel(): String =
        uiState.value.focusedGame?.let(::homeGamesJumpLabel).orEmpty()

    private fun moveFocus(direction: GamesViewDirection): Boolean {
        val state = uiState.value
        val count = state.gamesSet.items.size
        val isList = state.gamesConfig.mode == GamesLayoutMode.LIST
        val horizontal = !isList && state.gamesConfig.scrollAxis == HomeScrollAxis.HORIZONTAL
        val cells = masonryCells
        val target = if (cells.isNotEmpty() && !isList && !horizontal) {
            gamesViewMasonryMove(cells, state.focusedGameIndex, direction, lanes, count)
        } else {
            gamesViewLaneMove(state.focusedGameIndex, count, if (isList) 1 else lanes, direction, horizontal)
        } ?: return false
        focusGame(target)
        return true
    }
}
