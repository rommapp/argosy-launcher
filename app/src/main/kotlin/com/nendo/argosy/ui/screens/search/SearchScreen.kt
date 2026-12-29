package com.nendo.argosy.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.flowWithLifecycle
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.common.ReportCoverGlowFocus
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.GameCard
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.components.RecentSearchesList
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.dualscreen.PresentOnCompanion
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.gameoptions.GameOptionsMenu
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.screens.common.CollectionPicker
import com.nendo.argosy.ui.screens.common.CollectionPickerHost
import com.nendo.argosy.ui.screens.common.GamePlayOptionsHost
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.games.toGamesViewDetails
import com.nendo.argosy.ui.screens.home.games.toGamesViewGame
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull

private const val SEARCH_SLOT_OWNER = "search"

private const val ROW_TILE_FOCUS_SCALE = 1f

@Composable
fun SearchScreen(
    onGameSelect: (Long) -> Unit,
    onGamePlay: PlayGameRoute,
    onBack: () -> Unit,
    initialQuery: String? = null,
    viewModel: SearchViewModel = hiltViewModel()
) {
    LaunchedEffect(initialQuery) {
        if (initialQuery != null) viewModel.openWithQuery(initialQuery)
    }
    val uiState by viewModel.uiState.collectAsState()
    ReportCoverGlowFocus(gameId = uiState.focusedGame?.gameId, coverPath = uiState.focusedGame?.card?.coverPath)
    val focusRequester = remember { FocusRequester() }

    val actions = remember(onGameSelect, onGamePlay) { SearchGameActions(onSelect = onGameSelect, onPlay = onGamePlay) }
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(actions, onBack) { viewModel.createInputHandler(actions, onBack) }
    val previewHandler = remember(actions) { viewModel.createPreviewInputHandler(actions) }
    val dualScreenHandler = remember(actions) { viewModel.createDualScreenInputHandler(actions) }

    val lifecycleOwner = LocalLifecycleOwner.current
    SearchOnPresentation(
        viewModel = viewModel,
        state = uiState,
        lifecycle = lifecycleOwner.lifecycle,
        actions = actions
    )
    var holdsInput by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SEARCH)
                    holdsInput = true
                }
                Lifecycle.Event.ON_PAUSE -> holdsInput = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SEARCH)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val placeholder = stringResource(R.string.library_search_placeholder_games)
    ControllerKeyboardSession(
        open = uiState.showKeyboard && holdsInput,
        label = placeholder,
        text = uiState.query,
        onTextChange = { viewModel.updateQuery(it) },
        onSubmit = { viewModel.submitQuery() },
        onClose = { viewModel.closeKeyboard() },
        submitLabel = stringResource(R.string.library_search_keyboard_submit),
        onSystemKeyboard = { focusRequester.requestFocus() },
        onTopEdge = { viewModel.enterPreview() },
        focusOutside = uiState.previewFocused,
        accessory = {
            SearchPreviewRow(viewModel = viewModel, actions = actions)
            SearchHistoryPanel(viewModel = viewModel)
        }
    )

    ModalInputEffect(
        active = !uiState.dualScreen && uiState.showKeyboard && uiState.previewFocused,
        handler = previewHandler
    )
    ModalInputEffect(active = uiState.dualScreen && uiState.isAboveKeyboard, handler = dualScreenHandler)

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.dualScreen) {
            SearchControlScreen(
                viewModel = viewModel,
                state = uiState,
                placeholder = placeholder,
                focusRequester = focusRequester
            )
        } else {
            SearchGames(
                viewModel = viewModel,
                state = uiState,
                placeholder = placeholder,
                focusRequester = focusRequester,
                actions = actions
            )
        }
        SearchGameOptions(viewModel = viewModel, state = uiState, actions = actions)
        GamePlayOptionsHost(viewModel.playOptions, menuRows = uiState.optionsMenu?.playRows)
        SearchCollectionPicker(viewModel.collectionPicker)
    }
}

@Composable
private fun SearchCollectionPicker(picker: CollectionPicker) {
    val state by picker.state.collectAsState()
    ModalInputEffect(active = state?.isVisible == true, handler = picker.input, onInputLost = picker::dismiss)
    CollectionPickerHost(picker)
}

@Composable
private fun SearchGames(
    viewModel: SearchViewModel,
    state: SearchUiState,
    placeholder: String,
    focusRequester: FocusRequester,
    actions: SearchGameActions
) {
    val downloadIndicators = viewModel.downloadIndicators.collectAsState()
    val recentCount = state.shownRecents.size
    val stops = gameSearchStops(state.focusedIndex, recentCount)
    val aspect = LocalUiScale.current.aspectRatioClass
    val callbacks = remember(viewModel, actions, recentCount) {
        GameSearchCallbacks(
            onFieldClick = { viewModel.focusKeyboard() },
            onRecentClick = { index -> viewModel.pressAt(index, GamePress.TOUCH_TAP, actions) },
            onGameClick = { index -> viewModel.pressAt(recentCount + index, GamePress.TOUCH_TAP, actions) },
            onGameLongClick = { index -> viewModel.pressAt(recentCount + index, GamePress.TOUCH_LONG_PRESS, actions) },
            onColumnsChange = viewModel::updateColumns,
            onQueryChange = viewModel::updateQuery,
            onFieldFocused = { if (viewModel.uiState.value.showKeyboard) viewModel.closeKeyboard() },
            downloadIndicatorFor = { downloadIndicators.value[it] ?: GameDownloadIndicator.NONE }
        )
    }
    GameSearchView(
        state = GameSearchViewState(
            query = state.query,
            placeholder = placeholder,
            countLabel = if (state.isLanding) {
                null
            } else {
                pluralStringResource(R.plurals.library_search_result_count, state.resultCount, state.resultCount)
            },
            isSearching = state.isSearching,
            fieldFocused = stops.fieldFocused,
            recentsHeading = stringResource(R.string.library_search_heading_recent_searches),
            recents = remember(state.shownRecents) { state.shownRecents.map { GameSearchRecent(it) } },
            focusedRecent = stops.focusedRecent,
            gamesHeading = if (state.isLanding) {
                stringResource(R.string.library_search_heading_recently_played)
            } else {
                null
            },
            games = remember(state.shownGames) { state.shownGames.map { it.card.toGamesViewGame() } },
            focusedGame = stops.focusedGame,
            details = state.focusedGame?.card?.toGamesViewDetails(),
            showFocus = state.optionsMenu == null,
            paneAllowed = aspect != AspectRatioClass.TALL && aspect != AspectRatioClass.ULTRA_TALL,
            emptyMessage = searchEmptyMessage(state)
        ),
        callbacks = callbacks,
        modifier = Modifier.fillMaxSize(),
        fieldFocusRequester = focusRequester
    )
    if (stops.focusedGame >= 0 && !state.showKeyboard) {
        FooterHints(hints = cornerGameButtonHints(null, state.focusedGame?.card?.isFavorite == true), onHintClick = LocalHintTapDispatch.current)
    }
}

@Composable
private fun searchEmptyMessage(state: SearchUiState): String? = when {
    state.isLanding && state.shownRecents.isEmpty() -> pluralStringResource(
        R.plurals.library_search_min_query_hint,
        SearchViewModel.MIN_QUERY_LENGTH,
        SearchViewModel.MIN_QUERY_LENGTH
    )
    !state.isLanding && !state.isSearching -> stringResource(R.string.library_search_no_results, state.query)
    else -> null
}

@Composable
private fun SearchControlScreen(
    viewModel: SearchViewModel,
    state: SearchUiState,
    placeholder: String,
    focusRequester: FocusRequester
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ControllerKeyboardTapTarget(
            onTap = { viewModel.focusKeyboard() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacingMd)
        ) {
            ArgosyTextField(
                value = state.query,
                onValueChange = { viewModel.updateQuery(it) },
                focused = state.isFieldFocused,
                placeholder = placeholder,
                leadingIcon = Icons.Default.Search,
                trailing = if (state.isSearching) {
                    { BusyIndicator(modifier = Modifier.size(Dimens.iconSm)) }
                } else {
                    null
                },
                focusRequester = focusRequester,
                onFocusChanged = { if (it.isFocused && state.showKeyboard) viewModel.closeKeyboard() }
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (!state.showKeyboard) SearchHistoryPanel(viewModel = viewModel)
        }
    }
}

@Composable
private fun SearchGameOptions(viewModel: SearchViewModel, state: SearchUiState, actions: SearchGameActions) {
    val menu = state.optionsMenu
    val running = menu != null && LocalRunningGames.current.isRunning(menu.game.gameId)
    GameOptionsMenu(
        controller = viewModel.gameOptions,
        title = menu?.game?.title.orEmpty(),
        rows = remember(menu, running) {
            menu?.let { buildGameOptions(searchGameOptionsContext(it.game.card, it.confirmAction, running, it.playRows)) }.orEmpty()
        },
        onAction = { row -> viewModel.runGameOption(row, actions) },
        onDismiss = viewModel::closeOptions
    )
}

@Composable
private fun SearchOnPresentation(
    viewModel: SearchViewModel,
    state: SearchUiState,
    lifecycle: Lifecycle,
    actions: SearchGameActions
) {
    val manager = DualScreenManagerHolder.instance
    val owner = remember(viewModel) { SlotOwner.of(SEARCH_SLOT_OWNER, viewModel) }
    val presentationUp by (
        manager?.presentationUp ?: remember { MutableStateFlow(false) }
        ).collectAsState()
    val shownSlot by (
        manager?.presentationSlot ?: remember { MutableStateFlow<PresentationSlot>(PresentationSlot.Fallback) }
        ).collectAsState()
    val usesPresentation = searchUsesPresentation(presentationUp, shownSlot)
    LaunchedEffect(usesPresentation) { viewModel.setDualScreen(usesPresentation) }

    if (manager == null || !presentationUp) return
    PresentOnCompanion(owner = owner, slot = PresentationSlot.Search(owner, state.toPresentationState()))

    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(manager, owner, lifecycle) {
        manager.presentationTap
            .flowWithLifecycle(lifecycle)
            .filterNotNull()
            .filter { it.owner == owner }
            .collect { tap ->
                if (manager.consumePresentationTap(tap)) {
                    viewModel.pressCoverAt(tap.index, GamePress.TOUCH_TAP, currentActions)
                }
            }
    }
}

@Composable
private fun SearchHistoryPanel(viewModel: SearchViewModel) {
    val state by viewModel.uiState.collectAsState()
    val entries = state.historyEntries
    if (!state.dualScreen || entries.isEmpty()) return
    RecentSearchesList(
        heading = stringResource(R.string.library_search_history_heading),
        searches = entries,
        focusedIndex = state.historyIndex,
        isFocused = state.historyFocused,
        onRecentSearchSelect = { viewModel.selectRecentSearch(it) },
        modifier = Modifier
            .fillMaxSize()
            .background(LocalArgosyTheme.current.surfaceBase)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
    )
}

@Composable
private fun SearchPreviewRow(viewModel: SearchViewModel, actions: SearchGameActions) {
    val state by viewModel.uiState.collectAsState()
    val games = state.previewGames
    if (state.dualScreen || games.isEmpty()) return
    val tileHeight = Dimens.searchPreviewCoverHeight
    SearchCoverRow(
        games = games,
        focusedIndex = if (state.previewFocused) state.previewIndex else -1,
        tileWidth = tileHeight * LocalBoxArtStyle.current.aspectRatio,
        tileHeight = tileHeight,
        spacing = Dimens.spacingSm,
        onClick = { index -> viewModel.pressPreviewAt(index, GamePress.TOUCH_TAP, actions) },
        onLongClick = { index -> viewModel.pressPreviewAt(index, GamePress.TOUCH_LONG_PRESS, actions) },
        modifier = Modifier
            .fillMaxWidth()
            .background(LocalArgosyTheme.current.surfaceBase)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
    )
}

@Composable
private fun SearchCoverRow(
    games: List<SearchResultUi.Game>,
    focusedIndex: Int,
    tileWidth: Dp,
    tileHeight: Dp,
    spacing: Dp,
    onClick: (Int) -> Unit,
    onLongClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex in games.indices) listState.animateScrollToItemCentered(focusedIndex, reduced)
    }
    LazyRow(
        state = listState,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        itemsIndexed(games, key = { _, game -> game.key }) { index, game ->
            GameCard(
                game = game.card,
                isFocused = index == focusedIndex,
                focusScale = ROW_TILE_FOCUS_SCALE,
                modifier = Modifier
                    .width(tileWidth)
                    .height(tileHeight)
                    .nativeCover(game.card.coverPath, game.gameId)
                    .clickableNoFocus(onClick = { onClick(index) }, onLongClick = { onLongClick(index) })
            )
        }
    }
}
