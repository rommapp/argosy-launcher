package com.nendo.argosy.data.sync.fixtures

import com.nendo.argosy.data.local.dao.MainRomFile
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameFileEntity

/**
 * One game's main file. [filled] lists the tables whose records were moved, and to which file.
 */
class FakeSaveVersionDao(
    var localPath: String? = null,
    var mainFile: Long = 0L,
    var recorded: MainRomFile? = null
) : SaveVersionDao {
    val filled = mutableListOf<Pair<String, Long>>()
    val movedFrom = mutableSetOf<Long>()
    var fileRows: List<GameFileEntity> = emptyList()

    override suspend fun mainFileOf(gameId: Long): Long = mainFile

    override suspend fun mainFileAt(gameId: Long, localPath: String): Long? =
        mainFile.takeIf { localPath == this.localPath }

    override suspend fun recordedMainFile(gameId: Long): MainRomFile? = recorded

    override suspend fun setMainFile(gameId: Long, romFileId: Long) {
        mainFile = romFileId
    }

    override suspend fun filesWithoutListedId(
        gameId: Long,
        romId: Long,
        listedIds: List<Long>,
        isComplete: Boolean
    ): List<GameFileEntity> =
        fileRows.filter { it.rommFileId == null || (isComplete && it.rommFileId !in listedIds) }

    override suspend fun setRommFileId(fileRowId: Long, rommFileId: Long) {
        fileRows = fileRows.map { if (it.id == fileRowId) it.copy(rommFileId = rommFileId) else it }
    }

    override suspend fun hasFile(gameId: Long, rommFileId: Long): Boolean = fileRows.any { it.rommFileId == rommFileId }

    override suspend fun moveSaveCache(gameId: Long, from: Long, to: Long) = move("save_cache", from, to)
    override suspend fun moveSaveSync(gameId: Long, from: Long, to: Long) = move("save_sync", from, to)
    override suspend fun moveSaveChannels(gameId: Long, from: Long, to: Long) = move("save_channels", from, to)
    override suspend fun moveSnapshotChannels(gameId: Long, from: Long, to: Long) = move("snapshot_channels", from, to)
    override suspend fun moveSaveOwnership(gameId: Long, from: Long, to: Long) = move("save_ownership", from, to)
    override suspend fun moveStateCache(gameId: Long, from: Long, to: Long) = move("state_cache", from, to)
    override suspend fun moveStateOwnership(gameId: Long, from: Long, to: Long) = move("state_ownership", from, to)
    override suspend fun movePendingSyncQueue(gameId: Long, from: Long, to: Long) = move("pending_sync_queue", from, to)
    override suspend fun movePendingConflicts(gameId: Long, from: Long, to: Long) = move("pending_conflicts", from, to)

    private fun move(table: String, from: Long, to: Long) {
        filled += table to to
        movedFrom += from
    }
}
