package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The games of one set: header, jump list, grid or list, and the read-only pane. [empty] is
 * drawn in place of an empty set. The host drives [GamesViewState.focus] through a
 * [GamesViewNavigator]. On a horizontal grid [GamesViewCallbacks.onColumnsChange] reports rows.
 * [topEndReserved] is the top-end width the host draws over; the header and top title clear it.
 * [contentHeader] sits above the games, beside the pane.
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

        val headerTitleRoom = maxWidth * tokens.topTitleInsetStartRatio - tokens.headerInsetStartDp.dp
        val showsTopTitle = header != null && state.paneAllowed && !paneShown && !state.settings.isList &&
            focusedGame != null && state.items.isNotEmpty() &&
            headerTitleRoom >= tokens.topTitleHeaderMinWidthDp.dp
        if (showsTopTitle && focusedGame != null) {
            GamesViewTopTitle(
                game = focusedGame,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = maxWidth * tokens.topTitleInsetStartRatio,
                        end = maxOf(maxWidth * tokens.topTitleInsetEndRatio, topEndReserved),
                        top = tokens.headerInsetTopDp.dp
                    )
                    .fillMaxWidth()
            )
        }

        if (header != null) {
            GamesViewHeader(
                header = header,
                focus = state.focus,
                titleMaxWidth = if (showsTopTitle) {
                    headerTitleRoom
                } else {
                    Dp.Unspecified
                },
                onSwitcherClick = callbacks.onSwitcherClick,
                onActionClick = callbacks.onActionClick,
                onViewClick = callbacks.onViewClick,
                onBack = callbacks.onBack,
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
    onSwitcherClick: () -> Unit,
    onActionClick: () -> Unit,
    onViewClick: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GamesView
    val context = LocalContext.current
    val iconUri = remember(header.platformSlug) {
        header.platformSlug?.takeIf { it.isNotBlank() }?.let { PlatformIconAssets.resolveAssetUri(context, it) }
    }
    val switcherShape = RoundedCornerShape(Dimens.radiusControl)
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        if (onBack != null) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.gamesview_header_back),
                onClick = onBack
            )
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .widthIn(max = titleMaxWidth)
                    .argosyFocusIndicators(
                        focused = focus.region == GamesViewRegion.SWITCHER,
                        indicators = FocusIndicators.ListRow,
                        shape = switcherShape
                    )
                    .clip(switcherShape)
                    .clickableNoFocus(enabled = header.hasSwitcher, onClick = onSwitcherClick)
                    .padding(horizontal = Dimens.spacingXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                if (iconUri != null) {
                    AsyncImage(
                        model = iconUri,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(tokens.headerIconDp.dp)
                    )
                }
                Text(
                    text = header.title,
                    style = type.screenTitle,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (header.hasSwitcher) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = theme.textSecondary,
                        modifier = Modifier.size(Dimens.iconSm)
                    )
                }
            }
            Row(
                modifier = Modifier.widthIn(max = titleMaxWidth).padding(start = Dimens.spacingXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = header.facts,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                header.chips.forEach { chip -> GamesViewChip(text = chip) }
            }
        }
        header.action?.let { action ->
            GamesViewHeaderActionButton(
                action = action,
                focused = focus.region == GamesViewRegion.ACTION_BUTTON,
                onClick = onActionClick
            )
            if (header.hasViewButton) Spacer(modifier = Modifier.width(Dimens.spacingSm))
        }
        if (header.hasViewButton) {
            GamesViewViewButton(focused = focus.region == GamesViewRegion.VIEW_BUTTON, onClick = onViewClick)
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
private fun GamesViewChip(text: String) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GamesView
    Box(
        modifier = Modifier
            .background(
                theme.accent.copy(alpha = tokens.chipFillAlpha),
                RoundedCornerShape(Dimens.radiusSmall)
            )
            .padding(
                horizontal = tokens.chipPaddingHorizontalDp.dp,
                vertical = tokens.chipPaddingVerticalDp.dp
            )
    ) {
        Text(
            text = text,
            style = LocalArgosyType.current.caption,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GamesViewTopTitle(game: GamesViewGame, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = game.title,
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = gamesViewMetaLine(game),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun gamesViewMetaLine(game: GamesViewGame): String =
    listOfNotNull(
        game.platformName.takeIf { it.isNotBlank() },
        game.details.releaseYear?.toString(),
        game.details.genre
    ).joinToString(stringResource(R.string.gamesview_fact_separator))
