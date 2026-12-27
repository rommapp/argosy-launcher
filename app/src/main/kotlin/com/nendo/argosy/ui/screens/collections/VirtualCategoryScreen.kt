package com.nendo.argosy.ui.screens.collections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.ReportCoverGlowFocus
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.components.LetterJumpOverlay
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.gamesview.GamesViewHeaderAction
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.LocalOpenSearch
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.collections.dialogs.CollectionOptionsModal
import com.nendo.argosy.ui.screens.common.PlayGameRoute
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val CATEGORY_LABELS = GameSetLabels(
    loading = R.string.collections_category_loading,
    filteredEmptyTitle = R.string.collections_category_empty_filtered_title,
    filteredEmptyBody = R.string.collections_category_empty_filtered_body,
    filteredEmptyHint = R.string.collections_category_empty_filtered_hint
)

@Composable
fun VirtualCategoryScreen(
    onBack: () -> Unit,
    onGameClick: (Long) -> Unit,
    onGamePlay: PlayGameRoute,
    viewModel: VirtualCategoryViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val openSearch = LocalOpenSearch.current
    val hooks = remember(onGameClick, onGamePlay, openSearch) {
        viewModel.gameHooks(onGameClick, onGamePlay, onSearch = { openSearch(null) })
    }
    val inputHandler = remember(onBack, hooks) { viewModel.createInputHandler(onBack = onBack, hooks = hooks) }

    LaunchedEffect(viewModel) { viewModel.followFocusLeds() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_VIRTUAL_BROWSER)
                viewModel.republishCompanionDetail()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_VIRTUAL_BROWSER)
        viewModel.republishCompanionDetail()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val gameMenu by viewModel.gameActions.menu.collectAsState()
    val downloadAllConfirmVisible by viewModel.downloadAllConfirmVisible.collectAsState()
    val downloadIndicators by viewModel.downloadIndicators.collectAsState()
    ReportCoverGlowFocus(gameId = uiState.focusedGame?.id, coverPath = uiState.focusedGame?.coverPath)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GameSetHeader(
                title = uiState.categoryName,
                facts = groupedPluralResource(
                    R.plurals.collections_category_header_game_count,
                    uiState.games.size,
                    uiState.games.size
                ),
                backDescription = stringResource(R.string.collections_category_back_description),
                searchDescription = stringResource(R.string.collections_category_search_description),
                onBack = onBack,
                onSearchOpen = { viewModel.browser.openSearchPanel() },
                onViewClick = { viewModel.gameActions.openViewSettings() },
                focusedStop = uiState.gamesFocus.region.takeUnless { uiState.showOptionsModal },
                action = GamesViewHeaderAction(
                    label = stringResource(R.string.collections_category_header_button),
                    icon = Icons.Default.MoreHoriz
                ),
                onActionClick = viewModel::showOptionsModal
            )
            GameSetFilterChips(
                filter = uiState.filter,
                label = stringResource(R.string.collections_category_active_filters_label),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ComponentDefaults.GamesView.headerInsetStartDp.dp,
                        vertical = Dimens.spacingXs
                    )
            )
            GameSetGames(
                listing = uiState.listing,
                layout = uiState.layout,
                filter = uiState.filter,
                focus = uiState.gamesFocus,
                focusedIndex = uiState.focusedIndex,
                isFocusShown = !uiState.showOptionsModal && gameMenu == null,
                scrollTrigger = uiState.scrollTrigger,
                labels = CATEGORY_LABELS,
                downloadIndicators = downloadIndicators,
                onColumnsChange = viewModel.browser::updateGridColumns,
                onItemClick = { viewModel.handleItemTap(it, hooks) },
                onItemLongClick = { viewModel.handleGameLongPress(it, hooks) },
                onSectionClick = { viewModel.jumpToSection(it) },
                emptyContent = {
                    GameSetEmpty(
                        icon = Icons.Default.Category,
                        title = stringResource(R.string.collections_category_empty_title)
                    )
                }
            )
        }

        GameSetHints(
            coverFocused = uiState.listing.listing.games.isNotEmpty() && uiState.gamesFocus.onGames &&
                !uiState.layout.isListLayout,
            focusedIsFavorite = uiState.focusedGame?.isFavorite == true,
            swapScreens = R.string.collections_category_hint_swap_screens,
            holdSwapScreens = R.string.collections_category_hint_hold_swap_screens
        )

        LetterJumpOverlay(letter = uiState.overlayLetter, visible = uiState.showLetterOverlay)

        GameSetFilterHost(
            filter = uiState.filter,
            keyboardLabel = stringResource(R.string.collections_category_search_placeholder, uiState.categoryName),
            keyboardSubmitLabel = stringResource(R.string.collections_category_keyboard_submit),
            onDismiss = { viewModel.browser.toggleFilterMenu() },
            onCategorySelect = { viewModel.browser.setFilterCategory(it) },
            onOptionSelect = { viewModel.browser.selectFilterOption(it) },
            onSearchQueryChange = { viewModel.browser.updateSearchQuery(it) },
            onSearchFieldTap = { viewModel.browser.openSearchKeyboard() },
            onCloseKeyboard = { viewModel.browser.closeSearchKeyboard() },
            onReset = { viewModel.browser.clearCurrentCategoryFilters() },
            onClearAll = { viewModel.browser.clearAllFilters() }
        )

        ArgosyConfirmModalHost(
            visible = downloadAllConfirmVisible,
            title = stringResource(R.string.collections_category_downloadall_confirm_title),
            message = pluralStringResource(
                R.plurals.collections_category_downloadall_confirm_message,
                uiState.downloadableGamesCount,
                uiState.downloadableGamesCount
            ),
            confirmLabel = stringResource(R.string.collections_category_downloadall_confirm_action),
            onConfirm = viewModel::confirmDownloadAll,
            onDismiss = viewModel::dismissDownloadAllConfirm
        )

        DownloadAllModal(
            visible = uiState.downloadAllProgress.isActive,
            currentIndex = uiState.downloadAllProgress.currentIndex,
            totalCount = uiState.downloadAllProgress.totalCount
        )
    }

    if (uiState.showOptionsModal) {
        CollectionOptionsModal(
            collectionName = uiState.categoryName,
            focusIndex = uiState.optionsModalFocusIndex,
            onOptionSelect = { option -> viewModel.selectOption(option) },
            onDismiss = { viewModel.hideOptionsModal() },
            rows = uiState.optionRows,
            downloadableCount = uiState.downloadableGamesCount,
            isPinned = uiState.isPinned
        )
    }

    GameSetGameHosts(actions = viewModel.gameActions, hooks = hooks, layout = uiState.layout)
}

@Composable
private fun DownloadAllModal(
    visible: Boolean,
    currentIndex: Int,
    totalCount: Int
) {
    Modal(
        title = stringResource(R.string.collections_category_downloadall_title),
        visible = visible,
        centered = true
    ) {
        Text(
            text = pluralStringResource(
                R.plurals.collections_category_downloadall_progress,
                totalCount,
                currentIndex,
                totalCount
            ),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        ArgosyProgressBar(progress = if (totalCount > 0) currentIndex.toFloat() / totalCount else 0f)
    }
}
