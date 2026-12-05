package com.nendo.argosy.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "romm_steam_games",
    indices = [Index(value = ["steamAppId"], unique = true)]
)
data class RommSteamGameEntity(
    @PrimaryKey val rommId: Long,
    val steamAppId: Long,
    val name: String,
    val rommPlatformId: Long,
    val lastBackupChangeNumber: Long? = null
)
