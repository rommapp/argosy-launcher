package com.nendo.argosy.ui.screens.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesPanel
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.gamesview.GamesViewJumpList
import com.nendo.argosy.ui.gamesview.gamesViewJumpListWidth
import com.nendo.argosy.ui.gamesview.gamesViewSetTitleRoom
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.media.components.MediaEmptyState
import com.nendo.argosy.ui.screens.media.components.MediaErrorState
import com.nendo.argosy.ui.screens.media.components.MediaGridActions
import com.nendo.argosy.ui.screens.media.components.MediaLibraryArt
import com.nendo.argosy.ui.screens.media.components.MediaLibraryHeader
import com.nendo.argosy.ui.screens.media.components.MediaLibrarySkeleton
import com.nendo.argosy.ui.screens.media.components.MediaLibrarySwitcher
import com.nendo.argosy.ui.screens.media.components.MediaMessageState
import com.nendo.argosy.ui.screens.media.components.MediaPosterGrid
import com.nendo.argosy.ui.screens.media.components.MediaSearchHeader
import com.nendo.argosy.ui.screens.media.components.MediaShelfActions
import com.nendo.argosy.ui.screens.media.components.MediaShelfLayout
import com.nendo.argosy.ui.screens.media.components.MediaSignedOutState
import com.nendo.argosy.ui.screens.media.components.MediaUpNextShelves
import com.nendo.argosy.ui.screens.media.components.mediaLibraryIsCompact
import com.nendo.argosy.ui.screens.media.modals.MediaFilterDrawer
import com.nendo.argosy.ui.screens.media.modals.MediaItemMenuHost
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The media library: Up Next and each server library behind the name at the top, and a search over
 * all of them. A library is a poster grid that looks and moves like Home's Auto Grid.
 */
@Composable
fun MediaLibraryScreen(
    onBack: () -> Unit,
    onItemSelect: (String) -> Unit,
    libraryId: String? = null,
    onPlay: (itemId: String, startOver: Boolean) -> Unit = { _, _ -> },
    viewModel: MediaLibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val backdropSettings by viewModel.backdropSettings.collectAsState()

    LaunchedEffect(libraryId, uiState.libraries) {
        if (libraryId != null) viewModel.selectLibraryById(libraryId)
    }
    val inputDispatcher = LocalInputDispatcher.current

    val inputHandler = remember(viewModel, onBack, onItemSelect, onPlay) {
        MediaLibraryInputHandler(
            viewModel = viewModel,
            onExit = onBack,
            onItemSelect = onItemSelect,
            onPlay = { itemId -> onPlay(itemId, false) }
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_LIBRARY)
                viewModel.republishCompanionDetail()
                viewModel.refreshWatchState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_LIBRARY)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        val compact = mediaLibraryIsCompact(maxHeight)
        MediaLibraryArt(imageUrl = uiState.focusedItem?.backdropUrl.orEmpty(), settings = backdropSettings)
        Box(modifier = Modifier.fillMaxSize().padding(top = ComponentDefaults.GamesView.contentTopDp.dp)) {
            val search = uiState.search
            if (search != null) {
                MediaSearchResults(search = search, look = uiState.look, viewModel = viewModel, onPress = inputHandler::press)
            } else {
                val look = uiState.look.copy(namesFocused = gamesViewSetTitleRoom(pageWidth) == null)
                MediaLibraryContent(
                    uiState = uiState.copy(look = look),
                    compact = compact,
                    viewModel = viewModel,
                    onPress = inputHandler::press
                )
            }
        }
        uiState.search?.let { MediaSearchHeader(search = it, delegate = viewModel.search) }
            ?: MediaLibraryHeader(state = uiState, pageWidth = pageWidth, onPress = viewModel::pressHeaderButton)
        MediaLibraryHints(uiState = uiState, viewModel = viewModel)
    }

    MediaLibrarySwitcher(state = uiState, onChoose = viewModel::chooseTab, onDismiss = viewModel::closeSwitcher)

    MediaFilterDrawer(filter = viewModel.filter)

    MediaItemMenuHost(
        itemMenu = viewModel.itemMenu,
        onOpenDetails = onItemSelect,
        onStartOver = { itemId -> onPlay(itemId, true) }
    )

    GameButtonOverridesPanel(viewModel.buttonOverrides)
}

@Composable
private fun MediaLibraryHints(uiState: MediaLibraryUiState, viewModel: MediaLibraryViewModel) {
    val filter by viewModel.filter.state.collectAsState()
    val item = uiState.focusedItem?.takeIf { uiState.holdsItemFocus && !filter.isOpen } ?: return
    val hints = cornerGameButtonHints(GameButtonView.MEDIA, item.isFavorite)
    if (hints.isNotEmpty()) FooterHints(hints = hints, onHintClick = LocalHintTapDispatch.current)
}

@Composable
private fun MediaLibraryContent(
    uiState: MediaLibraryUiState,
    compact: Boolean,
    viewModel: MediaLibraryViewModel,
    onPress: (GamePress) -> Unit
) {
    when {
        !uiState.isSignedIn -> MediaSignedOutState()
        uiState.view == MediaLibraryView.UP_NEXT && !uiState.shelvesLoaded -> MediaLibrarySkeleton()
        uiState.view == MediaLibraryView.UP_NEXT -> MediaUpNextShelves(
            shelves = uiState.shelves,
            focusedShelf = if (uiState.zone == MediaLibraryZone.CONTENT) uiState.shelfIndex else -1,
            actions = remember(viewModel, onPress) {
                MediaShelfActions(
                    onCardClick = { shelf, index ->
                        viewModel.focusShelfItem(shelf, index)
                        onPress(GamePress.TOUCH_TAP)
                    },
                    onCardLongClick = { shelf, index ->
                        viewModel.focusShelfItem(shelf, index)
                        onPress(GamePress.TOUCH_LONG_PRESS)
                    },
                    onPosterLoaded = viewModel::onPosterLoaded
                )
            },
            contentPadding = PaddingValues(bottom = withNavBarClearance(Dimens.spacingXl)),
            layout = MediaShelfLayout(compact, uiState.look.copy(showTitles = true))
        )
        uiState.isLoading -> MediaLibrarySkeleton()
        uiState.errorMessage != null && uiState.items.isEmpty() ->
            MediaErrorState(message = uiState.errorMessage)
        uiState.isFilteredOut -> MediaMessageState(
            icon = Icons.Outlined.FilterAltOff,
            title = stringResource(R.string.media_library_filtered_out_title),
            message = null
        )
        uiState.isEmpty -> MediaEmptyState()
        else -> MediaLibraryPosters(uiState = uiState, viewModel = viewModel, onPress = onPress)
    }
}

@Composable
private fun MediaLibraryPosters(
    uiState: MediaLibraryUiState,
    viewModel: MediaLibraryViewModel,
    onPress: (GamePress) -> Unit
) {
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex, uiState.selectedTabIndex, uiState.filters, uiState.columnsCount) {
        if (uiState.items.isNotEmpty()) {
            gridState.animateScrollToItemCentered(
                uiState.focusedIndex.coerceIn(0, uiState.items.lastIndex),
                reduced,
                snapFarJumps = true
            )
        }
    }
    val frame = ComponentDefaults.GamesView
    val labels = remember(uiState.sections) { uiState.sections.map { it.label } }
    val jumpWidth = gamesViewJumpListWidth(labels)
    val start = if (uiState.showsJumpList) {
        frame.jumpListInsetStartDp.dp + jumpWidth + Dimens.spacingSm
    } else {
        frame.edgeInsetDp.dp
    }
    MediaPosterGrid(
        items = uiState.items,
        focusedIndex = if (uiState.zone == MediaLibraryZone.CONTENT) uiState.focusedIndex else -1,
        gridState = gridState,
        look = uiState.look,
        actions = remember(viewModel, onPress) {
            MediaGridActions(
                onColumnsChanged = viewModel::setColumnsCount,
                onItemClick = { index ->
                    viewModel.setFocusedIndex(index)
                    onPress(GamePress.TOUCH_TAP)
                },
                onItemLongClick = { index ->
                    viewModel.setFocusedIndex(index)
                    onPress(GamePress.TOUCH_LONG_PRESS)
                },
                onPosterLoaded = viewModel::onPosterLoaded
            )
        },
        modifier = Modifier.padding(start = start, end = frame.edgeInsetDp.dp)
    )
    if (uiState.showsJumpList) {
        GamesViewJumpList(
            labels = labels,
            currentLabel = labels[uiState.sectionIndex],
            focusedIndex = uiState.sectionIndex.takeIf { uiState.zone == MediaLibraryZone.JUMP_LIST },
            onLabelClick = viewModel::tapSection,
            modifier = Modifier
                .padding(
                    start = frame.jumpListInsetStartDp.dp,
                    top = frame.contentPaddingDp.dp,
                    bottom = frame.jumpListInsetBottomDp.dp
                )
                .width(jumpWidth)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun MediaSearchResults(
    search: MediaSearchUi,
    look: MediaGridLook,
    viewModel: MediaLibraryViewModel,
    onPress: (GamePress) -> Unit
) {
    when {
        search.status == MediaSearchStatus.IDLE -> Unit
        search.status == MediaSearchStatus.LOADING -> MediaLibrarySkeleton()
        search.items.isEmpty() -> MediaMessageState(
            icon = Icons.Outlined.SearchOff,
            title = stringResource(R.string.media_library_search_no_results),
            message = null
        )
        else -> {
            val gridState = rememberLazyGridState()
            val reduced = reducedMotion()
            LaunchedEffect(search.focusedIndex, search.query) {
                gridState.animateScrollToItemCentered(search.focusedIndex, reduced)
            }
            MediaPosterGrid(
                items = search.items,
                focusedIndex = if (search.onField) -1 else search.focusedIndex,
                gridState = gridState,
                look = look.copy(showTitles = true),
                actions = remember(viewModel, onPress) {
                    MediaGridActions(
                        onColumnsChanged = viewModel::setColumnsCount,
                        onItemClick = { index ->
                            viewModel.search.focus(index)
                            onPress(GamePress.TOUCH_TAP)
                        },
                        onItemLongClick = { index ->
                            viewModel.search.focus(index)
                            onPress(GamePress.TOUCH_LONG_PRESS)
                        },
                        onPosterLoaded = viewModel::onPosterLoaded
                    )
                },
                modifier = Modifier.padding(horizontal = ComponentDefaults.GamesView.edgeInsetDp.dp)
            )
        }
    }
}
