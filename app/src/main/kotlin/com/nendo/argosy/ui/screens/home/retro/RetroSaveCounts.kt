package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.snapshot.SnapshotChannelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * How many saves the channel a game plays from holds, from what this device already knows. It never
 * asks the server.
 */
class RetroSaveCounts @Inject constructor(
    private val versions: ActiveVersionRepository,
    private val snapshots: SnapshotChannelService,
    private val saveCache: SaveCacheManager,
    private val activeSaves: ActiveSaveRepository
) {
    private val _counts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val counts: StateFlow<Map<Long, Int>> = _counts.asStateFlow()

    fun request(scope: CoroutineScope, gameIds: List<Long>) {
        val unknown = gameIds.filter { it !in _counts.value }
        if (unknown.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            unknown.forEach { id ->
                val count = countOf(versions.of(id))
                _counts.update { it + (id to count) }
            }
        }
    }

    fun forget(gameId: Long) = _counts.update { it - gameId }

    fun forgetAll() = _counts.update { emptyMap() }

    private suspend fun countOf(version: SaveVersion): Int = snapshotCount(version) ?: cachedCount(version)

    private suspend fun snapshotCount(version: SaveVersion): Int? {
        if (!snapshots.isAvailable(version)) return null
        val library = snapshots.cached(version) ?: return null
        val entry = library.mine.firstOrNull { it.channel.id == library.deviceChannelId } ?: library.mine.firstOrNull()
            ?: return null
        val kept = maxOf(entry.channel.snapshotCount, if (entry.channel.current == null) 0 else 1)
        val unsent = snapshots.cachedSaves(version, library).count {
            !it.isOnServer && it.channelLabel.equals(entry.channel.label, ignoreCase = true)
        }
        return kept + entry.olderClientSaves.size + unsent
    }

    private suspend fun cachedCount(version: SaveVersion): Int {
        val saves = saveCache.getCachesForGameOnce(version, activeSaves.activeOwnerId())
        val active = saves.firstOrNull { it.isActive } ?: saves.maxByOrNull { it.cachedAt } ?: return 0
        return saves.count { it.channelName == active.channelName }
    }
}
