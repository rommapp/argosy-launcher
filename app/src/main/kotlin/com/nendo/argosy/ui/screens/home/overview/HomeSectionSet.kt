package com.nendo.argosy.ui.screens.home.overview

import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeMediaColumnKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionGroup
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val FAN_COVERS = ComponentDefaults.LibraryLanding.fanCoverCount

/**
 * What a section's card says about it: how much it holds and the covers it fans out, front one
 * first. [hasMedia] is true when some of it is films or shows.
 */
data class HomeSectionSet(val count: Int, val covers: List<String> = emptyList(), val hasMedia: Boolean = false)

/**
 * A card for every section Home shows, in Home's order.
 */
fun HomeUiState.overviewCards(): List<HomeRowItem.Section> =
    availableRows.filter { it != HomeRow.Overview }
        .mapNotNull { row -> sectionOf(row)?.let { HomeRowItem.Section(row, it) } }

/**
 * The section [row] draws, named in full.
 */
fun HomeUiState.sectionOf(row: HomeRow): HomeSection? {
    val key = sectionKeyOf(row) ?: return null
    return when (row) {
        is HomeRow.Platform -> platforms.getOrNull(row.index)?.let { HomeSection(key, it.displayName, it.slug) }
        HomeRow.Android, HomeRow.Steam ->
            HomeSection(key, shortLabelFor(row), key.value.removePrefix(HomeSectionGroup.PLATFORM.prefix))
        is HomeRow.PinnedRegular -> HomeSection(key, row.name)
        is HomeRow.PinnedVirtual -> HomeSection(key, row.name)
        is HomeRow.MediaLibrary -> HomeSection(key, mediaLibraries.getOrNull(row.index)?.name)
        HomeRow.Overview, HomeRow.Continue, HomeRow.Recommendations, HomeRow.Favorites,
        HomeRow.ContinueWatching, HomeRow.NextUp -> HomeSection(key)
    }
}

/**
 * What the section [key] holds, or null while that isn't known.
 */
fun HomeUiState.sectionSetOf(key: HomeSectionKey): HomeSectionSet? = when (key.group) {
    HomeSectionGroup.THEME -> when (key.theme) {
        HomeColumnTheme.CONTINUE -> gameSet(continueGames)
        HomeColumnTheme.RECOMMENDATIONS -> gameSet(recommendedGames)
        HomeColumnTheme.FAVORITES -> favoritesSet()
        else -> null
    }
    HomeSectionGroup.PLATFORM -> platformSets[key]
    HomeSectionGroup.COLLECTION ->
        pinnedCollections.firstOrNull { HomeSectionKey.collection(it) == key }?.let { pin ->
            pinnedGames[pin.id]?.let(::gameSet) ?: HomeSectionSet(pin.gameCount)
        }
    HomeSectionGroup.LIBRARY ->
        mediaLibraries.firstOrNull { HomeSectionKey.library(it.libraryId) == key }
            ?.let { HomeSectionSet(it.itemCount, hasMedia = true) }
    HomeSectionGroup.MEDIA -> when (key.media) {
        HomeMediaColumnKind.CONTINUE_WATCHING -> mediaSet(continueWatchingMedia)
        HomeMediaColumnKind.NEXT_UP -> mediaSet(nextUpMedia)
        null -> null
    }
    HomeSectionGroup.OVERVIEW, null -> null
}

private fun HomeUiState.favoritesSet(): HomeSectionSet {
    val games = gameSet(favoriteGames)
    val media = mediaSet(favoriteMediaShown)
    return HomeSectionSet(
        count = games.count + media.count,
        covers = (games.covers + media.covers).take(FAN_COVERS),
        hasMedia = media.count > 0
    )
}

private fun HomeUiState.gameSet(games: List<HomeGameUi>) = HomeSectionSet(
    count = games.size,
    covers = games.asSequence().mapNotNull { repairedCoverPaths[it.id] ?: it.coverPath }.take(FAN_COVERS).toList()
)

private fun mediaSet(media: List<HomeMediaUi>) = HomeSectionSet(
    count = media.size,
    covers = media.asSequence().map { it.posterUrl }.filter { it.isNotEmpty() }.distinct().take(FAN_COVERS).toList(),
    hasMedia = true
)
