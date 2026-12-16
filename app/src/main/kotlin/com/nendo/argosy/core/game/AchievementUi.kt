package com.nendo.argosy.core.game

import com.nendo.argosy.data.local.entity.AchievementEntity
import com.nendo.argosy.data.local.entity.SteamAchievementEntity

/**
 * RetroAchievements type tokens as RomM serialises them into [AchievementEntity.type]. Compared,
 * never displayed; labels live in ui/common/AchievementTypeUi.kt.
 */
object AchievementType {
    const val PROGRESSION = "progression"
    const val WIN_CONDITION = "win_condition"
    const val MISSABLE = "missable"
}

/**
 * One achievement as a list shows it. A RetroAchievements one has [raId] and [points]; a Steam one
 * has [steamName], [globalPercent] and [isSecret].
 */
data class AchievementUi(
    val raId: Long?,
    val title: String,
    val description: String?,
    val points: Int?,
    val type: String?,
    val badgeUrl: String?,
    val isUnlocked: Boolean = false,
    val isUnlockedHardcore: Boolean = false,
    val unlockedAtMillis: Long? = null,
    val steamName: String? = null,
    val globalPercent: Float? = null,
    val isSecret: Boolean = false
) {
    val key: String get() = steamName ?: raId.toString()

    val isConcealed: Boolean get() = isSecret && !isUnlocked
}

fun List<AchievementUi>.revealing(keys: Set<String>): List<AchievementUi> =
    if (keys.isEmpty()) this else map { if (it.isSecret && it.key in keys) it.copy(isSecret = false) else it }

fun SteamAchievementEntity.toAchievementUi() = AchievementUi(
    raId = null,
    title = title,
    description = description,
    points = null,
    type = null,
    badgeUrl = if (isUnlocked) iconUrl else iconLockedUrl ?: iconUrl,
    isUnlocked = isUnlocked,
    unlockedAtMillis = unlockedAt,
    steamName = apiName,
    globalPercent = globalPercent,
    isSecret = isSecret
)

fun AchievementEntity.toAchievementUi() = AchievementUi(
    raId = raId,
    title = title,
    description = description,
    points = points,
    type = type,
    badgeUrl = badgePath,
    isUnlocked = isUnlocked,
    isUnlockedHardcore = unlockedHardcoreAt != null,
    unlockedAtMillis = listOfNotNull(unlockedAt, unlockedHardcoreAt).maxOrNull()
)
