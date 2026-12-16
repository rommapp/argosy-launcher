package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey

@Entity(
    tableName = "steam_achievements",
    primaryKeys = ["gameId", "steamId", "apiName"],
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SteamAchievementEntity(
    val gameId: Long,
    val steamId: Long,
    val apiName: String,
    val title: String,
    val description: String?,
    val isSecret: Boolean,
    val iconUrl: String?,
    val iconLockedUrl: String?,
    val globalPercent: Float?,
    val isUnlocked: Boolean,
    val unlockedAt: Long?
)
