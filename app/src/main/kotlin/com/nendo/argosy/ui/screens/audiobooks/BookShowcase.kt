package com.nendo.argosy.ui.screens.audiobooks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.common.BlurredBackdrop
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.musicplayer.book.bookTimeLeft
import com.nendo.argosy.ui.components.musicplayer.book.chapterTitle
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.audiobooks.components.BookCoverImage
import com.nendo.argosy.ui.screens.audiobooks.components.bookCoverRatio
import com.nendo.argosy.ui.screens.audiobooks.components.bookDescription
import com.nendo.argosy.ui.screens.audiobooks.components.bookLength
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal const val SHOWCASE_STEP_SECONDS = 5.0
private const val MOST_TITLES = 6
private const val MS_PER_SECOND = 1000.0
private val Tokens = ComponentDefaults.Audiobooks

/**
 * What the presentation screen tells about the Audiobooks pages: the book, series or author in
 * focus. [chapter] is the one the book is on, where the page knows it.
 */
data class BookShowcaseState(val tile: BookTile, val square: Boolean, val chapter: BookChapter? = null) {
    val coverUrl: String?
        get() = when (tile) {
            is BookTile.Book -> tile.book.coverUrl
            is BookTile.Group -> tile.group.books.firstOrNull()?.coverUrl
        }
}

fun BooksUiState.showcaseSlot(): PresentationSlot.BookShowcase? =
    focusedTile?.let { PresentationSlot.BookShowcase(BookShowcaseState(it, hasSquareCovers)) }

/**
 * The book in the player, [positionMs] into its chapter.
 */
fun playingBookShowcase(book: BookPlaybackState, positionMs: Long, square: Boolean): BookShowcaseState {
    val seconds = (book.chapter?.startSeconds ?: 0.0) + positionMs / MS_PER_SECOND
    val shown = BookUi(
        key = BookKey(book.serverId, book.itemId),
        title = book.title,
        sortTitle = book.title,
        author = book.author,
        authorSort = null,
        narrator = null,
        seriesName = null,
        seriesSequence = null,
        description = null,
        genres = emptyList(),
        year = null,
        durationSeconds = book.durationSeconds,
        addedAtMillis = 0L,
        coverUrl = book.coverUrl,
        positionSeconds = (seconds / SHOWCASE_STEP_SECONDS).toInt() * SHOWCASE_STEP_SECONDS
    )
    return BookShowcaseState(BookTile.Book(shown), square, book.chapter)
}

@Composable
fun BookShowcase(state: BookShowcaseState, bottomInset: Dp) {
    Box(modifier = Modifier.fillMaxSize()) {
        state.coverUrl?.let { BlurredBackdrop(model = it) }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = Dimens.spacingXl,
                    end = Dimens.spacingXl,
                    top = Dimens.headerHeight,
                    bottom = bottomInset + Dimens.spacingLg
                )
        ) {
            if (maxWidth / maxHeight >= ComponentDefaults.HomeColumns.wideAspectMin) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl)
                ) {
                    ShowcaseCover(state, Modifier.fillMaxHeight(Tokens.showcaseCoverHeightRatio))
                    Column(modifier = Modifier.weight(1f)) {
                        ShowcaseNames(state.tile)
                        ShowcaseStory(state)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                        ShowcaseCover(state, Modifier.width(this@BoxWithConstraints.maxWidth * Tokens.showcaseCoverWidthRatio))
                        Column(modifier = Modifier.weight(1f)) { ShowcaseNames(state.tile) }
                    }
                    ShowcaseStory(state)
                }
            }
        }
    }
}

@Composable
private fun ShowcaseCover(state: BookShowcaseState, modifier: Modifier) {
    BookCoverImage(
        title = when (val tile = state.tile) {
            is BookTile.Book -> tile.book.title
            is BookTile.Group -> tile.group.name
        },
        coverUrl = state.coverUrl,
        modifier = modifier
            .aspectRatio(bookCoverRatio(state.square))
            .clip(RoundedCornerShape(Dimens.radiusControl))
    )
}

@Composable
private fun ShowcaseNames(tile: BookTile) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val book = (tile as? BookTile.Book)?.book
    val kicker = book?.let { bookSeries(it) ?: it.year?.toString() }
    if (kicker != null) {
        Text(text = kicker, style = type.body, color = theme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Text(
        text = if (tile is BookTile.Group) tile.group.name else book?.title.orEmpty(),
        style = type.hero,
        color = theme.textPrimary,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis
    )
    book?.author?.let {
        Text(text = it, style = type.sectionTitle, color = theme.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    book?.narrator?.let {
        Text(
            text = stringResource(R.string.book_page_narrator, it),
            style = type.row.copy(fontWeight = FontWeight.Normal),
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (tile is BookTile.Group) {
        val count = groupedPluralResource(R.plurals.books_count, tile.group.books.size, tile.group.books.size)
        Text(
            text = listOf(count, bookLength(tile.group.durationSeconds)).joinToString(stringResource(R.string.gamesview_fact_separator)),
            style = type.row.copy(fontWeight = FontWeight.Normal),
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}

/**
 * A book's series and its number in it, or null for a book in none.
 */
@Composable
fun bookSeries(book: BookUi): String? = book.seriesName?.let { name ->
    book.seriesSequence?.let { stringResource(R.string.book_page_series_number, name, it) } ?: name
}

@Composable
private fun ColumnScope.ShowcaseStory(state: BookShowcaseState) {
    when (val tile = state.tile) {
        is BookTile.Book -> BookStory(tile.book, state.chapter)
        is BookTile.Group -> GroupTitles(tile.group)
    }
}

@Composable
private fun ColumnScope.BookStory(book: BookUi, chapter: BookChapter?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    if (book.isStarted) {
        ArgosyProgressBar(
            progress = book.progressFraction,
            modifier = Modifier
                .padding(top = Dimens.spacingLg)
                .fillMaxWidth()
                .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        if (chapter != null) {
            Text(
                text = chapterTitle(chapter),
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = when {
                book.isFinished -> stringResource(R.string.books_state_finished)
                book.isStarted -> bookTimeLeft(book.secondsLeft)
                else -> bookLength(book.durationSeconds)
            },
            style = type.row.copy(fontWeight = FontWeight.Normal),
            color = theme.textSecondary,
            maxLines = 1
        )
    }
    val description = bookDescription(book.description)
    if (description.isNotEmpty()) {
        Text(
            text = description,
            style = type.row.copy(fontWeight = FontWeight.Normal),
            color = theme.textPrimary,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingMd).weight(1f, fill = false)
        )
    }
}

@Composable
private fun GroupTitles(group: BookGroupUi) {
    val theme = LocalArgosyTheme.current
    Column(modifier = Modifier.padding(top = Dimens.spacingLg), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        group.books.take(MOST_TITLES).forEach { book ->
            Text(
                text = book.title,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Normal),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
