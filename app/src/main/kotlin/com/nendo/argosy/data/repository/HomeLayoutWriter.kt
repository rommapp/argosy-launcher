package com.nendo.argosy.data.repository

import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridLayout
import com.nendo.argosy.domain.model.HomeLayoutSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one writer of the home layout settings, for Settings and for the custom grid's edit mode. A
 * change of the custom grid's shape records the scroll arrangement the tiles are laid out in and
 * reflows the scrolling tiles when the arrangement changes.
 */
@Singleton
class HomeLayoutWriter @Inject constructor(
    private val displayPreferencesRepository: DisplayPreferencesRepository,
    private val customGridShapeStore: CustomGridShapeStore,
    private val homeTileRepository: HomeTileRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    private val writeLock = Mutex()

    /**
     * [settings] as it is stored after leaving the custom grid [previous].
     */
    fun settle(previous: CustomGridConfig, settings: HomeLayoutSettings): HomeLayoutSettings {
        val next = settings.customGrid
        if (!shapeChanged(previous, next)) return settings
        val arrangement = customGridShapeStore.layoutFor(next).scrollArrangement
            ?: arrangedFrom(previous)?.scrollArrangement
        return settings.copy(customGrid = next.copy(scrollArrangement = arrangement))
    }

    /**
     * Stores [settled], as returned by [settle] for [previous].
     */
    suspend fun write(previous: CustomGridConfig, settled: HomeLayoutSettings) = writeLock.withLock {
        store(previous, settled)
    }

    /**
     * Stores the shape, slots, placement, new-game and blank-page settings of [edited] over the
     * stored custom grid, keeping its stored page count and scroll arrangement.
     */
    suspend fun writeCustomGrid(edited: CustomGridConfig) = writeLock.withLock {
        val stored = displayPreferencesRepository.preferences.first().homeLayout
        val previous = stored.customGrid
        val merged = previous.copy(
            columns = edited.columns,
            rows = edited.rows,
            showEmptySlots = edited.showEmptySlots,
            autoFit = edited.autoFit,
            autoAdd = edited.autoAdd,
            persistBlankPages = edited.persistBlankPages,
            lanesOnShortEdge = edited.lanesOnShortEdge
        )
        if (merged == previous) return@withLock
        store(previous, settle(previous, stored.copy(customGrid = merged)))
    }

    private suspend fun store(previous: CustomGridConfig, settled: HomeLayoutSettings) {
        displayPreferencesRepository.setHomeLayout(settled)
        if (!shapeChanged(previous, settled.customGrid)) return
        val from = arrangedFrom(previous) ?: return
        val to = customGridShapeStore.layoutFor(settled.customGrid)
        if (!from.needsScrollReflowTo(to)) return
        homeTileRepository.reflowScroll(syncPreferencesRepository.getRommUserId(), from, to)
    }

    private fun shapeChanged(previous: CustomGridConfig, next: CustomGridConfig): Boolean =
        previous.columns != next.columns || previous.rows != next.rows

    private fun arrangedFrom(previous: CustomGridConfig): CustomGridLayout? =
        previous.scrollArrangement?.layout
            ?: customGridShapeStore.layoutFor(previous).takeIf { it.scrollAxis != null }
}
