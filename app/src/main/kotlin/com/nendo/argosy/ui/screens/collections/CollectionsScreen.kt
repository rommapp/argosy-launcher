package com.nendo.argosy.ui.screens.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.model.CollectionCover
import com.nendo.argosy.domain.model.CollectionSummary
import com.nendo.argosy.ui.common.groupedCount
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.groupedStringResource
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.GameCard
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.gamebuttons.gameButtonHints
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.gamesview.GamesViewJumpList
import com.nendo.argosy.ui.gamesview.GamesViewViewButton
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionOptionsModal
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.screens.collections.dialogs.DeleteCollectionDialog
import com.nendo.argosy.ui.screens.collections.dialogs.EditCollectionDialog
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val MINUTES_PER_HOUR = 60

private class ShelfUi(
    val key: String,
    val name: String,
    val summary: CollectionSummary,
    val covers: List<CollectionCover>,
    val isPinned: Boolean,
    val isCollection: Boolean
)

private class ShelfActions(
    val onShelfClick: (Int) -> Unit,
    val onShelfLongClick: (Int) -> Unit,
    val onCoverClick: (Int, Int) -> Unit,
    val onCoverLongClick: (Int, Int) -> Unit,
    val onNewCollection: () -> Unit
)

@Composable
fun CollectionsScreen(
    onBack: () -> Unit,
    onCollectionClick: (Long) -> Unit,
    onVirtualCategoryClick: (String, String) -> Unit,
    onGameSelect: (Long) -> Unit,
    onGamePlay: PlayGameRoute,
    viewModel: CollectionsViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onCollectionClick, onVirtualCategoryClick, onGameSelect, onGamePlay) {
        viewModel.createInputHandler(
            onBack = onBack,
            onCollectionClick = onCollectionClick,
            onCategoryClick = onVirtualCategoryClick,
            onGameSelect = onGameSelect,
            onGamePlay = onGamePlay
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_COLLECTIONS)
                viewModel.refreshLocal()
                viewModel.republishCompanionDetail()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_COLLECTIONS)
        viewModel.republishCompanionDetail()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val gameMenu by viewModel.gameActions.menu.collectAsState()
    val focusedCoverIsFavorite by viewModel.focusedCoverIsFavorite.collectAsState()
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val frame = ComponentDefaults.GamesView
    val tokens = ComponentDefaults.CollectionShelf
    val tab = uiState.tab
    val showsFocus = !uiState.hasDialogOpen && !uiState.showOptionsModal && gameMenu == null
    val shelves = remember(uiState.collections, uiState.genres, uiState.gameModes, uiState.series, tab, uiState.pinnedCollectionIds) {
        if (tab == CollectionsTab.YOURS) {
            uiState.collections.map {
                ShelfUi("collection-${it.id}", it.name, it.summary, it.covers, it.id in uiState.pinnedCollectionIds, true)
            }
        } else {
            uiState.categoriesOf(tab).map {
                ShelfUi("${tab.name}-${it.name}", it.name, it.summary, it.covers, false, false)
            }
        }
    }
    val jumpStarts = remember(uiState.genres, uiState.gameModes, uiState.series, tab) { uiState.jumpStarts }
    val gameHooks = remember(onGameSelect, onGamePlay) { GameSetGameHooks(onGameSelect, onGamePlay) }
    val actions = remember(viewModel, onCollectionClick, onVirtualCategoryClick, gameHooks) {
        ShelfActions(
            onShelfClick = { index ->
                val state = viewModel.uiState.value
                if (state.isRowFocused && state.focusedIndex == index && state.focusedCoverIndex == null) {
                    viewModel.openFocused(onCollectionClick, onVirtualCategoryClick)
                } else {
                    viewModel.focusRow(index)
                }
            },
            onShelfLongClick = viewModel::handleCollectionLongPress,
            onCoverClick = { index, cover ->
                val state = viewModel.uiState.value
                if (state.isRowFocused && state.focusedIndex == index && state.focusedCoverIndex == cover) {
                    viewModel.pressFocusedCover(GamePress.TOUCH_TAP, gameHooks)
                } else {
                    viewModel.focusCover(index, cover)
                }
            },
            onCoverLongClick = { index, cover ->
                viewModel.focusCover(index, cover)
                viewModel.pressFocusedCover(GamePress.TOUCH_LONG_PRESS, gameHooks)
            },
            onNewCollection = viewModel::showCreateDialog
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = frame.headerInsetTopDp.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = frame.headerInsetStartDp.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.collections_screen_title),
                    style = type.screenTitle,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                GamesViewViewButton(
                    focused = showsFocus && uiState.focus.onViewButton,
                    onClick = { viewModel.gameActions.openViewSettings() }
                )
            }
            CollectionsTabStrip(
                tabs = uiState.tabs,
                current = tab,
                focused = showsFocus && uiState.focus.onStrip && !uiState.focus.onViewButton,
                countOf = uiState::countOf,
                onSelect = viewModel::selectTab,
                modifier = Modifier.padding(
                    start = frame.headerInsetStartDp.dp,
                    end = frame.headerInsetStartDp.dp,
                    top = tokens.stripTopDp.dp,
                    bottom = tokens.shelvesTopDp.dp
                )
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.isLoading -> BusyIndicator(modifier = Modifier.align(Alignment.Center))
                    shelves.isEmpty() && tab != CollectionsTab.YOURS -> Text(
                        text = stringResource(R.string.collections_section_empty),
                        style = type.body,
                        color = theme.textSecondary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    else -> Row(modifier = Modifier.fillMaxSize()) {
                        if (jumpStarts.isNotEmpty()) {
                            val labels = remember(jumpStarts) { jumpStarts.map { it.label } }
                            val currentLabel = shelves.getOrNull(uiState.focusedIndex)
                                ?.let { shelfJumpLabel(it.name) }
                                .orEmpty()
                            GamesViewJumpList(
                                labels = labels,
                                currentLabel = currentLabel,
                                focusedIndex = labels.indexOf(currentLabel)
                                    .takeIf { showsFocus && uiState.isJumpListFocused && it >= 0 },
                                onLabelClick = viewModel::jumpToLabel,
                                modifier = Modifier
                                    .padding(start = tokens.jumpListStartDp.dp, end = tokens.jumpListGapDp.dp)
                                    .width(tokens.jumpListWidthDp.dp)
                                    .fillMaxHeight()
                            )
                        }
                        CollectionShelves(
                            shelves = shelves,
                            showsNewCollection = tab == CollectionsTab.YOURS,
                            openIndex = if (uiState.focus.onStrip) -1 else uiState.focusedIndex,
                            shelfFocused = showsFocus && uiState.isRowFocused && uiState.focusedCoverIndex == null,
                            coverFocusIndex = uiState.focusedCoverIndex.takeIf { showsFocus },
                            actions = actions,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = if (jumpStarts.isEmpty()) frame.headerInsetStartDp.dp else 0.dp)
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            val coverHints = gameButtonHints(
                GameButtonView.COLLECTIONS,
                focusedCoverIsFavorite,
                missing = setOf(GameButtonAction.FILTER)
            )
            val hints = if (uiState.focusedCoverIndex != null) coverHints else buildList {
                add(
                    InputButton.X to stringResource(
                        if (uiState.isRefreshing) {
                            R.string.collections_screen_hint_refreshing
                        } else {
                            R.string.collections_screen_hint_refresh
                        }
                    )
                )
                if (uiState.focusedCollection != null) {
                    add(
                        InputButton.Y to stringResource(
                            if (uiState.isFocusedCollectionPinned) {
                                R.string.collections_screen_hint_unpin
                            } else {
                                R.string.collections_screen_hint_pin
                            }
                        )
                    )
                }
            }
            FooterHints(
                hints = if (overlayShown()) emptyList() else hints,
                onHintClick = { button ->
                    when (button) {
                        InputButton.X -> inputHandler.onContextMenu()
                        InputButton.Y -> inputHandler.onSecondaryAction()
                        else -> Unit
                    }
                }
            )
        }
    }

    val editing = uiState.editingCollection
    if (uiState.showCreateDialog) {
        if (editing != null) {
            EditCollectionDialog(
                currentName = editing.name,
                onDismiss = { viewModel.hideCreateDialog() },
                onSave = { name -> viewModel.updateCollection(editing.id, name) }
            )
        } else {
            CreateCollectionDialog(
                onDismiss = { viewModel.hideCreateDialog() },
                onCreate = { name -> viewModel.createCollection(name) }
            )
        }
    }

    if (uiState.showDeleteDialog && editing != null) {
        DeleteCollectionDialog(
            collectionName = editing.name,
            onDismiss = { viewModel.hideDeleteDialog() },
            onConfirm = { viewModel.deleteCollection(editing.id) }
        )
    }

    val focusedCollection = uiState.focusedCollection
    if (uiState.showOptionsModal && focusedCollection != null) {
        CollectionOptionsModal(
            collectionName = focusedCollection.name,
            focusIndex = uiState.optionsFocusedIndex,
            onOptionSelect = { viewModel.selectOption() },
            onDismiss = { viewModel.hideOptionsModal() }
        )
    }

    GameSetGameHosts(actions = viewModel.gameActions, hooks = gameHooks, layout = null)
}

@Composable
private fun CollectionsTabStrip(
    tabs: List<CollectionsTab>,
    current: CollectionsTab,
    focused: Boolean,
    countOf: (CollectionsTab) -> Int,
    onSelect: (CollectionsTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.CollectionShelf
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(tokens.tabGapDp.dp)) {
        tabs.forEach { tab ->
            val isCurrent = tab == current
            val isFocused = focused && isCurrent
            Row(
                modifier = Modifier
                    .height(tokens.tabHeightDp.dp)
                    .then(if (isCurrent && !isFocused) Modifier.background(restFill, shape) else Modifier)
                    .argosyFocusIndicators(
                        focused = isFocused,
                        indicators = FocusIndicators.TabRow,
                        shape = shape
                    )
                    .clip(shape)
                    .clickableNoFocus { onSelect(tab) }
                    .padding(horizontal = tokens.tabPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tokens.tabCountGapDp.dp)
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = type.body.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold),
                    color = if (isCurrent) theme.textPrimary else theme.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = groupedCount(countOf(tab)),
                    style = type.fact,
                    color = if (isCurrent) theme.textSecondary else theme.textFaint,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CollectionShelves(
    shelves: List<ShelfUi>,
    showsNewCollection: Boolean,
    openIndex: Int,
    shelfFocused: Boolean,
    coverFocusIndex: Int?,
    actions: ShelfActions,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.CollectionShelf
    val inset = ComponentDefaults.GamesView.headerInsetStartDp.dp
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(openIndex, shelves.size) {
        if (openIndex < 0) return@LaunchedEffect
        withFrameNanos { }
        listState.animateScrollToItemCentered(openIndex, reduced)
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        contentPadding = PaddingValues(bottom = withNavBarClearance(ComponentDefaults.GamesView.contentBottomDp.dp)),
        verticalArrangement = Arrangement.spacedBy(tokens.gapDp.dp)
    ) {
        itemsIndexed(shelves, key = { _, shelf -> shelf.key }) { index, shelf ->
            val open = index == openIndex
            Box(modifier = Modifier.fillMaxWidth().padding(end = inset)) {
                if (open) {
                    OpenShelf(
                        shelf = shelf,
                        focused = shelfFocused,
                        coverFocusIndex = coverFocusIndex,
                        onClick = { actions.onShelfClick(index) },
                        onLongClick = { actions.onShelfLongClick(index) },
                        onCoverClick = { cover -> actions.onCoverClick(index, cover) },
                        onCoverLongClick = { cover -> actions.onCoverLongClick(index, cover) }
                    )
                } else {
                    ClosedShelf(
                        shelf = shelf,
                        onClick = { actions.onShelfClick(index) },
                        onLongClick = { actions.onShelfLongClick(index) }
                    )
                }
            }
        }
        if (showsNewCollection) {
            item(key = "new-collection") {
                NewCollectionRow(
                    focused = shelfFocused && openIndex == shelves.size,
                    onClick = actions.onNewCollection,
                    modifier = Modifier.padding(end = inset)
                )
            }
        }
    }
}

@Composable
private fun ClosedShelf(shelf: ShelfUi, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = ComponentDefaults.CollectionShelf
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val covers = remember(shelf.covers) { shelf.covers.take(tokens.maxCovers) }
    val scrim = theme.surfaceRaised.copy(alpha = tokens.labelScrimAlpha)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.closedHeightDp.dp)
            .clip(shape)
            .background(pageCardFill())
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .alpha(tokens.closedCoverAlpha),
            horizontalArrangement = Arrangement.spacedBy(tokens.closedCoverGapDp.dp)
        ) {
            covers.forEach { cover ->
                AsyncImage(
                    model = rememberFileImageModel(cover.path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(tokens.closedCoverWidthDp.dp)
                        .fillMaxHeight()
                )
            }
        }
        Column(
            modifier = Modifier
                .width(tokens.labelWidthDp.dp)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        0f to scrim,
                        tokens.labelScrimSolidRatio to scrim,
                        1f to scrim.copy(alpha = 0f)
                    )
                )
                .padding(horizontal = tokens.paddingStartDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.labelGapDp.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = shelf.name,
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = shelfFacts(shelf, open = false),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenShelf(
    shelf: ShelfUi,
    focused: Boolean,
    coverFocusIndex: Int?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCoverClick: (Int) -> Unit,
    onCoverLongClick: (Int) -> Unit
) {
    val tokens = ComponentDefaults.CollectionShelf
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val coverRatio = LocalBoxArtStyle.current.aspectRatio
    val haloRoom = tokens.openCoverHeightDp.dp * ((ComponentDefaults.Focus.scaleFocused - 1f) / 2f) + Dimens.spacingXs
    val glowRoom = with(LocalDensity.current) { (LocalBoxArtStyle.current.outerEffectThicknessPx * 2f).toDp() }
    val restFill = pageCardFill()
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(coverFocusIndex, shelf.key) {
        listState.animateScrollToItemCentered(coverFocusIndex ?: 0, reduced)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focused) Modifier else Modifier.background(restFill, shape))
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
            .padding(top = tokens.openPaddingTopDp.dp, bottom = (tokens.openPaddingBottomDp.dp - haloRoom).coerceAtLeast(0.dp)),
        verticalArrangement = Arrangement.spacedBy((tokens.openHeadingGapDp.dp - haloRoom).coerceAtLeast(0.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = tokens.paddingStartDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.openFactGapDp.dp)
        ) {
            Text(
                text = shelf.name,
                style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(
                text = shelfFacts(shelf, open = true),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
            if (shelf.isPinned) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = stringResource(R.string.collections_pinned_description),
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconXs)
                )
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .overflowVertically(glowRoom)
                .scrollEdgeFade(listState, orientation = Orientation.Horizontal),
            contentPadding = PaddingValues(
                start = tokens.paddingStartDp.dp,
                end = tokens.paddingStartDp.dp,
                top = haloRoom + glowRoom,
                bottom = haloRoom + glowRoom
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.coverGapDp.dp)
        ) {
            itemsIndexed(shelf.covers, key = { _, cover -> cover.gameId }) { index, cover ->
                GameCard(
                    game = remember(cover) { cover.toCardUi() },
                    isFocused = index == coverFocusIndex,
                    showPlatformBadge = false,
                    showStatusOverlays = false,
                    modifier = Modifier
                        .height(tokens.openCoverHeightDp.dp)
                        .aspectRatio(coverRatio)
                        .clickableNoFocus(
                            onClick = { onCoverClick(index) },
                            onLongClick = { onCoverLongClick(index) }
                        )
                )
            }
        }
    }
}

private fun Modifier.overflowVertically(extra: Dp): Modifier = layout { measurable, constraints ->
    val extraPx = extra.roundToPx()
    val grown = constraints.copy(
        minHeight = constraints.minHeight + extraPx * 2,
        maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extraPx * 2 else constraints.maxHeight
    )
    val placeable = measurable.measure(grown)
    layout(placeable.width, (placeable.height - extraPx * 2).coerceAtLeast(0)) {
        placeable.place(0, -extraPx)
    }
}

private fun CollectionCover.toCardUi(): HomeGameUi = HomeGameUi(
    id = gameId,
    title = "",
    platformId = 0L,
    platformSlug = "",
    platformDisplayName = "",
    platformShortName = "",
    coverPath = path,
    backgroundPath = null,
    developer = null,
    releaseYear = null,
    genre = null,
    isFavorite = false,
    isDownloaded = false
)

@Composable
private fun NewCollectionRow(focused: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = ComponentDefaults.CollectionShelf
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val outline = theme.textPrimary.copy(alpha = tokens.newBorderAlpha)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.closedHeightDp.dp)
            .then(
                if (focused) {
                    Modifier
                } else {
                    Modifier.drawBehind {
                        val dash = tokens.newDashDp.dp.toPx()
                        drawRoundRect(
                            color = outline,
                            cornerRadius = CornerRadius(Dimens.radiusContainer.toPx()),
                            style = Stroke(
                                width = Dimens.borderThin.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))
                            )
                        )
                    }
                }
            )
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = tokens.paddingStartDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.newIconGapDp.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = if (focused) theme.accentInk else theme.textSecondary,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = stringResource(R.string.collections_new),
            style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun shelfFacts(shelf: ShelfUi, open: Boolean): String {
    val summary = shelf.summary
    val count = groupedPluralResource(R.plurals.collections_game_count, summary.gameCount, summary.gameCount)
    val playTime = if (shelfShowsPlayTime(shelf.isCollection, open) && summary.playTimeMinutes > 0) {
        shelfPlayTime(summary.playTimeMinutes)
    } else {
        null
    }
    val achievements = if (shelf.isCollection && summary.totalAchievements > 0) {
        groupedStringResource(
            R.string.collections_shelf_achievements,
            summary.earnedAchievements,
            summary.totalAchievements
        )
    } else {
        null
    }
    var line = count
    if (playTime != null) line = stringResource(R.string.collections_shelf_fact_join, line, playTime)
    if (achievements != null) line = stringResource(R.string.collections_shelf_fact_join, line, achievements)
    return line
}

@Composable
private fun shelfPlayTime(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val remainder = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.collections_shelf_playtime_minutes, remainder)
        remainder == 0 -> stringResource(R.string.collections_shelf_playtime_hours, hours)
        else -> stringResource(R.string.collections_shelf_playtime_hours_minutes, hours, remainder)
    }
}
