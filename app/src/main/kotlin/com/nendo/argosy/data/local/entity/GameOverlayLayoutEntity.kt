package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "game_overlay_layouts",
    foreignKeys = [
        ForeignKey(
            entity = GameEntity::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class GameOverlayLayoutEntity(
    @PrimaryKey val gameId: Long,
    val enabled: Boolean,
    val detail: String,
    val style: String,
    val draggable: Boolean,
    val showBattery: Boolean,
    val showClock: Boolean,
    val showSessionTime: Boolean,
    val showFps: Boolean,
    val showLastSave: Boolean,
    val showCpuGpu: Boolean,
    val showFramePacing: Boolean,
    val statsCorner: String,
    val statsFloating: Boolean,
    val statsOffsetX: Float,
    val statsOffsetY: Float,
    val performanceCorner: String,
    val performanceFloating: Boolean,
    val performanceOffsetX: Float,
    val performanceOffsetY: Float,
    val updatedAt: Long
)
