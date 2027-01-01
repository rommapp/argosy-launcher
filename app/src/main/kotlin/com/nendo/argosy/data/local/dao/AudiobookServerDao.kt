package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookServerDao {

    @Query("SELECT * FROM audiobook_servers ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<AudiobookServerEntity>>

    @Query("SELECT * FROM audiobook_servers ORDER BY addedAt DESC")
    suspend fun getAll(): List<AudiobookServerEntity>

    @Query("SELECT * FROM audiobook_servers WHERE id = :serverId")
    suspend fun get(serverId: String): AudiobookServerEntity?

    @Upsert
    suspend fun upsert(server: AudiobookServerEntity)

    @Query("UPDATE audiobook_servers SET username = :username WHERE id = :serverId")
    suspend fun setUsername(serverId: String, username: String)

    @Query("UPDATE audiobook_servers SET version = :version WHERE address = :address")
    suspend fun setVersion(address: String, version: String)

    @Query("UPDATE audiobook_servers SET needsSignIn = :needsSignIn WHERE id = :serverId")
    suspend fun setNeedsSignIn(serverId: String, needsSignIn: Boolean)

    @Query("DELETE FROM audiobook_servers WHERE id = :serverId")
    suspend fun delete(serverId: String)
}
