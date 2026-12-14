package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.AchievementEntity

/**
 * How many of a game's achievements the player has. [badgePaths] are image files on this device:
 * the earned badges, newest first, or the locked ones while [earned] is zero.
 */
data class TrophyProgress(val earned: Int, val total: Int, val badgePaths: List<String>) {
    companion object {
        fun of(achievements: List<AchievementEntity>): TrophyProgress? {
            if (achievements.isEmpty()) return null
            val earned = achievements.filter { it.isUnlocked }
            return TrophyProgress(
                earned = earned.size,
                total = achievements.size,
                badgePaths = if (earned.isEmpty()) {
                    achievements.mapNotNull { it.cachedBadgeUrlLock }
                } else {
                    earned.sortedByDescending { maxOf(it.unlockedAt ?: 0L, it.unlockedHardcoreAt ?: 0L) }
                        .mapNotNull { it.cachedBadgeUrl }
                }
            )
        }
    }
}
