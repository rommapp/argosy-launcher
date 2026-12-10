package com.nendo.argosy.ui.screens.collections

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionOptionsModal
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.screens.collections.dialogs.DeleteCollectionDialog
import com.nendo.argosy.ui.screens.collections.dialogs.EditCollectionDialog
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private class ShelfUi(
    val key: String,
    val name: String,
    val gameCount: Int,
    val coverPaths: List<String>,
    val isPinned: Boolean
)

@Composable
fun CollectionsScreen(
    onBack: () -> Unit,
    onCollectionClick: (Long) -> Unit,
    onVirtualCategoryClick: (String, String) -> Unit,
    viewModel: CollectionsViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onCollectionClick, onVirtualCategoryClick) {
        viewModel.createInputHandler(
            onBack = onBack,
            onCollectionClick = onCollectionClick,
            onCategoryClick = onVirtualCategoryClick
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
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GamesView
    val tab = uiState.tab
    val showsFocus = !uiState.hasDialogOpen
    val shelves = remember(uiState.collections, uiState.genres, uiState.gameModes, uiState.series, tab, uiState.pinnedCollectionIds) {
        if (tab == CollectionsTab.YOURS) {
            uiState.collections.map {
                ShelfUi("collection-${it.id}", it.name, it.summary.gameCount, it.coverPaths, it.id in uiState.pinnedCollectionIds)
            }
        } else {
            uiState.categoriesOf(tab).map {
                ShelfUi("${tab.name}-${it.name}", it.name, it.summary.gameCount, it.coverPaths, false)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = tokens.headerInsetStartDp.dp, top = tokens.headerInsetTopDp.dp, end = tokens.headerInsetStartDp.dp)
        ) {
            Text(
                text = stringResource(R.string.collections_screen_title),
                style = type.screenTitle,
                color = theme.textPrimary
            )
            CollectionsTabStrip(
                tabs = uiState.tabs,
                current = tab,
                focused = showsFocus && uiState.focus.onStrip,
                countOf = uiState::countOf,
                onSelect = viewModel::selectTab,
                modifier = Modifier.padding(top = Dimens.spacingSm, bottom = Dimens.spacingSm)
            )
            CollectionShelves(
                shelves = shelves,
                showsNewCollection = tab == CollectionsTab.YOURS,
                focusedIndex = if (showsFocus && uiState.isRowFocused) uiState.focusedIndex else -1,
                onShelfClick = { index ->
                    if (uiState.isRowFocused && uiState.focusedIndex == index) {
                        viewModel.openFocused(onCollectionClick, onVirtualCategoryClick)
                    } else {
                        viewModel.focusRow(index)
                    }
                },
                onShelfLongClick = viewModel::handleCollectionLongPress,
                onNewCollection = viewModel::showCreateDialog,
                modifier = Modifier.weight(1f)
            )
        }

        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            val hints = buildList {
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
                hints = hints,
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
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        tabs.forEach { tab ->
            val isCurrent = tab == current
            Row(
                modifier = Modifier
                    .argosyFocusIndicators(
                        focused = focused && isCurrent,
                        indicators = FocusIndicators.TabRow,
                        shape = shape
                    )
                    .clip(shape)
                    .clickableNoFocus { onSelect(tab) }
                    .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = type.row.copy(fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal),
                    color = if (isCurrent) theme.textPrimary else theme.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = countOf(tab).toString(),
                    style = type.fact,
                    color = theme.textSecondary,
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
    focusedIndex: Int,
    onShelfClick: (Int) -> Unit,
    onShelfLongClick: (Int) -> Unit,
    onNewCollection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.CollectionShelf
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex, shelves.size) {
        if (focusedIndex >= 0) listState.animateScrollToItemCentered(focusedIndex, reduced)
    }
    if (shelves.isEmpty() && !showsNewCollection) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.collections_section_empty),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .scrollEdgeFade(listState),
        contentPadding = PaddingValues(bottom = withNavBarClearance(ComponentDefaults.GamesView.contentBottomDp.dp)),
        verticalArrangement = Arrangement.spacedBy(tokens.gapDp.dp)
    ) {
        itemsIndexed(shelves, key = { _, shelf -> shelf.key }) { index, shelf ->
            CollectionShelf(
                shelf = shelf,
                focused = index == focusedIndex,
                onClick = { onShelfClick(index) },
                onLongClick = { onShelfLongClick(index) }
            )
        }
        if (showsNewCollection) {
            item(key = "new-collection") {
                OptionItem(
                    label = stringResource(R.string.collections_new),
                    icon = Icons.Default.Add,
                    isFocused = focusedIndex == shelves.size,
                    onClick = onNewCollection
                )
            }
        }
    }
}

@Composable
private fun CollectionShelf(shelf: ShelfUi, focused: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val tokens = ComponentDefaults.CollectionShelf
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val coverShape = RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp)
    val coverRatio = LocalBoxArtStyle.current.aspectRatio
    val height by animateDpAsState(
        targetValue = if (focused) tokens.openHeightDp.dp else tokens.closedHeightDp.dp,
        animationSpec = tween(motionDuration(Motion.durationFast)),
        label = "collection-shelf-height"
    )
    val covers = remember(shelf.coverPaths) { shelf.coverPaths.take(tokens.maxCovers) }
    val countText = pluralStringResource(R.plurals.collections_game_count, shelf.gameCount, shelf.gameCount)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
    ) {
        if (focused) {
            Column(modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd)) {
                ShelfHeading(shelf = shelf, countText = countText)
                Row(
                    modifier = Modifier
                        .padding(top = Dimens.spacingSm)
                        .fillMaxWidth()
                        .clipToBounds()
                        .wrapContentWidth(align = Alignment.Start, unbounded = true),
                    horizontalArrangement = Arrangement.spacedBy(tokens.coverGapDp.dp)
                ) {
                    covers.forEach { path ->
                        AsyncImage(
                            model = rememberFileImageModel(path),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .height(tokens.openCoverHeightDp.dp)
                                .aspectRatio(coverRatio)
                                .clip(coverShape)
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .alpha(tokens.closedCoverAlpha),
                horizontalArrangement = Arrangement.spacedBy(tokens.coverGapDp.dp)
            ) {
                covers.forEach { path ->
                    AsyncImage(
                        model = rememberFileImageModel(path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(coverRatio * tokens.closedCoverWidthRatio)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(horizontal = Dimens.spacingMd),
                contentAlignment = Alignment.CenterStart
            ) {
                ShelfHeading(shelf = shelf, countText = countText)
            }
        }
    }
}

@Composable
private fun ShelfHeading(shelf: ShelfUi, countText: String) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = shelf.name,
            style = type.row.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text(text = countText, style = type.fact, color = theme.textSecondary, maxLines = 1)
        if (shelf.isPinned) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = stringResource(R.string.collections_pinned_description),
                tint = theme.textSecondary,
                modifier = Modifier.size(Dimens.iconXs)
            )
        }
    }
}
