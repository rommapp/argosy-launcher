package com.nendo.argosy.ui.screens.home.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.cardart.UnnamedCardTitle
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.materialColor
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.gamesview.GamesView
import com.nendo.argosy.ui.gamesview.GamesViewCallbacks
import com.nendo.argosy.ui.gamesview.GamesViewHeaderUi
import com.nendo.argosy.ui.gamesview.GamesViewItem
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.gamebuttons.gameButtonHints
import com.nendo.argosy.ui.gamesview.GamesViewRows
import com.nendo.argosy.ui.gamesview.GamesViewSettingsPanel
import com.nendo.argosy.ui.gamesview.GamesViewState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowFallbackContent
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel
import com.nendo.argosy.ui.screens.home.overview.HomeOverviewPage
import com.nendo.argosy.ui.screens.home.overview.sectionCard
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun HomeGamesSurface(
    uiState: HomeUiState,
    arts: Map<HomeSectionKey, CardArt>,
    viewModel: HomeViewModel,
    dimsArt: Boolean,
    bottomInset: Dp,
    statusWidth: Dp,
    downloadIndicatorFor: (Long) -> GameDownloadIndicator,
    onConfirm: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier
) {
    val controller = viewModel.gamesLayout
    val set = uiState.gamesSet
    val items = remember(set) {
        set.items.mapIndexed { index, item -> GamesViewItem.Game(item.game.toGamesViewGame(), index) }
    }
    val jumpLabels = remember(set) { homeGamesJumpLabels(set) }
    val settings = remember(uiState.gamesConfig, uiState.boxArt3d) {
        uiState.gamesConfig.toGamesViewSettings(uiState.boxArt3d)
    }
    val focusedGame = uiState.focusedGame
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentIndicatorFor by rememberUpdatedState(downloadIndicatorFor)
    val callbacks = remember(viewModel) {
        GamesViewCallbacks(
            onGameClick = { index ->
                controller.navigator.focusGames()
                if (viewModel.focusForTap(index)) currentOnConfirm()
            },
            onGameLongClick = { index ->
                controller.navigator.focusGames()
                viewModel.handleItemLongPress(index)
            },
            onJumpLabelClick = controller::jumpTo,
            onSwitcherClick = { viewModel.nextRow() },
            onViewClick = {},
            onColumnsChange = controller::setLanes,
            onCoverLoadFailed = viewModel::repairCoverImage,
            onMasonryCells = controller::setMasonryCells,
            downloadIndicatorFor = { currentIndicatorFor(it) }
        )
    }
    val row = uiState.currentRow
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (dimsArt) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        materialColor(SurfaceRole.CANVAS).copy(alpha = ComponentDefaults.GamesView.homeArtScrimAlpha)
                    )
            )
        }
        GamesView(
            state = GamesViewState(
                header = GamesViewHeaderUi(
                    title = row.shortLabelRes?.let { stringResource(it) } ?: uiState.shortLabelFor(row),
                    facts = if (uiState.isOverview) {
                        val cards = uiState.currentItems.size
                        groupedPluralResource(R.plurals.home_sections_overview_facts, cards, cards)
                    } else {
                        headerFacts(set)
                    },
                    platformSlug = uiState.currentPlatform?.slug,
                    hasSwitcher = uiState.availableRows.size > 1,
                    hasViewButton = false
                ),
                items = items,
                jumpLabels = jumpLabels,
                currentJumpLabel = focusedGame?.let(::homeGamesJumpLabel).orEmpty(),
                focusedGameIndex = uiState.focusedGameIndex,
                focus = uiState.gamesFocus,
                settings = settings,
                details = focusedGame?.toGamesViewDetails(),
                isLoading = uiState.isPlatformRowLoading,
                showFocus = !uiState.appBarFocused,
                showPlatformBadge = row !is HomeRow.Platform && row != HomeRow.Steam && row != HomeRow.Android,
                scrollTrigger = row.hashCode(),
                coverOverrides = uiState.repairedCoverPaths,
                paneAllowed = !presentationTakesSlotsState(),
                rowHints = gameButtonHints(GameButtonView.HOME, focusedGame?.isFavorite == true)
            ),
            callbacks = callbacks,
            modifier = Modifier.padding(bottom = bottomInset),
            topEndReserved = statusWidth,
            empty = {
                if (uiState.isOverview) {
                    HomeOverviewPage(
                        uiState = uiState,
                        arts = arts,
                        viewModel = viewModel,
                        sidePadding = ComponentDefaults.LibraryLanding.contentPaddingDp.dp,
                        bottomInset = 0.dp,
                        onConfirm = onConfirm,
                        onHold = onHold
                    )
                } else {
                    HomeRowFallbackContent(uiState, onSync = { viewModel.syncFromRomm() })
                }
            }
        )
        val card = uiState.focusedItem as? HomeRowItem.Section
        if (card != null && uiState.gamesFocus.onGames) {
            UnnamedCardTitle(card = uiState.sectionCard(card.section, arts), pageWidth = maxWidth)
        }
    }
}

@Composable
internal fun HomeSettingsPanelHost(uiState: HomeUiState, controller: HomeGamesController) {
    GamesViewSettingsPanel(
        controller = controller.settingsPanel,
        buttons = controller.buttonOverrides,
        title = stringResource(R.string.home_games_settings_title),
        settings = remember(uiState.gamesConfig, uiState.boxArt3d) {
            uiState.gamesConfig.toGamesViewSettings(uiState.boxArt3d)
        },
        offered = if (uiState.layoutKind == HomeLayoutKind.AUTO_GRID) GamesViewRows.HOME else GamesViewRows.BUTTONS_ONLY,
        onChange = controller::writeSettings,
        onDismiss = controller.settingsPanel::close
    )
}

@Composable
private fun headerFacts(set: HomeGamesSet): String {
    val shown = set.items.size
    val count = if (shown < set.total) {
        groupedPluralResource(R.plurals.home_games_header_count_of, set.total, shown, set.total)
    } else {
        groupedPluralResource(R.plurals.home_games_header_count, shown, shown)
    }
    return listOf(count, stringResource(SortOption.LOCAL_AND_RECENT.labelRes))
        .joinToString(stringResource(R.string.gamesview_fact_separator))
}
