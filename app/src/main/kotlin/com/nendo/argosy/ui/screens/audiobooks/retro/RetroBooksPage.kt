package com.nendo.argosy.ui.screens.audiobooks.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroJump
import com.nendo.argosy.ui.retro.RetroPage
import com.nendo.argosy.ui.retro.RetroPageBars
import com.nendo.argosy.ui.retro.rememberMenuSkin
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BooksHeaderButton
import com.nendo.argosy.ui.screens.audiobooks.BooksInputHandler
import com.nendo.argosy.ui.screens.audiobooks.BooksUiState
import com.nendo.argosy.ui.screens.audiobooks.BooksViewModel
import com.nendo.argosy.ui.screens.audiobooks.BooksZone
import com.nendo.argosy.ui.screens.music.retro.RetroMessage
import com.nendo.argosy.ui.screens.music.retro.RetroMusicLoading
import com.nendo.argosy.ui.screens.music.retro.RetroMusicMessage
import com.nendo.argosy.ui.screens.music.retro.RetroShelfLayout
import com.nendo.argosy.ui.screens.music.retro.RetroTabButton
import com.nendo.argosy.ui.screens.music.retro.RetroTabs
import com.nendo.argosy.ui.screens.music.retro.RetroTabsHeader
import kotlin.math.roundToInt

private const val MESSAGE_WIDTH = 400
private const val MESSAGE_HEIGHT = 130

/**
 * The Audiobooks page in the 16-bit look: a shelf of books under its tabs, with what the one facing
 * forward is below it.
 */
@Composable
fun RetroBooksPage(uiState: BooksUiState, viewModel: BooksViewModel, input: BooksInputHandler, modifier: Modifier = Modifier) {
    val quickNavigation by viewModel.quickNavigationEnabled.collectAsState()
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    val shoulders = if (quickNavigation) "LT" to "RT" else "L" to "R"
    RetroPage(
        bars = RetroPageBars(
            route = Screen.Audiobooks.route,
            jump = RetroJump(stringResource(uiState.choice.view.tabRes), shoulders.first, shoulders.second),
            buttons = if (overlayShown()) emptyList() else bookcaseButtons(uiState)
        ),
        skin = rememberMenuSkin(),
        onJump = viewModel::cycleView,
        onPress = press,
        modifier = modifier
    ) {
        val width = maxWidth.value.roundToInt()
        val height = maxHeight.value.roundToInt()
        val layout = remember(width, height, uiState.hasSquareCovers) {
            BookcaseLayout(RetroShelfLayout(width, height), uiState.hasSquareCovers)
        }
        val painter = rememberBookPainter()
        val focused = uiState.shelf.getOrNull(uiState.shelfIndex)
        if (focused == null) {
            EmptyShelf(uiState, layout.shelf)
        } else {
            val chapters by viewModel.shelfChapters.collectAsState(emptyList())
            RetroBookcase(uiState, painter, layout, remember(viewModel, input) { bookcaseActions(viewModel, input) })
            RetroBookDetails(focused, chapters, layout.shelf)
        }
        RetroTabsHeader(
            tabs = bookTabs(uiState),
            onTab = { viewModel.chooseView(uiState.views[it]) },
            onButton = { viewModel.pressHeaderButton(if (it == 0) BooksHeaderButton.FILTER else BooksHeaderButton.SEARCH) }
        )
    }
}

private fun bookcaseActions(viewModel: BooksViewModel, input: BooksInputHandler) = BookcaseActions(
    onStep = { delta -> viewModel.stepOnShelf(delta) },
    onPress = {
        viewModel.stepOnShelf(0)
        input.open(plays = true)
    },
    onHold = {
        viewModel.stepOnShelf(0)
        input.open(plays = false)
    }
)

@Composable
private fun bookTabs(uiState: BooksUiState): RetroTabs {
    val onHeader = uiState.zone == BooksZone.HEADER
    return RetroTabs(
        names = uiState.views.map { stringResource(it.tabRes) },
        current = uiState.views.indexOf(uiState.choice.view),
        tabsFocused = onHeader && uiState.headerButton == BooksHeaderButton.SWITCHER,
        buttons = listOf(
            RetroTabButton(PixelMark.FUNNEL, stringResource(R.string.books_header_filter)),
            RetroTabButton(PixelMark.LENS, stringResource(R.string.books_header_search))
        ),
        focusedButton = when {
            !onHeader || uiState.headerButton == BooksHeaderButton.SWITCHER -> null
            uiState.headerButton == BooksHeaderButton.FILTER -> 0
            else -> 1
        }
    )
}

@Composable
private fun EmptyShelf(uiState: BooksUiState, layout: RetroShelfLayout) {
    val width = minOf(MESSAGE_WIDTH, layout.windowWidth)
    val window = Modifier.retroWindow(
        x = (layout.width - width) / 2,
        y = (layout.height - MESSAGE_HEIGHT) / 2,
        width = width,
        height = MESSAGE_HEIGHT
    )
    val message = when {
        !uiState.isSignedIn ->
            RetroMessage(stringResource(R.string.books_signed_out_title), stringResource(R.string.books_signed_out_message))
        !uiState.isLoaded || uiState.hasNothing && uiState.isSyncing -> null
        uiState.hasNothing && uiState.hasSyncFailed ->
            RetroMessage(stringResource(R.string.books_failed_title), stringResource(R.string.books_failed_message))
        uiState.isLandingPage && uiState.tiles.isNotEmpty() -> RetroMessage(stringResource(R.string.books_listening_empty))
        uiState.listing.isFilteredOut -> RetroMessage(stringResource(R.string.books_filtered_out))
        else -> RetroMessage(stringResource(R.string.books_empty_title), stringResource(R.string.books_empty_message))
    }
    if (message == null) RetroMusicLoading(window) else RetroMusicMessage(message, window)
}

@Composable
private fun bookcaseButtons(uiState: BooksUiState): List<Pair<InputButton, String>> {
    val filter = InputButton.X to stringResource(R.string.books_hint_filter)
    val back = InputButton.B to stringResource(R.string.book_page_back)
    val tile = uiState.focusedTile.takeIf { uiState.holdsTileFocus }
    return when (tile) {
        null -> listOf(filter, back)
        is BookTile.Group -> listOf(InputButton.A to stringResource(R.string.books_hint_open), filter)
        is BookTile.Book -> {
            val play = if (tile.book.isStarted) R.string.book_page_resume else R.string.book_page_play
            listOf(InputButton.A to stringResource(play), InputButton.Y to stringResource(R.string.books_hint_details))
        }
    }
}
