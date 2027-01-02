package com.nendo.argosy.ui.screens.audiobooks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.nendo.argosy.ui.common.BlurredBackdrop
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.gamesview.GamesViewJumpList
import com.nendo.argosy.ui.gamesview.gamesViewJumpListWidth
import com.nendo.argosy.ui.gamesview.gamesViewSetTitleRoom
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.LocalRetroBarOver
import com.nendo.argosy.ui.retro.rememberRetroPageInput
import com.nendo.argosy.ui.screens.audiobooks.components.BookFilterDrawer
import com.nendo.argosy.ui.screens.audiobooks.components.BookGrid
import com.nendo.argosy.ui.screens.audiobooks.components.BookGridActions
import com.nendo.argosy.ui.screens.audiobooks.components.BookGridUi
import com.nendo.argosy.ui.screens.audiobooks.components.BooksHeader
import com.nendo.argosy.ui.screens.audiobooks.components.BooksSearchHeader
import com.nendo.argosy.ui.screens.audiobooks.components.BooksSwitcher
import com.nendo.argosy.ui.screens.audiobooks.retro.RetroBooksPage
import com.nendo.argosy.ui.screens.media.components.MediaLibrarySkeleton
import com.nendo.argosy.ui.screens.media.components.MediaMessageState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val BOOKS_SLOT_OWNER = "audiobooks"

/**
 * The audiobooks of every server signed in to: Continue Listening over the whole library, or the
 * books by series or author behind the name at the top, and a search over all of them.
 */
@Composable
fun BooksScreen(
    onBack: () -> Unit,
    onOpenBook: (BookKey) -> Unit,
    viewModel: BooksViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val inputDispatcher = LocalInputDispatcher.current
    val pageInput = remember(viewModel, onBack, onOpenBook) { BooksInputHandler(viewModel, onBack, onOpenBook) }
    val inputHandler = rememberRetroPageInput(pageInput, Screen.Audiobooks.route) {
        viewModel.uiState.value.search == null && !viewModel.filter.state.value.isOpen
    }
    val isClassic = PixelLook.isOn
    LaunchedEffect(isClassic) { viewModel.setBookcase(isClassic) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.Audiobooks.route)
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.Audiobooks.route)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (presentationTakesSlotsState()) {
        val owner = remember(viewModel) { SlotOwner.of(BOOKS_SLOT_OWNER, viewModel) }
        uiState.showcaseSlot()?.let { PresentOnCompanionLive(owner = owner, slot = it) }
    }

    if (isClassic && uiState.search == null) {
        CompositionLocalProvider(LocalRetroBarOver provides inputHandler.barOver()) {
            RetroBooksPage(uiState, viewModel, pageInput)
        }
    } else {
        ModernBooksPage(uiState, viewModel, pageInput)
    }

    BooksSwitcher(uiState, onChoose = viewModel::chooseView, onDismiss = viewModel::closeSwitcher)
    BookFilterDrawer(viewModel.filter)
}

@Composable
private fun ModernBooksPage(uiState: BooksUiState, viewModel: BooksViewModel, inputHandler: BooksInputHandler) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        uiState.focusedTile?.coverUrl?.let { BlurredBackdrop(model = it) }
        Box(modifier = Modifier.fillMaxSize().padding(top = ComponentDefaults.GamesView.contentTopDp.dp)) {
            val search = uiState.search
            if (search != null) {
                BookSearchResults(search, uiState, viewModel, inputHandler)
            } else {
                BooksContent(uiState, gamesViewSetTitleRoom(pageWidth) == null, viewModel, inputHandler)
            }
        }
        uiState.search?.let { BooksSearchHeader(it, viewModel) }
            ?: BooksHeader(uiState, pageWidth, onPress = viewModel::pressHeaderButton)
        BooksHints(uiState, viewModel)
    }
}

private val BookTile.coverUrl: String?
    get() = when (this) {
        is BookTile.Book -> book.coverUrl
        is BookTile.Group -> group.books.firstOrNull()?.coverUrl
    }

@Composable
private fun BooksHints(uiState: BooksUiState, viewModel: BooksViewModel) {
    val filter by viewModel.filter.state.collectAsState()
    if (filter.isOpen || !uiState.isSignedIn) return
    val open = when (uiState.focusedTile.takeIf { uiState.holdsTileFocus }) {
        null -> null
        is BookTile.Book -> InputButton.Y to stringResource(R.string.books_hint_details)
        is BookTile.Group -> InputButton.Y to stringResource(R.string.books_hint_open)
    }
    val filterHint = if (uiState.search == null) InputButton.X to stringResource(R.string.books_hint_filter) else null
    val hints = listOfNotNull(filterHint, open)
    if (hints.isNotEmpty()) FooterHints(hints = hints, onHintClick = LocalHintTapDispatch.current)
}

@Composable
private fun BooksContent(
    uiState: BooksUiState,
    namesFocused: Boolean,
    viewModel: BooksViewModel,
    input: BooksInputHandler
) {
    when {
        !uiState.isSignedIn -> MediaMessageState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.books_signed_out_title),
            message = stringResource(R.string.books_signed_out_message)
        )
        !uiState.isLoaded || uiState.hasNothing && uiState.isSyncing -> MediaLibrarySkeleton()
        uiState.hasNothing && uiState.hasSyncFailed -> MediaMessageState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.books_failed_title),
            message = stringResource(R.string.books_failed_message)
        )
        uiState.listing.isFilteredOut && uiState.hasNothing -> MediaMessageState(
            icon = Icons.Outlined.FilterAltOff,
            title = stringResource(R.string.books_filtered_out),
            message = null
        )
        uiState.hasNothing -> MediaMessageState(
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            title = stringResource(R.string.books_empty_title),
            message = stringResource(R.string.books_empty_message).takeIf { uiState.isLandingPage }
        )
        else -> BooksLibrary(uiState, namesFocused, viewModel, input)
    }
}

@Composable
private fun BooksLibrary(
    uiState: BooksUiState,
    namesFocused: Boolean,
    viewModel: BooksViewModel,
    input: BooksInputHandler
) {
    val frame = ComponentDefaults.GamesView
    val labels = remember(uiState.listing.sections) { uiState.listing.sections.map { it.label } }
    val jumpWidth = gamesViewJumpListWidth(labels)
    val start = if (uiState.showsJumpList) frame.jumpListInsetStartDp.dp + jumpWidth + Dimens.spacingSm else frame.edgeInsetDp.dp
    BookGrid(
        ui = BookGridUi(
            tiles = uiState.tiles,
            focusedTile = uiState.tileIndex.takeIf { uiState.zone == BooksZone.LIBRARY },
            anchorTile = uiState.tileIndex,
            listening = uiState.listening,
            focusedListening = uiState.listeningIndex.takeIf { uiState.zone == BooksZone.LISTENING },
            listeningIndex = uiState.listeningIndex,
            density = uiState.density,
            square = uiState.hasSquareCovers,
            namesFocused = namesFocused
        ),
        actions = remember(viewModel, input) {
            BookGridActions(
                onColumnsChanged = viewModel::setColumns,
                onTileClick = { index ->
                    viewModel.focusTile(index)
                    input.open(plays = true)
                },
                onTileLongClick = { index ->
                    viewModel.focusTile(index)
                    input.open(plays = false)
                },
                onListeningClick = { index ->
                    viewModel.focusListening(index)
                    input.open(plays = true)
                },
                onListeningLongClick = { index ->
                    viewModel.focusListening(index)
                    input.open(plays = false)
                }
            )
        },
        modifier = Modifier.padding(start = start, end = frame.edgeInsetDp.dp)
    )
    if (uiState.showsJumpList) {
        GamesViewJumpList(
            labels = labels,
            currentLabel = labels[uiState.sectionIndex],
            focusedIndex = uiState.sectionIndex.takeIf { uiState.zone == BooksZone.JUMP_LIST },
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
private fun BookSearchResults(
    search: BookSearchUi,
    uiState: BooksUiState,
    viewModel: BooksViewModel,
    input: BooksInputHandler
) {
    when {
        search.draft.isBlank() -> Unit
        search.results.isEmpty() -> MediaMessageState(
            icon = Icons.Outlined.SearchOff,
            title = stringResource(R.string.books_search_none),
            message = null
        )
        else -> BookGrid(
            ui = BookGridUi(
                tiles = remember(search.results) { search.results.map(BookTile::Book) },
                focusedTile = search.focusedIndex.takeIf { !search.onField },
                anchorTile = search.focusedIndex,
                density = uiState.density,
                square = uiState.hasSquareCovers
            ),
            actions = remember(viewModel, input) {
                BookGridActions(
                    onColumnsChanged = viewModel::setColumns,
                    onTileClick = { index ->
                        viewModel.focusResult(index)
                        input.open(plays = true)
                    },
                    onTileLongClick = { index ->
                        viewModel.focusResult(index)
                        input.open(plays = false)
                    }
                )
            },
            modifier = Modifier.padding(horizontal = ComponentDefaults.GamesView.edgeInsetDp.dp)
        )
    }
}
