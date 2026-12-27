package com.nendo.argosy.ui.screens.media.components

import android.graphics.Bitmap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.screens.media.MediaGridLook
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaShelfUi
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private val Tokens = ComponentDefaults.MediaLibrary

data class MediaShelfLayout(val compact: Boolean, val look: MediaGridLook)

data class MediaShelfActions(
    val onCardClick: (shelf: Int, index: Int) -> Unit,
    val onCardLongClick: (shelf: Int, index: Int) -> Unit,
    val onPosterLoaded: (itemId: String, bitmap: Bitmap) -> Unit
)

/**
 * The rows of the landing page. [focusedShelf] is negative while focus is in the header.
 */
@Composable
fun MediaUpNextShelves(
    shelves: List<MediaShelfUi>,
    focusedShelf: Int,
    actions: MediaShelfActions,
    contentPadding: PaddingValues,
    layout: MediaShelfLayout,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val topKey = shelves.firstOrNull()?.key
    LaunchedEffect(topKey) {
        if (focusedShelf <= 0) listState.scrollToItem(0)
    }
    FocusedScroll(listState = listState, focusedIndex = focusedShelf)
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Tokens.shelfGapDp.dp)
    ) {
        itemsIndexed(shelves, key = { _, shelf -> shelf.key }) { index, shelf ->
            Column {
                MediaShelfHeading(shelf)
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                MediaShelfRow(
                    shelf = shelf,
                    shelfIndex = index,
                    isFocused = index == focusedShelf,
                    actions = actions,
                    layout = layout
                )
            }
        }
    }
}

@Composable
private fun MediaShelfHeading(shelf: MediaShelfUi) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .height(Tokens.shelfHeaderHeightDp.dp)
            .padding(horizontal = Tokens.edgeDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = shelf.kind.labelRes?.let { stringResource(it) } ?: shelf.genre.orEmpty(),
            style = type.body.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1
        )
        if (shelf.kind.showsCount) {
            Text(text = shelf.items.size.toString(), style = type.fact, color = theme.textFaint, maxLines = 1)
        }
    }
}

@Composable
private fun MediaShelfRow(
    shelf: MediaShelfUi,
    shelfIndex: Int,
    isFocused: Boolean,
    actions: MediaShelfActions,
    layout: MediaShelfLayout
) {
    val cardWidth = when {
        shelf.kind.isWide && layout.compact -> Tokens.shelfCardWidthCompactDp.dp
        shelf.kind.isWide -> Tokens.shelfCardWidthDp.dp
        layout.compact ->Tokens.shelfPosterWidthCompactDp.dp
        else -> Tokens.shelfPosterWidthDp.dp
    }
    val size = shelf.items.size
    val loops = fillsPastTheScreen(size, cardWidth)
    val listState = rememberLazyListState()
    val focusedPosition = rememberLoopingFocus(listState, shelf.focusedIndex, size, loops)
    LazyRow(
        state = listState,
        modifier = Modifier.scrollEdgeFade(listState, orientation = Orientation.Horizontal),
        contentPadding = PaddingValues(horizontal = Tokens.edgeDp.dp, vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Tokens.shelfGapDp.dp)
    ) {
        items(count = if (loops) Int.MAX_VALUE else size, key = { it }) { position ->
            val index = position % size
            MediaShelfTile(
                shelf = shelf,
                index = index,
                width = cardWidth,
                isFocused = isFocused && position == focusedPosition,
                look = layout.look,
                onClick = { actions.onCardClick(shelfIndex, index) },
                onLongClick = { actions.onCardLongClick(shelfIndex, index) },
                onPosterLoaded = actions.onPosterLoaded
            )
        }
    }
}

@Composable
private fun MediaShelfTile(
    shelf: MediaShelfUi,
    index: Int,
    width: Dp,
    isFocused: Boolean,
    look: MediaGridLook,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPosterLoaded: (itemId: String, bitmap: Bitmap) -> Unit
) {
    val item = shelf.items[index]
    if (shelf.kind.isWide) {
        MediaShelfCard(
            item = item,
            size = DpSize(width, width * Tokens.shelfCardHeightDp / Tokens.shelfCardWidthDp),
            isFocused = isFocused,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        MediaPosterCard(
            item = item,
            isFocused = isFocused,
            look = look,
            onClick = onClick,
            onLongClick = onLongClick,
            onPosterLoaded = onPosterLoaded,
            modifier = Modifier.width(width)
        )
    }
}

@Composable
private fun fillsPastTheScreen(count: Int, cardWidth: Dp): Boolean =
    (cardWidth + Tokens.shelfGapDp.dp) * (count - 1) > LocalConfiguration.current.screenWidthDp.dp

@Composable
private fun rememberLoopingFocus(listState: LazyListState, focusedIndex: Int, size: Int, loops: Boolean): Int {
    val reduced = reducedMotion()
    var position by rememberSaveable(size, loops) { mutableIntStateOf(focusedIndex) }
    LaunchedEffect(focusedIndex, size, loops) {
        val target = if (loops) nearestRepeat(position, focusedIndex, size) else focusedIndex
        if (target < 0) {
            position = target + size
            listState.scrollToItem(listState.firstVisibleItemIndex + size, listState.firstVisibleItemScrollOffset)
        } else {
            position = target
        }
        listState.animateScrollToItemCentered(position, reduced, snapFarJumps = true)
    }
    return position
}

internal fun nearestRepeat(position: Int, index: Int, size: Int): Int {
    val ahead = (index - position).mod(size)
    return if (ahead <= size - ahead) position + ahead else position + ahead - size
}

@Composable
private fun MediaShelfCard(
    item: MediaItemUi,
    size: DpSize,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val episode = item.episodeLabel(LocalContext.current)
    Column(
        modifier = Modifier
            .width(size.width)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .boxArtFrame(isFocused = isFocused, background = SolidColor(theme.surfaceRaised))
        ) {
            AsyncImage(
                model = item.thumbUrl.ifBlank { item.backdropUrl },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            MediaTileBadges(
                item = item,
                modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.spacingXs)
            )
            if (item.progressFraction > 0f) {
                MediaProgressBar(
                    fraction = item.progressFraction,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        Text(
            text = item.seriesName?.takeIf { episode != null } ?: item.title,
            style = type.body.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingSm)
        )
        Text(
            text = if (episode != null) {
                listOf(episode, item.title).joinToString(MEDIA_FACT_SEPARATOR)
            } else {
                mediaItemFacts(item)
            },
            style = type.fact,
            color = if (isFocused) theme.textSecondary else theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
