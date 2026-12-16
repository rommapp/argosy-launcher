package com.nendo.argosy.ui.gamesview

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.common.rememberBox3dAspectRatio
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.components.GameCard
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.InlineHints
import com.nendo.argosy.ui.components.gamelist.GameCoverImage
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.navigation.navTransitionOrigin
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.observeTouchDown
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val HEADER_CONTENT = "header"
private const val GAME_CONTENT = "game"

private fun GamesViewItem.itemKey(): Any = when (this) {
    is GamesViewItem.Header -> "header-$label"
    is GamesViewItem.Game -> game.id
}

private fun GamesViewItem.itemContentType(): String = when (this) {
    is GamesViewItem.Header -> HEADER_CONTENT
    is GamesViewItem.Game -> GAME_CONTENT
}

@Composable
internal fun GamesViewContent(state: GamesViewState, callbacks: GamesViewCallbacks, columns: Int) {
    when {
        state.settings.isList -> GamesViewList(state, callbacks)
        state.settings.isHorizontal -> GamesViewHorizontalGrid(state, callbacks, rows = columns)
        LocalBoxArtStyle.current.nativeAspectRatio -> GamesViewMasonry(state, callbacks, columns)
        else -> GamesViewGrid(state, callbacks, columns)
    }
}

@Composable
private fun contentPadding(): PaddingValues {
    val tokens = ComponentDefaults.GamesView
    return PaddingValues(
        start = tokens.contentPaddingDp.dp,
        end = tokens.contentPaddingDp.dp,
        top = tokens.contentPaddingDp.dp,
        bottom = withNavBarClearance(tokens.contentBottomDp.dp)
    )
}

@Composable
private fun rememberFocusedItemIndex(state: GamesViewState): Int =
    remember(state.items, state.focusedGameIndex) { gamesViewItemIndex(state.items, state.focusedGameIndex) }

@Composable
private fun CenterOnFocus(
    state: GamesViewState,
    focusedItemIndex: Int,
    columns: Int,
    scroll: suspend (index: Int, animate: Boolean) -> Unit
) {
    val reduced = reducedMotion()
    var placed by remember { mutableStateOf(false) }
    val currentScroll by rememberUpdatedState(scroll)
    val currentIndex by rememberUpdatedState(focusedItemIndex)
    val follows by rememberUpdatedState(state.followFocus)
    LaunchedEffect(state.scrollTrigger, columns, focusedItemIndex >= 0) {
        if (currentIndex < 0) return@LaunchedEffect
        currentScroll(currentIndex, placed && !reduced)
        placed = true
    }
    LaunchedEffect(focusedItemIndex) {
        if (focusedItemIndex < 0 || !placed || !follows) return@LaunchedEffect
        currentScroll(focusedItemIndex, !reduced)
    }
}

@Composable
private fun GamesViewGrid(state: GamesViewState, callbacks: GamesViewCallbacks, columns: Int) {
    val tokens = ComponentDefaults.GamesView
    val focusedItemIndex = rememberFocusedItemIndex(state)
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = remember { focusedItemIndex.coerceAtLeast(0) }
    )
    CenterOnFocus(state, focusedItemIndex, columns) { index, animate ->
        gridState.scrollToItemCentered(index, animate = animate, snapFarJumps = true)
    }
    val aspectRatio = LocalBoxArtStyle.current.aspectRatio
    val gamesFocused = state.showFocus && state.focus.onGames
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gap = tokens.gridGapDp.dp
        val cardWidth = (maxWidth - tokens.contentPaddingDp.dp * 2 - gap * (columns - 1)) / columns
        val cardHeight = cardWidth / aspectRatio
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = contentPadding(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(gridState)
                .observeTouchDown(callbacks.onTouchDown)
        ) {
            items(
                count = state.items.size,
                key = { state.items[it].itemKey() },
                span = { index ->
                    when (state.items[index]) {
                        is GamesViewItem.Header -> GridItemSpan(maxLineSpan)
                        is GamesViewItem.Game -> GridItemSpan(1)
                    }
                },
                contentType = { state.items[it].itemContentType() }
            ) { index ->
                when (val item = state.items[index]) {
                    is GamesViewItem.Header -> GamesViewSectionHeader(item.label)
                    is GamesViewItem.Game -> {
                        val isCursor = item.gameIndex == state.focusedGameIndex
                        GamesViewTile(
                            game = item.game,
                            isCursor = isCursor,
                            gamesFocused = gamesFocused,
                            state = state,
                            callbacks = callbacks,
                            coverModifier = Modifier.height(cardHeight),
                            onClick = { callbacks.onGameClick(item.gameIndex) },
                            onLongClick = { callbacks.onGameLongClick(item.gameIndex) },
                            modifier = Modifier.zIndex(if (isCursor) 1f else 0f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamesViewHorizontalGrid(state: GamesViewState, callbacks: GamesViewCallbacks, rows: Int) {
    val tokens = ComponentDefaults.GamesView
    val games = remember(state.items) { state.items.filterIsInstance<GamesViewItem.Game>() }
    val focusedItemIndex = remember(games, state.focusedGameIndex) {
        games.indexOfFirst { it.gameIndex == state.focusedGameIndex }
    }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = remember { focusedItemIndex.coerceAtLeast(0) }
    )
    CenterOnFocus(state, focusedItemIndex, rows) { index, animate ->
        gridState.scrollToItemCentered(index, animate = animate, snapFarJumps = true, horizontal = true)
    }
    val aspectRatio = LocalBoxArtStyle.current.aspectRatio
    val gamesFocused = state.showFocus && state.focus.onGames
    val padding = contentPadding()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gap = tokens.gridGapDp.dp
        val titleHeight = when {
            state.tileCaptions -> (tokens.tileTitleHeightDp + tokens.tilePlatformHeightDp).dp
            state.settings.showTitles -> tokens.tileTitleHeightDp.dp
            else -> 0.dp
        }
        val lanesHeight = maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding()
        val cardHeight = ((lanesHeight - gap * (rows - 1)) / rows - titleHeight).coerceAtLeast(0.dp)
        val cardWidth = cardHeight * aspectRatio
        LazyHorizontalGrid(
            rows = GridCells.Fixed(rows),
            state = gridState,
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(gridState, orientation = Orientation.Horizontal)
                .observeTouchDown(callbacks.onTouchDown)
        ) {
            items(
                count = games.size,
                key = { games[it].game.id },
                contentType = { GAME_CONTENT }
            ) { index ->
                val item = games[index]
                val isCursor = item.gameIndex == state.focusedGameIndex
                GamesViewTile(
                    game = item.game,
                    isCursor = isCursor,
                    gamesFocused = gamesFocused,
                    state = state,
                    callbacks = callbacks,
                    coverModifier = Modifier.height(cardHeight),
                    onClick = { callbacks.onGameClick(item.gameIndex) },
                    onLongClick = { callbacks.onGameLongClick(item.gameIndex) },
                    modifier = Modifier
                        .width(cardWidth)
                        .zIndex(if (isCursor) 1f else 0f)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GamesViewMasonry(state: GamesViewState, callbacks: GamesViewCallbacks, columns: Int) {
    val tokens = ComponentDefaults.GamesView
    val focusedItemIndex = rememberFocusedItemIndex(state)
    val gridState = rememberLazyStaggeredGridState(
        initialFirstVisibleItemIndex = remember { focusedItemIndex.coerceAtLeast(0) }
    )
    CenterOnFocus(state, focusedItemIndex, columns) { index, animate ->
        gridState.scrollToItemCentered(index, animate = animate, snapFarJumps = true)
    }
    val currentItems by rememberUpdatedState(state.items)
    val currentOnCells by rememberUpdatedState(callbacks.onMasonryCells)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo }.collect { visible ->
            currentOnCells(
                visible.mapNotNull { info ->
                    (currentItems.getOrNull(info.index) as? GamesViewItem.Game)?.let { item ->
                        GamesViewCellBounds(
                            gameIndex = item.gameIndex,
                            left = info.offset.x,
                            top = info.offset.y,
                            right = info.offset.x + info.size.width,
                            bottom = info.offset.y + info.size.height
                        )
                    }
                }
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose { currentOnCells(emptyList()) }
    }
    val fallbackRatio = LocalBoxArtStyle.current.aspectRatio
    val gamesFocused = state.showFocus && state.focus.onGames
    val gap = tokens.gridGapDp.dp
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = gridState,
        contentPadding = contentPadding(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalItemSpacing = gap,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(gridState)
            .observeTouchDown(callbacks.onTouchDown)
    ) {
        items(
            count = state.items.size,
            key = { state.items[it].itemKey() },
            contentType = { state.items[it].itemContentType() },
            span = { index ->
                when (state.items[index]) {
                    is GamesViewItem.Header -> StaggeredGridItemSpan.FullLine
                    is GamesViewItem.Game -> StaggeredGridItemSpan.SingleLane
                }
            }
        ) { index ->
            when (val item = state.items[index]) {
                is GamesViewItem.Header -> GamesViewSectionHeader(item.label)
                is GamesViewItem.Game -> {
                    val game = item.game
                    val isCursor = item.gameIndex == state.focusedGameIndex
                    val coverPath = state.coverOverrides[game.id] ?: rememberResolvedCoverPath(game.id, game.coverPath)
                    val ratio = game.box3dPath?.takeIf { state.settings.boxArt3d }
                        ?.let { rememberBox3dAspectRatio(it, fallbackRatio) }
                        ?: rememberCoverAspectRatio(coverPath, fallbackRatio)
                    GamesViewTile(
                        game = game,
                        isCursor = isCursor,
                        gamesFocused = gamesFocused,
                        state = state,
                        callbacks = callbacks,
                        coverModifier = Modifier.aspectRatio(ratio),
                        onClick = { callbacks.onGameClick(item.gameIndex) },
                        onLongClick = { callbacks.onGameLongClick(item.gameIndex) },
                        modifier = Modifier.zIndex(if (isCursor) 1f else 0f)
                    )
                }
            }
        }
    }
}

@Composable
private fun GamesViewSectionHeader(label: String) {
    GroupHeader(
        title = label,
        ruled = true,
        inset = false,
        modifier = Modifier.padding(top = Dimens.spacingSm)
    )
}

@Composable
private fun GamesViewTile(
    game: GamesViewGame,
    isCursor: Boolean,
    gamesFocused: Boolean,
    state: GamesViewState,
    callbacks: GamesViewCallbacks,
    coverModifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GamesView
    val indicatorFor by rememberUpdatedState(callbacks.downloadIndicatorFor)
    val downloadIndicator by remember(game.id) { derivedStateOf { indicatorFor(game.id) } }
    val neutral = isCursor && state.showFocus && !gamesFocused
    val coverShape = RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp)
    val titlesUnder = state.settings.showTitles || state.tileCaptions
    val topTitleShown = state.paneAllowed && !state.showsPane && !state.tileCaptions
    Column(modifier = modifier.fillMaxWidth()) {
        GameCard(
            game = remember(game) { game.toCardUi() },
            isFocused = isCursor && gamesFocused,
            showPlatformBadge = state.showPlatformBadge,
            coverPathOverride = state.coverOverrides[game.id],
            onCoverLoadFailed = callbacks.onCoverLoadFailed,
            downloadIndicator = downloadIndicator,
            useBoxArt = state.settings.boxArt3d,
            modifier = Modifier
                .fillMaxWidth()
                .then(coverModifier)
                .then(
                    if (neutral) {
                        Modifier.border(
                            Dimens.borderMedium,
                            theme.textPrimary.copy(alpha = tokens.neutralFocusAlpha),
                            coverShape
                        )
                    } else {
                        Modifier
                    }
                )
                .navTransitionOrigin(game.id, isCursor)
                .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
        )
        if (titlesUnder) {
            Text(
                text = game.title,
                style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.SemiBold),
                color = if (isCursor && gamesFocused) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(tokens.tileTitleHeightDp.dp)
                    .padding(top = tokens.tileTitlePaddingTopDp.dp)
                    .alpha(if (isCursor && topTitleShown) 0f else 1f)
            )
        }
        if (state.tileCaptions) {
            Text(
                text = game.platformName,
                style = LocalArgosyType.current.caption,
                color = theme.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(tokens.tilePlatformHeightDp.dp)
            )
        }
    }
}

private fun GamesViewGame.toCardUi(): HomeGameUi = HomeGameUi(
    id = id,
    title = title,
    platformId = platformId,
    platformSlug = platformSlug,
    platformDisplayName = platformName,
    platformShortName = platformName,
    coverPath = coverPath,
    boxSpinePath = boxSpinePath,
    box3dPath = box3dPath,
    gradientColors = gradientColors,
    backgroundPath = null,
    developer = null,
    releaseYear = null,
    genre = null,
    isFavorite = isFavorite,
    isDownloaded = isDownloaded,
    playableWithoutFile = playableWithoutFile,
    isRommGame = isRommGame,
    needsInstall = needsInstall
)

@Composable
private fun GamesViewList(state: GamesViewState, callbacks: GamesViewCallbacks) {
    val tokens = ComponentDefaults.GamesView
    val focusedItemIndex = rememberFocusedItemIndex(state)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = remember { focusedItemIndex.coerceAtLeast(0) }
    )
    CenterOnFocus(state, focusedItemIndex, 1) { index, animate ->
        listState.scrollToItemCentered(index, animate = animate, snapFarJumps = true)
    }
    val gamesFocused = state.showFocus && state.focus.onGames
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val showsPlayed = gamesViewListShowsPlayed(maxWidth - tokens.contentPaddingDp.dp * 2)
        LazyColumn(
            state = listState,
            contentPadding = contentPadding(),
            verticalArrangement = Arrangement.spacedBy(tokens.listRowGapDp.dp),
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(listState)
                .observeTouchDown(callbacks.onTouchDown)
        ) {
            items(
                count = state.items.size,
                key = { state.items[it].itemKey() },
                contentType = { state.items[it].itemContentType() }
            ) { index ->
                when (val item = state.items[index]) {
                    is GamesViewItem.Header -> GamesViewSectionHeader(item.label)
                    is GamesViewItem.Game -> {
                        val isCursor = item.gameIndex == state.focusedGameIndex
                        GamesViewListRow(
                            game = item.game,
                            focused = isCursor && gamesFocused,
                            neutral = isCursor && state.showFocus && !gamesFocused,
                            showsPlayed = showsPlayed,
                            hints = state.rowHints.takeIf { isCursor && gamesFocused }.orEmpty(),
                            coverPath = state.coverOverrides[item.game.id]
                                ?: rememberResolvedCoverPath(item.game.id, item.game.coverPath),
                            downloadIndicatorFor = callbacks.downloadIndicatorFor,
                            onCoverLoadFailed = callbacks.onCoverLoadFailed,
                            onClick = { callbacks.onGameClick(item.gameIndex) },
                            onLongClick = { callbacks.onGameLongClick(item.gameIndex) }
                        )
                    }
                }
            }
        }
    }
}

private const val LIST_ROW_GAPS_WITHOUT_PLAYED = 2

private fun gamesViewListRowFixedWidth(withPlayed: Boolean): Dp {
    val tokens = ComponentDefaults.GamesView
    val base = rowPaddingHorizontal * 2 +
        tokens.listCoverWidthDp.dp +
        tokens.listRatingWidthDp.dp +
        tokens.listCoverGapDp.dp * LIST_ROW_GAPS_WITHOUT_PLAYED
    return if (withPlayed) base + tokens.listCoverGapDp.dp + tokens.listPlayedWidthDp.dp else base
}

internal fun gamesViewListShowsPlayed(rowWidth: Dp): Boolean =
    rowWidth - gamesViewListRowFixedWidth(withPlayed = true) >= ComponentDefaults.GamesView.listTitleMinWidthDp.dp

internal fun gamesViewListMinWidth(): Dp =
    gamesViewListRowFixedWidth(withPlayed = false) + ComponentDefaults.GamesView.listTitleMinWidthDp.dp

@Composable
private fun GamesViewListRow(
    game: GamesViewGame,
    focused: Boolean,
    neutral: Boolean,
    showsPlayed: Boolean,
    hints: List<Pair<InputButton, String>>,
    coverPath: String?,
    downloadIndicatorFor: (Long) -> GameDownloadIndicator,
    onCoverLoadFailed: ((Long, String) -> Unit)?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GamesView
    val indicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val indicator by remember(game.id) { derivedStateOf { indicatorFor(game.id) } }
    val running = LocalRunningGames.current.isRunning(game.id)
    val rowShape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .then(
                if (neutral) {
                    Modifier.border(
                        Dimens.borderThin,
                        theme.textPrimary.copy(alpha = tokens.neutralFocusAlpha),
                        rowShape
                    )
                } else {
                    Modifier
                }
            )
            .then(
                rowFrameModifier(
                    focused = focused,
                    minHeight = tokens.listRowHeightDp.dp,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
            )
            .navTransitionOrigin(game.id, focused),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.listCoverGapDp.dp)
    ) {
        GameCoverImage(
            title = game.title,
            coverPath = coverPath,
            contentScale = ContentScale.Crop,
            onLoadFailed = onCoverLoadFailed?.let { failed -> { path: String -> failed(game.id, path) } },
            modifier = Modifier
                .size(width = tokens.listCoverWidthDp.dp, height = tokens.listCoverHeightDp.dp)
                .clip(RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = game.title,
                    style = type.row.copy(fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold),
                    color = theme.textPrimary,
                    maxLines = if (showsPlayed) 1 else tokens.listTitleMaxLinesNarrow,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (game.isFavorite) {
                    ListMark(Icons.Default.Favorite, stringResource(R.string.gamesview_row_cd_favorite))
                }
                if (game.isDownloaded) {
                    ListMark(Icons.Default.CheckCircle, stringResource(R.string.gamesview_row_cd_downloaded))
                }
            }
            MetaLineWithHints(hints = hints) {
                Text(
                    text = gamesViewMetaLine(game),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val status = when {
            indicator.isShown -> stringResource(
                R.string.gamesview_row_download_progress,
                (indicator.progress * PERCENT).toInt()
            )
            running -> stringResource(R.string.gamesview_row_running)
            else -> null
        }
        if (showsPlayed || status != null) {
            Text(
                text = status ?: game.details.lastPlayedEpochMilli?.let { relativeDay(it) }.orEmpty(),
                style = type.fact,
                color = if (running && !indicator.isShown) theme.statusGood else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = if (showsPlayed) Modifier.width(tokens.listPlayedWidthDp.dp) else Modifier
            )
        }
        Text(
            text = game.details.rating?.let { stringResource(R.string.gamesview_row_rating, it.toInt()) }.orEmpty(),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(tokens.listRatingWidthDp.dp)
        )
    }
}

@Composable
private fun MetaLineWithHints(hints: List<Pair<InputButton, String>>, meta: @Composable () -> Unit) {
    if (hints.isEmpty()) {
        meta()
        return
    }
    val gap = Dimens.spacingMd
    Layout(contents = listOf(meta, { InlineHints(hints) })) { (metaMeasurables, hintMeasurables), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val hintRow = hintMeasurables.first().measure(loose)
        val room = constraints.maxWidth - hintRow.width - gap.roundToPx()
        val metaText = metaMeasurables.first()
            .takeIf { room >= minOf(it.maxIntrinsicWidth(loose.maxHeight), constraints.maxWidth / 2) }
            ?.measure(loose.copy(maxWidth = room))
        val height = maxOf(hintRow.height, metaText?.height ?: 0)
        layout(constraints.maxWidth, height) {
            metaText?.placeRelative(0, (height - metaText.height) / 2)
            val hintX = if (metaText == null) 0 else constraints.maxWidth - hintRow.width
            hintRow.placeRelative(hintX, (height - hintRow.height) / 2)
        }
    }
}

@Composable
private fun ListMark(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String) {
    Icon(
        imageVector = icon,
        contentDescription = description,
        tint = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.size(Dimens.iconXs)
    )
}

private const val PERCENT = 100

internal fun relativeDay(epochMilli: Long, now: Long = System.currentTimeMillis()): String =
    DateUtils.getRelativeTimeSpanString(epochMilli, now, DateUtils.DAY_IN_MILLIS).toString()
