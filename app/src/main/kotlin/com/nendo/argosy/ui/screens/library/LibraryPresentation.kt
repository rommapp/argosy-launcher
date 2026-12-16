package com.nendo.argosy.ui.screens.library

import android.content.Context
import androidx.annotation.StringRes
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.local.dao.MediaLibraryStats
import com.nendo.argosy.data.local.dao.PlatformShowcaseStats
import com.nendo.argosy.data.local.dao.SHOWCASE_COVER_LIMIT
import com.nendo.argosy.data.model.PlatformSystem
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.ui.common.PresentationShowcaseSource
import com.nendo.argosy.ui.common.groupedCount
import com.nendo.argosy.ui.dualscreen.CompanionFact
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner

internal class LibraryPresentationPublisher(
    private val context: Context,
    owner: Any,
    private val gameRepository: GameRepository,
    private val mediaRepository: MediaRepository,
    private val showcaseSource: PresentationShowcaseSource,
    private val systems: () -> List<PlatformSystem>
) {
    private val companionOwner = SlotOwner.of("library", owner)
    private val platformShowcaseOwner = SlotOwner.of("library.platforms", owner)
    private var isDescribing = false
    private var platformStatsCache: Map<Long, PlatformShowcaseStats>? = null

    fun invalidateStats() {
        platformStatsCache = null
    }

    fun start() {
        isDescribing = true
    }

    fun stop() {
        isDescribing = false
        val dsm = DualScreenManagerHolder.instance ?: return
        dsm.setCompanionDetail(companionOwner, null)
        dsm.releaseSlot(platformShowcaseOwner)
    }

    suspend fun publishPlatformShowcase(cell: LibraryCellUi?) {
        if (!isDescribing) return
        val dsm = DualScreenManagerHolder.instance ?: return
        if (cell == null) {
            dsm.releaseSlot(platformShowcaseOwner)
            return
        }
        val showcase = when (val target = cell.target) {
            LibraryCellTarget.AllGames -> gameShowcaseFor(
                cell,
                platformStats().values.reduceOrNull(::combineStats),
                gameRepository.showcaseCovers(null, oneEntryPerGroup = true)
            )
            is LibraryCellTarget.Platform -> gameShowcaseFor(
                cell,
                systemStats(target.platformId),
                gameRepository.showcaseCovers(target.platformId, oneEntryPerGroup = true)
            )
            is LibraryCellTarget.Media -> mediaShowcaseFor(
                cell,
                mediaRepository.libraryStats(target.libraryId),
                mediaRepository.showcasePosterUrls(target.libraryId, SHOWCASE_COVER_LIMIT)
            )
        }
        if (!isDescribing) return
        dsm.presentSlot(platformShowcaseOwner, showcase)
    }

    suspend fun publishGame(gameId: Long?, friends: Map<Int, List<FriendActivity>>) {
        if (!isDescribing) return
        val dsm = DualScreenManagerHolder.instance ?: return
        val detail = gameId?.let { showcaseSource.gameDetail(it, friends) }
        if (!isDescribing) return
        dsm.setCompanionDetail(companionOwner, detail)
        if (gameId != null && showcaseSource.backfillLogo(gameId)) {
            val withLogo = showcaseSource.gameDetail(gameId, friends)
            if (isDescribing) dsm.setCompanionDetail(companionOwner, withLogo)
        }
    }

    private suspend fun platformStats(): Map<Long, PlatformShowcaseStats> =
        platformStatsCache ?: gameRepository.statsByPlatform().also { platformStatsCache = it }

    private suspend fun systemStats(platformId: Long): PlatformShowcaseStats? {
        val memberIds = systems().firstOrNull { it.platform.id == platformId }?.memberIds
            ?: listOf(platformId)
        val stats = platformStats()
        return memberIds.mapNotNull { stats[it] }.reduceOrNull(::combineStats)
    }

    private fun combineStats(a: PlatformShowcaseStats, b: PlatformShowcaseStats) = a.copy(
        gameCount = a.gameCount + b.gameCount,
        installedCount = a.installedCount + b.installedCount,
        achievementsEarned = a.achievementsEarned + b.achievementsEarned,
        achievementsTotal = a.achievementsTotal + b.achievementsTotal,
        playTimeMinutes = a.playTimeMinutes + b.playTimeMinutes,
        earliestYear = listOfNotNull(a.earliestYear, b.earliestYear).minOrNull(),
        latestYear = listOfNotNull(a.latestYear, b.latestYear).maxOrNull()
    )

    private fun gameShowcaseFor(
        cell: LibraryCellUi,
        stats: PlatformShowcaseStats?,
        covers: List<String>
    ) = com.nendo.argosy.ui.common.gameShowcase(
        context = context,
        name = if (cell.isAllGames) {
            context.getString(R.string.library_showcase_all_games)
        } else {
            cell.name
        },
        coverPaths = covers,
        stats = stats,
        fallbackCount = cell.itemCount
    )

    private fun mediaShowcaseFor(
        cell: LibraryCellUi,
        stats: MediaLibraryStats?,
        posters: List<String>
    ) = PresentationSlot.PlatformShowcase(
        name = cell.name,
        yearSpan = com.nendo.argosy.ui.common.showcaseYearSpan(stats?.earliestYear, stats?.latestYear),
        coverPaths = posters,
        facts = buildList {
            val countLabel = when (cell.mediaKind) {
                MediaCellKind.MOVIES -> R.string.library_showcase_fact_movies
                MediaCellKind.SHOWS, null -> R.string.library_showcase_fact_shows
            }
            add(fact(countLabel, stats?.itemCount ?: cell.itemCount))
            stats ?: return@buildList
            if (stats.downloadedCount > 0) {
                add(fact(R.string.library_showcase_fact_downloaded, stats.downloadedCount))
            }
            add(fact(R.string.library_showcase_fact_watched, stats.watchedCount))
        }
    )

    private fun fact(@StringRes label: Int, count: Int) =
        CompanionFact(context.getString(label), context.resources.groupedCount(count))
}
