package com.nendo.argosy.ui.screens.audiobooks.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.gamesview.GamesViewDensity
import com.nendo.argosy.ui.gamesview.coverWidthDp
import com.nendo.argosy.ui.gamesview.gamesViewColumns
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val LISTENING_KEY = "listening"
private const val LISTENING_HEADING_KEY = "listening-heading"
private const val LIBRARY_HEADING_KEY = "library-heading"
private const val ITEMS_ABOVE_TILES = 3

class BookGridActions(
    val onColumnsChanged: (Int) -> Unit,
    val onTileClick: (Int) -> Unit,
    val onTileLongClick: (Int) -> Unit,
    val onListeningClick: (Int) -> Unit = {},
    val onListeningLongClick: (Int) -> Unit = {}
)

/**
 * What the grid shows, with the Continue Listening row over the tiles when [listening] has books.
 * A focus index is null while that part doesn't hold focus. The view scrolls to [anchorTile] when
 * it isn't on the row. [namesFocused] is false where the page names the focused tile itself.
 */
data class BookGridUi(
    val tiles: List<BookTile>,
    val focusedTile: Int?,
    val anchorTile: Int,
    val listening: List<BookUi> = emptyList(),
    val focusedListening: Int? = null,
    val listeningIndex: Int = 0,
    val density: GamesViewDensity = GamesViewDensity.LARGE,
    val square: Boolean = true,
    val namesFocused: Boolean = true
)

@Composable
fun BookGrid(ui: BookGridUi, actions: BookGridActions, modifier: Modifier = Modifier) {
    val frame = ComponentDefaults.GamesView
    val padding = frame.contentPaddingDp.dp
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    val above = if (ui.listening.isEmpty()) 0 else ITEMS_ABOVE_TILES
    val onListening = ui.focusedListening != null
    LaunchedEffect(ui.anchorTile, onListening, above, ui.tiles.size) {
        when {
            onListening || ui.anchorTile == 0 && ui.focusedTile == null -> gridState.animateScrollToItemCentered(0, reduced)
            ui.tiles.isNotEmpty() -> gridState.animateScrollToItemCentered(above + ui.anchorTile, reduced, snapFarJumps = true)
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = gamesViewColumns(
            contentWidthDp = (maxWidth - padding * 2).value,
            coverWidthDp = ui.density.coverWidthDp(),
            gapDp = frame.gridGapDp,
            minColumns = frame.minColumns
        )
        LaunchedEffect(columns) { actions.onColumnsChanged(columns) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().scrollEdgeFade(gridState),
            contentPadding = PaddingValues(
                start = padding,
                end = padding,
                top = if (ui.listening.isEmpty()) padding + Dimens.spacingSm else padding,
                bottom = withNavBarClearance(frame.contentBottomDp.dp)
            ),
            horizontalArrangement = Arrangement.spacedBy(frame.gridGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(frame.gridGapDp.dp)
        ) {
            if (ui.listening.isNotEmpty()) {
                item(key = LISTENING_HEADING_KEY, span = { GridItemSpan(maxLineSpan) }) {
                    BooksHeading(stringResource(R.string.books_listening_heading), ui.listening.size)
                }
                item(key = LISTENING_KEY, span = { GridItemSpan(maxLineSpan) }) { ListeningRow(ui, actions) }
                item(key = LIBRARY_HEADING_KEY, span = { GridItemSpan(maxLineSpan) }) {
                    BooksHeading(stringResource(R.string.books_library_heading), ui.tiles.size)
                }
            }
            itemsIndexed(ui.tiles, key = { _, tile -> tile.key }) { index, tile ->
                val isFocused = index == ui.focusedTile
                BookTileCard(
                    tile = tile,
                    isFocused = isFocused,
                    square = ui.square,
                    showsName = ui.namesFocused || !isFocused,
                    onClick = { actions.onTileClick(index) },
                    onLongClick = { actions.onTileLongClick(index) },
                    modifier = Modifier.zIndex(if (isFocused) 1f else 0f)
                )
            }
        }
    }
}

@Composable
private fun BooksHeading(title: String, count: Int) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.height(ComponentDefaults.MediaLibrary.shelfHeaderHeightDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = title,
            style = type.body.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1
        )
        Text(text = count.toString(), style = type.fact, color = theme.textFaint, maxLines = 1)
    }
}

@Composable
private fun ListeningRow(ui: BookGridUi, actions: BookGridActions) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(ui.listeningIndex, ui.listening.size) {
        listState.animateScrollToItemCentered(ui.listeningIndex, reduced)
    }
    Column(modifier = Modifier.padding(bottom = Dimens.spacingSm)) {
        LazyRow(
            state = listState,
            modifier = Modifier.scrollEdgeFade(listState, orientation = Orientation.Horizontal),
            horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.GamesView.gridGapDp.dp)
        ) {
            itemsIndexed(ui.listening, key = { _, book -> "${book.key.serverId}/${book.key.itemId}" }) { index, book ->
                BookListeningCard(
                    book = book,
                    isFocused = index == ui.focusedListening,
                    square = ui.square,
                    width = ComponentDefaults.Audiobooks.listeningCardWidthDp.dp,
                    onClick = { actions.onListeningClick(index) },
                    onLongClick = { actions.onListeningLongClick(index) }
                )
            }
        }
    }
}
