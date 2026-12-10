package com.nendo.argosy.ui.screens.media.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.media.MediaBackdropSettings
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaLibraryTab
import com.nendo.argosy.ui.screens.media.MediaShelfKind
import com.nendo.argosy.ui.screens.media.MediaShelfUi
import com.nendo.argosy.ui.screens.media.episodeLabel
import com.nendo.argosy.ui.screens.media.formatRuntime
import com.nendo.argosy.ui.screens.media.runtimeLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val FACT_SEPARATOR = " · "
private val Tokens = ComponentDefaults.MediaLibrary

/**
 * The media library's header: the screen title, the Search button, and the strip of tabs under
 * them. [focusedIndex] is the header stop that holds focus, counting the tabs and then Search, or
 * a negative number while focus is in the content.
 */
@Composable
fun MediaLibraryHeader(
    tabs: List<MediaLibraryTab>,
    selectedIndex: Int,
    focusedIndex: Int,
    onStop: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Tokens.edgeDp.dp, end = Tokens.edgeDp.dp, top = Tokens.headerTopDp.dp),
        verticalArrangement = Arrangement.spacedBy(Tokens.tabsTopDp.dp)
    ) {
        Row(
            modifier = Modifier.height(Tokens.headerHeightDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.media_library_title),
                style = type.screenTitle,
                color = theme.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            ActionButton(
                label = stringResource(R.string.media_library_header_search),
                onClick = { onStop(tabs.size) },
                focused = focusedIndex == tabs.size,
                icon = Icons.Default.Search,
                onArt = true
            )
        }
        if (tabs.isNotEmpty()) {
            val listState = rememberLazyListState()
            FocusedScroll(listState = listState, focusedIndex = selectedIndex)
            LazyRow(
                state = listState,
                modifier = Modifier
                    .widthIn(max = Tokens.tabsWidthDp.dp)
                    .height(Tokens.tabHeightDp.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.key }) { index, tab ->
                    val selected = index == selectedIndex
                    val shape = RoundedCornerShape(Dimens.radiusControl)
                    Box(
                        modifier = Modifier
                            .height(Tokens.tabHeightDp.dp)
                            .clip(shape)
                            .then(if (selected) Modifier.background(theme.surfaceRaised, shape) else Modifier)
                            .argosyFocusIndicators(
                                focused = index == focusedIndex,
                                indicators = FocusIndicators.TabRow,
                                shape = shape
                            )
                            .clickableNoFocus { onStop(index) }
                            .padding(horizontal = Dimens.spacingLg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (tab) {
                                MediaLibraryTab.UpNext -> stringResource(R.string.media_library_tab_up_next)
                                is MediaLibraryTab.Library -> tab.library.name
                            },
                            style = type.body.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
                            color = if (selected) theme.textPrimary else theme.textFaint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * The focused item's art across the top of a library view, fading into the base on the leading
 * side and along its bottom edge.
 */
@Composable
fun MediaLibraryArt(imageUrl: String, settings: MediaBackdropSettings, modifier: Modifier = Modifier) {
    val base = LocalArgosyTheme.current.surfaceBase
    Box(modifier = modifier.fillMaxWidth().height(Tokens.artHeightDp.dp)) {
        MediaBackdrop(imageUrl = imageUrl, settings = settings, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to base,
                        Tokens.artScrimStartRatio to base,
                        Tokens.artScrimMidRatio to base.copy(alpha = Tokens.artScrimMidAlpha),
                        1f to base.copy(alpha = Tokens.artScrimEndAlpha)
                    )
                )
                .background(
                    Brush.verticalGradient(
                        Tokens.artFadeStartRatio to Color.Transparent,
                        1f to base
                    )
                )
        )
    }
}

/**
 * The focused item named above a library view: its show for an episode, its title, one line of
 * facts and two lines of overview.
 */
@Composable
fun MediaLibraryLead(item: MediaItemUi?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(start = Tokens.edgeDp.dp, top = Tokens.leadTopDp.dp)
            .width(Tokens.leadWidthDp.dp)
            .height(Tokens.leadHeightDp.dp)
    ) {
        if (item != null) MediaLeadText(item = item)
    }
}

@Composable
private fun MediaLeadText(item: MediaItemUi) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column {
        val kicker = item.seriesName?.takeIf { item.seriesId != null }
        if (kicker != null) {
            Text(
                text = kicker,
                style = type.fact.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        GameTitle(
            title = item.title,
            titleStyle = type.hero,
            titleColor = theme.textPrimary,
            adaptiveSize = true,
            maxLines = 1
        )
        val facts = mediaItemFacts(item)
        if (facts.isNotEmpty()) {
            Text(
                text = facts,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.spacingSm)
            )
        }
        item.overview?.let { overview ->
            Text(
                text = overview,
                style = type.body,
                color = theme.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.spacingSm)
            )
        }
    }
}

/**
 * One line of facts for [item]: the episode code or year, the runtime or season count, and the
 * time left when it was stopped part way.
 */
@Composable
fun mediaItemFacts(item: MediaItemUi): String {
    val context = LocalContext.current
    val seasons = item.childCount?.takeIf { item.isSeries && it > 0 }
        ?.let { pluralStringResource(R.plurals.media_detail_chip_season_count, it, it) }
    val left = item.remainingTicks?.let {
        stringResource(R.string.media_library_fact_time_left, formatRuntime(context, it))
    }
    return listOfNotNull(
        item.episodeLabel(context) ?: item.year?.toString(),
        item.runtimeLabel(context),
        seasons,
        left
    ).joinToString(FACT_SEPARATOR)
}

/**
 * The Up Next shelves: Continue Watching and Next Up as rows of wide cards. [focusedShelf] is
 * negative while focus is in the header.
 */
@Composable
fun MediaUpNextShelves(
    shelves: List<MediaShelfUi>,
    focusedShelf: Int,
    onCardClick: (shelf: Int, index: Int) -> Unit,
    onCardLongClick: (shelf: Int, index: Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues()
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusedShelf)
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(Tokens.shelfGapDp.dp)
    ) {
        itemsIndexed(shelves, key = { _, shelf -> shelf.kind.name }) { index, shelf ->
            MediaShelf(
                shelf = shelf,
                isFocused = index == focusedShelf,
                onCardClick = { card -> onCardClick(index, card) },
                onCardLongClick = { card -> onCardLongClick(index, card) }
            )
        }
    }
}

@Composable
private fun MediaShelf(
    shelf: MediaShelfUi,
    isFocused: Boolean,
    onCardClick: (Int) -> Unit,
    onCardLongClick: (Int) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(shelf.focusedIndex, shelf.items.size) {
        if (shelf.items.isNotEmpty()) {
            listState.animateScrollToItemCentered(shelf.focusedIndex.coerceIn(0, shelf.items.lastIndex), reduced)
        }
    }
    Column {
        Row(
            modifier = Modifier
                .height(Tokens.shelfHeaderHeightDp.dp)
                .padding(horizontal = Tokens.edgeDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = stringResource(
                    when (shelf.kind) {
                        MediaShelfKind.CONTINUE_WATCHING -> R.string.media_library_shelf_continue_watching
                        MediaShelfKind.NEXT_UP -> R.string.media_library_shelf_next_up
                    }
                ),
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1
            )
            Text(
                text = shelf.items.size.toString(),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        LazyRow(
            state = listState,
            modifier = Modifier.scrollEdgeFade(listState, orientation = Orientation.Horizontal),
            contentPadding = PaddingValues(horizontal = Tokens.edgeDp.dp, vertical = Dimens.spacingSm),
            horizontalArrangement = Arrangement.spacedBy(Tokens.shelfGapDp.dp)
        ) {
            itemsIndexed(shelf.items, key = { _, item -> item.itemId }) { index, item ->
                MediaShelfCard(
                    item = item,
                    isFocused = isFocused && index == shelf.focusedIndex,
                    onClick = { onCardClick(index) },
                    onLongClick = { onCardLongClick(index) }
                )
            }
        }
    }
}

@Composable
private fun MediaShelfCard(
    item: MediaItemUi,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val episode = item.episodeLabel(context)
    Column(
        modifier = Modifier
            .width(Tokens.shelfCardWidthDp.dp)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .size(width = Tokens.shelfCardWidthDp.dp, height = Tokens.shelfCardHeightDp.dp)
                .boxArtFrame(isFocused = isFocused, background = SolidColor(theme.surfaceRaised))
        ) {
            AsyncImage(
                model = item.thumbUrl.ifBlank { item.backdropUrl },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.progressFraction > 0f) {
                ArgosyProgressBar(
                    progress = item.progressFraction,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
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
                listOf(episode, item.title).joinToString(FACT_SEPARATOR)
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
