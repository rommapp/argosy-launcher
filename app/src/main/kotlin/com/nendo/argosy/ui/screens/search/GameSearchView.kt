package com.nendo.argosy.ui.screens.search

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.gamesview.GamesView
import com.nendo.argosy.ui.gamesview.GamesViewCallbacks
import com.nendo.argosy.ui.gamesview.GamesViewDetails
import com.nendo.argosy.ui.gamesview.GamesViewGame
import com.nendo.argosy.ui.gamesview.GamesViewItem
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewState
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private val GAME_SEARCH_SETTINGS = GamesViewSettings()

/**
 * One remembered query in the row under the search field. [countLabel] is how many games it
 * found, where the host knows.
 */
data class GameSearchRecent(val query: String, val countLabel: String? = null)

/**
 * Everything game search draws: the field, the row of [recents], the cover grid and the pane.
 * [focusedRecent] and [focusedGame] are -1 while focus is elsewhere. [gamesHeading] names the
 * games while they are not results, and [fieldReadOnly] is a field the host opens typing from.
 */
data class GameSearchViewState(
    val query: String = "",
    val placeholder: String = "",
    val countLabel: String? = null,
    val isSearching: Boolean = false,
    val fieldFocused: Boolean = false,
    val fieldReadOnly: Boolean = false,
    val recentsHeading: String = "",
    val recents: List<GameSearchRecent> = emptyList(),
    val focusedRecent: Int = -1,
    val gamesHeading: String? = null,
    val games: List<GamesViewGame> = emptyList(),
    val focusedGame: Int = -1,
    val details: GamesViewDetails? = null,
    val showFocus: Boolean = true,
    val paneAllowed: Boolean = true,
    val emptyMessage: String? = null
)

/**
 * The game search callbacks. A host passes a remembered instance.
 */
class GameSearchCallbacks(
    val onFieldClick: () -> Unit,
    val onRecentClick: (Int) -> Unit,
    val onGameClick: (Int) -> Unit,
    val onGameLongClick: (Int) -> Unit,
    val onColumnsChange: (Int) -> Unit,
    val onQueryChange: (String) -> Unit = {},
    val onFieldFocused: () -> Unit = {},
    val onTouchDown: () -> Unit = {},
    val downloadIndicatorFor: (Long) -> GameDownloadIndicator = { GameDownloadIndicator.NONE }
)

fun gameSearchFixedColumns(paneAllowed: Boolean): Int? =
    if (paneAllowed) ComponentDefaults.GameSearch.columns else null

/**
 * Game search on the shared games view, for the Search screen and the L3 menu's Search tab.
 * [fieldFocusRequester] hands the field to the system keyboard.
 */
@Composable
fun GameSearchView(
    state: GameSearchViewState,
    callbacks: GameSearchCallbacks,
    modifier: Modifier = Modifier,
    fieldFocusRequester: FocusRequester? = null
) {
    val items = remember(state.games) {
        state.games.mapIndexed { index, game -> GamesViewItem.Game(game, index) }
    }
    val gamesCallbacks = remember(callbacks) {
        GamesViewCallbacks(
            onGameClick = callbacks.onGameClick,
            onGameLongClick = callbacks.onGameLongClick,
            onJumpLabelClick = {},
            onSwitcherClick = {},
            onViewClick = {},
            onColumnsChange = callbacks.onColumnsChange,
            onTouchDown = callbacks.onTouchDown,
            downloadIndicatorFor = callbacks.downloadIndicatorFor
        )
    }
    val short = isShortScreen()
    GamesView(
        state = GamesViewState(
            header = null,
            items = items,
            focusedGameIndex = state.focusedGame,
            settings = GAME_SEARCH_SETTINGS,
            details = state.details,
            showFocus = state.showFocus && state.focusedGame >= 0,
            paneAllowed = state.paneAllowed,
            fixedColumns = gameSearchFixedColumns(state.paneAllowed && !short),
            tileCaptions = true,
            paneCover = !short
        ),
        callbacks = gamesCallbacks,
        modifier = modifier,
        contentHeader = { GameSearchHeader(state, callbacks, fieldFocusRequester) },
        empty = { state.emptyMessage?.let { GameSearchMessage(it) } }
    )
}

@Composable
private fun GameSearchHeader(
    state: GameSearchViewState,
    callbacks: GameSearchCallbacks,
    fieldFocusRequester: FocusRequester?
) {
    val inset = ComponentDefaults.GamesView.contentPaddingDp.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = inset, end = inset, top = inset),
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.GameSearch.fieldGapDp.dp)
    ) {
        ControllerKeyboardTapTarget(onTap = callbacks.onFieldClick, modifier = Modifier.fillMaxWidth()) {
            ArgosyTextField(
                value = state.query,
                onValueChange = callbacks.onQueryChange,
                focused = state.showFocus && state.fieldFocused,
                readOnly = state.fieldReadOnly,
                placeholder = state.placeholder,
                leadingIcon = Icons.Default.Search,
                trailing = { GameSearchFieldTrailing(state) },
                focusRequester = fieldFocusRequester,
                onFocusChanged = { if (it.isFocused) callbacks.onFieldFocused() }
            )
        }
        if (state.recents.isNotEmpty()) {
            GroupHeader(title = state.recentsHeading, inset = false)
            GameSearchRecents(
                recents = state.recents,
                focusedIndex = if (state.showFocus) state.focusedRecent else -1,
                onClick = callbacks.onRecentClick
            )
        }
        if (state.gamesHeading != null && state.games.isNotEmpty()) {
            GroupHeader(title = state.gamesHeading, inset = false)
        }
    }
}

@Composable
private fun GameSearchFieldTrailing(state: GameSearchViewState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        if (state.isSearching) BusyIndicator(modifier = Modifier.size(Dimens.iconSm))
        if (state.countLabel != null) {
            Text(
                text = state.countLabel,
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GameSearchRecents(
    recents: List<GameSearchRecent>,
    focusedIndex: Int,
    onClick: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex) {
        if (focusedIndex in recents.indices) listState.animateScrollToItemCentered(focusedIndex, reduced)
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.GameSearch.recentChipGapDp.dp),
        modifier = Modifier
            .fillMaxWidth()
            .scrollEdgeFade(listState, orientation = Orientation.Horizontal)
    ) {
        itemsIndexed(recents, key = { _, recent -> recent.query }) { index, recent ->
            GameSearchRecentChip(
                recent = recent,
                focused = index == focusedIndex,
                onClick = { onClick(index) }
            )
        }
    }
}

@Composable
private fun GameSearchRecentChip(recent: GameSearchRecent, focused: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .heightIn(min = Dimens.menuRowHeight)
            .widthIn(max = ComponentDefaults.GameSearch.recentChipMaxWidthDp.dp)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = rowPaddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        RowIcon(icon = Icons.Default.History, focused = focused, size = Dimens.iconSm)
        Text(
            text = recent.query,
            style = LocalArgosyType.current.body,
            color = rowLabelColor(focused),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (recent.countLabel != null) {
            Text(
                text = recent.countLabel,
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GameSearchMessage(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingXl),
        contentAlignment = Alignment.TopCenter
    ) {
        Text(
            text = message,
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}
