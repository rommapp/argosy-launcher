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
    val targetFps: Int? = null,
    val createdAt: Long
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
