package com.nendo.argosy.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.ui.common.toHomeGameUi
import com.nendo.argosy.ui.gameoptions.GameOptionHandlers
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.armsFaceHold
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.input.holdPress
import com.nendo.argosy.ui.navigation.GameNavigationContext
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.CollectionPicker
import com.nendo.argosy.ui.screens.common.DownloadIndicatorSource
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.common.GamePlayOptions
import com.nendo.argosy.ui.screens.common.GamePlayRows
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.GridUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed class SearchResultUi {
    abstract val key: String
    abstract val title: String

    data class Game(
        override val key: String,
        override val title: String,
        val gameId: Long,
        val card: HomeGameUi
    ) : SearchResultUi()
}

/**
 * Where a press on a game goes. [onPlay] starts the game and [onSelect] opens its details.
 */
class SearchGameActions(
    val onSelect: (Long) -> Unit,
    val onPlay: PlayGameRoute
)

/**
 * The Options menu open on [game]. [confirmAction] is what A press did when it opened.
 */
data class SearchOptionsMenu(
    val game: SearchResultUi.Game,
    val confirmAction: GameButtonAction,
    val playRows: GamePlayRows = GamePlayRows()
)

data class SearchUiState(
    val query: String = "",
    val gameResults: List<SearchResultUi.Game> = emptyList(),
    val isSearching: Boolean = false,
    val focusedIndex: Int = -1,
    val showKeyboard: Boolean = true,
    val recentSearches: List<String> = emptyList(),
    val recentGames: List<SearchResultUi.Game> = emptyList(),
    val gridDensity: GridDensity = GridDensity.NORMAL,
    val columns: Int = ComponentDefaults.GameSearch.columns,
    val previewFocused: Boolean = false,
    val previewIndex: Int = 0,
    val dualScreen: Boolean = false,
    val historyFocused: Boolean = false,
    val historyIndex: Int = 0,
    val optionsMenu: SearchOptionsMenu? = null
) {
    val isFieldFocused: Boolean get() = focusedIndex == SearchViewModel.SEARCH_FIELD_INDEX

    val resultCount: Int get() = gameResults.size

    val hasResults: Boolean get() = gameResults.isNotEmpty()

    val isLanding: Boolean get() = query.length < SearchViewModel.MIN_QUERY_LENGTH

    val gridSpacingDp: Int get() = GridUtils.getGridSpacingDp(gridDensity)

    val previewGames: List<SearchResultUi.Game> get() = gameResults.take(SearchViewModel.PREVIEW_LIMIT)

    val presentationColumns: Int get() = GridUtils.getPresentationGameColumns(gridDensity)

    val coverGames: List<SearchResultUi.Game>
        get() = if (isLanding) recentGames.filter { it.title.contains(query.trim(), ignoreCase = true) } else gameResults

    val historyEntries: List<String>
        get() = recentSearches.filter { it.contains(query.trim(), ignoreCase = true) }

    /**
     * The recent searches the screen lists under the field. None once a query runs.
     */
    val shownRecents: List<String> get() = if (isLanding) recentSearches else emptyList()

    /**
     * The games of the screen's grid: recently played on the landing, the results after.
     */
    val shownGames: List<SearchResultUi.Game> get() = if (isLanding) recentGames else gameResults

    val focusedGame: SearchResultUi.Game?
        get() = gameSearchStops(focusedIndex, shownRecents.size).focusedGame
            .takeIf { it >= 0 }
            ?.let(shownGames::getOrNull)

    internal val focusRegions: List<FocusRegion>
        get() = gameSearchRegions(shownRecents.size, shownGames.size, columns)

    internal val presentationRegions: List<FocusRegion>
        get() = listOf(FocusRegion(coverGames.size, presentationColumns))
}

private val ROWS_THAT_STAY_ON_SEARCH = setOf(GameOptionId.FAVORITE, GameOptionId.ADD_TO_COLLECTION)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val gameRepository: GameRepository,
    private val platformRepository: PlatformRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val downloadFileStatusRepository: DownloadFileStatusRepository,
    private val gameNavigationContext: GameNavigationContext,
    private val gameActions: GameActionsDelegate,
    collectionModal: CollectionModalDelegate,
    playOptionsFactory: GamePlayOptions.Factory,
    downloadIndicatorSource: DownloadIndicatorSource
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val downloadIndicators: StateFlow<Map<Long, GameDownloadIndicator>> = downloadIndicatorSource.indicators

    val gameOptions = GameOptionsController()

    val collectionPicker = CollectionPicker(viewModelScope, collectionModal)

    val playOptions = playOptionsFactory.create(viewModelScope)

    private val platformNames = MutableStateFlow<Map<Long, String>>(emptyMap())

    private var searchJob: Job? = null
    private var optionsJob: Job? = null
    private var openedWithQuery = false

    init {
        observePlatformNames()
        observeLanding()
    }

    private fun observePlatformNames() {
        viewModelScope.launch {
            platformRepository.observeAllPlatforms().collect { platforms ->
                platformNames.value = platforms.associate { it.id to it.name }
            }
        }
    }

    private fun observeLanding() {
        viewModelScope.launch {
            preferencesRepository.preferences
                .map { it.app.libraryRecentSearches to it.display.gridDensity }
                .distinctUntilChanged()
                .collect { (searches, density) ->
                    _uiState.update {
                        it.copy(recentSearches = searches, gridDensity = density)
                            .withFocusClamped()
                            .withAboveKeyboardClamped()
                    }
                }
        }
        viewModelScope.launch {
            gameRepository.observeRecentlyPlayed(RECENT_GAMES_LIMIT).collect { games ->
                val cards = withContext(Dispatchers.IO) { games.toGameResults() }
                _uiState.update {
                    it.copy(recentGames = cards).withMenuRefreshed(cards).withFocusClamped().withAboveKeyboardClamped()
                }
            }
        }
    }

    fun updateColumns(columns: Int) {
        _uiState.update { if (it.columns == columns || columns < 1) it else it.copy(columns = columns) }
    }

    fun setDualScreen(enabled: Boolean) {
        _uiState.update { state ->
            if (state.dualScreen == enabled) return@update state
            state.copy(
                dualScreen = enabled,
                previewFocused = false,
                previewIndex = 0,
                historyFocused = false,
                historyIndex = 0,
                focusedIndex = if (enabled) SEARCH_FIELD_INDEX else state.focusedIndex
            )
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query).withFocusClamped().withAboveKeyboardClamped() }
        performSearch(query)
    }

    /**
     * Runs [query] the first time the screen opens with one, the way a recent search does. A
     * screen rebuilt for a configuration change keeps whatever the user has typed since.
     */
    fun openWithQuery(query: String) {
        if (openedWithQuery) return
        openedWithQuery = true
        selectRecentSearch(query)
    }

    fun selectRecentSearch(query: String) {
        _uiState.update {
            it.copy(
                query = query,
                focusedIndex = SEARCH_FIELD_INDEX,
                showKeyboard = it.dualScreen,
                previewFocused = false,
                historyFocused = false
            )
        }
        performSearch(query)
    }

    fun submitQuery() {
        rememberQuery()
        if (!_uiState.value.dualScreen) {
            closeKeyboard()
            return
        }
        _uiState.update { state ->
            if (state.coverGames.isEmpty()) state else state.copy(previewFocused = true, previewIndex = 0, historyFocused = false)
        }
    }

    private fun performSearch(query: String) {
        searchJob?.cancel()

        if (query.length < MIN_QUERY_LENGTH) {
            _uiState.update {
                it.copy(
                    gameResults = emptyList(),
                    isSearching = false,
                    focusedIndex = SEARCH_FIELD_INDEX,
                    previewFocused = false,
                    previewIndex = 0
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            delay(DEBOUNCE_MS)

            var answered = false
            gameRepository.search(query)
                .map { it.take(RESULTS_LIMIT) }
                .distinctUntilChanged()
                .collect { games ->
                    val results = withContext(Dispatchers.IO) { games.toGameResults() }
                    val refreshes = answered
                    answered = true
                    _uiState.update { if (refreshes) it.withResultsRefreshed(results) else it.withNewResults(results) }
                }
        }
    }

    private suspend fun List<GameEntity>.toGameResults(): List<SearchResultUi.Game> {
        val names = platformNames.value
        val art = gameRepository.getArt(map { it.id })
        return map { game ->
            SearchResultUi.Game(
                key = "game:${game.id}",
                title = game.title,
                gameId = game.id,
                card = game.toHomeGameUi(
                    downloadStatus = downloadFileStatusRepository,
                    art = art[game.id],
                    firstScreenshotUrl = null,
                    platformDisplayName = names[game.platformId]
                )
            )
        }
    }

    private fun targetOf(move: FocusMove): FocusTarget {
        val state = _uiState.value
        if (state.isFieldFocused) {
            val hasStops = state.focusRegions.any { it.size > 0 }
            return if (move == FocusMove.DOWN && hasStops) FocusTarget.Stop(0) else FocusTarget.Boundary
        }
        return moveAcross(state.focusRegions, state.focusedIndex, move)
    }

    private fun applyTarget(target: FocusTarget): Boolean = when (target) {
        is FocusTarget.Stop -> {
            _uiState.update { it.copy(focusedIndex = target.index, showKeyboard = false) }
            true
        }
        FocusTarget.Field -> {
            _uiState.update { it.copy(focusedIndex = SEARCH_FIELD_INDEX) }
            true
        }
        FocusTarget.Boundary -> false
    }

    fun focusKeyboard() {
        _uiState.update {
            it.copy(showKeyboard = true, focusedIndex = SEARCH_FIELD_INDEX, previewFocused = false, historyFocused = false)
        }
    }

    fun closeKeyboard() {
        _uiState.update { state ->
            state.copy(
                showKeyboard = false,
                previewFocused = false,
                historyFocused = false,
                focusedIndex = if (state.hasResults && !state.dualScreen) 0 else state.focusedIndex
            )
        }
    }

    /**
     * Takes focus from the keyboard into what sits above it. On one screen that is the result row.
     * On two it is the history list, or the presentation grid when no history matches. False when
     * that holds nothing, which leaves the keyboard to handle the press itself.
     */
    fun enterPreview(): Boolean {
        var entered = false
        _uiState.update { state ->
            val next = state.enteringAboveKeyboard()
            entered = next != null
            next ?: state
        }
        return entered
    }

    private fun exitPreview() {
        _uiState.update { it.returningToKeyboard() }
    }

    private fun moveAboveKeyboard(move: FocusMove): InputResult {
        var moved = false
        _uiState.update { state ->
            val next = state.aboveKeyboardStep(move)
            moved = next != null
            next ?: state
        }
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    /**
     * Runs [press] on the presentation cover at [index]. An action that opens an overlay closes the
     * keyboard, which shares the control screen with it and would cover it.
     */
    fun pressCoverAt(index: Int, press: GamePress, actions: SearchGameActions): InputResult {
        val covers = _uiState.value.coverGames
        val game = covers.getOrNull(index) ?: return InputResult.handled(SoundType.BOUNDARY)
        val opensOverlay = buttonAction(press) in OVERLAY_ACTIONS
        _uiState.update {
            it.copy(
                previewFocused = true,
                previewIndex = index,
                historyFocused = false,
                showKeyboard = it.showKeyboard && !opensOverlay
            )
        }
        return pressGame(game, covers, press, actions)
    }

    fun selectHistoryAt(index: Int) {
        val entry = _uiState.value.historyEntries.getOrNull(index) ?: return
        selectRecentSearch(entry)
    }

    private fun movePreview(delta: Int) {
        _uiState.update { state ->
            val count = state.previewGames.size
            if (count == 0) state else state.copy(previewIndex = (state.previewIndex + delta).mod(count))
        }
    }

    /**
     * Runs [press] on the game at [index] of the row above the keyboard. Every action but Favorite
     * closes the keyboard, which would cover what it opens, and leaves focus on that game in the grid.
     */
    fun pressPreviewAt(index: Int, press: GamePress, actions: SearchGameActions): InputResult {
        val state = _uiState.value
        val game = state.previewGames.getOrNull(index) ?: return InputResult.handled(SoundType.BOUNDARY)
        val leaves = buttonAction(press) in KEYBOARD_LEAVING_ACTIONS
        _uiState.update { if (leaves) it.leavingKeyboardFor(index) else it.copy(previewIndex = index) }
        return pressGame(game, state.gameResults, press, actions)
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                gameResults = emptyList(),
                isSearching = false,
                focusedIndex = SEARCH_FIELD_INDEX,
                showKeyboard = true,
                previewFocused = false,
                previewIndex = 0,
                historyFocused = false
            )
        }
    }

    private fun rememberQuery() {
        val query = _uiState.value.query
        if (query.length < MIN_QUERY_LENGTH) return
        viewModelScope.launch { appPreferencesRepository.addLibraryRecentSearch(query) }
    }

    private fun openGame(gameId: Long, group: List<SearchResultUi.Game>, onGameSelect: (Long) -> Unit) {
        gameNavigationContext.setContext(group.map { it.gameId })
        onGameSelect(gameId)
    }

    private fun pressGame(
        game: SearchResultUi.Game,
        group: List<SearchResultUi.Game>,
        press: GamePress,
        actions: SearchGameActions
    ): InputResult {
        return when (buttonAction(press)) {
            GameButtonAction.PLAY -> {
                rememberQuery()
                actions.onPlay(game.gameId)
                InputResult.HANDLED
            }
            GameButtonAction.DETAILS -> {
                rememberQuery()
                openGame(game.gameId, group, actions.onSelect)
                InputResult.handled(SoundType.SELECT)
            }
            GameButtonAction.OPTIONS -> {
                openOptions(game, buttonAction(GamePress.CONFIRM))
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            GameButtonAction.FAVORITE -> {
                toggleFavorite(game.gameId)
                InputResult.HANDLED
            }
            GameButtonAction.ADD_TO_COLLECTION -> {
                collectionPicker.show(game.gameId)
                InputResult.handled(SoundType.SILENT)
            }
            GameButtonAction.SEARCH,
            GameButtonAction.FILTER,
            GameButtonAction.VIEW_SETTINGS,
            GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    private fun buttonAction(press: GamePress): GameButtonAction =
        gamePressAction(preferencesRepository.gameButtons, null, press)

    private fun armsGameHold(event: GamepadEvent): Boolean =
        _uiState.value.optionsMenu == null && armsFaceHold(preferencesRepository.gameButtons, null, event)

    private fun openOptions(game: SearchResultUi.Game, confirmAction: GameButtonAction) {
        if (optionsJob?.isActive == true) return
        optionsJob = viewModelScope.launch {
            val menu = SearchOptionsMenu(game, confirmAction, playOptions.rowsFor(game.gameId))
            val context = searchGameOptionsContext(game.card, confirmAction, isRunning = false, playRows = menu.playRows)
            _uiState.update { it.copy(optionsMenu = menu) }
            gameOptions.open(gameOptionsOpeningFocus(buildGameOptions(context), context))
        }
    }

    fun closeOptions() {
        optionsJob?.cancel()
        gameOptions.close()
        _uiState.update { it.copy(optionsMenu = null) }
    }

    /**
     * Runs [row] of the open Options menu, then closes the menu.
     */
    fun runGameOption(row: GameOptionRow, actions: SearchGameActions): InputResult {
        val state = _uiState.value
        val menu = state.optionsMenu ?: return InputResult.HANDLED
        if (row.id !in ROWS_THAT_STAY_ON_SEARCH) rememberQuery()
        return gameOptionHandlers(menu, state.shownGames, actions).run(row)
    }

    internal fun gameOptionHandlers(
        menu: SearchOptionsMenu,
        shownGames: List<SearchResultUi.Game>,
        actions: SearchGameActions
    ): GameOptionHandlers {
        val gameId = menu.game.gameId
        return GameOptionHandlers(
            closeMenu = ::closeOptions,
            handlers = playOptions.handlers(gameId, menu.playRows, actions.onPlay) + mapOf(
                GameOptionId.DETAILS to { _ -> openGame(gameId, shownGames, actions.onSelect) },
                GameOptionId.FAVORITE to { _ -> toggleFavorite(gameId) },
                GameOptionId.ADD_TO_COLLECTION to { _ -> collectionPicker.show(gameId) }
            )
        )
    }

    private fun toggleFavorite(gameId: Long) {
        viewModelScope.launch {
            val isFavorite = gameActions.toggleFavorite(gameId) ?: return@launch
            _uiState.update { it.withFavorite(gameId, isFavorite) }
        }
    }

    private fun activate(index: Int, press: GamePress, actions: SearchGameActions): InputResult {
        val state = _uiState.value
        val stops = gameSearchStops(index, state.shownRecents.size)
        val recent = state.shownRecents.getOrNull(stops.focusedRecent)
        if (recent != null) {
            if (press != GamePress.CONFIRM && press != GamePress.TOUCH_TAP) return InputResult.UNHANDLED
            selectRecentSearch(recent)
            return InputResult.HANDLED
        }
        val game = state.shownGames.getOrNull(stops.focusedGame) ?: return InputResult.UNHANDLED
        return pressGame(game, state.shownGames, press, actions)
    }

    fun createInputHandler(actions: SearchGameActions, onBack: () -> Unit): InputHandler = object : InputHandler {
        override fun onUp(): InputResult = moveVertically(FocusMove.UP)

        override fun onDown(): InputResult = moveVertically(FocusMove.DOWN)

        private fun moveVertically(move: FocusMove): InputResult {
            val moved = if (_uiState.value.dualScreen) enterPreview() else applyTarget(targetOf(move))
            return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onLeft(): InputResult {
            if (_uiState.value.isFieldFocused) return InputResult.UNHANDLED
            return if (applyTarget(targetOf(FocusMove.LEFT))) InputResult.HANDLED else InputResult.UNHANDLED
        }

        override fun onRight(): InputResult {
            if (_uiState.value.isFieldFocused) return InputResult.UNHANDLED
            return if (applyTarget(targetOf(FocusMove.RIGHT))) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onConfirm(): InputResult {
            if (_uiState.value.isFieldFocused) {
                focusKeyboard()
                return InputResult.HANDLED
            }
            return activate(_uiState.value.focusedIndex, GamePress.CONFIRM, actions)
        }

        override fun onLongConfirm(): InputResult {
            if (_uiState.value.focusedGame == null) return InputResult.UNHANDLED
            return activate(_uiState.value.focusedIndex, holdPress(InputDispatcher.currentConfirmSource), actions)
        }

        override fun onSelect(): InputResult = focusedGamePress(GamePress.SELECT)

        override fun onContextMenu(): InputResult = focusedGamePress(GamePress.X)

        override fun onLongContextMenu(): InputResult = focusedGamePress(GamePress.HOLD_X)

        override fun onSecondaryAction(): InputResult = focusedGamePress(GamePress.Y)

        override fun onLongSecondaryAction(): InputResult = focusedGamePress(GamePress.HOLD_Y)

        override fun armsHold(event: GamepadEvent): Boolean =
            _uiState.value.focusedGame != null && armsGameHold(event)

        private fun focusedGamePress(press: GamePress): InputResult {
            if (_uiState.value.focusedGame == null) return InputResult.UNHANDLED
            return activate(_uiState.value.focusedIndex, press, actions)
        }

        override fun onBack(): InputResult {
            val state = _uiState.value
            if (state.query.isNotEmpty()) {
                clearSearch()
            } else {
                onBack()
            }
            return InputResult.HANDLED
        }

        override fun onMenu(): InputResult = InputResult.UNHANDLED
    }

    /**
     * Drives the result row above the open keyboard. It sits over the keyboard's own handler and
     * claims every button; Down or Back returns focus to the keyboard.
     */
    fun createPreviewInputHandler(actions: SearchGameActions): InputHandler = object : InputHandler {
        override fun onUp(): InputResult = InputResult.handled(SoundType.BOUNDARY)

        override fun onDown(): InputResult {
            exitPreview()
            return InputResult.HANDLED
        }

        override fun onLeft(): InputResult {
            movePreview(-1)
            return InputResult.HANDLED
        }

        override fun onRight(): InputResult {
            movePreview(1)
            return InputResult.HANDLED
        }

        override fun onConfirm(): InputResult =
            pressPreviewAt(_uiState.value.previewIndex, GamePress.CONFIRM, actions)

        override fun onLongConfirm(): InputResult =
            pressPreviewAt(_uiState.value.previewIndex, holdPress(InputDispatcher.currentConfirmSource), actions)

        override fun onSelect(): InputResult =
            pressPreviewAt(_uiState.value.previewIndex, GamePress.SELECT, actions)

        override fun onBack(): InputResult {
            exitPreview()
            return InputResult.handled(SoundType.BACK)
        }

        override fun onMenu(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onContextMenu(): InputResult = previewPress(GamePress.X)
        override fun onLongContextMenu(): InputResult = previewPress(GamePress.HOLD_X)
        override fun onSecondaryAction(): InputResult = previewPress(GamePress.Y)
        override fun onLongSecondaryAction(): InputResult = previewPress(GamePress.HOLD_Y)
        override fun armsHold(event: GamepadEvent): Boolean = armsGameHold(event)

        private fun previewPress(press: GamePress): InputResult =
            pressPreviewAt(_uiState.value.previewIndex, press, actions)

        override fun onPrevSection(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onNextSection(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onPrevTrigger(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onNextTrigger(): InputResult = InputResult.handled(SoundType.SILENT)
    }

    /**
     * Drives the history list and the presentation grid while two-screen focus sits on either. It
     * sits over the keyboard's own handler and claims every button. Back returns focus to the
     * keyboard.
     */
    fun createDualScreenInputHandler(actions: SearchGameActions): InputHandler = object : InputHandler {
        override fun onUp(): InputResult = moveAboveKeyboard(FocusMove.UP)
        override fun onDown(): InputResult = moveAboveKeyboard(FocusMove.DOWN)
        override fun onLeft(): InputResult = moveAboveKeyboard(FocusMove.LEFT)
        override fun onRight(): InputResult = moveAboveKeyboard(FocusMove.RIGHT)

        override fun onConfirm(): InputResult {
            val state = _uiState.value
            if (state.historyFocused) {
                selectHistoryAt(state.historyIndex)
                return InputResult.HANDLED
            }
            return pressCoverAt(state.previewIndex, GamePress.CONFIRM, actions)
        }

        override fun onLongConfirm(): InputResult = pressFocusedCover(holdPress(InputDispatcher.currentConfirmSource))

        override fun onSelect(): InputResult = pressFocusedCover(GamePress.SELECT)

        private fun pressFocusedCover(press: GamePress): InputResult {
            val state = _uiState.value
            if (state.historyFocused) return InputResult.handled(SoundType.SILENT)
            return pressCoverAt(state.previewIndex, press, actions)
        }

        override fun onBack(): InputResult {
            exitPreview()
            return InputResult.handled(SoundType.BACK)
        }

        override fun onPrevSection(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onNextSection(): InputResult = InputResult.handled(SoundType.SILENT)

        override fun onMenu(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onContextMenu(): InputResult = pressFocusedCover(GamePress.X)
        override fun onLongContextMenu(): InputResult = pressFocusedCover(GamePress.HOLD_X)
        override fun onSecondaryAction(): InputResult = pressFocusedCover(GamePress.Y)
        override fun onLongSecondaryAction(): InputResult = pressFocusedCover(GamePress.HOLD_Y)
        override fun armsHold(event: GamepadEvent): Boolean = !_uiState.value.historyFocused && armsGameHold(event)
        override fun onPrevTrigger(): InputResult = InputResult.handled(SoundType.SILENT)
        override fun onNextTrigger(): InputResult = InputResult.handled(SoundType.SILENT)
    }

    /**
     * Moves focus to stop [index] of the screen and runs [press] on it, as a tap does.
     */
    fun pressAt(index: Int, press: GamePress, actions: SearchGameActions) {
        _uiState.update { it.copy(focusedIndex = index, showKeyboard = false, previewFocused = false) }
        activate(index, press, actions)
    }

    companion object {
        const val SEARCH_FIELD_INDEX = -1
        const val MIN_QUERY_LENGTH = 2
        const val PREVIEW_LIMIT = 12
        private const val RECENT_GAMES_LIMIT = 20
        private const val DEBOUNCE_MS = 300L
        private const val RESULTS_LIMIT = 40
        private val OVERLAY_ACTIONS = setOf(GameButtonAction.OPTIONS, GameButtonAction.ADD_TO_COLLECTION)
        private val KEYBOARD_LEAVING_ACTIONS = OVERLAY_ACTIONS + setOf(GameButtonAction.PLAY, GameButtonAction.DETAILS)
    }
}
