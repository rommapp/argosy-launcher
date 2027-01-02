package com.nendo.argosy.data.audiobook

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.nendo.argosy.data.local.dao.AudiobookDao
import com.nendo.argosy.data.local.dao.AudiobookDownloadDao
import com.nendo.argosy.data.local.dao.AudiobookProgressDao
import com.nendo.argosy.data.local.dao.AudiobookServerDao
import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.AudiobookDownloadRow
import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookInProgress
import com.nendo.argosy.data.local.entity.AudiobookLibraryEntity
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import com.nendo.argosy.data.local.entity.AudiobookSessionEntity
import com.nendo.argosy.data.model.AudiobookDownloadState
import com.nendo.argosy.data.preferences.AudiobookshelfPreferencesRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfAccount
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfRoutes
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.romm.LibrarySyncPace
import com.nendo.argosy.data.remote.ssl.UserCertStore
import com.squareup.moshi.Moshi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.Instant

class MemoryPreferences(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(state.value).toPreferences().also { state.value = it }
}

class FakeAudiobookServerDao : AudiobookServerDao {
    val rows = MutableStateFlow(emptyList<AudiobookServerEntity>())

    override fun observeAll(): Flow<List<AudiobookServerEntity>> =
        rows.map { all -> all.sortedBy { it.addedAt } }

    override suspend fun getAll(): List<AudiobookServerEntity> = observeAll().first()

    override suspend fun get(serverId: String): AudiobookServerEntity? = rows.value.firstOrNull { it.id == serverId }

    override suspend fun upsert(server: AudiobookServerEntity) =
        rows.update { all -> all.filterNot { it.id == server.id } + server }

    override suspend fun setUsername(serverId: String, username: String) =
        change({ it.id == serverId }) { it.copy(username = username) }

    override suspend fun setVersion(address: String, version: String) =
        change({ it.address == address }) { it.copy(version = version) }

    override suspend fun setSecondAddress(serverId: String, secondAddress: String?) =
        change({ it.id == serverId }) { it.copy(secondAddress = secondAddress) }

    override suspend fun setNeedsSignIn(serverId: String, needsSignIn: Boolean) =
        change({ it.id == serverId }) { it.copy(needsSignIn = needsSignIn) }

    override suspend fun delete(serverId: String) = rows.update { all -> all.filterNot { it.id == serverId } }

    private fun change(
        matches: (AudiobookServerEntity) -> Boolean,
        change: (AudiobookServerEntity) -> AudiobookServerEntity
    ) = rows.update { all -> all.map { if (matches(it)) change(it) else it } }
}

class FakeAudiobookDao : AudiobookDao {
    val books = MutableStateFlow(emptyList<AudiobookEntity>())
    val files = MutableStateFlow(emptyList<AudiobookFileEntity>())
    val chapters = MutableStateFlow(emptyList<AudiobookChapterEntity>())
    val libraries = MutableStateFlow(emptyList<AudiobookLibraryEntity>())
    val downloads = MutableStateFlow(emptyList<AudiobookDownloadEntity>())

    override fun observeLibrary(serverIds: List<String>): Flow<List<AudiobookEntity>> =
        books.map { all -> all.filter { it.serverId in serverIds }.sortedBy { it.sortTitle.lowercase() } }

    override fun observeHasTallCovers(serverIds: List<String>): Flow<Boolean> =
        combine(libraries, books) { libraries, books ->
            val withBooks = books.map { it.serverId to it.libraryId }.toSet()
            libraries.any {
                it.serverId in serverIds && !it.hasSquareCovers && (it.serverId to it.libraryId) in withBooks
            }
        }

    override suspend fun upsertLibraries(libraries: List<AudiobookLibraryEntity>) {
        val keys = libraries.map { it.serverId to it.libraryId }.toSet()
        this.libraries.update { all -> all.filterNot { (it.serverId to it.libraryId) in keys } + libraries }
    }

    override suspend fun deleteLibraries(serverId: String) =
        libraries.update { all -> all.filterNot { it.serverId == serverId } }

    override fun observeBook(serverId: String, itemId: String): Flow<AudiobookEntity?> =
        books.map { all -> all.firstOrNull { it.serverId == serverId && it.itemId == itemId } }

    override fun observeFiles(serverId: String, itemId: String): Flow<List<AudiobookFileEntity>> =
        files.map { all ->
            all.filter { it.serverId == serverId && it.itemId == itemId }.sortedBy { it.fileIndex }
        }

    override fun observeChapters(serverId: String, itemId: String): Flow<List<AudiobookChapterEntity>> =
        chapters.map { all ->
            all.filter { it.serverId == serverId && it.itemId == itemId }.sortedBy { it.chapterIndex }
        }

    override suspend fun getBook(serverId: String, itemId: String): AudiobookEntity? =
        observeBook(serverId, itemId).first()

    override suspend fun getBooks(serverId: String, itemIds: List<String>): List<AudiobookEntity> =
        books.value.filter { it.serverId == serverId && it.itemId in itemIds }

    override suspend fun getFiles(serverId: String, itemId: String): List<AudiobookFileEntity> =
        observeFiles(serverId, itemId).first()

    override suspend fun getItemIds(serverId: String, libraryId: String): List<String> =
        books.value.filter { it.serverId == serverId && it.libraryId == libraryId }.map { it.itemId }

    override suspend fun getLatestItemIds(serverId: String, limit: Int): List<String> =
        books.value.filter { it.serverId == serverId }.sortedByDescending { it.updatedAt }.take(limit).map { it.itemId }

    override suspend fun getLibraryIds(serverId: String): List<String> =
        books.value.filter { it.serverId == serverId }.map { it.libraryId }.distinct()

    override suspend fun getItemIdsWithDownload(serverId: String): List<String> =
        downloads.value.filter { it.serverId == serverId }.map { it.itemId }

    override suspend fun getFinishedDownload(serverId: String, itemId: String): AudiobookDownloadEntity? =
        downloads.value.firstOrNull {
            it.serverId == serverId && it.itemId == itemId && it.state == AudiobookDownloadState.DONE
        }

    override suspend fun setLocalPath(serverId: String, itemId: String, ino: String, path: String) =
        changeFiles({ it.serverId == serverId && it.itemId == itemId && it.ino == ino }) { it.copy(localPath = path) }

    override suspend fun clearLocalPaths(serverId: String, itemId: String) =
        changeFiles({ it.serverId == serverId && it.itemId == itemId }) { it.copy(localPath = null) }

    private fun changeFiles(
        matches: (AudiobookFileEntity) -> Boolean,
        change: (AudiobookFileEntity) -> AudiobookFileEntity
    ) = files.update { all -> all.map { if (matches(it)) change(it) else it } }

    override suspend fun upsertBooks(books: List<AudiobookEntity>) {
        val keys = books.map { it.serverId to it.itemId }.toSet()
        this.books.update { all -> all.filterNot { (it.serverId to it.itemId) in keys } + books }
    }

    override suspend fun upsertFiles(files: List<AudiobookFileEntity>) {
        val keys = files.map { Triple(it.serverId, it.itemId, it.ino) }.toSet()
        this.files.update { all -> all.filterNot { Triple(it.serverId, it.itemId, it.ino) in keys } + files }
    }

    override suspend fun upsertChapters(chapters: List<AudiobookChapterEntity>) {
        val keys = chapters.map { Triple(it.serverId, it.itemId, it.chapterIndex) }.toSet()
        this.chapters.update { all ->
            all.filterNot { Triple(it.serverId, it.itemId, it.chapterIndex) in keys } + chapters
        }
    }

    override suspend fun deleteBooks(serverId: String, itemIds: List<String>) =
        books.update { all -> all.filterNot { it.serverId == serverId && it.itemId in itemIds } }

    override suspend fun deleteFiles(serverId: String, itemIds: List<String>) =
        files.update { all -> all.filterNot { it.serverId == serverId && it.itemId in itemIds } }

    override suspend fun deleteChapters(serverId: String, itemIds: List<String>) =
        chapters.update { all -> all.filterNot { it.serverId == serverId && it.itemId in itemIds } }

    override suspend fun deleteAllBooks(serverId: String) =
        books.update { all -> all.filterNot { it.serverId == serverId } }

    override suspend fun deleteAllFiles(serverId: String) =
        files.update { all -> all.filterNot { it.serverId == serverId } }

    override suspend fun deleteAllChapters(serverId: String) =
        chapters.update { all -> all.filterNot { it.serverId == serverId } }
}

class FakeAudiobookDownloadDao(private val books: FakeAudiobookDao) : AudiobookDownloadDao {
    private val rows = books.downloads

    override fun observeAll(): Flow<List<AudiobookDownloadRow>> = combine(rows, books.books) { rows, books ->
        rows.sortedBy { it.queuedAt }.mapNotNull { row ->
            books.firstOrNull { it.serverId == row.serverId && it.itemId == row.itemId }
                ?.let { AudiobookDownloadRow(row, it.title, it.author) }
        }
    }

    override suspend fun getAll(): List<AudiobookDownloadEntity> = rows.value.sortedBy { it.queuedAt }

    override suspend fun setFolder(serverId: String, itemId: String, folder: String) =
        change(serverId, itemId) { it.copy(folder = folder) }

    override suspend fun get(serverId: String, itemId: String): AudiobookDownloadEntity? =
        rows.value.firstOrNull { it.serverId == serverId && it.itemId == itemId }

    override suspend fun getByState(state: AudiobookDownloadState): List<AudiobookDownloadEntity> =
        rows.value.filter { it.state == state }.sortedBy { it.queuedAt }

    override suspend fun upsert(download: AudiobookDownloadEntity) = rows.update { all ->
        all.filterNot { it.serverId == download.serverId && it.itemId == download.itemId } + download
    }

    override suspend fun setState(serverId: String, itemId: String, state: AudiobookDownloadState, failure: String?) =
        change(serverId, itemId) { it.copy(state = state, failure = failure) }

    override suspend fun setBytes(serverId: String, itemId: String, downloadedBytes: Long, totalBytes: Long) =
        change(serverId, itemId) { it.copy(downloadedBytes = downloadedBytes, totalBytes = totalBytes) }

    override suspend fun setPart(serverId: String, itemId: String, ino: String?, validator: String?, totalBytes: Long?) =
        change(serverId, itemId) { it.copy(partIno = ino, partValidator = validator, partTotalBytes = totalBytes) }

    override suspend fun delete(serverId: String, itemId: String) =
        rows.update { all -> all.filterNot { it.serverId == serverId && it.itemId == itemId } }

    private fun change(serverId: String, itemId: String, change: (AudiobookDownloadEntity) -> AudiobookDownloadEntity) =
        rows.update { all -> all.map { if (it.serverId == serverId && it.itemId == itemId) change(it) else it } }
}

class FakeAudiobookProgressDao(private val books: FakeAudiobookDao) : AudiobookProgressDao {
    val rows = MutableStateFlow(emptyList<AudiobookProgressEntity>())
    val sessions = MutableStateFlow(emptyList<AudiobookSessionEntity>())

    override fun observeContinueListening(serverIds: List<String>): Flow<List<AudiobookInProgress>> =
        rows.map { all ->
            all.filter { it.serverId in serverIds && !it.isFinished && !it.isHidden && it.currentTimeSeconds > 0 }
                .sortedByDescending { it.lastUpdate }
                .mapNotNull { row -> books.getBook(row.serverId, row.itemId)?.let { AudiobookInProgress(it, row) } }
        }

    override fun observeAll(serverIds: List<String>): Flow<List<AudiobookProgressEntity>> =
        rows.map { all -> all.filter { it.serverId in serverIds } }

    override fun observe(serverId: String, itemId: String): Flow<AudiobookProgressEntity?> =
        rows.map { all -> all.firstOrNull { it.serverId == serverId && it.itemId == itemId } }

    override suspend fun get(serverId: String, itemId: String): AudiobookProgressEntity? =
        observe(serverId, itemId).first()

    override suspend fun getAll(serverId: String): List<AudiobookProgressEntity> =
        rows.value.filter { it.serverId == serverId }

    override suspend fun getPending(serverId: String): List<AudiobookProgressEntity> =
        getAll(serverId).filter { it.isPending }.sortedBy { it.lastUpdate }

    override suspend fun upsert(rows: List<AudiobookProgressEntity>) {
        val keys = rows.map { it.serverId to it.itemId }.toSet()
        this.rows.update { all -> all.filterNot { (it.serverId to it.itemId) in keys } + rows }
    }

    override suspend fun settle(serverId: String, itemId: String, sentUpdate: Instant) = rows.update { all ->
        all.map {
            val isSent = it.serverId == serverId && it.itemId == itemId && it.lastUpdate == sentUpdate
            if (isSent) it.copy(isPending = false) else it
        }
    }

    override suspend fun getSessions(serverId: String): List<AudiobookSessionEntity> =
        sessions.value.filter { it.serverId == serverId }.sortedBy { it.startedAt }

    override suspend fun upsertSession(session: AudiobookSessionEntity) =
        sessions.update { all -> all.filterNot { it.id == session.id } + session }

    override suspend fun deleteSession(id: String, sentUpdate: Instant) =
        sessions.update { all -> all.filterNot { it.id == id && it.updatedAt == sentUpdate } }

    override suspend fun deleteSessions(serverId: String) =
        sessions.update { all -> all.filterNot { it.serverId == serverId } }

    override suspend fun deleteProgress(serverId: String) =
        rows.update { all -> all.filterNot { it.serverId == serverId } }
}

/**
 * The audiobook data layer over in-memory tables, talking to whatever address a test signs in to.
 */
class AudiobookBench(
    val store: DataStore<Preferences> = MemoryPreferences(),
    val folder: AudiobookFolder = AudiobookFolder({ File("build/no-audiobooks") })
) {
    private val moshi = Moshi.Builder().build()
    private val certs = mockk<UserCertStore> { every { trustManager() } returns null }

    val api = AudiobookshelfApiClient(moshi, certs)
    val preferences = AudiobookshelfPreferencesRepository(store, moshi)
    val serverDao = FakeAudiobookServerDao()
    val bookDao = FakeAudiobookDao()
    val progressDao = FakeAudiobookProgressDao(bookDao)
    val servers = AudiobookshelfServerStore(serverDao, preferences)
    val networks = MutableSharedFlow<Unit>()
    val routes = AudiobookshelfRoutes(
        serverDao, bookDao, api, networks, CoroutineScope(Dispatchers.IO + SupervisorJob()), System::currentTimeMillis
    )
    val session = AudiobookshelfSession(servers, api, routes)
    val repository = AudiobookRepository(
        serverStore = servers,
        api = api,
        bookDao = bookDao,
        progressDao = progressDao,
        librarySync = AudiobookLibrarySync(session, api, bookDao, LibrarySyncPace(playingPauseMs = 0L)),
        progressSync = AudiobookProgressSync(session, api, progressDao, preferences),
        folder = folder
    )

    /**
     * Signs in and returns the server's id.
     */
    suspend fun signIn(
        address: String,
        access: String = "a1",
        refresh: String? = "r1",
        username: String = "reader"
    ): String = servers.signIn(servers.add(address), AudiobookshelfAccount(username, access, refresh))!!

    /**
     * Adds a server beside the ones signed in to.
     */
    suspend fun addServer(id: String, address: String, access: String, refresh: String?) {
        serverDao.upsert(AudiobookServerEntity(id, address, "reader", null, false, Instant.ofEpochMilli(1)))
        preferences.setTokens(id, com.nendo.argosy.data.preferences.AudiobookshelfTokens(access, refresh))
    }
}
