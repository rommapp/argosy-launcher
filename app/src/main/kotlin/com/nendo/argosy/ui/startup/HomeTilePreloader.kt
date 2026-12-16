package com.nendo.argosy.ui.startup

import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.screens.home.HomeFirstFrameCache
import com.nendo.argosy.ui.screens.home.phaseOneTilesSnapshot
import com.nendo.argosy.ui.screens.home.shownHomeTiles
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

enum class HomeTilePreload { CACHED, ALREADY_CACHED, NOT_CUSTOM_GRID, NO_TILES }

/**
 * Reads the stored tiles the first Home will draw into [HomeFirstFrameCache], so the custom grid
 * mounts with its tiles in place.
 */
@Singleton
class HomeTilePreloader @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val homeTileRepository: HomeTileRepository,
    private val firstFrameCache: HomeFirstFrameCache
) {
    suspend fun preload(): HomeTilePreload {
        val prefs = preferencesRepository.awaitLatest()
        if (prefs.display.homeLayout.selected != HomeLayoutKind.CUSTOM_GRID) return HomeTilePreload.NOT_CUSTOM_GRID
        if (firstFrameCache.tiles != null) return HomeTilePreload.ALREADY_CACHED
        val kind = prefs.display.homeLayout.customGrid.gridKind
        val stored = homeTileRepository.observeTiles(syncPreferencesRepository.getRommUserId(), kind).first()
        val shown = shownHomeTiles(stored, prefs.isJellyfinSignedIn)
        if (shown.isEmpty()) return HomeTilePreload.NO_TILES
        if (firstFrameCache.tiles != null) return HomeTilePreload.ALREADY_CACHED
        firstFrameCache.tiles = phaseOneTilesSnapshot(kind, shown)
        return HomeTilePreload.CACHED
    }
}
