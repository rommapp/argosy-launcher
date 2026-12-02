package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.repository.LibraryLinkMatches
import com.nendo.argosy.data.repository.LibraryLinkSummary
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.ui.common.toGridStatus
import com.nendo.argosy.ui.components.RaTileStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The stored tiles the grid draws. Media tiles are left out while no media account is signed in;
 * the stored rows stay untouched.
 */
fun shownHomeTiles(tiles: List<HomeTile>, mediaShown: Boolean): List<HomeTile> =
    if (mediaShown) tiles else tiles.filterNot { it.target is HomeTileTargetRef.Media }

/**
 * The tiles of [shown] whose target differs from the one last resolved for that tile id.
 */
fun pendingHomeTileIds(resolved: Map<Long, HomeTileTargetRef>, shown: List<HomeTile>): Set<Long> =
    shown.filter { resolved[it.id] != it.target }.map { it.id }.toSet()

/**
 * A first-frame snapshot holding [shown] with nothing resolved yet, every tile pending.
 */
fun phaseOneTilesSnapshot(gridKind: HomeGridKind, shown: List<HomeTile>): HomeTilesSnapshot =
    HomeTilesSnapshot(
        gridKind = gridKind,
        tiles = shown,
        raTiles = emptyMap(),
        tileGames = emptyMap(),
        tileCollections = emptyMap(),
        tileApps = emptyMap(),
        tileLibraryLinks = emptyMap(),
        tileStacks = emptyMap(),
        tileFolders = emptyMap(),
        tileShowcases = emptyMap(),
        continueGameId = null,
        raTileSummaries = emptyMap(),
        pendingTileIds = shown.map { it.id }.toSet()
    )

/**
 * What each RetroAchievements tile in [shown] displays, keyed by tile id. [loadAll] is called once
 * with every distinct pick, so tiles sharing a pick share one build. A tile [loadAll] answers
 * nothing for has no entry.
 */
suspend fun resolveRaTileSummaries(
    shown: List<HomeTile>,
    loadAll: suspend (Set<Long?>) -> Map<Long?, RaTileContent>
): Map<Long, RaTileContent> {
    val picks = shown.mapNotNull { tile ->
        (tile.target as? HomeTileTargetRef.Feature)
            ?.takeIf { it.kind == FeatureTileKind.RA_SUMMARY }
            ?.let { tile.id to it.pickedGameId }
    }
    if (picks.isEmpty()) return emptyMap()
    val content = loadAll(picks.map { (_, pick) -> pick }.toSet())
    return picks.mapNotNull { (tileId, pick) -> content[pick]?.let { tileId to it } }.toMap()
}

/**
 * The grid's routing status for each tile in [summaries].
 */
fun raTileStatuses(summaries: Map<Long, RaTileContent>): Map<Long, RaTileStatus> =
    summaries.mapValues { (_, content) -> content.toGridStatus() }

/**
 * Library link queries for one publish. Each distinct series set, match set, summary and stack is
 * computed once and shared by every caller in that publish, concurrent callers included. A rule's
 * summaries in both sibling modes and its stack all derive from its one match set.
 */
class LibraryLinkResolutions(
    loadSeriesGameIds: suspend (Set<String>) -> Set<Long>,
    loadMatches: suspend (LibraryLinkFilters, Set<Long>?) -> LibraryLinkMatches,
    summarize: suspend (LibraryLinkMatches, Boolean) -> LibraryLinkSummary,
    orderStack: suspend (LibraryLinkMatches, ActiveSort) -> List<Long>
) {
    private val series = SuspendMemo(loadSeriesGameIds)
    private val matches = SuspendMemo<LibraryLinkFilters, LibraryLinkMatches> { filters ->
        loadMatches(filters, seriesGameIdsFor(filters))
    }
    private val summaries = SuspendMemo<Pair<LibraryLinkFilters, Boolean>, LibraryLinkSummary> { (filters, collapse) ->
        summarize(matches.get(filters), collapse)
    }
    private val stacks = SuspendMemo<LibraryLinkFilters, List<Long>> { filters ->
        orderStack(matches.get(filters), filters.sort)
    }

    suspend fun summary(filters: LibraryLinkFilters, collapseSiblings: Boolean = false): LibraryLinkSummary =
        summaries.get(filters to collapseSiblings)

    suspend fun stack(filters: LibraryLinkFilters): List<Long> = stacks.get(filters)

    private suspend fun seriesGameIdsFor(filters: LibraryLinkFilters): Set<Long>? =
        filters.series.takeIf { it.isNotEmpty() }?.let { series.get(it) }
}

private class SuspendMemo<K, V>(private val compute: suspend (K) -> V) {
    private val lock = Mutex()
    private val entries = HashMap<K, CompletableDeferred<V>>()

    suspend fun get(key: K): V {
        val (entry, owns) = lock.withLock {
            entries[key]?.let { it to false }
                ?: CompletableDeferred<V>().also { entries[key] = it }.let { it to true }
        }
        if (owns) {
            runCatching { compute(key) }
                .onSuccess { entry.complete(it) }
                .onFailure { entry.completeExceptionally(it) }
        }
        return entry.await()
    }
}
