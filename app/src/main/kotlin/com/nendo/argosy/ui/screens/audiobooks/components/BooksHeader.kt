package com.nendo.argosy.ui.screens.audiobooks.components

import android.text.Html
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.components.musicplayer.book.bookTimeLeft
import com.nendo.argosy.ui.gamesview.GamesViewHeaderUi
import com.nendo.argosy.ui.gamesview.GamesViewSetTitle
import com.nendo.argosy.ui.gamesview.GamesViewTopTitle
import com.nendo.argosy.ui.gamesview.gamesViewSetTitleRoom
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.audiobooks.BookSearchUi
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.BooksHeaderButton
import com.nendo.argosy.ui.screens.audiobooks.BooksUiState
import com.nendo.argosy.ui.screens.audiobooks.BooksView
import com.nendo.argosy.ui.screens.audiobooks.BooksViewModel
import com.nendo.argosy.ui.screens.audiobooks.BooksZone
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val SECONDS_PER_MINUTE = 60
private val Frame = ComponentDefaults.GamesView

@Composable
private fun HeaderRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Frame.headerInsetStartDp.dp,
                end = Frame.headerInsetStartDp.dp,
                top = Frame.headerInsetTopDp.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        content = content
    )
}

/**
 * The Audiobooks page's header on a page [pageWidth] wide: the view it is on, the focused book, and
 * the Filter and Search buttons.
 */
@Composable
fun BooksHeader(state: BooksUiState, pageWidth: Dp, onPress: (BooksHeaderButton) -> Unit) {
    val tile = state.focusedTile
    val setTitleRoom = gamesViewSetTitleRoom(pageWidth).takeIf { tile != null }
    if (setTitleRoom != null && tile != null) {
        GamesViewTopTitle(
            title = when (tile) {
                is BookTile.Book -> tile.book.title
                is BookTile.Group -> tile.group.name
            },
            facts = tileFacts(tile),
            modifier = Modifier
                .padding(
                    start = pageWidth * Frame.topTitleInsetStartRatio,
                    end = pageWidth * Frame.topTitleInsetEndRatio,
                    top = Frame.headerInsetTopDp.dp
                )
                .fillMaxWidth()
        )
    }
    val focused = state.headerButton.takeIf { state.zone == BooksZone.HEADER }
    val filterCount = state.listing.choice.filters.activeCount
    HeaderRow {
        GamesViewSetTitle(
            header = GamesViewHeaderUi(
                title = state.choice.groupName ?: stringResource(state.choice.view.labelRes),
                facts = pageFacts(state),
                hasSwitcher = true
            ),
            focused = focused == BooksHeaderButton.SWITCHER,
            maxWidth = setTitleRoom ?: Dp.Unspecified,
            onSwitcherClick = { onPress(BooksHeaderButton.SWITCHER) },
            modifier = Modifier.weight(1f)
        )
        IconActionButton(
            icon = Icons.Default.FilterList,
            contentDescription = if (filterCount > 0) {
                stringResource(R.string.books_header_filter_active, filterCount)
            } else {
                stringResource(R.string.books_header_filter)
            },
            onClick = { onPress(BooksHeaderButton.FILTER) },
            focused = focused == BooksHeaderButton.FILTER,
            onArt = true,
            tint = LocalArgosyTheme.current.accent.takeIf { filterCount > 0 }
        )
        IconActionButton(
            icon = Icons.Default.Search,
            contentDescription = stringResource(R.string.books_header_search),
            onClick = { onPress(BooksHeaderButton.SEARCH) },
            focused = focused == BooksHeaderButton.SEARCH,
            onArt = true
        )
    }
}

@Composable
private fun pageFacts(state: BooksUiState): String {
    if (!state.isLoaded) return ""
    val context = LocalContext.current
    val separator = stringResource(R.string.gamesview_fact_separator)
    val grouped = state.tiles.firstOrNull() is BookTile.Group
    val count = if (grouped) null else groupedPluralResource(R.plurals.books_count, state.tiles.size, state.tiles.size)
    val filters = state.listing.choice.filters
    return remember(count, filters, separator, context) {
        (listOfNotNull(count) + bookFilterValues(context, filters)).joinToString(separator)
    }
}

@Composable
private fun tileFacts(tile: BookTile): String {
    val facts = when (tile) {
        is BookTile.Book -> listOfNotNull(tile.book.author, bookState(tile.book), tile.book.serverName)
        is BookTile.Group -> listOf(
            groupedPluralResource(R.plurals.books_count, tile.group.books.size, tile.group.books.size),
            bookLength(tile.group.durationSeconds)
        )
    }
    return facts.joinToString(stringResource(R.string.gamesview_fact_separator))
}

/**
 * How far along [book] is: its length, the time left in it, or that it is finished.
 */
@Composable
fun bookState(book: BookUi): String = when {
    book.isFinished -> stringResource(R.string.books_state_finished)
    book.isStarted -> bookTimeLeft(book.secondsLeft)
    else -> bookLength(book.durationSeconds)
}

@Composable
fun bookLength(seconds: Double): String {
    val minutes = (seconds / SECONDS_PER_MINUTE).toInt()
    return if (minutes < SECONDS_PER_MINUTE) {
        stringResource(R.string.books_length_minutes, minutes)
    } else {
        stringResource(R.string.books_length_hours, minutes / SECONDS_PER_MINUTE, minutes % SECONDS_PER_MINUTE)
    }
}

/**
 * A book's [description] without the markup servers keep in it.
 */
@Composable
fun bookDescription(description: String?): String = remember(description) {
    description?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_COMPACT).toString().trim() }.orEmpty()
}

/**
 * The list of views the header's name opens.
 */
@Composable
fun BooksSwitcher(state: BooksUiState, onChoose: (BooksView) -> Unit, onDismiss: () -> Unit) {
    EnumPickerModal(
        title = stringResource(R.string.books_switcher_title),
        options = state.views.map { stringResource(it.labelRes) },
        selectedIndex = state.views.indexOf(state.choice.view),
        onSelect = { onChoose(state.views[it]) },
        onDismiss = onDismiss,
        visible = state.isSwitcherOpen
    )
}

@Composable
fun BooksSearchHeader(search: BookSearchUi, viewModel: BooksViewModel) {
    HeaderRow {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.books_search_back),
            onClick = { viewModel.back() }
        )
        ModalSearchField(
            query = search.draft,
            onQueryChange = viewModel::setSearchDraft,
            keyboardOpen = search.keyboardOpen,
            onOpenKeyboard = viewModel::openKeyboard,
            onCloseKeyboard = viewModel::closeKeyboard,
            focused = search.onField,
            modifier = Modifier.width(ComponentDefaults.MediaLibrary.searchFieldWidthDp.dp),
            placeholder = stringResource(R.string.books_search_placeholder),
            onSearch = viewModel::submitSearch
        )
    }
}
