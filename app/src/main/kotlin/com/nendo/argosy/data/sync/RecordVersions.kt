package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity

val SaveCacheEntity.version: SaveVersion get() = SaveVersionKeys.ofRecord(gameId, romFileId)

val SaveSyncEntity.version: SaveVersion get() = SaveVersionKeys.ofRecord(gameId, romFileId)

val PendingConflictEntity.version: SaveVersion get() = SaveVersionKeys.ofRecord(gameId, romFileId)

val PendingSyncQueueEntity.version: SaveVersion get() = SaveVersionKeys.ofRecord(gameId, romFileId)

/**
 * The version that last wrote the save this row is for, null when no game is recorded.
 */
val SaveOwnershipEntity.version: SaveVersion? get() = gameId?.let { SaveVersionKeys.ofRecord(it, romFileId) }

/**
 * The version that last wrote the state this row is for, null when no game is recorded.
 */
val StateOwnershipEntity.version: SaveVersion? get() = gameId?.let { SaveVersionKeys.ofRecord(it, romFileId) }
