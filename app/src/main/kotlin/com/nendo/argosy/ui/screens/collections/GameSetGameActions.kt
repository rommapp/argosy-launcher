package com.nendo.argosy.ui.screens.collections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.common.RunningGameUi
import com.nendo.argosy.ui.common.isAndroidApp
import com.nendo.argosy.ui.common.isRommGame
import com.nendo.argosy.ui.common.needsAndroidInstall
import com.nendo.argosy.ui.common.resolveDownloaded
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
import com.nendo.argosy.ui.gameoptions.GameOptionHandlers
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewSettingsController
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.armsFaceHold
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.CollectionPicker
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.common.GamePlayOptions
import com.nendo.argosy.ui.screens.common.GamePlayRows
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.library.toGridDensity
import com.nendo.argosy.ui.screens.running.RunningGameMenu
import com.nendo.argosy.ui.screens.running.RunningMoveTarget
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The game Options menu open over a collection, a category or the Collections shelves, with what
 * its rows are built from. [moveTargets] are the screens a running game can move to.
 */
data class GameSetGameMenu(
    val gameId: Long,
    val title: String,
    val game: GameOptionsGame,
    val confirmAction: GameButtonAction,
    val running: RunningGameUi? = null,
    val moveTargets: List<RunningMoveTarget> = emptyList(),
    val playRows: GamePlayRows = GamePlayRows(),
    val offersFilter: Boolean = false,
    val offersRemoveFromCollection: Boolean = false
) {
    val context: GameOptionsContext
        get() = GameOptionsContext(
            host = GameOptionsHost.QUICK_MENU,
            game = game.copy(isDownloadPaused = playRows.isDownloadPaused),
            confirmAction = confirmAction,
            running = running?.let { GameOptionsRunning(moveTargetScreens = moveTargets.map { it.screenNumber }) },
            stream = playRows.stream,
            playScreens = playRows.screenNumbers,
            hasSiblingGroup = playRows.hasSiblingGroup,
            offersAddToCollection = true,
            offersRefreshData = true,
            offersGameSetFilter = offersFilter,
            offersRemoveFromCollection = offersRemoveFromCollection
        )

    val rows: List<GameOptionRow> get() = buildGameOptions(context)
}

/**
 * What a game set screen does for the actions only it can run. A null hook leaves its action
 * out of the Options menu, and a button bound to it plays the boundary sound.
 */
class GameSetGameHooks(
    val onGameSelect: (Long) -> Unit,
    val onGamePlay: PlayGameRoute,
    val onFilter: (() -> Unit)? = null,
    val onRemoveFromCollection: ((Long) -> Unit)? = null,
    val onSearch: (() -> Unit)? = null
)

/**
 * The game buttons of the Collections shelves, a collection and a category: each press read from
 * the player's table for [GameButtonView.COLLECTIONS], the game Options menu, and the Add to
 * Collection picker. [focusedGameId] is the game a press acts on.
 */
class GameSetGameActions private constructor(
    private val scope: CoroutineScope,
    private val focusedGameId: () -> Long?,
    private val deps: Dependencies
) {
    class Dependencies @Inject constructor(
        val gameRepository: GameRepository,
        val downloadFileStatusRepository: DownloadFileStatusRepository,
        val preferencesRepository: UserPreferencesRepository,
        val displayPreferencesRepository: DisplayPreferencesRepository,
        val controlsPreferencesRepository: ControlsPreferencesRepository,
        val gameActions: GameActionsDelegate,
        val collectionModal: CollectionModalDelegate,
        val runningGameMenu: RunningGameMenu,
        val playOptions: GamePlayOptions.Factory
    ) {
        fun create(scope: CoroutineScope, focusedGameId: () -> Long?) =
            GameSetGameActions(scope, focusedGameId, this)
    }

    val gameOptions = GameOptionsController()

    val viewSettings = GamesViewSettingsController()

    val buttonOverrides = GameButtonOverridesController(
        GameButtonView.COLLECTIONS,
        scope,
        deps.preferencesRepository,
        deps.controlsPreferencesRepository
    )

    val runningGameMenu: RunningGameMenu get() = deps.runningGameMenu

    val playOptions = deps.playOptions.create(scope)

    private val _menu = MutableStateFlow<GameSetGameMenu?>(null)
    val menu: StateFlow<GameSetGameMenu?> = _menu.asStateFlow()

    val collectionPicker = CollectionPicker(scope, deps.collectionModal)

    private var menuJob: Job? = null

    val hasOverlay: Boolean
        get() = _menu.value != null || collectionPicker.isOpen

    /**
     * Runs what [press] does to game [gameId], read once from the player's game buttons.
     */
    fun press(gameId: Long, press: GamePress, hooks: GameSetGameHooks): InputResult {
        val buttons = deps.preferencesRepository.gameButtons
        return when (gamePressAction(buttons, GameButtonView.COLLECTIONS, press)) {
            GameButtonAction.PLAY -> InputResult.HANDLED.also { hooks.onGamePlay(gameId) }
            GameButtonAction.DETAILS -> InputResult.HANDLED.also { hooks.onGameSelect(gameId) }
            GameButtonAction.OPTIONS -> InputResult.handled(SoundType.OPEN_MODAL).also {
                openMenu(gameId, gamePressAction(buttons, GameButtonView.COLLECTIONS, GamePress.CONFIRM), hooks)
            }
            GameButtonAction.FAVORITE -> InputResult.handled(SoundType.SILENT).also { toggleFavorite(gameId) }
            GameButtonAction.ADD_TO_COLLECTION -> InputResult.handled(SoundType.SILENT).also {
                collectionPicker.show(gameId)
            }
            GameButtonAction.SEARCH -> runHook(hooks.onSearch)
            GameButtonAction.FILTER -> runHook(hooks.onFilter)
            GameButtonAction.VIEW_SETTINGS -> openViewSettings()
            GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    fun armsHold(event: GamepadEvent): Boolean =
        !hasOverlay && armsFaceHold(deps.preferencesRepository.gameButtons, GameButtonView.COLLECTIONS, event)

    private fun runHook(hook: (() -> Unit)?): InputResult {
        if (hook == null) return InputResult.handled(SoundType.BOUNDARY)
        hook()
        return InputResult.HANDLED
    }

    fun openViewSettings(): InputResult {
        viewSettings.open()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    /**
     * Writes the layout and density every collection and category shares. Only a value that differs
     * from the current one is stored.
     */
    fun applyViewSettings(settings: GamesViewSettings) {
        val layout = if (settings.isList) LibraryLayout.LIST else LibraryLayout.GRID
        val density = settings.density.toGridDensity()
        scope.launch {
            val current = deps.preferencesRepository.awaitLatest().display.gameSetView
            if (layout != current.layout) deps.displayPreferencesRepository.setGameSetLayout(layout)
            if (density != current.density) deps.displayPreferencesRepository.setGameSetDensity(density)
        }
    }

    private fun toggleFavorite(gameId: Long) {
        scope.launch { deps.gameActions.toggleFavorite(gameId) }
    }

    private fun openMenu(gameId: Long, confirmAction: GameButtonAction, hooks: GameSetGameHooks) {
        if (menuJob?.isActive == true) return
        menuJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val game = deps.gameRepository.getById(gameId) ?: return@withContext null
                game.title to GameOptionsGame(
                    isDownloaded = game.resolveDownloaded(deps.downloadFileStatusRepository),
                    needsInstall = game.needsAndroidInstall,
                    isRommGame = game.isRommGame,
                    isAndroidApp = game.isAndroidApp,
                    isFavorite = game.isFavorite
                )
            } ?: return@launch
            val running = deps.runningGameMenu.markFor(gameId)
            val moveTargets = deps.runningGameMenu.moveTargets(running)
            val playRows = playOptions.rowsFor(gameId)
            if (focusedGameId() != gameId) return@launch
            val menu = GameSetGameMenu(
                gameId = gameId,
                title = loaded.first,
                game = loaded.second,
                confirmAction = confirmAction,
                running = running,
                moveTargets = moveTargets,
                playRows = playRows,
                offersFilter = hooks.onFilter != null,
                offersRemoveFromCollection = hooks.onRemoveFromCollection != null
            )
            _menu.value = menu
            gameOptions.open(gameOptionsOpeningFocus(menu.rows, menu.context))
        }
    }

    fun closeMenu() {
        menuJob?.cancel()
        gameOptions.close()
        _menu.value = null
    }

    /**
     * Runs [row] of the open game Options menu. Favorite keeps the menu open on the flipped row;
     * every other row closes it first.
     */
    fun runOption(row: GameOptionRow, hooks: GameSetGameHooks): InputResult {
        val menu = _menu.value ?: return InputResult.HANDLED
        return gameOptionHandlers(menu, hooks).run(row)
    }

    internal fun gameOptionHandlers(menu: GameSetGameMenu, hooks: GameSetGameHooks) = GameOptionHandlers(
        closeMenu = ::closeMenu,
        keepsMenuOpen = setOf(GameOptionId.FAVORITE),
        handlers = playOptions.handlers(menu.gameId, menu.playRows, hooks.onGamePlay) + mapOf(
            GameOptionId.FAVORITE to { _ -> flipFavorite(menu.gameId) },
            GameOptionId.DETAILS to { _ -> hooks.onGameSelect(menu.gameId) },
            GameOptionId.ADD_TO_COLLECTION to { _ -> collectionPicker.show(menu.gameId) },
            GameOptionId.MOVE_TO_DISPLAY to { row -> moveRunningGame(menu, row.slot) },
            GameOptionId.CLOSE_GAME to { _ -> deps.runningGameMenu.requestClose(menu.running, menu.title) },
            GameOptionId.REFRESH_DATA to { _ -> refreshData(menu.gameId) },
            GameOptionId.REMOVE_FROM_COLLECTION to { _ -> hooks.onRemoveFromCollection?.invoke(menu.gameId) },
            GameOptionId.FILTER to { _ -> hooks.onFilter?.invoke() }
        )
    )

    private fun moveRunningGame(menu: GameSetGameMenu, slot: Int) {
        val running = menu.running ?: return
        val target = menu.moveTargets.getOrNull(slot) ?: return
        deps.runningGameMenu.moveTo(scope, running, target, menu.title)
    }

    private fun refreshData(gameId: Long) {
        scope.launch { deps.gameActions.refreshData(gameId) }
    }

    private fun flipFavorite(gameId: Long) {
        scope.launch {
            val isFavorite = deps.gameActions.toggleFavorite(gameId) ?: return@launch
            _menu.update { open ->
                if (open?.gameId != gameId) open else open.copy(game = open.game.copy(isFavorite = isFavorite))
            }
        }
    }

    /**
     * [screen], with the Add to Collection picker taking every press while it is open.
     */
    fun routeInput(screen: InputHandler): InputHandler =
        switchedInput { if (collectionPicker.isOpen) collectionPicker.input else screen }
}
