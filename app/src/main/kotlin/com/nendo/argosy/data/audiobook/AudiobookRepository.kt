package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.dao.AudiobookDao
import com.nendo.argosy.data.local.dao.AudiobookProgressDao
import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookInProgress
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.AudiobookSessionEntity
import com.nendo.argosy.data.model.AudiobookListening
import com.nendo.argosy.data.model.AudiobookPosition
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerAccount
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class AudiobookDetails(
    val book: AudiobookEntity,
    val files: List<AudiobookFileEntity>,
    val chapters: List<AudiobookChapterEntity>,
    val progress: AudiobookProgressEntity?
)

/**
 * The audiobooks of every Audiobookshelf server signed in to, and where each one was left.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class AudiobookRepository @Inject constructor(
    private val serverStore: AudiobookshelfServerStore,
    private val api: AudiobookshelfApiClient,
    private val bookDao: AudiobookDao,
    private val progressDao: AudiobookProgressDao,
    private val librarySync: AudiobookLibrarySync,
    private val progressSync: AudiobookProgressSync,
    private val folder: AudiobookFolder
) {
    /**
     * Servers signed in to, and those that ended their sign-in and wait for a new one.
     */
    val servers: Flow<List<AudiobookServer>> =
        serverStore.accounts.map { accounts -> accounts.mapNotNull { it.toServer() } }.distinctUntilChanged()

    private val serverIds: Flow<List<String>> =
        servers.map { servers -> servers.map { it.id } }.distinctUntilChanged()

    val continueListening: Flow<List<AudiobookInProgress>> =
        serverIds.flatMapLatest { progressDao.observeContinueListening(it) }

    val library: Flow<List<AudiobookEntity>> = serverIds.flatMapLatest { bookDao.observeLibrary(it) }

    val progress: Flow<List<AudiobookProgressEntity>> = serverIds.flatMapLatest { progressDao.observeAll(it) }

    /**
     * Whether covers are drawn square, as the servers' libraries are set up.
     */
    val hasSquareCovers: Flow<Boolean> =
        serverIds.flatMapLatest { bookDao.observeHasTallCovers(it) }.map { !it }.distinctUntilChanged()

    fun observeBook(serverId: String, itemId: String): Flow<AudiobookDetails?> = combine(
        bookDao.observeBook(serverId, itemId),
        bookDao.observeFiles(serverId, itemId),
        bookDao.observeChapters(serverId, itemId),
        progressDao.observe(serverId, itemId)
    ) { book, files, chapters, progress -> book?.let { AudiobookDetails(it, files, chapters, progress) } }

    /**
     * Where a book's cover is, which is the [bookFolder] of a downloaded book that came with one.
     */
    fun coverUrl(server: AudiobookServer, book: AudiobookEntity, bookFolder: File?): String? {
        val stored = bookFolder?.let(folder::coverIn)?.takeIf { it.isFile }
        return stored?.toURI()?.toString()
            ?: api.coverUrl(server.address, book.itemId, book.updatedAt?.toEpochMilli())
    }

    suspend fun coverUrl(book: AudiobookEntity): String? = withContext(Dispatchers.IO) {
        servers.first().firstOrNull { it.id == book.serverId }
            ?.let { coverUrl(it, book, bookDao.getFinishedDownload(book.serverId, book.itemId)?.let(folder::of)) }
    }

    suspend fun coverUrl(serverId: String, itemId: String): String? = bookDao.getBook(serverId, itemId)?.let { coverUrl(it) }

    /**
     * Exchanges progress with a server and then syncs its libraries, the books in progress first.
     */
    suspend fun sync(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        refreshContinueListening(serverId).onFailure { return@withContext Result.failure(it) }
        librarySync.sync(serverId)
    }

    suspend fun refreshContinueListening(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        progressSync.refresh(serverId).onFailure { return@withContext Result.failure(it) }
        librarySync.syncInProgress(serverId)
    }

    suspend fun refreshBook(serverId: String, itemId: String): Result<Unit> =
        withContext(Dispatchers.IO) { librarySync.syncBook(serverId, itemId) }

    /**
     * Stores where a book was left and then sends it. On a failure it stays here until
     * [sendPending] gets it through.
     */
    suspend fun saveProgress(serverId: String, itemId: String, position: AudiobookPosition): Result<Unit> =
        withContext(Dispatchers.IO) {
            progressDao.recordPosition(serverId, itemId, position, now())
            progressSync.send(serverId, itemId)
        }

    suspend fun removeFromContinueListening(serverId: String, itemId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            progressDao.hide(serverId, itemId, now())
            progressSync.send(serverId, itemId)
        }

    /**
     * Stores where a book is without sending it. [sendPending] sends it.
     */
    suspend fun recordPosition(serverId: String, itemId: String, position: AudiobookPosition) =
        withContext(Dispatchers.IO) { progressDao.recordPosition(serverId, itemId, position, now()) }

    /**
     * Stores listening for the server's listening stats. [sendPending] sends it.
     */
    suspend fun recordListening(serverId: String, itemId: String, listening: AudiobookListening) =
        withContext(Dispatchers.IO) {
            val book = bookDao.getBook(serverId, itemId) ?: return@withContext
            progressDao.upsertSession(
                AudiobookSessionEntity(
                    id = listening.id,
                    serverId = serverId,
                    itemId = itemId,
                    libraryId = book.libraryId,
                    mediaId = book.mediaId,
                    title = book.title,
                    author = book.author,
                    durationSeconds = book.durationSeconds,
                    startTimeSeconds = listening.startSeconds,
                    currentTimeSeconds = listening.currentSeconds,
                    listenedSeconds = listening.listenedSeconds,
                    startedAt = listening.startedAt,
                    updatedAt = now()
                )
            )
        }

    /**
     * Keeps a playback speed for one book, or goes back to normal speed with null.
     */
    suspend fun setSpeed(serverId: String, itemId: String, speed: Float?) =
        progressDao.setSpeed(serverId, itemId, speed)

    /**
     * Sends everything waiting, server by server. A server out of reach keeps what it is owed.
     */
    suspend fun sendPending() = withContext(Dispatchers.IO) {
        serverStore.accounts.first().filter { it.isSignedIn }.forEach { progressSync.sendPending(it.server.id) }
    }

    suspend fun sendPending(serverId: String): Result<Unit> =
        withContext(Dispatchers.IO) { progressSync.sendPending(serverId) }

    /**
     * How many books were listened to with the server not told yet.
     */
    suspend fun unsentBooks(serverId: String): Int = withContext(Dispatchers.IO) {
        val places = progressDao.getPending(serverId).map { it.itemId }
        (places + progressDao.getSessions(serverId).map { it.itemId }).distinct().size
    }

    /**
     * Deletes everything stored here about a server's books and the places in them.
     */
    suspend fun forgetServer(serverId: String) = withContext(Dispatchers.IO) {
        bookDao.deleteServer(serverId)
        progressDao.deleteServer(serverId)
    }

    private fun AudiobookshelfServerAccount.toServer(): AudiobookServer? {
        val username = server.username ?: return null
        if (!isSignedIn && !server.needsSignIn) return null
        return AudiobookServer(server.id, server.address, username, server.version, needsSignIn = !isSignedIn)
    }

    private fun now(): Instant = Instant.ofEpochMilli(System.currentTimeMillis())
}
