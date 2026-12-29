package com.nendo.argosy.domain.usecase.home

import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeMediaColumnKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.domain.model.draws
import com.nendo.argosy.domain.usecase.collection.GetPinnedCollectionsUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * The sections a Home layout can show, with or without anything in them, and the player's changes
 * to them.
 */
class HomeSectionsUseCase @Inject constructor(
    private val platformRepository: PlatformRepository,
    private val getPinnedCollections: GetPinnedCollectionsUseCase,
    private val mediaRepository: MediaRepository,
    private val displayPreferences: DisplayPreferencesRepository
) {
    /**
     * Every section [layout] can show, in that layout's own order.
     */
    fun offered(layout: HomeLayoutKind): Flow<List<HomeSection>> = combine(
        platformRepository.observePlatformSystemsWithGames(),
        getPinnedCollections(),
        mediaRepository.isSignedIn,
        mediaRepository.observeLibraries()
    ) { systems, pins, signedIn, libraries ->
        val platforms = systems.map { it.platform }.map { platform ->
            platform.id to HomeSection(
                key = HomeSectionKey.platform(platform.slug, platform.fsSlug),
                name = platform.getDisplayName(),
                platformSlug = platform.slug
            )
        }
        val collections = pins.sortedByDescending { it.displayOrder }
            .map { HomeSection(HomeSectionKey.collection(it), it.displayName) }
        val media = if (!signedIn) emptyList() else {
            libraries.map { HomeSection(HomeSectionKey.library(it.libraryId), it.name) } +
                HomeMediaColumnKind.entries.map { HomeSection(HomeSectionKey.media(it)) }
        }
        val overview = listOf(HomeSection(HomeSectionKey.OVERVIEW))
        (overview + inOrderOf(layout, platforms, collections, media)).filter { layout.draws(it.key) }.distinctBy { it.key }
    }

    suspend fun save(sections: HomeSections) = displayPreferences.updateHomeSections { sections }

    /**
     * Writes down the order Home has now, unless the player already chose one.
     */
    suspend fun settle() {
        val layout = displayPreferences.preferences.first().homeLayout
        if (layout.sections.order.isNotEmpty()) return
        val offered = offered(layout.selected).first().map { it.key }
        displayPreferences.updateHomeSections { if (it.order.isEmpty()) it.settled(offered) else it }
    }

    private fun inOrderOf(
        layout: HomeLayoutKind,
        platforms: List<Pair<Long, HomeSection>>,
        collections: List<HomeSection>,
        media: List<HomeSection>
    ): List<HomeSection> {
        val themes = HomeColumnTheme.entries.filter { it != HomeColumnTheme.PINNED_COLLECTION }
        if (layout == HomeLayoutKind.COLUMNS) {
            val (last, leading) = themes.partition { it == HomeColumnTheme.MOST_PLAYED_GENRE }
            return leading.map(::section) + collections + last.map(::section) + platforms.map { it.second } + media
        }
        val own = OWN_ROW_PLATFORMS.mapNotNull { id -> platforms.firstOrNull { it.first == id } }
        return themes.map(::section) + (own + (platforms - own.toSet())).map { it.second } + collections + media
    }

    private fun section(theme: HomeColumnTheme) = HomeSection(HomeSectionKey.theme(theme))

    private companion object {
        val OWN_ROW_PLATFORMS = listOf(LocalPlatformIds.ANDROID, LocalPlatformIds.STEAM)
    }
}
