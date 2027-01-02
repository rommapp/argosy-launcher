package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.AudiobookDownloadRow
import com.nendo.argosy.data.model.AudiobookDownloadState
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookDownloadDao {

    @Query(
        "SELECT d.*, b.title AS title, b.author AS author FROM audiobook_downloads d " +
            "JOIN audiobooks b ON b.serverId = d.serverId AND b.itemId = d.itemId " +
            "ORDER BY d.queuedAt, d.itemId"
    )
    fun observeAll(): Flow<List<AudiobookDownloadRow>>

    @Query("SELECT * FROM audiobook_downloads ORDER BY queuedAt, itemId")
    suspend fun getAll(): List<AudiobookDownloadEntity>

    @Query("UPDATE audiobook_downloads SET folder = :folder WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun setFolder(serverId: String, itemId: String, folder: String)

    @Query("SELECT * FROM audiobook_downloads WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun get(serverId: String, itemId: String): AudiobookDownloadEntity?

    @Query("SELECT * FROM audiobook_downloads WHERE state = :state ORDER BY queuedAt, itemId")
    suspend fun getByState(state: AudiobookDownloadState): List<AudiobookDownloadEntity>

    @Upsert
    suspend fun upsert(download: AudiobookDownloadEntity)

    @Query("UPDATE audiobook_downloads SET state = :state, failure = :failure WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun setState(serverId: String, itemId: String, state: AudiobookDownloadState, failure: String? = null)

    @Query(
        "UPDATE audiobook_downloads SET downloadedBytes = :downloadedBytes, totalBytes = :totalBytes " +
            "WHERE serverId = :serverId AND itemId = :itemId"
    )
    suspend fun setBytes(serverId: String, itemId: String, downloadedBytes: Long, totalBytes: Long)

    @Query(
        "UPDATE audiobook_downloads SET partIno = :ino, partValidator = :validator, partTotalBytes = :totalBytes " +
            "WHERE serverId = :serverId AND itemId = :itemId"
    )
    suspend fun setPart(serverId: String, itemId: String, ino: String?, validator: String?, totalBytes: Long?)

    @Query("DELETE FROM audiobook_downloads WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun delete(serverId: String, itemId: String)
}
