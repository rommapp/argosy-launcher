package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.AudiobookInProgress
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.AudiobookSessionEntity
import com.nendo.argosy.data.model.AudiobookPosition
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface AudiobookProgressDao {

    @Query(
        "SELECT b.*, p.serverId AS progress_serverId, p.itemId AS progress_itemId, " +
            "p.currentTimeSeconds AS progress_currentTimeSeconds, p.durationSeconds AS progress_durationSeconds, " +
            "p.isFinished AS progress_isFinished, p.isHidden AS progress_isHidden, " +
            "p.lastUpdate AS progress_lastUpdate, p.isPending AS progress_isPending, p.speed AS progress_speed " +
            "FROM audiobook_progress p " +
            "JOIN audiobooks b ON b.serverId = p.serverId AND b.itemId = p.itemId " +
            "WHERE p.serverId IN (:serverIds) AND p.isFinished = 0 AND p.isHidden = 0 " +
            "AND p.currentTimeSeconds > 0 ORDER BY p.lastUpdate DESC"
    )
    fun observeContinueListening(serverIds: List<String>): Flow<List<AudiobookInProgress>>

    @Query("SELECT * FROM audiobook_progress WHERE serverId IN (:serverIds)")
    fun observeAll(serverIds: List<String>): Flow<List<AudiobookProgressEntity>>

    @Query("SELECT * FROM audiobook_progress WHERE serverId = :serverId AND itemId = :itemId")
    fun observe(serverId: String, itemId: String): Flow<AudiobookProgressEntity?>

    @Query("SELECT * FROM audiobook_progress WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun get(serverId: String, itemId: String): AudiobookProgressEntity?

    @Query("SELECT * FROM audiobook_progress WHERE serverId = :serverId")
    suspend fun getAll(serverId: String): List<AudiobookProgressEntity>

    @Query("SELECT * FROM audiobook_progress WHERE serverId = :serverId AND isPending = 1 ORDER BY lastUpdate")
    suspend fun getPending(serverId: String): List<AudiobookProgressEntity>

    @Upsert
    suspend fun upsert(rows: List<AudiobookProgressEntity>)

    @Query(
        "UPDATE audiobook_progress SET isPending = 0 " +
            "WHERE serverId = :serverId AND itemId = :itemId AND lastUpdate = :sentUpdate"
    )
    suspend fun settle(serverId: String, itemId: String, sentUpdate: Instant)

    @Query("SELECT * FROM audiobook_sessions WHERE serverId = :serverId ORDER BY startedAt")
    suspend fun getSessions(serverId: String): List<AudiobookSessionEntity>

    @Upsert
    suspend fun upsertSession(session: AudiobookSessionEntity)

    @Query("DELETE FROM audiobook_sessions WHERE id = :id AND updatedAt = :sentUpdate")
    suspend fun deleteSession(id: String, sentUpdate: Instant)

    @Query("DELETE FROM audiobook_sessions WHERE serverId = :serverId")
    suspend fun deleteSessions(serverId: String)

    @Query("DELETE FROM audiobook_progress WHERE serverId = :serverId")
    suspend fun deleteProgress(serverId: String)

    @Transaction
    suspend fun deleteServer(serverId: String) {
        deleteSessions(serverId)
        deleteProgress(serverId)
    }

    /**
     * Records where a book was left, pending until the server has it. The row always ends up newer
     * than it was, on a device whose clock is behind too.
     */
    @Transaction
    suspend fun recordPosition(serverId: String, itemId: String, position: AudiobookPosition, now: Instant) {
        val stored = get(serverId, itemId) ?: AudiobookProgressEntity(serverId, itemId)
        upsert(
            listOf(
                stored.copy(
                    currentTimeSeconds = position.seconds,
                    durationSeconds = position.durationSeconds,
                    isFinished = position.isFinished,
                    isHidden = false,
                    lastUpdate = maxOf(now, stored.lastUpdate.plusMillis(1)),
                    isPending = true
                )
            )
        )
    }

    /**
     * Takes a book out of Continue Listening, pending until the server knows. Listening to it again
     * brings it back.
     */
    @Transaction
    suspend fun hide(serverId: String, itemId: String, now: Instant) {
        val stored = get(serverId, itemId) ?: return
        upsert(
            listOf(
                stored.copy(
                    isHidden = true,
                    lastUpdate = maxOf(now, stored.lastUpdate.plusMillis(1)),
                    isPending = true
                )
            )
        )
    }

    @Transaction
    suspend fun setSpeed(serverId: String, itemId: String, speed: Float?) {
        val stored = get(serverId, itemId) ?: AudiobookProgressEntity(serverId, itemId)
        upsert(listOf(stored.copy(speed = speed)))
    }

    /**
     * Takes everything a server knows, [rows], as its state. A row that is pending or was updated later
     * than the server's stays as it is. A book the server lists no progress for goes back to its start.
     */
    @Transaction
    suspend fun applyServerProgress(serverId: String, rows: List<AudiobookProgressEntity>) {
        val stored = getAll(serverId).associateBy { it.itemId }
        val taken = rows.filter { row ->
            val mine = stored[row.itemId]
            mine == null || (!mine.isPending && mine.lastUpdate <= row.lastUpdate)
        }
        val listed = rows.mapTo(mutableSetOf()) { it.itemId }
        val restarted = stored.values
            .filter { it.itemId !in listed && !it.isPending && it.lastUpdate > Instant.EPOCH }
            .map { AudiobookProgressEntity(serverId, it.itemId, speed = it.speed) }
        upsert(taken.map { it.copy(speed = stored[it.itemId]?.speed) } + restarted)
    }

    /**
     * Replaces [sent] with the server's newer row, unless the book was listened to in the meantime.
     */
    @Transaction
    suspend fun takeServerRow(sent: AudiobookProgressEntity, server: AudiobookProgressEntity) {
        val stored = get(sent.serverId, sent.itemId) ?: return
        if (stored.lastUpdate != sent.lastUpdate) return
        upsert(listOf(server.copy(isPending = false, speed = stored.speed)))
    }
}
