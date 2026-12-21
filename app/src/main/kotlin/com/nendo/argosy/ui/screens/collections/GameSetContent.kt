package com.nendo.argosy.ui.screens.collections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.components.ActiveFilterChipRow
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.dualscreen.selectSwapModeState
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.gamebuttons.gameButtonHints
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.gamesview.GamesView
import com.nendo.argosy.ui.gamesview.GamesViewCallbacks
import com.nendo.argosy.ui.gamesview.GamesViewEmptyState
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.gamesview.GamesViewLayout
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.library.FilterCategory
import com.nendo.argosy.ui.screens.library.LibraryFilterDrawer
import com.nendo.argosy.ui.screens.library.chips
import com.nendo.argosy.ui.screens.library.toGamesViewDensity
import com.nendo.argosy.ui.screens.library.toGamesViewItems
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

internal fun GameSetLayout.toGamesViewSettings() = GamesViewSettings(
    layout = if (isListLayout) GamesViewLayout.LIST else GamesViewLayout.GRID,
    density = gridDensity.toGamesViewDensity(),
    showPane = false,
    boxArt3d = boxArt3d
)

data class GameSetLabels(
    @StringRes val loading: Int,
    @StringRes val filteredEmptyTitle: Int,
    @StringRes val filteredEmptyBody: Int,
    @StringRes val filteredEmptyHint: Int
)

@Composable
internal fun GameSetGames(
    listing: GameSetListing,
    layout: GameSetLayout,
    filter: GameSetFilterUi,
    focus: GamesViewFocus,
    focusedIndex: Int,
    isFocusShown: Boolean,
    scrollTrigger: Int,
    labels: GameSetLabels,
    downloadIndicators: Map<Long, GameDownloadIndicator>,
    onColumnsChange: (Int) -> Unit,
    onItemClick: (Int) -> Unit,
    onItemLongClick: (Int) -> Unit,
    onSectionClick: (String) -> Unit,
    emptyContent: @Composable () -> Unit
) {
    val games = listing.listing.games
    when {
        !listing.isLoaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(labels.loading),
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
        listing.totalCount == 0 -> emptyContent()
        games.isEmpty() -> GamesViewEmptyState(
            title = stringResource(labels.filteredEmptyTitle),
            body = stringResource(
                labels.filteredEmptyBody,
                filter.panel.activeFilters.summary(LocalContext.current)
            )
        )
        else -> {
            val items = remember(listing.listing.gridItems) { listing.listing.gridItems.toGamesViewItems() }
            val currentIndicators by rememberUpdatedState(downloadIndicators)
            val currentOnItemClick by rememberUpdatedState(onItemClick)
            val currentOnItemLongClick by rememberUpdatedState(onItemLongClick)
            val currentOnSectionClick by rememberUpdatedState(onSectionClick)
            val currentOnColumnsChange by rememberUpdatedState(onColumnsChange)
            val callbacks = remember {
                GamesViewCallbacks(
                    onGameClick = { currentOnItemClick(it) },
                    onGameLongClick = { currentOnItemLongClick(it) },
                    onJumpLabelClick = { currentOnSectionClick(it) },
                    onSwitcherClick = {},
                    onViewClick = {},
                    onColumnsChange = { currentOnColumnsChange(it) },
                    downloadIndicatorFor = { currentIndicators[it] ?: GameDownloadIndicator.NONE }
                )
            }
            GamesView(
                state = GamesViewState(
                    header = null,
                    items = items,
                    jumpLabels = listing.listing.sectionLabels,
                    currentJumpLabel = listing.listing.sectionLabelForGameIndex(focusedIndex),
                    focusedGameIndex = focusedIndex,
                    focus = focus,
                    settings = layout.toGamesViewSettings(),
                    showFocus = isFocusShown,
                    showPlatformBadge = true,
                    scrollTrigger = scrollTrigger,
                    rowHints = gameButtonHints(
                        GameButtonView.COLLECTIONS,
                        games.getOrNull(focusedIndex)?.isFavorite == true
                    )
                ),
                callbacks = callbacks
            )
        }
    }
}

@Composable
internal fun GameSetHints(
    coverFocused: Boolean,
    focusedIsFavorite: Boolean,
    @StringRes swapScreens: Int,
    @StringRes holdSwapScreens: Int
) {
    val onTap = LocalHintTapDispatch.current
    val label = when (selectSwapModeState()) {
        SelectSwapMode.TAP -> swapScreens
        SelectSwapMode.HOLD -> holdSwapScreens
        null -> null
    }
    FooterHints(
        hints = label?.let { listOf(InputButton.SELECT to stringResource(it)) }.orEmpty() +
            if (coverFocused) cornerGameButtonHints(GameButtonView.COLLECTIONS, focusedIsFavorite) else emptyList(),
        onHintClick = { button ->
            if (button == InputButton.SELECT) DualScreenManagerHolder.instance?.swapRoles() else onTap?.invoke(button)
        }
    )
}

@Composable
internal fun GameSetFilterChips(filter: GameSetFilterUi, label: String, modifier: Modifier = Modifier) {
    val chips = remember(filter.panel.activeFilters) { filter.panel.activeFilters.chips }
    ActiveFilterChipRow(label = label, chips = chips, modifier = modifier)
}

@Composable
internal fun GameSetFilterHost(
    filter: GameSetFilterUi,
    keyboardLabel: String,
    keyboardSubmitLabel: String,
    onDismiss: () -> Unit,
    onCategorySelect: (FilterCategory) -> Unit,
    onOptionSelect: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFieldTap: () -> Unit,
    onCloseKeyboard: () -> Unit,
    onReset: () -> Unit,
    onClearAll: () -> Unit
) {
    val searchFieldFocus = remember { FocusRequester() }
    ControllerKeyboardSession(
        open = filter.isSearchKeyboardOpen && filter.showFilterMenu &&
            filter.panel.currentFilterCategory == FilterCategory.SEARCH,
        label = keyboardLabel,
        text = filter.panel.activeFilters.searchQuery,
        onTextChange = onSearchQueryChange,
        onSubmit = onCloseKeyboard,
        onClose = onCloseKeyboard,
        submitLabel = keyboardSubmitLabel,
        onSystemKeyboard = {
            onCloseKeyboard()
            searchFieldFocus.requestFocus()
        }
    )
    LibraryFilterDrawer(
        visible = filter.showFilterMenu,
        panel = filter.panel,
        searchFieldFocus = searchFieldFocus,
        onDismiss = onDismiss,
        onCategorySelect = onCategorySelect,
        onOptionSelect = onOptionSelect,
        onSearchQueryChange = onSearchQueryChange,
        onSearchFieldFocused = onCloseKeyboard,
        onSearchFieldTap = onSearchFieldTap,
        onReset = onReset,
        onClearAll = onClearAll
    )
}
