package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.model.PlatformSystem
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import javax.inject.Inject

/**
 * The covers platform cards fan out, for the whole library and for each platform in turn.
 */
class LandingFans(val allGames: List<String>, val bySystem: List<List<String>>)

class LandingFanLoader @Inject constructor(private val imageCacheManager: ImageCacheManager) {

    suspend fun load(systems: List<PlatformSystem>, games: List<GameListItem>): LandingFans {
        val byPlatform = games.groupBy { it.platformId }
        return LandingFans(
            allGames = coverPaths(games),
            bySystem = systems.map { system -> coverPaths(system.memberIds.flatMap { byPlatform[it].orEmpty() }) }
        )
    }

    private suspend fun coverPaths(games: List<GameListItem>): List<String> =
        landingFanGameIds(games, ComponentDefaults.LibraryLanding.fanCoverCount)
            .mapNotNull { imageCacheManager.artFor(it)?.coverPath }
}
