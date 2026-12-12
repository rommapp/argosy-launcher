package com.nendo.argosy.ui.screens.collections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.common.RunningGameUi
import com.nendo.argosy.ui.common.needsAndroidInstall
import com.nendo.argosy.ui.common.resolveDownloaded
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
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
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.library.toGridDensity
import com.nendo.argosy.ui.screens.running.RunningGameMenu
import com.nendo.argosy.ui.screens.running.RunningMoveTarget
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    val offersFilter: Boolean = false,
    val offersRemoveFromCollection: Boolean = false
) {
    val context: GameOptionsContext
        get() = GameOptionsContext(
            host = GameOptionsHost.QUICK_MENU,
            game = game,
            confirmAction = confirmAction,
            running = running?.let { GameOptionsRunning(moveTargetScreens = moveTargets.map { it.screenNumber }) },
            offersAddToCollection = true,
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
    val onGamePlay: (Long) -> Unit,
    val onFilter: (() -> Unit)? = null,
    val onRemoveFromCollection: ((Long) -> Unit)? = null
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
        val gameActions: GameActionsDelegate,
        val collectionModal: CollectionModalDelegate,
        val runningGameMenu: RunningGameMenu
    ) {
        fun create(scope: CoroutineScope, focusedGameId: () -> Long?) =
            GameSetGameActions(scope, focusedGameId, this)
    }

    val gameOptions = GameOptionsController()

    val viewSettings = GamesViewSettingsController()

    val buttonOverrides = GameButtonOverridesController(GameButtonView.COLLECTIONS, scope, deps.preferencesRepository)

    val runningGameMenu: RunningGameMenu get() = deps.runningGameMenu

    private val _menu = MutableStateFlow<GameSetGameMenu?>(null)
    val menu: StateFlow<GameSetGameMenu?> = _menu.asStateFlow()

    private val ownsCollectionPicker = MutableStateFlow(false)

    val collectionPicker: StateFlow<CollectionModalDelegate.State?> =
        combine(deps.collectionModal.state, ownsCollectionPicker) { picker, owned -> picker.takeIf { owned } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    private var menuJob: Job? = null

    init {
        scope.launch {
            deps.collectionModal.state.collect { picker ->
                if (!picker.isVisible && !picker.showCreateDialog) ownsCollectionPicker.value = false
            }
        }
    }

    private val isCollectionPickerOpen: Boolean
        get() = ownsCollectionPicker.value && deps.collectionModal.state.value.isVisible

    val hasOverlay: Boolean
        get() = _menu.value != null || isCollectionPickerOpen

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
                showCollectionPicker(gameId)
            }
            GameButtonAction.FILTER -> openFilter(hooks)
            GameButtonAction.VIEW_SETTINGS -> openViewSettings()
            GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    fun armsHold(event: GamepadEvent): Boolean =
        !hasOverlay && armsFaceHold(deps.preferencesRepository.gameButtons, GameButtonView.COLLECTIONS, event)

    private fun openFilter(hooks: GameSetGameHooks): InputResult {
        val onFilter = hooks.onFilter ?: return InputResult.handled(SoundType.BOUNDARY)
        onFilter()
        return InputResult.HANDLED
    }

    fun openViewSettings(): InputResult {
        viewSettings.open()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    /**
     * Writes the layout and density a set shares with the Library.
     */
    fun applyViewSettings(settings: GamesViewSettings) {
        scope.launch {
            deps.preferencesRepository.setLibraryLayout(
                if (settings.isList) LibraryLayout.LIST else LibraryLayout.GRID
            )
            deps.preferencesRepository.setGridDensity(settings.density.toGridDensity())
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
                    isFavorite = game.isFavorite
                )
            } ?: return@launch
            val running = deps.runningGameMenu.markFor(gameId)
            val moveTargets = deps.runningGameMenu.moveTargets(running)
            if (focusedGameId() != gameId) return@launch
            val menu = GameSetGameMenu(
                gameId = gameId,
                title = loaded.first,
                game = loaded.second,
                confirmAction = confirmAction,
                running = running,
                moveTargets = moveTargets,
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
        if (!row.isEnabled) return InputResult.handled(SoundType.SILENT)
        if (row.id == GameOptionId.FAVORITE) {
            flipFavorite(menu.gameId)
            return InputResult.handled(SoundType.SILENT)
        }
        closeMenu()
        when (row.id) {
            GameOptionId.RESUME, GameOptionId.PLAY, GameOptionId.DOWNLOAD -> hooks.onGamePlay(menu.gameId)
            GameOptionId.DETAILS -> hooks.onGameSelect(menu.gameId)
            GameOptionId.ADD_TO_COLLECTION -> showCollectionPicker(menu.gameId)
            GameOptionId.MOVE_TO_DISPLAY -> {
                val running = menu.running
                val target = menu.moveTargets.getOrNull(row.slot)
                if (running != null && target != null) deps.runningGameMenu.moveTo(scope, running, target, menu.title)
            }
            GameOptionId.CLOSE_GAME -> deps.runningGameMenu.requestClose(menu.running, menu.title)
            GameOptionId.REMOVE_FROM_COLLECTION -> hooks.onRemoveFromCollection?.invoke(menu.gameId)
            GameOptionId.FILTER -> hooks.onFilter?.invoke()
            else -> Unit
        }
        return InputResult.HANDLED
    }

    private fun flipFavorite(gameId: Long) {
        scope.launch {
            val isFavorite = deps.gameActions.toggleFavorite(gameId) ?: return@launch
            _menu.update { open ->
                if (open?.gameId != gameId) open else open.copy(game = open.game.copy(isFavorite = isFavorite))
            }
        }
    }

    private fun showCollectionPicker(gameId: Long) {
        ownsCollectionPicker.value = true
        deps.collectionModal.show(scope, gameId)
    }

    fun dismissCollectionPicker() = deps.collectionModal.dismiss()

    fun toggleInCollection(collectionId: Long) = deps.collectionModal.toggleCollection(scope, collectionId)

    fun showCreateCollection() = deps.collectionModal.showCreateDialog()

    fun hideCreateCollection() = deps.collectionModal.hideCreateDialog()

    fun createCollection(name: String) = deps.collectionModal.createAndAdd(scope, name)

    private val collectionPickerInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = handled { deps.collectionModal.moveFocusUp() }
        override fun onDown(): InputResult = handled { deps.collectionModal.moveFocusDown() }
        override fun onLeft(): InputResult = InputResult.HANDLED
        override fun onRight(): InputResult = InputResult.HANDLED
        override fun onConfirm(): InputResult = handled { deps.collectionModal.confirmSelection(scope) }
        override fun onBack(): InputResult = handled { deps.collectionModal.dismiss() }
        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickUp(): InputResult = InputResult.HANDLED
        override fun onRightStickDown(): InputResult = InputResult.HANDLED
        override fun onRightStickLeft(): InputResult = InputResult.HANDLED
        override fun onRightStickRight(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLongSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onLongContextMenu(): InputResult = InputResult.HANDLED

        private fun handled(action: () -> Unit): InputResult {
            action()
            return InputResult.HANDLED
        }
    }

    /**
     * [screen], with the Add to Collection picker taking every press while it is open.
     */
    fun routeInput(screen: InputHandler): InputHandler =
        switchedInput { if (isCollectionPickerOpen) collectionPickerInput else screen }
}
