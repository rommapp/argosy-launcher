package com.nendo.argosy.ui.screens.library

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.R
import com.nendo.argosy.ui.gamesview.GamesViewGame
import com.nendo.argosy.ui.gamesview.GamesViewItem

fun LibraryGameUi.toGamesViewGame(): GamesViewGame = GamesViewGame(
    id = id,
    title = title,
    platformId = platformId,
    platformSlug = platformSlug,
    platformName = platformDisplayName,
    coverPath = coverPath,
    boxSpinePath = boxSpinePath,
    box3dPath = box3dPath,
    gradientColors = gradientColors,
    isFavorite = isFavorite,
    isDownloaded = isDownloaded,
    playableWithoutFile = playableWithoutFile,
    isRommGame = isRommGame,
    needsInstall = needsInstall,
    details = listDetails
)

fun List<LibraryGridItem>.toGamesViewItems(): List<GamesViewItem> = map { item ->
    when (item) {
        is LibraryGridItem.Header -> GamesViewItem.Header(item.label, item.sidebarLabel)
        is LibraryGridItem.Game -> GamesViewItem.Game(item.game.toGamesViewGame(), item.gameIndex)
    }
}

/**
 * The header chips for the filters in effect, the sort left out: the header's fact line names it.
 */
@Composable
fun ActiveFilters.headerChips(): List<String> {
    val context = LocalContext.current
    return remember(this, context) {
        entries.filter { it.category != FilterCategory.SORT && it.category != FilterCategory.SEARCH }
            .map { it.valueText(context) }
    }
}

internal fun ActiveFilterEntry.valueText(context: Context): String {
    val first = text ?: labelRes?.let { context.getString(it) }.orEmpty()
    return if (count > 1) context.getString(R.string.library_filter_value_more, first, count - 1) else first
}
