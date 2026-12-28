package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import java.time.Instant

/**
 * A stretch this device had a game open that no play session covers to its end: its play time could
 * not be measured, or its session was recovered with an earlier end. Never shown, counted or sent.
 */
@Entity(tableName = "game_runs", primaryKeys = ["gameId", "startTime"], indices = [Index("ownerUserId")])
data class GameRunEntity(
    val gameId: Long,
    val startTime: Instant,
    val endTime: Instant,
    val ownerUserId: Long?,
    val deviceId: String,
    val igdbId: Long?,
    val platformSlug: String
)
