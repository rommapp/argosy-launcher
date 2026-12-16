package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "performance_profiles")
data class PerformanceProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val board: String,
    val deviceModel: String,
    val cpuMaxKhz: String,
    val gpuMaxHz: Int,
    val performanceMode: String? = null,
    val fanMode: Int? = null,
    val fanDuty: Int? = null,
    val refreshRateHz: Int? = null,
    val autoTargetFps: Int? = null,
    val createdAt: Long
)

/**
 * A game's Auto tuning: whether it is on, its target, and what the loop learned. [memory] holds
 * the learned floors and settled steps, and is valid only for the [board], [fingerprint] and
 * [ceilingKey] it was learned under.
 */
@Entity(tableName = "auto_tuning_games")
data class AutoTuningGameEntity(
    @PrimaryKey val gameId: Long,
    val enabled: Boolean,
    val targetFps: Int,
    val board: String,
    val fingerprint: String,
    val ceilingKey: String?,
    val memory: String?,
    val updatedAt: Long
)

@Entity(
    tableName = "performance_profile_assignments",
    primaryKeys = ["tier", "scopeKey"],
    indices = [Index(value = ["profileId"])]
)
data class PerformanceProfileAssignmentEntity(
    val tier: String,
    val scopeKey: String,
    val profileId: String
)
