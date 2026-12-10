package com.nendo.argosy.ui.quickmenu.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.GameListDetails
import com.nendo.argosy.ui.gamesview.GamesViewDetails
import com.nendo.argosy.ui.gamesview.GamesViewGame
import com.nendo.argosy.ui.quickmenu.QuickMenuGameUi
import com.nendo.argosy.ui.quickmenu.SEARCH_FIELD_INDEX
import com.nendo.argosy.ui.quickmenu.SearchResultsPreview
import com.nendo.argosy.ui.quickmenu.SearchTabState
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.search.GameSearchCallbacks
import com.nendo.argosy.ui.screens.search.GameSearchRecent
import com.nendo.argosy.ui.screens.search.GameSearchView
import com.nendo.argosy.ui.screens.search.GameSearchViewState
import com.nendo.argosy.ui.screens.search.gameSearchStops

/**
 * What the Search tab hands the shared game search view. [games] is the grid: the recently added
 * games, or the results of the focused recent search, which take taps and no focus. [query] is
 * the focused recent search's, shown in the field.
 */
data class QuickMenuSearchShown(
    val query: String,
    val games: List<QuickMenuGameUi>,
    val gamesFocusable: Boolean,
    val isSearching: Boolean,
    val resultCount: Int?,
    val fieldFocused: Boolean,
    val focusedRecent: Int,
    val focusedGame: Int
)

/**
 * Maps the Search tab's [focusIndex], where 0 is the field, onto the game search view.
 */
fun quickMenuSearchShown(search: SearchTabState, results: SearchResultsPreview?, focusIndex: Int): QuickMenuSearchShown {
    val recentCount = if (search.showsRecentlyAdded) 0 else search.recentSearches.size
    val stops = gameSearchStops(focusIndex - 1, recentCount)
    val focusedQuery = search.recentSearches.getOrNull(stops.focusedRecent)?.query
    val preview = results?.takeIf { focusedQuery != null && it.query == focusedQuery }
    return QuickMenuSearchShown(
        query = focusedQuery.orEmpty(),
        games = if (search.showsRecentlyAdded) search.recentlyAdded else preview?.games.orEmpty(),
        gamesFocusable = search.showsRecentlyAdded,
        isSearching = preview != null && preview.games == null,
        resultCount = preview?.games?.size,
        fieldFocused = stops.fieldFocused,
        focusedRecent = stops.focusedRecent,
        focusedGame = if (search.showsRecentlyAdded) stops.focusedGame else -1
    )
}

/**
 * The Search tab on the shared game search view: the field that opens Search, the recent searches
 * with the focused one's results as covers, or the newest games when nothing was searched.
 * [focusIndex] 0 is the field.
 */
@Composable
fun QuickMenuSearchContent(
    search: SearchTabState,
    results: SearchResultsPreview?,
    paneAllowed: Boolean,
    focusIndex: Int,
    showCursor: Boolean,
    downloadIndicators: Map<Long, GameDownloadIndicator>,
    onStopTap: (Int) -> Unit,
    onGameLongPress: (Int) -> Unit,
    onResultTap: (Long) -> Unit,
    onColumnsChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val shown = remember(search, results, focusIndex) { quickMenuSearchShown(search, results, focusIndex) }
    val currentShown = rememberUpdatedState(shown)
    val currentIndicators = rememberUpdatedState(downloadIndicators)
    val callbacks = remember(onStopTap, onGameLongPress, onResultTap, onColumnsChange) {
        GameSearchCallbacks(
            onFieldClick = { onStopTap(SEARCH_FIELD_INDEX) },
            onRecentClick = { index -> onStopTap(index + 1) },
            onGameClick = { index ->
                val now = currentShown.value
                if (now.gamesFocusable) onStopTap(index + 1) else now.games.getOrNull(index)?.let { onResultTap(it.id) }
            },
            onGameLongClick = { index -> if (currentShown.value.gamesFocusable) onGameLongPress(index + 1) },
            onColumnsChange = onColumnsChange,
            downloadIndicatorFor = { currentIndicators.value[it] ?: GameDownloadIndicator.NONE }
        )
    }
    val focusedGame = shown.games.getOrNull(shown.focusedGame)
    GameSearchView(
        state = GameSearchViewState(
            query = shown.query,
            placeholder = stringResource(R.string.ui_quick_menu_search_field),
            countLabel = shown.resultCount?.let {
                pluralStringResource(R.plurals.ui_quick_menu_search_result_count, it, it)
            },
            isSearching = shown.isSearching,
            fieldFocused = shown.fieldFocused,
            fieldReadOnly = true,
            recentsHeading = stringResource(R.string.ui_quick_menu_search_recent_heading),
            recents = if (search.showsRecentlyAdded) {
                emptyList()
            } else {
                search.recentSearches.map { entry ->
                    GameSearchRecent(
                        query = entry.query,
                        countLabel = pluralStringResource(
                            R.plurals.ui_quick_menu_search_result_count,
                            entry.resultCount,
                            entry.resultCount
                        )
                    )
                }
            },
            focusedRecent = shown.focusedRecent,
            gamesHeading = if (search.showsRecentlyAdded) {
                stringResource(R.string.ui_quick_menu_search_recently_added_heading)
            } else {
                null
            },
            games = remember(shown.games) { shown.games.map { it.toGamesViewGame() } },
            focusedGame = shown.focusedGame,
            details = focusedGame?.let {
                GamesViewDetails(gameId = it.id, description = it.description, developer = it.developer)
            },
            showFocus = showCursor,
            paneAllowed = paneAllowed
        ),
        callbacks = callbacks,
        modifier = modifier.fillMaxSize()
    )
}

internal fun QuickMenuGameUi.toGamesViewGame(): GamesViewGame = GamesViewGame(
    id = id,
    title = title,
    platformId = platformId,
    platformSlug = platformSlug,
    platformName = platformName.orEmpty(),
    coverPath = coverPath,
    isFavorite = isFavorite,
    isDownloaded = isDownloaded,
    needsInstall = needsInstall,
    details = GameListDetails(
        releaseYear = year,
        genre = genre,
        rating = rating,
        playTimeMinutes = playTimeMinutes,
        lastPlayedEpochMilli = lastPlayed?.toEpochMilli()
    )
)
