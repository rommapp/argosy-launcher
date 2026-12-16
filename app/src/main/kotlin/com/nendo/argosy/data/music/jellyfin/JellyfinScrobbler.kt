package com.nendo.argosy.data.music.jellyfin

import com.nendo.argosy.data.local.dao.MusicListenDao
import com.nendo.argosy.data.local.entity.MusicListenEntity
import com.nendo.argosy.data.music.identity.MusicAccountReader
import com.nendo.argosy.data.music.stats.MusicScrobbler
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiClient
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.nendo.argosy.data.remote.jellyfin.JellyfinResult
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "JellyfinScrobbler"
private const val FLUSH_BATCH = 50
private val FLUSH_INTERVAL_MS = TimeUnit.MINUTES.toMillis(15)

/**
 * Reports Jellyfin plays. A counted listen is marked pending and submitted as played at its original
 * start time; pending listens flush oldest first at start, whenever the server connection comes up,
 * and every 15 minutes. Nothing is reported while a track plays.
 */
@Singleton
class JellyfinScrobbler @Inject constructor(
    private val apiClient: JellyfinApiClient,
    private val connectionManager: JellyfinConnectionManager,
    private val listenDao: MusicListenDao,
    private val accountReader: MusicAccountReader
) : MusicScrobbler {
    override val source: MusicSourceKind = MusicSourceKind.JELLYFIN

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flushLock = Mutex()

    init {
        scope.launch {
            while (true) {
                flush()
                delay(FLUSH_INTERVAL_MS)
            }
        }
        scope.launch {
            connectionManager.connectionState
                .map { it is JellyfinConnectionState.Connected }
                .distinctUntilChanged()
                .filter { it }
                .collect { flush() }
        }
    }

    override suspend fun submitCounted(ownerKey: Long, listenId: Long) {
        listenDao.markScrobblePending(ownerKey, listenId)
        flush()
    }

    suspend fun flush() {
        val userId = apiClient.currentUserId() ?: return
        if (!connectionManager.isConnected()) return
        val accounts = accountReader.current()
        flushPending(userId, accounts.ownerKey, accounts.jellyfinAccountKey)
    }

    internal suspend fun flushPending(userId: String, ownerKey: Long, accountKey: String): Int =
        flushLock.withLock {
            var sent = 0
            var more = true
            while (more) {
                val batch = listenDao.pendingScrobbles(ownerKey, source.token, accountKey, FLUSH_BATCH)
                val accepted = batch.takeWhile { submit(userId, it) }.size
                sent += accepted
                more = accepted == FLUSH_BATCH
            }
            sent
        }

    private suspend fun submit(userId: String, listen: MusicListenEntity): Boolean {
        val result = apiClient.markPlayedAt(listen.sourceTrackId, userId, Instant.ofEpochMilli(listen.startedAt))
        if (result is JellyfinResult.Error) {
            Logger.verbose(TAG) { "Listen report held for retry: ${result.message}" }
            return false
        }
        listenDao.markScrobbleSent(listen.ownerKey, listen.id, System.currentTimeMillis())
        return true
    }
}
