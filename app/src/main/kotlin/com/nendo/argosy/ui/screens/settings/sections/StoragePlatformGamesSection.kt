package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown
import com.nendo.argosy.domain.usecase.storage.GameStorageBucket
import com.nendo.argosy.domain.usecase.storage.GameStorageBucketRow
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.StorageGameSort
import com.nendo.argosy.ui.screens.settings.StorageLocationFilter
import com.nendo.argosy.ui.screens.settings.StoragePlatformFocusZone
import com.nendo.argosy.ui.screens.settings.StoragePlatformGamesState
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SettingsRowTapArea
import com.nendo.argosy.ui.screens.settings.components.SettingsRowsSkeleton
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.sections.input.StoragePlatformGamesSectionInput
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatBytes

@StringRes
internal fun bucketDisplayLabelRes(bucket: GameStorageBucket): Int = when (bucket) {
    GameStorageBucket.BASE -> R.string.settings_storage_bucket_base
    GameStorageBucket.UPDATES -> R.string.settings_storage_bucket_updates
    GameStorageBucket.DLC -> R.string.settings_storage_bucket_dlc
    GameStorageBucket.HACKS -> R.string.settings_storage_bucket_hacks
    GameStorageBucket.SOUNDTRACK -> R.string.settings_storage_bucket_soundtrack
    GameStorageBucket.OTHER -> R.string.settings_storage_bucket_other
}

internal sealed class StoragePlatformGamesItem(
    val key: String,
    val section: String?,
    open val isFocusable: Boolean = true
) {
    data object EmptyState : StoragePlatformGamesItem("emptyState", section = null) {
        override val isFocusable = false
    }

    class GameCard(val gameId: Long) : StoragePlatformGamesItem(
        key = "game_$gameId",
        section = "games"
    )

    companion object {
        fun buildItems(games: List<GameStorageBreakdown>): List<StoragePlatformGamesItem> = buildList {
            if (games.isEmpty()) {
                add(EmptyState)
            } else {
                games.forEach { add(GameCard(it.gameId)) }
            }
        }
    }
}

internal data class StoragePlatformGamesLayoutInfo(
    val layout: SettingsLayout<StoragePlatformGamesItem, Unit>
)

internal fun createStoragePlatformGamesLayout(items: List<StoragePlatformGamesItem>) =
    SettingsLayout<StoragePlatformGamesItem, Unit>(
        allItems = items,
        isFocusable = { it.isFocusable },
        visibleWhen = { _, _ -> true },
        sectionOf = { it.section }
    )

internal fun createStoragePlatformGamesLayoutInfo(state: SettingsUiState): StoragePlatformGamesLayoutInfo =
    StoragePlatformGamesLayoutInfo(
        createStoragePlatformGamesLayout(
            StoragePlatformGamesItem.buildItems(state.storagePlatformGames.visibleGames)
        )
    )

internal fun storagePlatformGamesMaxFocusIndex(info: StoragePlatformGamesLayoutInfo): Int =
    info.layout.maxFocusIndex(Unit)

internal sealed interface StoragePlatformDetailStop {
    data class Group(val row: GameStorageBucketRow) : StoragePlatformDetailStop
    data object DeleteGame : StoragePlatformDetailStop
}

internal fun storagePlatformDetailStops(game: GameStorageBreakdown): List<StoragePlatformDetailStop> =
    game.buckets.map { StoragePlatformDetailStop.Group(it) } + StoragePlatformDetailStop.DeleteGame

internal fun storagePlatformFocusedGame(state: SettingsUiState): GameStorageBreakdown? =
    state.storagePlatformGames.visibleGames.getOrNull(state.focusedIndex)

internal fun storagePlatformZoneAbove(state: StoragePlatformGamesState): StoragePlatformFocusZone? {
    val sortShown = state.games.isNotEmpty()
    return when (state.focusZone) {
        StoragePlatformFocusZone.LIST -> when {
            sortShown -> StoragePlatformFocusZone.SORT
            state.showsLocationTabs -> StoragePlatformFocusZone.TABS
            else -> null
        }
        StoragePlatformFocusZone.SORT -> StoragePlatformFocusZone.TABS.takeIf { state.showsLocationTabs }
        else -> null
    }
}

internal fun storagePlatformZoneBelow(state: StoragePlatformGamesState): StoragePlatformFocusZone? {
    val list = StoragePlatformFocusZone.LIST.takeIf { state.visibleGames.isNotEmpty() }
    return when (state.focusZone) {
        StoragePlatformFocusZone.TABS -> if (state.games.isNotEmpty()) StoragePlatformFocusZone.SORT else list
        StoragePlatformFocusZone.SORT -> list
        else -> null
    }
}

internal fun groupTrashIsDanger(bucket: GameStorageBucket): Boolean =
    bucket == GameStorageBucket.UPDATES || bucket == GameStorageBucket.DLC

internal fun activateStoragePlatformFocus(vm: SettingsViewModel, state: SettingsUiState): InputResult {
    val platformGames = state.storagePlatformGames
    val game = storagePlatformFocusedGame(state)
    return when (platformGames.focusZone) {
        StoragePlatformFocusZone.SORT -> {
            vm.cycleStoragePlatformGamesSort()
            InputResult.HANDLED
        }
        StoragePlatformFocusZone.TABS -> InputResult.handled(SoundType.SILENT)
        StoragePlatformFocusZone.LIST -> {
            if (game == null) return InputResult.handled(SoundType.SILENT)
            vm.setStoragePlatformFocusZone(StoragePlatformFocusZone.DETAIL)
            InputResult.HANDLED
        }
        StoragePlatformFocusZone.DETAIL -> {
            if (game == null) return InputResult.handled(SoundType.SILENT)
            val stops = storagePlatformDetailStops(game)
            when (val stop = stops[platformGames.highlightedCategoryIndex.coerceIn(0, stops.lastIndex)]) {
                is StoragePlatformDetailStop.Group -> {
                    if (!stop.row.selectable) return InputResult.handled(SoundType.SILENT)
                    vm.requestStoragePlatformCategoryDelete(game.gameId, stop.row.bucket)
                    InputResult.handled(SoundType.OPEN_MODAL)
                }
                StoragePlatformDetailStop.DeleteGame -> {
                    vm.requestStoragePlatformGameDelete(game.gameId)
                    InputResult.handled(SoundType.OPEN_MODAL)
                }
            }
        }
    }
}

@Composable
fun StoragePlatformGamesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state = uiState.storagePlatformGames
    val visibleGames = remember(state.games, state.locationFilter, state.sort) { state.visibleGames }
    val showsLocationTabs = remember(state.games, state.localOnly) { state.showsLocationTabs }
    val focusedGame = visibleGames.getOrNull(uiState.focusedIndex)
    val zone = state.focusZone

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd)) {
        val split = maxWidth >= ComponentDefaults.StorageScale.splitMinWidth.dp
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            if (showsLocationTabs) {
                LocationFilterTabs(
                    selected = state.locationFilter,
                    focused = zone == StoragePlatformFocusZone.TABS,
                    onSelect = viewModel::setStorageLocationFilter
                )
            }
            if (state.games.isNotEmpty()) {
                GameListHeader(
                    games = visibleGames,
                    sort = state.sort,
                    sortFocused = zone == StoragePlatformFocusZone.SORT,
                    onCycleSort = viewModel::cycleStoragePlatformGamesSort
                )
            }
            if (visibleGames.isEmpty()) {
                PlatformGamesEmptyState(state)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
                ) {
                    PlatformGameList(
                        games = visibleGames,
                        coverPaths = state.coverPaths,
                        focusedIndex = uiState.focusedIndex,
                        listFocused = zone == StoragePlatformFocusZone.LIST,
                        showPlatform = state.localOnly,
                        onGameTap = viewModel::onStoragePlatformGameTap,
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(if (split) ComponentDefaults.StorageScale.listPaneRatio else 1f)
                    )
                    if (split && focusedGame != null) {
                        StoragePlatformGameDetail(
                            game = focusedGame,
                            focusedStop = state.highlightedCategoryIndex.takeIf { zone == StoragePlatformFocusZone.DETAIL },
                            onStopTap = viewModel::onStoragePlatformDetailTap,
                            onDeleteGroup = { viewModel.requestStoragePlatformCategoryDelete(focusedGame.gameId, it) },
                            onDeleteGame = { viewModel.requestStoragePlatformGameDelete(focusedGame.gameId) },
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1f - ComponentDefaults.StorageScale.listPaneRatio)
                                .background(
                                    LocalArgosyTheme.current.surfaceSunken,
                                    RoundedCornerShape(Dimens.radiusContainer)
                                )
                                .padding(Dimens.spacingMd)
                        )
                    }
                }
            }
        }
        if (!split && focusedGame != null) {
            PlatformGameDetailModal(
                visible = zone == StoragePlatformFocusZone.DETAIL,
                game = focusedGame,
                focusedStop = state.highlightedCategoryIndex,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun PlatformGameDetailModal(
    visible: Boolean,
    game: GameStorageBreakdown,
    focusedStop: Int,
    viewModel: SettingsViewModel
) {
    val handler = remember(viewModel) { detailModalHandler(viewModel) }
    ModalInputEffect(active = visible, handler = handler)
    Modal(
        visible = visible,
        tier = OverlayTier.Takeover,
        fillHeight = true,
        onDismiss = { viewModel.setStoragePlatformFocusZone(StoragePlatformFocusZone.LIST) }
    ) {
        StoragePlatformGameDetail(
            game = game,
            focusedStop = focusedStop,
            onStopTap = viewModel::onStoragePlatformDetailTap,
            onDeleteGroup = { viewModel.requestStoragePlatformCategoryDelete(game.gameId, it) },
            onDeleteGame = { viewModel.requestStoragePlatformGameDelete(game.gameId) },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}

private fun detailModalHandler(viewModel: SettingsViewModel): InputHandler {
    val section = StoragePlatformGamesSectionInput(viewModel)
    return object : InputHandler {
        override fun onUp(): InputResult = section.onUp()
        override fun onDown(): InputResult = section.onDown()
        override fun onLeft(): InputResult = section.onLeft()
        override fun onRight(): InputResult = section.onRight()
        override fun onSecondaryAction(): InputResult = section.onSecondaryAction()
        override fun onConfirm(): InputResult = activateStoragePlatformFocus(viewModel, viewModel.uiState.value)

        override fun onBack(): InputResult {
            viewModel.setStoragePlatformFocusZone(StoragePlatformFocusZone.LIST)
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
    }
}

@StringRes
private fun StorageGameSort.labelRes(): Int = when (this) {
    StorageGameSort.SIZE -> R.string.settings_storage_platform_games_sort_size
    StorageGameSort.TITLE -> R.string.settings_storage_platform_games_sort_title
    StorageGameSort.LEAST_RECENTLY_PLAYED -> R.string.settings_storage_platform_games_sort_least_played
}

@Composable
private fun GameListHeader(
    games: List<GameStorageBreakdown>,
    sort: StorageGameSort,
    sortFocused: Boolean,
    onCycleSort: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val totalBytes = remember(games) { games.sumOf { it.totalBytes } }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = groupedPluralResource(
                R.plurals.settings_storage_platform_games_summary,
                games.size,
                games.size,
                formatBytes(totalBytes)
            ),
            style = LocalArgosyType.current.fact,
            color = theme.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        StorageSortButton(
            value = stringResource(sort.labelRes()),
            focused = sortFocused,
            onClick = onCycleSort
        )
    }
}

@StringRes
private fun StorageLocationFilter.tabLabelRes(): Int = when (this) {
    StorageLocationFilter.ALL -> R.string.settings_storage_local_only_tab_all
    StorageLocationFilter.INTERNAL -> R.string.settings_storage_local_only_tab_internal
    StorageLocationFilter.REMOVABLE -> R.string.settings_storage_local_only_tab_sd_card
    StorageLocationFilter.UNKNOWN -> R.string.settings_storage_local_only_tab_unknown
}

@Composable
private fun LocationFilterTabs(
    selected: StorageLocationFilter,
    focused: Boolean,
    onSelect: (StorageLocationFilter) -> Unit
) {
    val filters = StorageLocationFilter.entries
    val labels = filters.map { stringResource(it.tabLabelRes()) }
    SegmentedControl(
        options = labels,
        selectedIndex = filters.indexOf(selected),
        onSelect = { onSelect(filters[it]) },
        focused = focused,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PlatformGamesEmptyState(state: StoragePlatformGamesState) {
    if (state.isLoading) {
        SettingsRowsSkeleton(label = stringResource(R.string.settings_storage_platform_games_loading))
        return
    }
    StorageEmptyState(
        title = stringResource(R.string.settings_storage_platform_games_empty_title),
        message = if (state.localOnly && state.locationFilter != StorageLocationFilter.ALL) {
            stringResource(R.string.settings_storage_local_only_tab_empty_message)
        } else if (state.showsLocationTabs && state.locationFilter != StorageLocationFilter.ALL) {
            stringResource(R.string.settings_storage_platform_games_tab_empty_message, state.platformName)
        } else if (state.localOnly) {
            stringResource(R.string.settings_storage_local_only_empty_message)
        } else {
            stringResource(R.string.settings_storage_platform_games_empty_message, state.platformName)
        }
    )
}

@Composable
private fun PlatformGameList(
    games: List<GameStorageBreakdown>,
    coverPaths: Map<Long, String?>,
    focusedIndex: Int,
    listFocused: Boolean,
    showPlatform: Boolean,
    onGameTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val touchFocus = LocalSettingsTouchFocus.current
    val context = LocalContext.current
    FocusedScroll(listState = listState, focusedIndex = focusedIndex, isTouchMode = touchFocus.isTouchMode)
    LazyColumn(
        state = listState,
        modifier = modifier.scrollEdgeFade(listState),
        contentPadding = PaddingValues(bottom = LocalNavBarOverlayInset.current),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        itemsIndexed(games, key = { _, game -> game.gameId }) { index, game ->
            val focused = listFocused && index == focusedIndex
            val groups = remember(game.buckets, context) {
                game.buckets.joinToString(GROUP_SEPARATOR) { context.getString(bucketDisplayLabelRes(it.bucket)) }
            }
            SettingsRowTapArea(index) {
                ArgosyRow(
                    focused = focused,
                    restFill = true,
                    minHeight = ComponentDefaults.CategoryTile.minHeight.dp,
                    onClick = { onGameTap(index) }
                ) {
                    ListCover(coverPaths[game.gameId])
                    RowText(
                        label = game.title,
                        supporting = groups,
                        overline = game.platformName.takeIf { showPlatform },
                        focused = focused,
                        supportingStyle = LocalArgosyType.current.fact,
                        labelMaxLines = 1,
                        supportingMaxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    RowValue(text = formatBytes(game.totalBytes), focused = focused)
                }
            }
        }
    }
}

@Composable
private fun ListCover(coverPath: String?) {
    val model = rememberFileImageModel(coverPath)
    val modifier = Modifier
        .size(
            width = ComponentDefaults.StorageScale.listCoverWidth.dp,
            height = ComponentDefaults.StorageScale.listCoverHeight.dp
        )
        .clip(RoundedCornerShape(Dimens.radiusSmall))
        .background(LocalArgosyTheme.current.surfaceOverlay)
    if (model != null) {
        AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier = modifier)
    }
}

private const val GROUP_SEPARATOR = STORAGE_FACT_SEPARATOR
