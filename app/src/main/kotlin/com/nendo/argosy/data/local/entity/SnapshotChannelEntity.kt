package com.nendo.argosy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "snapshot_channels",
    primaryKeys = ["ownerUserId", "gameId", "romFileId", "label"]
)
data class SnapshotChannelEntity(
    val ownerUserId: Long,
    val gameId: Long,
    val label: String,
    val channelId: String,
    @ColumnInfo(defaultValue = "0")
    val romFileId: Long,
    val heldSnapshotId: Long? = null,
    val heldDigest: String? = null,
    val heldSaveHash: String? = null,
    val heldSaveIdentityHash: String? = null,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0")
    val heldByChoice: Boolean = false
)
