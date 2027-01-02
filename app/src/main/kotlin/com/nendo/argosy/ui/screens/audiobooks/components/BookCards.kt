package com.nendo.argosy.ui.screens.audiobooks.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.components.musicplayer.book.bookTimeLeft
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.audiobooks.BookGroupUi
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val MOST_BEHIND = 2

fun bookCoverRatio(square: Boolean): Float = if (square) 1f else ComponentDefaults.Audiobooks.tallCoverRatio

/**
 * A book's cover filling its box, or its title where it has none.
 */
@Composable
fun BookCoverImage(title: String, coverUrl: String?, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(modifier = modifier.background(theme.surfaceRaised), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(Dimens.spacingSm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
            Text(
                text = title,
                style = LocalArgosyType.current.caption,
                color = theme.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * One book, series or author in the grid, as wide as its column.
 */
@Composable
fun BookTileCard(
    tile: BookTile,
    isFocused: Boolean,
    square: Boolean,
    showsName: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val nameAlpha = if (showsName) 1f else 0f
    Column(modifier = modifier.fillMaxWidth().clickableNoFocus(onClick = onClick, onLongClick = onLongClick)) {
        when (tile) {
            is BookTile.Book -> BookCoverTile(tile.book, isFocused, square)
            is BookTile.Group -> GroupCoverTile(tile.group, isFocused, square)
        }
        Text(
            text = when (tile) {
                is BookTile.Book -> tile.book.title
                is BookTile.Group -> tile.group.name
            },
            style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.SemiBold),
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingSm).alpha(nameAlpha)
        )
        Text(
            modifier = Modifier.alpha(nameAlpha),
            text = when (tile) {
                is BookTile.Book -> tile.book.author.orEmpty()
                is BookTile.Group -> groupedPluralResource(R.plurals.books_count, tile.group.books.size, tile.group.books.size)
            },
            style = LocalArgosyType.current.fact,
            color = theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BookCoverTile(book: BookUi, isFocused: Boolean, square: Boolean) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(bookCoverRatio(square))
            .boxArtFrame(isFocused = isFocused, background = SolidColor(theme.surfaceRaised))
    ) {
        BookCoverImage(book.title, book.coverUrl, Modifier.fillMaxSize())
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.spacingXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            if (book.isOnDevice) CoverMark(Icons.Default.DownloadForOffline, R.string.books_cover_downloaded)
            if (book.isFinished) CoverMark(Icons.Default.CheckCircle, R.string.books_cover_finished)
        }
        if (book.isStarted) {
            ArgosyProgressBar(
                progress = book.progressFraction,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(Dimens.spacingSm)
                    .fillMaxWidth()
                    .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
            )
        }
    }
}

@Composable
private fun CoverMark(icon: ImageVector, @StringRes nameRes: Int) = Icon(
    imageVector = icon,
    contentDescription = stringResource(nameRes),
    tint = LocalArgosyTheme.current.accent,
    modifier = Modifier.size(Dimens.iconSm)
)

@Composable
private fun GroupCoverTile(group: BookGroupUi, isFocused: Boolean, square: Boolean) {
    val tokens = ComponentDefaults.Audiobooks
    val front = group.books.firstOrNull() ?: return
    val behind = group.books.drop(1).take(MOST_BEHIND)
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val lift by animateFloatAsState(
        targetValue = if (isFocused) ComponentDefaults.Focus.scaleFocused else 1f,
        animationSpec = tween(Motion.durationContent, easing = Motion.argosyEase),
        label = "book-stack-lift"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .scale(lift)
            .padding(top = (tokens.stackStepDp * MOST_BEHIND).dp, end = (tokens.stackStepDp * MOST_BEHIND).dp)
    ) {
        behind.withIndex().reversed().forEach { (index, book) ->
            val step = index + 1
            BookCoverImage(
                title = "",
                coverUrl = book.coverUrl,
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = (tokens.stackStepDp * step).dp, y = -(tokens.stackStepDp * step).dp)
                    .scale(scaleX = 1f, scaleY = if (step == 1) tokens.stackScale else tokens.stackScale * tokens.stackScale)
                    .clip(shape)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bookCoverRatio(square))
                .boxArtFrame(
                    isFocused = isFocused,
                    scaleOverride = 1f,
                    alphaOverride = 1f,
                    background = SolidColor(LocalArgosyTheme.current.surfaceRaised)
                )
        ) {
            BookCoverImage(front.title, front.coverUrl, Modifier.fillMaxSize())
        }
    }
}

/**
 * A book being listened to, with the time left in it.
 */
@Composable
fun BookListeningCard(
    book: BookUi,
    isFocused: Boolean,
    square: Boolean,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val coverHeight = ComponentDefaults.Audiobooks.listeningCoverHeightDp.dp
    Row(
        modifier = Modifier
            .width(width)
            .clip(shape)
            .background(theme.surfaceRaised)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.ListRow, onArt = true, shape = shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        BookCoverImage(
            title = book.title,
            coverUrl = book.coverUrl,
            modifier = Modifier
                .size(width = coverHeight * bookCoverRatio(square), height = coverHeight)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            book.author?.let { author ->
                Text(
                    text = author,
                    style = type.caption,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = bookTimeLeft(book.secondsLeft),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(vertical = Dimens.spacingXs)
            )
            ArgosyProgressBar(
                progress = book.progressFraction,
                modifier = Modifier.fillMaxWidth().height(ComponentDefaults.GameDetail.progressHeightDp.dp)
            )
        }
    }
}
