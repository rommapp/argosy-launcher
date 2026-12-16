package com.nendo.argosy.data.repository

import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.game.toAchievementUi
import com.nendo.argosy.data.model.EarnedTrophy
import com.nendo.argosy.data.model.TrophyProgress
import java.time.Instant
import javax.inject.Inject

/**
 * A game's achievements on this device, whichever service they come from.
 */
class GameAchievements @Inject constructor(
    private val retroAchievements: RetroAchievementsRepository,
    private val steam: SteamAchievementsRepository
) {
    suspend fun cached(gameId: Long): List<AchievementUi> =
        steam.cached(gameId).map { it.toAchievementUi() }
            .ifEmpty { retroAchievements.getCachedAchievements(gameId).map { it.toAchievementUi() } }

    suspend fun progress(gameId: Long): TrophyProgress? =
        steam.progress(gameId) ?: retroAchievements.trophyProgress(gameId)

    suspend fun earnedKeys(gameId: Long): Set<String> =
        cached(gameId).filter { it.isUnlocked }.map { it.key }.toSet()

    /**
     * The achievements of [gameId] earned since [startedAt] and not in [alreadyEarned], newest
     * first.
     */
    suspend fun newlyEarned(gameId: Long, alreadyEarned: Set<String>, startedAt: Instant): List<EarnedTrophy> {
        val steamRows = steam.cached(gameId)
        if (steamRows.isEmpty()) {
            return retroAchievements.newlyEarned(gameId, alreadyEarned.mapNotNull { it.toLongOrNull() }.toSet())
        }
        return steamRows
            .filter { it.isUnlocked && it.apiName !in alreadyEarned }
            .mapNotNull { row ->
                row.unlockedAt
                    ?.takeIf { it >= startedAt.truncatedToSecond() }
                    ?.let { EarnedTrophy(title = row.title, badgePath = row.iconUrl, earnedAt = it) }
            }
            .sortedByDescending { it.earnedAt }
    }

    private fun Instant.truncatedToSecond(): Long = epochSecond * MS_PER_SECOND

    private companion object {
        const val MS_PER_SECOND = 1_000L
    }
}
