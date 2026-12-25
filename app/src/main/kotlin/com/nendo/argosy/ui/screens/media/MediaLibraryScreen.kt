package com.nendo.argosy.ui.screens.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamesview.GamesViewJumpList
import com.nendo.argosy.ui.gamesview.gamesViewJumpListWidth
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.media.components.MediaEmptyState
import com.nendo.argosy.ui.screens.media.components.MediaErrorState
import com.nendo.argosy.ui.screens.media.components.MediaLibraryArt
import com.nendo.argosy.ui.screens.media.components.MediaLibraryHeader
import com.nendo.argosy.ui.screens.media.components.MediaLibraryLead
import com.nendo.argosy.ui.screens.media.components.MediaLibrarySkeleton
import com.nendo.argosy.ui.screens.media.components.MediaMessageState
import com.nendo.argosy.ui.screens.media.components.MediaPosterGrid
import com.nendo.argosy.ui.screens.media.components.MediaSearchHeader
import com.nendo.argosy.ui.screens.media.components.MediaSignedOutState
import com.nendo.argosy.ui.screens.media.components.MediaUpNextShelves
import com.nendo.argosy.ui.screens.media.components.mediaLibraryIsCompact
import com.nendo.argosy.ui.screens.media.modals.MediaFilterDrawer
import com.nendo.argosy.ui.screens.media.modals.MediaItemMenuHost
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The media library: an Up Next tab of shelves ahead of one tab per server library, each a grid of
 * posters, and a search over all of them. The focused item's art and facts lead every view. Confirm
 * plays the focused item, the top face button opens its details, the left one the filter, and
 * Select opens Options.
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

    val focusedItem = uiState.focusedItem
    val playItem: (MediaItemUi) -> Unit = { item ->
        viewModel.play(item, onPlay = { itemId -> onPlay(itemId, false) }, onOpenDetails = onItemSelect)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = mediaLibraryIsCompact(maxHeight)
        MediaLibraryArt(imageUrl = focusedItem?.backdropUrl.orEmpty(), settings = backdropSettings)
        Column(modifier = Modifier.fillMaxSize()) {
            val search = uiState.search
            if (search != null) {
                MediaSearchHeader(search = search, delegate = viewModel.search)
            } else {
                MediaLibraryHeader(state = uiState, onStop = viewModel::tapHeader)
            }
            MediaLibraryLead(item = focusedItem, compact = compact)
            Box(modifier = Modifier.fillMaxSize()) {
                if (search != null) {
                    MediaSearchResults(search = search, viewModel = viewModel, onPlay = playItem)
                } else {
                    MediaLibraryContent(uiState = uiState, compact = compact, viewModel = viewModel, onPlay = playItem)
                }
            }
        }
        MediaLibraryHints(uiState = uiState, viewModel = viewModel, onItemSelect = onItemSelect)
    }

    MediaFilterDrawer(filter = viewModel.filter)

    MediaItemMenuHost(
        itemMenu = viewModel.itemMenu,
        onOpenDetails = onItemSelect,
        onStartOver = { itemId -> onPlay(itemId, true) }
    )
}

@Composable
private fun MediaLibraryHints(
    uiState: MediaLibraryUiState,
    viewModel: MediaLibraryViewModel,
    onItemSelect: (String) -> Unit
) {
    val itemMenu by viewModel.itemMenu.state.collectAsState()
    val filter by viewModel.filter.state.collectAsState()
    if (itemMenu.isOpen || filter.isOpen) return
    val focusedItem = uiState.focusedItem?.takeIf { uiState.holdsItemFocus }
    val details = stringResource(R.string.media_library_hint_details)
    val filterLabel = stringResource(R.string.media_library_hint_filter)
    val hints = buildList {
        if (uiState.search == null && uiState.selectedLibrary != null) add(InputButton.X to filterLabel)
        if (focusedItem != null) add(InputButton.Y to details)
    }
    if (hints.isEmpty()) return
    FooterHints(
        hints = hints,
        onHintClick = { button ->
            when (button) {
                InputButton.X -> viewModel.openFilter()
                InputButton.Y -> focusedItem?.let { onItemSelect(it.detailItemId) }
                else -> Unit
            }
        }
    )
}

@Composable
private fun MediaLibraryContent(
    uiState: MediaLibraryUiState,
    compact: Boolean,
    viewModel: MediaLibraryViewModel,
    onPlay: (MediaItemUi) -> Unit
) {
    when {
        !uiState.isSignedIn -> MediaSignedOutState()
        uiState.view == MediaLibraryView.UP_NEXT -> MediaUpNextShelves(
            shelves = uiState.shelves,
            focusedShelf = if (uiState.zone == MediaLibraryZone.CONTENT) uiState.shelfIndex else -1,
            onCardClick = { shelf, index ->
                viewModel.focusShelfItem(shelf, index)
                uiState.shelves.getOrNull(shelf)?.items?.getOrNull(index)?.let(onPlay)
            },
            onCardLongClick = { shelf, index ->
                viewModel.focusShelfItem(shelf, index)
                viewModel.openMenu()
            },
            contentPadding = PaddingValues(bottom = withNavBarClearance(Dimens.spacingXl)),
            compact = compact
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
        else -> MediaLibraryPosters(uiState = uiState, viewModel = viewModel, onPlay = onPlay)
    }
}

@Composable
private fun MediaLibraryPosters(
    uiState: MediaLibraryUiState,
    viewModel: MediaLibraryViewModel,
    onPlay: (MediaItemUi) -> Unit
) {
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(uiState.focusedIndex, uiState.selectedTabIndex, uiState.filters) {
        if (uiState.items.isNotEmpty()) {
            gridState.animateScrollToItemCentered(
                uiState.focusedIndex.coerceIn(0, uiState.items.lastIndex),
                reduced,
                snapFarJumps = true
            )
        }
    }
    val edge = ComponentDefaults.MediaLibrary.edgeDp.dp
    val frame = ComponentDefaults.GamesView
    val labels = remember(uiState.sections) { uiState.sections.map { it.label } }
    val jumpWidth = gamesViewJumpListWidth(labels)
    val start = if (uiState.showsJumpList) {
        maxOf(edge, frame.jumpListInsetStartDp.dp + jumpWidth + Dimens.spacingSm)
    } else {
        edge
    }
    MediaPosterGrid(
        items = uiState.items,
        focusedIndex = if (uiState.zone == MediaLibraryZone.CONTENT) uiState.focusedIndex else -1,
        gridState = gridState,
        contentPadding = PaddingValues(
            start = start,
            end = edge,
            top = Dimens.spacingMd,
            bottom = withNavBarClearance(Dimens.spacingXl)
        ),
        onColumnsChanged = viewModel::setColumnsCount,
        onItemClick = { index ->
            viewModel.setFocusedIndex(index)
            uiState.items.getOrNull(index)?.let(onPlay)
        },
        onItemLongClick = { index ->
            viewModel.setFocusedIndex(index)
            viewModel.openMenu()
        },
        onPosterLoaded = viewModel::onPosterLoaded
    )
    if (uiState.showsJumpList) {
        GamesViewJumpList(
            labels = labels,
            currentLabel = labels[uiState.sectionIndex],
            focusedIndex = uiState.sectionIndex.takeIf { uiState.zone == MediaLibraryZone.JUMP_LIST },
            onLabelClick = viewModel::tapSection,
            modifier = Modifier
                .padding(start = frame.jumpListInsetStartDp.dp, bottom = frame.jumpListInsetBottomDp.dp)
                .width(jumpWidth)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun MediaSearchResults(
    search: MediaSearchUi,
    viewModel: MediaLibraryViewModel,
    onPlay: (MediaItemUi) -> Unit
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
            val edge = ComponentDefaults.MediaLibrary.edgeDp.dp
            MediaPosterGrid(
                items = search.items,
                focusedIndex = if (search.onField) -1 else search.focusedIndex,
                gridState = gridState,
                contentPadding = PaddingValues(
                    start = edge,
                    end = edge,
                    top = Dimens.spacingMd,
                    bottom = withNavBarClearance(Dimens.spacingXl)
                ),
                onColumnsChanged = viewModel::setColumnsCount,
                onItemClick = { index ->
                    viewModel.search.focus(index)
                    search.items.getOrNull(index)?.let(onPlay)
                },
                onItemLongClick = { index ->
                    viewModel.search.focus(index)
                    viewModel.openMenu()
                },
                onPosterLoaded = viewModel::onPosterLoaded
            )
        }
    }
}
