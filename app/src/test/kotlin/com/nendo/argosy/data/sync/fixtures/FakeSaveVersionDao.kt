package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.local.dao.MainRomFile
import com.nendo.argosy.data.local.dao.SaveVersionDao

/**
 * One game's main file. [filled] lists the tables whose waiting records were handed a file.
 */
class FakeSaveVersionDao(
    var localPath: String? = null,
    var mainFile: Long = 0L,
    var recorded: MainRomFile? = null
) : SaveVersionDao {
    val filled = mutableListOf<Pair<String, Long>>()

    override suspend fun mainFileOf(gameId: Long): Long = mainFile

    override suspend fun mainFileAt(gameId: Long, localPath: String): Long? =
        mainFile.takeIf { localPath == this.localPath }

    override suspend fun recordedMainFile(gameId: Long): MainRomFile? = recorded

    override suspend fun setMainFile(gameId: Long, romFileId: Long) {
        mainFile = romFileId
    }

    override suspend fun fillSaveCache(gameId: Long, romFileId: Long) = fill("save_cache", romFileId)
    override suspend fun fillSaveSync(gameId: Long, romFileId: Long) = fill("save_sync", romFileId)
    override suspend fun fillSaveChannels(gameId: Long, romFileId: Long) = fill("save_channels", romFileId)
    override suspend fun fillSnapshotChannels(gameId: Long, romFileId: Long) = fill("snapshot_channels", romFileId)
    override suspend fun fillSaveOwnership(gameId: Long, romFileId: Long) = fill("save_ownership", romFileId)
    override suspend fun fillStateCache(gameId: Long, romFileId: Long) = fill("state_cache", romFileId)
    override suspend fun fillStateOwnership(gameId: Long, romFileId: Long) = fill("state_ownership", romFileId)
    override suspend fun fillPendingSyncQueue(gameId: Long, romFileId: Long) = fill("pending_sync_queue", romFileId)
    override suspend fun fillPendingConflicts(gameId: Long, romFileId: Long) = fill("pending_conflicts", romFileId)

    private fun fill(table: String, romFileId: Long) {
        filled += table to romFileId
    }
}
