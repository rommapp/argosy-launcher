package com.nendo.argosy.ui.inputtour

import androidx.annotation.StringRes
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import kotlin.math.ceil

/**
 * One of the player's games as the tour's demos draw it.
 */
data class TourGame(
    val id: Long,
    val title: String,
    val platform: String,
    val coverPath: String?,
    val playMinutes: Int,
    val backgroundPath: String?
) {
    /**
     * The letter this title files under on a letter rail, or '#' for one that starts with a digit.
     */
    val letter: Char
        get() = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.takeIf { it.isLetter() } ?: OTHER_LETTER
}

/**
 * One Home row: its fixed label [labelRes] when it has one, else [name], and some of its games.
 */
data class TourSection(@StringRes val labelRes: Int?, val name: String, val games: List<TourGame>)

/**
 * The slice of the player's library the tour's demos play on, taken from Home when the tour opens.
 * [games] is in letter-rail order, [mostPlayed] by play time, [recent] as Home's Continue row and
 * [favorites] as its Favorites row.
 */
data class TourLibrary(
    val sections: List<TourSection> = emptyList(),
    val games: List<TourGame> = emptyList(),
    val mostPlayed: List<TourGame> = emptyList(),
    val recent: List<TourGame> = emptyList(),
    val favorites: List<TourGame> = emptyList()
) {
    val rail: List<Char> get() = games.map { it.letter }.distinct()
}

internal const val OTHER_LETTER = '#'
internal const val TOUR_MAX_SECTIONS = 8
internal const val TOUR_SECTION_COVERS = 8
internal const val TOUR_MAX_LIST = 40
internal const val TOUR_MAX_SHORTLIST = 8

/**
 * Builds the tour's library from what Home already holds. Games are de-duplicated across rows,
 * a row with no games is left out unless no row has any, and a long list is thinned evenly so
 * the letter rail still spans the library.
 */
fun tourLibrary(state: HomeUiState): TourLibrary {
    val covers = state.repairedCoverPaths
    val pool = homeGamePool(state)
    val sections = state.availableRows.mapNotNull { row -> sectionFor(row, state, pool) }
    val shown = sections.filter { it.games.isNotEmpty() }.ifEmpty { sections }
        .take(TOUR_MAX_SECTIONS)
        .map { section -> section.copy(games = section.games.coversFirst().take(TOUR_SECTION_COVERS)) }
    val ordered = pool.map { it.toTourGame(covers) }.sortedWith(
        compareBy<TourGame>({ it.letter != OTHER_LETTER }, { it.letter }, { it.title.lowercase() })
    )
    val played = pool.filter { it.playTimeMinutes > 0 }
        .sortedByDescending { it.playTimeMinutes }
        .map { it.toTourGame(covers) }
    val recent = state.recentGames.filterNot { it.isHidden }.map { it.toTourGame(covers) }
    val favorites = state.favoriteGames.filterNot { it.isHidden }.map { it.toTourGame(covers) }
    return TourLibrary(
        sections = shown,
        games = thinned(ordered, TOUR_MAX_LIST),
        mostPlayed = played.ifEmpty { recent.ifEmpty { ordered } }.take(TOUR_MAX_SHORTLIST),
        recent = recent.ifEmpty { ordered }.coversFirst().take(TOUR_MAX_SHORTLIST),
        favorites = favorites.ifEmpty { ordered }.coversFirst().take(TOUR_MAX_SHORTLIST)
    )
}

internal fun List<TourGame>.coversFirst(): List<TourGame> = sortedBy { it.coverPath.isNullOrBlank() }

private fun HomeGameUi.toTourGame(repairedCovers: Map<Long, String>): TourGame = TourGame(
    id = id,
    title = title,
    platform = platformShortName.ifBlank { platformDisplayName },
    coverPath = repairedCovers[id] ?: coverPath,
    playMinutes = playTimeMinutes,
    backgroundPath = backgroundPath
)

private fun homeGamePool(state: HomeUiState): List<HomeGameUi> =
    (
        state.recentGames + state.favoriteGames + state.recommendedGames + state.androidGames +
            state.steamGames + state.pinnedGames.values.flatten() +
            state.platformItems.filterIsInstance<HomeRowItem.Game>().map { it.game } + state.tileGames.values
        ).filterNot { it.isHidden }.distinctBy { it.id }

private fun sectionFor(row: HomeRow, state: HomeUiState, pool: List<HomeGameUi>): TourSection? {
    val games: List<HomeGameUi> = when (row) {
        HomeRow.Continue -> state.recentGames
        HomeRow.Favorites -> state.favoriteGames
        HomeRow.Recommendations -> state.recommendedGames
        HomeRow.Android -> state.androidGames
        HomeRow.Steam -> state.steamGames
        is HomeRow.Platform -> {
            val platform = state.platforms.getOrNull(row.index) ?: return null
            pool.filter { it.platformId == platform.id }
        }
        is HomeRow.PinnedRegular -> state.pinnedGames[row.pinId].orEmpty()
        is HomeRow.PinnedVirtual -> state.pinnedGames[row.pinId].orEmpty()
        HomeRow.Overview, HomeRow.ContinueWatching, HomeRow.NextUp, is HomeRow.MediaLibrary -> return null
    }
    val name = when (row) {
        is HomeRow.PinnedRegular -> row.name
        is HomeRow.PinnedVirtual -> row.name
        else -> state.shortLabelFor(row)
    }
    return TourSection(
        labelRes = row.shortLabelRes,
        name = name,
        games = games.filterNot { it.isHidden }.distinctBy { it.id }.map { it.toTourGame(state.repairedCoverPaths) }
    )
}

/**
 * Every n-th item of [items] from the first, so at most [max] remain in their order.
 */
internal fun <T> thinned(items: List<T>, max: Int): List<T> {
    if (items.size <= max || max <= 0) return items.take(max.coerceAtLeast(0))
    val step = ceil(items.size.toDouble() / max).toInt()
    return items.filterIndexed { index, _ -> index % step == 0 }
}
