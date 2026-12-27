package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The games of one set. The host drives [GamesViewState.focus] through a [GamesViewNavigator].
 * On a horizontal grid [GamesViewCallbacks.onColumnsChange] reports rows. [topEndReserved] is
 * the top-end width the host draws over; the header and top title clear it.
 */
@Composable
fun GamesView(
    state: GamesViewState,
    callbacks: GamesViewCallbacks,
    modifier: Modifier = Modifier,
    topEndReserved: Dp = 0.dp,
    contentHeader: @Composable () -> Unit = {},
    empty: @Composable () -> Unit = {}
) {
    val tokens = ComponentDefaults.GamesView
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val jumpShown = state.jumpLabels.size >= GAMES_VIEW_MIN_JUMP_LABELS && state.items.isNotEmpty()
        val jumpWidth = gamesViewJumpListWidth(state.jumpLabels)
        val contentStart = if (jumpShown) {
            tokens.jumpListInsetStartDp.dp + jumpWidth + Dimens.spacingSm
        } else {
            tokens.edgeInsetDp.dp
        }
        val paneEnd = maxWidth * tokens.paneWidthRatio
        val listCrowdedByPane = state.settings.isList &&
            maxWidth - contentStart - paneEnd - tokens.contentPaddingDp.dp * 2 < gamesViewListMinWidth()
        val paneShown = state.showsPane && !listCrowdedByPane
        val contentEnd = if (paneShown) paneEnd else tokens.edgeInsetDp.dp
        val contentWidth = maxWidth - contentStart - contentEnd - tokens.contentPaddingDp.dp * 2
        val columns = when {
            state.settings.isList -> 1
            state.settings.isHorizontal -> state.settings.density.horizontalRows()
            state.fixedColumns != null -> state.fixedColumns.coerceAtLeast(1)
            else -> gamesViewColumns(
                contentWidthDp = contentWidth.value,
                coverWidthDp = state.settings.density.coverWidthDp(),
                gapDp = tokens.gridGapDp,
                minColumns = tokens.minColumns
            )
        }
        LaunchedEffect(columns) { callbacks.onColumnsChange(columns) }
        val header = state.header
        val contentTop = if (header != null) tokens.contentTopDp.dp else 0.dp
        val sideTop = if (header != null) tokens.paneTopDp.dp else tokens.contentPaddingDp.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = contentStart, top = contentTop, end = contentEnd)
        ) {
            contentHeader()
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when {
                    state.isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        BusyIndicator()
                    }
                    state.items.isEmpty() -> empty()
                    else -> GamesViewContent(state = state, callbacks = callbacks, columns = columns)
                }
            }
        }

        if (jumpShown) {
            GamesViewJumpList(
                labels = state.jumpLabels,
                currentLabel = state.currentJumpLabel,
                focusedIndex = state.focus.jumpIndex.takeIf { state.focus.region == GamesViewRegion.JUMP_LIST },
                onLabelClick = callbacks.onJumpLabelClick,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = tokens.jumpListInsetStartDp.dp,
                        top = sideTop,
                        bottom = tokens.jumpListInsetBottomDp.dp
                    )
                    .width(jumpWidth)
                    .fillMaxHeight()
            )
        }

        val focusedGame = state.focusedGame
        if (paneShown && focusedGame != null && state.items.isNotEmpty()) {
            GamesViewPane(
                game = focusedGame,
                details = state.details?.takeIf { it.gameId == focusedGame.id },
                isList = state.settings.isList,
                downloadIndicator = callbacks.downloadIndicatorFor(focusedGame.id),
                showCover = state.paneCover,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = sideTop,
                        end = tokens.paneInsetEndDp.dp,
                        bottom = tokens.paneBottomDp.dp
                    )
                    .width(maxWidth * tokens.paneWidthRatio - tokens.paneGapDp.dp - tokens.paneInsetEndDp.dp)
                    .fillMaxHeight()
            )
        }

        val setTitleRoom = gamesViewSetTitleRoom(maxWidth).takeIf {
            header != null && state.paneAllowed && !paneShown && !state.settings.isList &&
                focusedGame != null && state.items.isNotEmpty()
        }
        var buttonsWidthPx by remember { mutableIntStateOf(0) }
        val buttonsEnd = with(LocalDensity.current) { buttonsWidthPx.toDp() } +
            tokens.headerInsetStartDp.dp + Dimens.spacingSm
        if (setTitleRoom != null && focusedGame != null) {
            GamesViewTopTitle(
                title = focusedGame.title,
                facts = gamesViewMetaLine(focusedGame),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = maxWidth * tokens.topTitleInsetStartRatio,
                        end = maxOf(maxWidth * tokens.topTitleInsetEndRatio, topEndReserved, buttonsEnd),
                        top = tokens.headerInsetTopDp.dp
                    )
                    .fillMaxWidth()
            )
        }

        if (header != null) {
            GamesViewHeader(
                header = header,
                focus = state.focus,
                titleMaxWidth = setTitleRoom ?: Dp.Unspecified,
                filtersLabelled = setTitleRoom == null && maxWidth >= tokens.filterLabelsMinWidthDp.dp,
                callbacks = callbacks,
                onButtonsWidth = { buttonsWidthPx = it },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(
                        start = tokens.headerInsetStartDp.dp,
                        top = tokens.headerInsetTopDp.dp,
                        end = maxOf(tokens.headerInsetStartDp.dp, topEndReserved)
                    )
            )
        }
    }
}

@Composable
private fun GamesViewHeader(
    header: GamesViewHeaderUi,
    focus: GamesViewFocus,
    titleMaxWidth: Dp,
    filtersLabelled: Boolean,
    callbacks: GamesViewCallbacks,
    onButtonsWidth: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        if (callbacks.onBack != null) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.gamesview_header_back),
                onClick = callbacks.onBack
            )
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
        }
        GamesViewSetTitle(
            header = header,
            focused = focus.region == GamesViewRegion.SWITCHER,
            maxWidth = titleMaxWidth,
            onSwitcherClick = callbacks.onSwitcherClick,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier.onSizeChanged { onButtonsWidth(it.width) },
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            header.filters?.let { filters ->
                GamesViewFilterButtons(
                    filters = filters,
                    focusedRegion = focus.region,
                    labelled = filtersLabelled,
                    onSearchClick = callbacks.onSearchClick,
                    onFilterClick = callbacks.onFilterClick
                )
            }
            header.action?.let { action ->
                GamesViewHeaderActionButton(
                    action = action,
                    focused = focus.region == GamesViewRegion.ACTION_BUTTON,
                    onClick = callbacks.onActionClick
                )
            }
            if (header.hasViewButton) {
                GamesViewViewButton(
                    focused = focus.region == GamesViewRegion.VIEW_BUTTON,
                    onClick = callbacks.onViewClick
                )
            }
        }
    }
}

@Composable
fun GamesViewViewButton(focused: Boolean, onClick: () -> Unit) {
    ActionButton(
        label = stringResource(R.string.gamesview_view_button),
        onClick = onClick,
        focused = focused,
        icon = Icons.Default.Tune
    )
}

@Composable
fun GamesViewHeaderActionButton(action: GamesViewHeaderAction, focused: Boolean, onClick: () -> Unit) {
    ActionButton(label = action.label, onClick = onClick, focused = focused, icon = action.icon)
}

@Composable
internal fun gamesViewMetaLine(game: GamesViewGame): String =
    listOfNotNull(
        game.platformName.takeIf { it.isNotBlank() },
        game.details.releaseYear?.toString(),
        game.details.genre
    ).joinToString(stringResource(R.string.gamesview_fact_separator))
