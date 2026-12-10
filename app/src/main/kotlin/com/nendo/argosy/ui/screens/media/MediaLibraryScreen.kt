package com.nendo.argosy.ui.screens.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import com.nendo.argosy.ui.components.LocalNavBarClearance
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.media.components.MediaEmptyState
import com.nendo.argosy.ui.screens.media.components.MediaErrorState
import com.nendo.argosy.ui.screens.media.components.MediaLibraryArt
import com.nendo.argosy.ui.screens.media.components.MediaLibraryHeader
import com.nendo.argosy.ui.screens.media.components.MediaLibraryLead
import com.nendo.argosy.ui.screens.media.components.MediaLibrarySkeleton
import com.nendo.argosy.ui.screens.media.components.MediaPosterGrid
import com.nendo.argosy.ui.screens.media.components.MediaShowsColumns
import com.nendo.argosy.ui.screens.media.components.MediaSignedOutState
import com.nendo.argosy.ui.screens.media.components.MediaUpNextShelves
import com.nendo.argosy.ui.screens.media.modals.MediaDetailMenuModalHost
import com.nendo.argosy.ui.screens.media.modals.MediaDownloadModalHost
import com.nendo.argosy.ui.screens.media.modals.MediaResumeModalHost
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The media library: an Up Next tab of shelves ahead of one tab per server library. A library of
 * films is a grid of posters and a library of shows is columns. Confirm plays the focused item,
 * the top face button opens its details and Select opens Options.
 */
@Composable
fun MediaLibraryScreen(
    onBack: () -> Unit,
    onItemSelect: (String) -> Unit,
    libraryId: String? = null,
    onPlay: (itemId: String, startOver: Boolean) -> Unit = { _, _ -> },
    onOpenSearch: () -> Unit = {},
    viewModel: MediaLibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val backdropSettings by viewModel.backdropSettings.collectAsState()

    LaunchedEffect(libraryId, uiState.libraries) {
        if (libraryId != null) viewModel.selectLibraryById(libraryId)
    }
    val inputDispatcher = LocalInputDispatcher.current
    val playItem: (String) -> Unit = { itemId -> onPlay(itemId, false) }

    val inputHandler = remember(viewModel, onBack, onItemSelect, onPlay, onOpenSearch) {
        viewModel.createInputHandler(
            onBack = onBack,
            onItemSelect = onItemSelect,
            onPlay = { itemId -> onPlay(itemId, false) },
            onSearch = onOpenSearch
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_LIBRARY)
                viewModel.republishCompanionDetail()
                viewModel.reloadFocusedShow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MEDIA_LIBRARY)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val inContent = uiState.zone == MediaLibraryZone.CONTENT
    val focusedItem = uiState.focusedItem
    val showsReady = uiState.view == MediaLibraryView.SHOWS && uiState.isSignedIn && uiState.items.isNotEmpty()
    val header: @Composable () -> Unit = {
        MediaLibraryHeader(
            tabs = uiState.tabs,
            selectedIndex = uiState.selectedTabIndex,
            focusedIndex = if (inContent) -1 else uiState.headerIndex,
            onStop = { index ->
                viewModel.tapHeader(index)
                if (index == uiState.searchHeaderIndex) onOpenSearch()
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (showsReady) {
            MediaShowsColumns(
                uiState = uiState,
                showFocus = inContent,
                onSlotCount = viewModel::setShowsSlotCount,
                onColumnTap = { offset ->
                    if (offset != 0) {
                        viewModel.focusShowColumn(offset)
                    } else {
                        focusedItem?.let { viewModel.play(it, playItem, onItemSelect) }
                    }
                },
                onColumnLongPress = viewModel::openMenu,
                bottomInset = LocalNavBarClearance.current
            )
            header()
        } else {
            MediaLibraryArt(imageUrl = focusedItem?.backdropUrl.orEmpty(), settings = backdropSettings)
            Column(modifier = Modifier.fillMaxSize()) {
                header()
                MediaLibraryLead(item = focusedItem)
                Box(modifier = Modifier.fillMaxSize()) {
                    MediaLibraryContent(
                        uiState = uiState,
                        inContent = inContent,
                        viewModel = viewModel,
                        onPlay = playItem,
                        onItemSelect = onItemSelect
                    )
                }
            }
        }

        val overlayOpen = uiState.menu != null || uiState.downloadPrompt != null || uiState.resumePrompt != null
        if (inContent && focusedItem != null && !overlayOpen) {
            FooterHints(
                hints = listOf(InputButton.Y to stringResource(R.string.media_library_hint_details)),
                onHintClick = { button ->
                    if (button == InputButton.Y) onItemSelect(focusedItem.detailItemId)
                }
            )
        }
    }

    MediaResumeModalHost(
        prompt = uiState.resumePrompt,
        onResume = { itemId ->
            viewModel.dismissResumePrompt()
            onPlay(itemId, false)
        },
        onStartOver = { itemId ->
            viewModel.dismissResumePrompt()
            onPlay(itemId, true)
        },
        onDismiss = viewModel::dismissResumePrompt
    )

    MediaDownloadModalHost(
        prompt = uiState.downloadPrompt,
        onMove = viewModel::moveDownloadFocus,
        onFocus = viewModel::focusDownloadOption,
        onConfirm = viewModel::confirmDownloadOption,
        onDismiss = viewModel::dismissDownloadPrompt,
        onCollapseSeason = viewModel::moveDownloadSideways,
        onCommitSelection = viewModel::commitEpisodeSelection
    )

    MediaDetailMenuModalHost(
        menu = uiState.menu,
        onMove = viewModel::moveMenuFocus,
        onFocus = viewModel::focusMenuOption,
        onConfirm = { viewModel.confirmMenuOption(onItemSelect) },
        onDismiss = viewModel::dismissMenu
    )
}

@Composable
private fun MediaLibraryContent(
    uiState: MediaLibraryUiState,
    inContent: Boolean,
    viewModel: MediaLibraryViewModel,
    onPlay: (String) -> Unit,
    onItemSelect: (String) -> Unit
) {
    val bottomPadding = withNavBarClearance(Dimens.spacingXl)
    when {
        !uiState.isSignedIn -> MediaSignedOutState()
        uiState.view == MediaLibraryView.UP_NEXT -> MediaUpNextShelves(
            shelves = uiState.shelves,
            focusedShelf = if (inContent) uiState.shelfIndex else -1,
            onCardClick = { shelf, index ->
                viewModel.focusShelfItem(shelf, index)
                uiState.shelves.getOrNull(shelf)?.items?.getOrNull(index)
                    ?.let { viewModel.play(it, onPlay, onItemSelect) }
            },
            onCardLongClick = { shelf, index ->
                viewModel.focusShelfItem(shelf, index)
                viewModel.openMenu()
            },
            contentPadding = PaddingValues(bottom = bottomPadding)
        )
        uiState.isLoading -> MediaLibrarySkeleton()
        uiState.errorMessage != null && uiState.items.isEmpty() ->
            MediaErrorState(message = uiState.errorMessage.orEmpty())
        uiState.isEmpty -> MediaEmptyState()
        else -> {
            val gridState = rememberLazyGridState()
            val reduced = reducedMotion()
            LaunchedEffect(uiState.focusedIndex, uiState.selectedTabIndex) {
                if (uiState.items.isNotEmpty()) {
                    gridState.animateScrollToItemCentered(
                        uiState.focusedIndex.coerceIn(0, uiState.items.lastIndex),
                        reduced
                    )
                }
            }
            val edge = ComponentDefaults.MediaLibrary.edgeDp.dp
            MediaPosterGrid(
                items = uiState.items,
                focusedIndex = if (inContent) uiState.focusedIndex else -1,
                gridState = gridState,
                contentPadding = PaddingValues(
                    start = edge,
                    end = edge,
                    top = Dimens.spacingSm,
                    bottom = bottomPadding
                ),
                onColumnsChanged = viewModel::setColumnsCount,
                onItemClick = { index ->
                    viewModel.setFocusedIndex(index)
                    uiState.items.getOrNull(index)?.let { viewModel.play(it, onPlay, onItemSelect) }
                },
                onItemLongClick = { index ->
                    viewModel.setFocusedIndex(index)
                    viewModel.openMenu()
                },
                onPosterLoaded = viewModel::onPosterLoaded
            )
        }
    }
}
