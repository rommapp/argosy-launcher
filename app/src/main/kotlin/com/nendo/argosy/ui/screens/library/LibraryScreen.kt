package com.nendo.argosy.ui.screens.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.components.AddToCollectionModal
import com.nendo.argosy.ui.components.CollectionItem
import com.nendo.argosy.ui.components.DiscPickerModal
import com.nendo.argosy.ui.cardart.CardArtHost
import com.nendo.argosy.ui.cardart.CardArtViewModel
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.MemcardPickerModal
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.gamebuttons.gameButtonHints
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.gamesview.GamesView
import com.nendo.argosy.ui.gamesview.GamesViewCallbacks
import com.nendo.argosy.ui.gamesview.GamesViewEmptyState
import com.nendo.argosy.ui.gamesview.GamesViewHeaderUi
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.gamesview.GamesViewRows
import com.nendo.argosy.ui.gamesview.GamesViewSettingsPanel
import com.nendo.argosy.ui.gamesview.GamesViewState
import com.nendo.argosy.ui.input.DiscPickerInputHandler
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.MemcardPickerInputHandler
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.input.VariantPickerInputHandler
import com.nendo.argosy.ui.navigation.LocalOpenSearch
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.library.retro.RetroLibrary
import com.nendo.argosy.ui.screens.library.retro.RetroLibraryLinks
import com.nendo.argosy.ui.screens.library.retro.isOnHeader
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.retro.LocalRetroBarOver
import com.nendo.argosy.ui.retro.rememberRetroPageInput
import com.nendo.argosy.ui.theme.PixelLook
import kotlin.math.abs

@Composable
fun LibraryScreen(
    isDefaultView: Boolean,
    onGameSelect: (Long) -> Unit,
    onMediaLibrarySelect: (String) -> Unit,
    onNavigateToDefault: () -> Unit,
    onDrawerToggle: () -> Unit,
    initialPlatformId: Long? = null,
    initialSource: String? = null,
    initialTileFilters: String? = null,
    viewModel: LibraryViewModel = hiltViewModel(),
    cardArt: CardArtViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val serverState by viewModel.serverState.collectAsState()
    val downloadIndicators = viewModel.downloadIndicators.collectAsState()
    val gameInView = uiState.focusedGame?.takeUnless { PixelLook.isOn && uiState.isPlatformGrid }
    com.nendo.argosy.ui.common.ReportCoverGlowFocus(gameId = gameInView?.id, coverPath = gameInView?.coverPath)

    LaunchedEffect(initialPlatformId) {
        if (initialPlatformId != null) viewModel.setInitialPlatform(initialPlatformId)
    }
    LaunchedEffect(initialTileFilters) {
        LibraryFilterArgs.decode(initialTileFilters)?.let { viewModel.setInitialTileFilters(it) }
    }
    LaunchedEffect(initialSource) {
        SourceFilter.entries.find { it.name == initialSource }?.let { viewModel.setInitialSourceFilter(it) }
    }

    val context = LocalContext.current
    val searchFieldFocus = remember { FocusRequester() }
    var searchKeyboardOpen by remember { mutableStateOf(false) }
    ControllerKeyboardSession(
        open = searchKeyboardOpen && uiState.showFilterMenu &&
            uiState.currentFilterCategory == FilterCategory.SEARCH,
        label = stringResource(R.string.library_filter_search_placeholder),
        text = uiState.activeFilters.searchQuery,
        onTextChange = { viewModel.updateSearchQuery(it) },
        onSubmit = { searchKeyboardOpen = false },
        onClose = { searchKeyboardOpen = false },
        submitLabel = stringResource(R.string.library_filter_keyboard_submit),
        onSystemKeyboard = {
            searchKeyboardOpen = false
            searchFieldFocus.requestFocus()
        }
    )
    val openSearch by rememberUpdatedState(LocalOpenSearch.current)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is LibraryEvent.LaunchIntent -> {
                    try {
                        context.startActivity(event.intent)
                    } catch (e: Exception) {
                        android.util.Log.e("LibraryScreen", "Failed to start activity", e)
                    }
                }
                LibraryEvent.OpenSearchKeyboard -> searchKeyboardOpen = true
                LibraryEvent.OpenSearch -> openSearch(null)
                is LibraryEvent.OpenCardArt -> cardArt.open(
                    event.cell.artKey,
                    if (event.cell.isAllGames) context.getString(R.string.library_cell_all_games) else event.cell.name,
                    offersPattern = PixelLook.isOn
                )
            }
        }
    }

    val inputDispatcher = LocalInputDispatcher.current
    val pageInput = remember(onGameSelect, onMediaLibrarySelect, onDrawerToggle, isDefaultView) {
        viewModel.createInputHandler(
            isDefaultView = isDefaultView,
            onGameSelect = onGameSelect,
            onMediaLibrarySelect = onMediaLibrarySelect,
            onNavigateToDefault = onNavigateToDefault,
            onDrawerToggle = onDrawerToggle
        )
    }
    val inputHandler = rememberRetroPageInput(
        page = pageInput,
        route = Screen.Library.route,
        isAtTop = { viewModel.uiState.value.isOnHeader },
        canLeave = { viewModel.uiState.value.let { !it.hasOverlay && !it.isReorderingPlatforms } }
    )

    LaunchedEffect(viewModel) { viewModel.followFocusLeds() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_LIBRARY)
                viewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_LIBRARY)
        viewModel.republishCompanionDetail()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val siblingChoiceState by viewModel.siblingChoiceState.collectAsState()

    val swipeThreshold = with(LocalDensity.current) { Dimens.spacingXxl.toPx() }
    val edgeThreshold = with(LocalDensity.current) { Dimens.headerHeightLg.toPx() }
    val currentOnDrawerToggle by rememberUpdatedState(onDrawerToggle)
    val currentIsPlatformGrid by rememberUpdatedState(uiState.isPlatformGrid)
    val swipeGestureModifier = Modifier.pointerInput(swipeThreshold, edgeThreshold) {
        var totalDragX = 0f
        var totalDragY = 0f
        var startX = 0f
        detectDragGestures(
            onDragStart = { offset ->
                totalDragX = 0f
                totalDragY = 0f
                startX = offset.x
            },
            onDragEnd = {
                when {
                    startX < edgeThreshold && totalDragX > swipeThreshold -> currentOnDrawerToggle()
                    currentIsPlatformGrid -> Unit
                    totalDragX > swipeThreshold && abs(totalDragX) > abs(totalDragY) -> viewModel.previousPlatform()
                    totalDragX < -swipeThreshold && abs(totalDragX) > abs(totalDragY) -> viewModel.nextPlatform()
                }
            },
            onDrag = { _, dragAmount ->
                totalDragX += dragAmount.x
                totalDragY += dragAmount.y
            }
        )
    }

    val streamFirst by viewModel.streamLauncher.streamFirst.collectAsState()
    val indicatorFor = remember(downloadIndicators) {
        { gameId: Long -> downloadIndicators.value[gameId] ?: GameDownloadIndicator.NONE }
    }
    val onBack: (() -> Unit)? = if (uiState.canReturnToPlatformGrid || !isDefaultView) {
        { inputHandler.onBack() }
    } else {
        null
    }
    CompositionLocalProvider(
        com.nendo.argosy.ui.screens.stream.LocalStreamFirst provides streamFirst,
        LocalRetroBarOver provides inputHandler.barOver()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().then(swipeGestureModifier)) {
                when {
                    PixelLook.isOn -> RetroLibrary(
                        uiState = uiState,
                        serverState = serverState,
                        viewModel = viewModel,
                        cardArt = cardArt,
                        indicatorFor = indicatorFor,
                        links = RetroLibraryLinks(onGameSelect, onMediaLibrarySelect, onBack)
                    )
                    uiState.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BusyIndicator()
                    }
                    uiState.isPlatformGrid -> LibraryLandingHost(
                        uiState = uiState,
                        serverState = serverState,
                        viewModel = viewModel,
                        cardArt = cardArt,
                        onMediaLibrarySelect = onMediaLibrarySelect
                    )
                    else -> LibraryGamesHost(
                        uiState = uiState,
                        serverState = serverState,
                        viewModel = viewModel,
                        downloadIndicatorFor = indicatorFor,
                        onGameSelect = onGameSelect,
                        onBack = onBack
                    )
                }
                if (!PixelLook.isOn) {
                    Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                        LibraryHints(uiState = uiState, viewModel = viewModel)
                    }
                }
            }

            LibraryFilterDrawer(
                visible = uiState.showFilterMenu,
                panel = uiState.filterPanel,
                searchFieldFocus = searchFieldFocus,
                onDismiss = { viewModel.closeFilterMenu() },
                onCategorySelect = { viewModel.setFilterCategory(it) },
                onOptionSelect = { viewModel.selectFilterOption(it) },
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                onSearchFieldFocused = { searchKeyboardOpen = false },
                onSearchFieldTap = { viewModel.openFilterSearchKeyboard() },
                onReset = { viewModel.clearCurrentCategoryFilters() },
                onClearAll = { viewModel.clearAllFilters() }
            )

            LibrarySetSwitcher(
                visible = uiState.showSetSwitcher,
                platformNames = uiState.platforms.map { it.displayName },
                currentIndex = uiState.currentPlatformIndex + 1,
                focusIndex = uiState.setSwitcherFocusIndex,
                onSelect = { viewModel.selectSet(it) },
                onDismiss = { viewModel.closeSetSwitcher() }
            )

            GamesViewSettingsPanel(
                controller = viewModel.viewSettings,
                buttons = viewModel.buttonOverrides,
                title = stringResource(R.string.library_view_settings_title),
                settings = uiState.viewSettings,
                offered = GamesViewRows.LIBRARY,
                onChange = { viewModel.applyViewSettings(it) },
                onDismiss = { viewModel.closeViewSettings() }
            )

            com.nendo.argosy.ui.gameoptions.GameOptionsMenu(
                controller = viewModel.gameOptions,
                title = uiState.focusedGame?.title.orEmpty(),
                rows = remember(uiState, serverState) { libraryGameOptionRows(uiState, serverState) },
                onAction = { row -> viewModel.runGameOption(row, onGameSelect) },
                onDismiss = viewModel::closeQuickMenu,
                wrapMode = { viewModel.menuWrapMode }
            )

            com.nendo.argosy.ui.screens.common.ScreenNumbersEffect(
                shown = uiState.showQuickMenu && uiState.quickMenuScreens.size > 1
            )

            com.nendo.argosy.ui.common.GameConfirmHost(viewModel.gameConfirm)

            com.nendo.argosy.ui.screens.running.RunningGameCloseHost(viewModel.runningGameMenu)

            com.nendo.argosy.ui.screens.stream.StreamLaunchHost(viewModel.streamLauncher)

            LibraryPickerHosts(uiState = uiState, viewModel = viewModel)

            CardArtHost(cardArt)

            com.nendo.argosy.ui.screens.common.SiblingChoiceModalHost(
                state = siblingChoiceState,
                onMove = viewModel::moveSiblingChoiceFocus,
                onFocus = viewModel::setSiblingChoiceFocus,
                onConfirm = viewModel::confirmSiblingChoice,
                onDismiss = viewModel::dismissSiblingChoice
            )
        }
    }
}

@Composable
private fun LibraryLandingHost(
    uiState: LibraryUiState,
    serverState: ServerState,
    viewModel: LibraryViewModel,
    cardArt: CardArtViewModel,
    onMediaLibrarySelect: (String) -> Unit
) {
    val arts by cardArt.arts.collectAsState()
    if (uiState.platformGridIsEmpty) {
        LibraryLandingEmpty(serverConfigured = serverState.isConfigured)
        return
    }
    val haptics = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    LibraryLanding(
        cells = uiState.platformCells,
        arts = arts,
        platformCount = uiState.platformCellCount,
        mediaLibraryCount = uiState.mediaCellCount,
        focusedIndex = if (uiState.landingHeaderStop == null) uiState.platformGridFocusedIndex else -1,
        header = LibraryLandingHeader(uiState.activeFilters.headerFilters, uiState.landingHeaderStop),
        onHeaderClick = viewModel::openFilterFrom,
        heldIndex = uiState.platformReorder?.let { reorder ->
            uiState.platformCells.indexOfFirst { it.isPlatform } + reorder.heldIndex
        },
        gridState = gridState,
        onColumnsChange = viewModel::updateLandingColumns,
        onCellClick = { index ->
            if (uiState.isReorderingPlatforms) {
                viewModel.placeHeldPlatformCell(index)
            } else {
                viewModel.openLandingCell(index, onMediaLibrarySelect)
            }
        },
        onCellLongClick = { index ->
            if (viewModel.liftPlatformCellAt(index)) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    )
}

@Composable
private fun LibraryGamesHost(
    uiState: LibraryUiState,
    serverState: ServerState,
    viewModel: LibraryViewModel,
    downloadIndicatorFor: (Long) -> GameDownloadIndicator,
    onGameSelect: (Long) -> Unit,
    onBack: (() -> Unit)?
) {
    val items = remember(uiState.gridItems) { uiState.gridItems.toGamesViewItems() }
    val focusedId = uiState.focusedGame?.id
    val currentOnGameSelect by rememberUpdatedState(onGameSelect)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentIndicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val offersBack = onBack != null
    val callbacks = remember(viewModel, offersBack) {
        GamesViewCallbacks(
            onGameClick = { viewModel.handleItemTap(it, currentOnGameSelect) },
            onGameLongClick = { viewModel.handleItemLongPress(it) },
            onJumpLabelClick = { viewModel.tapJumpLabel(it) },
            onSwitcherClick = { viewModel.openSetSwitcher() },
            onViewClick = { viewModel.openViewSettings() },
            onSearchClick = { viewModel.openFilterFrom(GamesViewRegion.SEARCH_BUTTON) },
            onFilterClick = { viewModel.openFilterFrom(GamesViewRegion.FILTER_BUTTON) },
            onColumnsChange = viewModel::updateGridColumns,
            onBack = if (offersBack) {
                { currentOnBack?.invoke() }
            } else {
                null
            },
            onTouchDown = { viewModel.enterTouchMode() },
            onCoverLoadFailed = viewModel::repairCoverImage,
            onMasonryCells = viewModel::setMasonryCells,
            downloadIndicatorFor = { currentIndicatorFor(it) }
        )
    }
    GamesView(
        state = GamesViewState(
            header = GamesViewHeaderUi(
                title = librarySetName(uiState),
                facts = librarySetFacts(uiState),
                platformSlug = uiState.currentPlatform?.slug,
                chips = uiState.activeFilters.headerChips(),
                hasSwitcher = uiState.platforms.isNotEmpty(),
                filters = uiState.activeFilters.headerFilters
            ),
            items = items,
            jumpLabels = uiState.sectionLabels,
            currentJumpLabel = uiState.currentSectionLabel,
            focusedGameIndex = uiState.focusedIndex,
            focus = uiState.gamesFocus,
            settings = uiState.viewSettings,
            details = uiState.focusedDetails
                ?.takeIf { it.gameId == focusedId }
                ?.copy(saveState = uiState.saveStates[focusedId]),
            showFocus = !uiState.isTouchMode || uiState.hasSelectedGame,
            followFocus = !uiState.isTouchMode,
            showPlatformBadge = uiState.currentPlatformIndex < 0,
            scrollTrigger = uiState.sectionJumpTrigger + uiState.currentPlatformIndex,
            coverOverrides = uiState.repairedCoverPaths,
            paneAllowed = !presentationTakesSlotsState(),
            rowHints = gameButtonHints(GameButtonView.LIBRARY, uiState.focusedGame?.isFavorite == true)
        ),
        callbacks = callbacks,
        empty = {
            val words = gamesEmptyText(uiState, serverState.isConfigured)
            GamesViewEmptyState(title = words.title, body = words.body)
        }
    )
}

@Composable
private fun LibraryHints(uiState: LibraryUiState, viewModel: LibraryViewModel) {
    if (uiState.isPlatformGrid) {
        val liftedHints = liftedReorderHints(
            move = stringResource(R.string.library_landing_hint_move),
            cancel = stringResource(R.string.library_landing_hint_cancel),
            moveButton = InputButton.DPAD
        )
        val reorderHint = stringResource(R.string.library_landing_hint_reorder)
        val artHint = stringResource(R.string.card_art_hint_library)
        FooterHints(
            hints = when {
                uiState.isReorderingPlatforms -> liftedHints
                else -> listOfNotNull(
                    (InputButton.Y to reorderHint).takeIf { uiState.focusedPlatformCell != null },
                    (InputButton.X to artHint).takeIf { uiState.focusedCell != null }
                )
            },
            onHintClick = { button ->
                when (button) {
                    InputButton.A -> viewModel.dropPlatformCell()
                    InputButton.B -> viewModel.cancelPlatformCellLift()
                    InputButton.X -> viewModel.openCardArt()
                    InputButton.Y -> if (uiState.isReorderingPlatforms) {
                        viewModel.dropPlatformCell()
                    } else {
                        viewModel.liftPlatformCell()
                    }
                    else -> Unit
                }
            },
            forced = uiState.isReorderingPlatforms
        )
        return
    }
    val coverFocused = uiState.focusedGame != null && uiState.gamesFocus.onGames &&
        !uiState.viewSettings.isList && (!uiState.isTouchMode || uiState.hasSelectedGame)
    if (coverFocused) {
        FooterHints(hints = cornerGameButtonHints(GameButtonView.LIBRARY, uiState.focusedGame?.isFavorite == true), onHintClick = LocalHintTapDispatch.current)
    }
}

@Composable
private fun LibraryPickerHosts(uiState: LibraryUiState, viewModel: LibraryViewModel) {
    val inputDispatcher = LocalInputDispatcher.current
    val currentState by rememberUpdatedState(uiState)

    AnimatedVisibility(visible = uiState.showAddToCollectionModal, enter = fadeIn(), exit = fadeOut()) {
        AddToCollectionModal(
            collections = uiState.collections.map { collection ->
                CollectionItem(
                    id = collection.id,
                    name = collection.name,
                    isInCollection = collection.isInCollection
                )
            },
            focusIndex = uiState.collectionModalFocusIndex,
            onToggleCollection = { viewModel.toggleGameInCollection(it) },
            onCreate = { viewModel.showCreateCollectionFromModal() },
            onDismiss = { viewModel.dismissAddToCollectionModal() }
        )
    }

    if (uiState.showCreateCollectionDialog) {
        CreateCollectionDialog(
            onDismiss = { viewModel.hideCreateCollectionDialog() },
            onCreate = { name -> viewModel.createCollectionFromModal(name) }
        )
    }

    uiState.discPickerState?.let { pickerState ->
        DiscPickerModal(
            discs = pickerState.discs,
            focusIndex = uiState.discPickerFocusIndex,
            onSelectDisc = viewModel::selectDisc,
            onDismiss = viewModel::dismissDiscPicker
        )
    }
    val discPickerInputHandler = remember(viewModel) {
        DiscPickerInputHandler(
            getDiscs = { currentState.discPickerState?.discs ?: emptyList() },
            getFocusIndex = { currentState.discPickerFocusIndex },
            onFocusChange = { viewModel.setDiscPickerFocusIndex(it) },
            onSelect = { viewModel.selectDisc(it) },
            onDismiss = { viewModel.dismissDiscPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
    }
    val showDiscPicker = uiState.discPickerState != null
    LaunchedEffect(showDiscPicker) {
        if (showDiscPicker) viewModel.setDiscPickerFocusIndex(0)
    }
    ModalInputEffect(active = showDiscPicker, handler = discPickerInputHandler, inputDispatcher = inputDispatcher)

    uiState.variantPickerState?.let { pickerState ->
        com.nendo.argosy.ui.screens.gamedetail.modals.VariantPickerModal(
            variants = pickerState.variants,
            focusIndex = uiState.variantPickerFocusIndex,
            onSelectVariant = viewModel::selectVariant,
            onDismiss = viewModel::dismissVariantPicker
        )
    }
    val variantPickerInputHandler = remember(viewModel) {
        VariantPickerInputHandler(
            getVariants = { currentState.variantPickerState?.variants ?: emptyList() },
            getFocusIndex = { currentState.variantPickerFocusIndex },
            onFocusChange = { viewModel.setVariantPickerFocusIndex(it) },
            onSelect = { viewModel.selectVariant(it) },
            onDismiss = { viewModel.dismissVariantPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
    }
    val showVariantPicker = uiState.variantPickerState != null
    LaunchedEffect(showVariantPicker) {
        if (showVariantPicker) viewModel.setVariantPickerFocusIndex(0)
    }
    ModalInputEffect(active = showVariantPicker, handler = variantPickerInputHandler, inputDispatcher = inputDispatcher)

    uiState.memcardPickerState?.let { pickerState ->
        MemcardPickerModal(
            cards = pickerState.cards,
            focusIndex = uiState.memcardPickerFocusIndex,
            selectedCardPath = null,
            onSelectCard = viewModel::selectMemcard,
            onDismiss = viewModel::dismissMemcardPicker
        )
    }
    val memcardPickerInputHandler = remember(viewModel) {
        MemcardPickerInputHandler(
            getCards = { currentState.memcardPickerState?.cards ?: emptyList() },
            getFocusIndex = { currentState.memcardPickerFocusIndex },
            onFocusChange = { viewModel.setMemcardPickerFocusIndex(it) },
            onSelect = { viewModel.selectMemcard(it) },
            onDismiss = { viewModel.dismissMemcardPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
    }
    val showMemcardPicker = uiState.memcardPickerState != null
    LaunchedEffect(showMemcardPicker) {
        if (showMemcardPicker) viewModel.setMemcardPickerFocusIndex(0)
    }
    ModalInputEffect(active = showMemcardPicker, handler = memcardPickerInputHandler, inputDispatcher = inputDispatcher)
}
