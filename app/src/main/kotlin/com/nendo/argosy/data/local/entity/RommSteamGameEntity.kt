package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "romm_steam_games",
    primaryKeys = ["ownerUserId", "rommId"],
    indices = [Index(value = ["ownerUserId", "steamAppId"], unique = true)]
)
data class RommSteamGameEntity(
    val ownerUserId: Long,
    val rommId: Long,
    val steamAppId: Long,
    val name: String,
    val rommPlatformId: Long,
    val lastBackupChangeNumber: Long? = null
)
