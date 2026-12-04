package com.nendo.argosy.domain.usecase.achievement

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.AchievementDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.repository.RAPatchFetchResult
import com.nendo.argosy.data.repository.RaMetadataSource
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toAchievementDefinition
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toAchievementDefinitions
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toEarnedByRaId
import com.nendo.argosy.data.repository.RetroAchievementsRepository.Companion.toRommEarnedByBadgeId
import java.time.Instant
import javax.inject.Inject

data class AchievementCounts(
    val total: Int,
    val earned: Int
)

class FetchAchievementsUseCase @Inject constructor(
    private val romMRepository: RomMRepository,
    private val raRepository: RetroAchievementsRepository,
    private val raMetadataSource: RaMetadataSource,
    private val achievementDao: AchievementDao,
    private val gameDao: GameDao,
    private val overlayWriter: com.nendo.argosy.data.repository.GameUserOverlayWriter,
    private val imageCacheManager: ImageCacheManager
) {
    /**
     * Stored counts after refreshing [gameId]'s rows from RomM when [rommId] is set, else read-only
     * from RetroAchievements for [raId] (`r=patch` and web API key), or null when no source answered.
     */
    suspend operator fun invoke(
        gameId: Long,
        rommId: Long? = null,
        raId: Long? = null,
        refreshProgression: Boolean = true
    ): AchievementCounts? {
        if (rommId != null) {
            return fetchFromRomM(rommId, gameId, refreshProgression)
        }
        if (raId != null) {
            return fetchFromRetroAchievements(raId, gameId)
        }
        return null
    }

    private suspend fun fetchFromRomM(
        rommId: Long,
        gameId: Long,
        refreshProgression: Boolean
    ): AchievementCounts? {
        return when (val result = romMRepository.getRom(rommId)) {
            is RomMResult.Success -> {
                val rom = result.data
                val apiAchievements = rom.raMetadata?.achievements
                if (apiAchievements.isNullOrEmpty()) return null
                val verifiedRaId = gameDao.getById(gameId)?.takeIf { it.raIdVerified }?.verifiedRaId
                if (verifiedRaId != null && verifiedRaId != rom.raId) return null

                val rommEarnedByBadgeId = if (rom.raId != null) {
                    if (refreshProgression) romMRepository.refreshRAProgressionIfNeeded(force = true)
                    romMRepository.getEarnedAchievements(rom.raId).toRommEarnedByBadgeId()
                } else {
                    emptyMap()
                }

                val counts = raRepository.syncAchievementsForGame(
                    gameId = gameId,
                    gameRaId = rom.raId,
                    definitions = apiAchievements.map { it.toAchievementDefinition() },
                    rommEarnedById = rommEarnedByBadgeId
                ) ?: return null

                recordFetched(gameId, counts)
            }
            is RomMResult.Error -> null
        }
    }

    private suspend fun fetchFromRetroAchievements(raId: Long, gameId: Long): AchievementCounts? {
        val signedIn = raRepository.isLoggedIn()
        val webProgress = raMetadataSource.webGameProgress(raId, Instant.now())
        if (!signedIn && webProgress == null) return null

        val patchDefinitions = if (signedIn) {
            val live = (raRepository.fetchPatchData(raId) as? RAPatchFetchResult.Fetched)?.patchData
            (live ?: raRepository.getCachedPatchData(raId))?.toAchievementDefinitions().orEmpty()
        } else {
            emptyList()
        }
        val definitions = patchDefinitions.ifEmpty { webProgress?.toAchievementDefinitions().orEmpty() }

        val counts = raRepository.syncAchievementsForGame(
            gameId = gameId,
            gameRaId = raId,
            definitions = definitions,
            earnedByRaId = webProgress?.toEarnedByRaId().orEmpty()
        ) ?: return null

        return recordFetched(gameId, counts)
    }

    private suspend fun recordFetched(
        gameId: Long,
        counts: RetroAchievementsRepository.AchievementCounts
    ): AchievementCounts {
        gameDao.updateAchievementsFetchedAt(gameId, System.currentTimeMillis())
        overlayWriter.updateAchievementCount(gameId, counts.total, counts.earned)
        queueBadgeCaching(gameId)
        return AchievementCounts(total = counts.total, earned = counts.earned)
    }

    private suspend fun queueBadgeCaching(gameId: Long) {
        achievementDao.getAllForGame(gameId).forEach { achievement ->
            if (achievement.cachedBadgeUrl == null && achievement.badgeUrl != null) {
                imageCacheManager.queueBadgeCache(
                    achievement.id,
                    achievement.badgeUrl,
                    achievement.badgeUrlLock
                )
            }
        }
    }
}
