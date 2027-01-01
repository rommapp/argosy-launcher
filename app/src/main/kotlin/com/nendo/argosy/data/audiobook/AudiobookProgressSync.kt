package com.nendo.argosy.data.audiobook

import android.os.Build
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.local.dao.AudiobookProgressDao
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.AudiobookSessionEntity
import com.nendo.argosy.data.preferences.AudiobookshelfPreferencesRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfDeviceDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfHttpException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfProgressUpdate
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSessionsRequest
import com.nendo.argosy.util.KeyedMutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private const val SESSIONS_PER_REQUEST = 50
private val BOOK_REFUSALS = setOf(400, 403, 404)

/**
 * Exchanges progress with the servers. A position waiting here is sent unless the server's own is
 * newer, in which case the server's is taken.
 */
@Singleton
class AudiobookProgressSync @Inject constructor(
    private val session: AudiobookshelfSession,
    private val api: AudiobookshelfApiClient,
    private val dao: AudiobookProgressDao,
    private val preferences: AudiobookshelfPreferencesRepository
) {
    private val exchanges = KeyedMutex()

    suspend fun send(serverId: String, itemId: String): Result<Unit> = exchanges[serverId].withLock {
        val row = dao.get(serverId, itemId)
        if (row == null || !row.isPending) Result.success(Unit) else sendPosition(row)
    }

    /**
     * Sends everything waiting for a server. One the server turns down stays and doesn't hold up the rest.
     */
    suspend fun sendPending(serverId: String): Result<Unit> = exchanges[serverId].withLock { sendAll(serverId) }

    /**
     * Sends what is waiting, and then takes the server's progress for every other book.
     */
    suspend fun refresh(serverId: String): Result<Unit> = exchanges[serverId].withLock {
        sendAll(serverId).onFailure { if (!it.isBookRefusal()) return Result.failure(it) }
        session.call(serverId, api::allProgress).map { progress ->
            dao.applyServerProgress(serverId, progress.mapNotNull { it.toProgress(serverId) })
        }
    }

    private suspend fun sendAll(serverId: String): Result<Unit> {
        var refusal: Throwable? = null
        dao.getSessions(serverId).chunked(SESSIONS_PER_REQUEST).forEach { sessions ->
            sendSessions(serverId, sessions).onFailure {
                if (!it.isBookRefusal()) return Result.failure(it)
                refusal = it
            }
        }
        dao.getPending(serverId).forEach { row ->
            sendPosition(row).onFailure {
                if (!it.isBookRefusal()) return Result.failure(it)
                refusal = it
            }
        }
        return refusal?.let { Result.failure(it) } ?: Result.success(Unit)
    }

    private suspend fun sendPosition(row: AudiobookProgressEntity): Result<Unit> {
        val known = session.call(row.serverId) { address, token -> api.itemProgress(address, token, row.itemId) }
            .getOrElse { return Result.failure(it) }
            ?.toProgress(row.serverId)
        if (known != null && known.lastUpdate > row.lastUpdate) {
            dao.takeServerRow(sent = row, server = known)
            return Result.success(Unit)
        }
        val update = row.toUpdate()
        if (known?.isFinished == true && !row.isFinished) {
            val reopening = AudiobookshelfProgressUpdate(isFinished = false, lastUpdate = update.lastUpdate)
            sendUpdate(row, reopening).onFailure { return Result.failure(it) }
        }
        return sendUpdate(row, update).map { dao.settle(row.serverId, row.itemId, row.lastUpdate) }
    }

    private suspend fun sendUpdate(row: AudiobookProgressEntity, update: AudiobookshelfProgressUpdate): Result<Unit> =
        session.call(row.serverId) { address, token -> api.updateProgress(address, token, row.itemId, update) }

    private suspend fun sendSessions(serverId: String, sessions: List<AudiobookSessionEntity>): Result<Unit> {
        val request = AudiobookshelfSessionsRequest(sessions.map { it.toDto() }, device())
        return session.call(serverId) { address, token -> api.sendSessions(address, token, request) }
            .map { refused ->
                sessions.filterNot { it.id in refused }.forEach { dao.deleteSession(it.id, it.updatedAt) }
            }
    }

    private suspend fun device() = AudiobookshelfDeviceDto(
        deviceId = preferences.deviceId(),
        clientVersion = BuildConfig.VERSION_NAME,
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        sdkVersion = Build.VERSION.SDK_INT
    )

    private fun Throwable.isBookRefusal(): Boolean = this is AudiobookshelfHttpException && code in BOOK_REFUSALS
}
