package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.AchievementEntity

/**
 * How many of a game's achievements the player has.
 */
data class TrophyProgress(val earned: Int, val total: Int) {
    companion object {
        fun of(achievements: List<AchievementEntity>): TrophyProgress? =
            if (achievements.isEmpty()) null else TrophyProgress(achievements.count { it.isUnlocked }, achievements.size)
    }
}
