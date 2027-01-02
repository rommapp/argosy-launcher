package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.dao.AudiobookDao
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.romm.LibrarySyncPace
import com.nendo.argosy.util.KeyedMutex
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookLibrarySync"

/**
 * Brings the books of a server onto this device, without their files and chapters.
 */
@Singleton
class AudiobookLibrarySync @Inject constructor(
    private val session: AudiobookshelfSession,
    private val api: AudiobookshelfApiClient,
    private val dao: AudiobookDao,
    private val pace: LibrarySyncPace
) {
    private val syncs = KeyedMutex()

    /**
     * Syncs every audiobook library of a server. Books are removed only from a library whose whole
     * list arrived.
     */
    suspend fun sync(serverId: String): Result<Unit> = syncs[serverId].withLock {
        val libraries = session.call(serverId, api::libraries).getOrElse { return Result.failure(it) }
        val shelves = libraries.filterNot { it.isPodcasts }.mapNotNull { it.toLibrary(serverId) }
        dao.replaceLibraries(serverId, shelves)
        val libraryIds = shelves.map { it.libraryId }
        libraryIds.forEach { libraryId ->
            syncLibrary(serverId, libraryId).onFailure { return Result.failure(it) }
        }
        if (libraries.all { it.id != null }) {
            (dao.getLibraryIds(serverId) - libraryIds.toSet()).forEach { libraryId ->
                dao.removeMissing(serverId, dao.getItemIds(serverId, libraryId))
            }
        }
        Result.success(Unit)
    }

    /**
     * Stores the books being listened to, which the server answers in one call.
     */
    suspend fun syncInProgress(serverId: String): Result<Unit> =
        session.call(serverId, api::itemsInProgress).map { items ->
            dao.storePage(serverId, items.mapNotNull { it.toBook(serverId) })
        }

    /**
     * Stores one book with its files and chapters.
     */
    suspend fun syncBook(serverId: String, itemId: String): Result<Unit> {
        val item = session.call(serverId) { address, token -> api.item(address, token, itemId) }
            .getOrElse { return Result.failure(it) }
        val book = item.toBook(serverId, dao.getBook(serverId, itemId)?.libraryId)
            ?: return Result.failure(IOException("The answer is not an audiobook"))
        dao.storeDetails(book, item.media?.toFiles(serverId, itemId), item.media?.toChapters(serverId, itemId))
        return Result.success(Unit)
    }

    private suspend fun syncLibrary(serverId: String, libraryId: String): Result<Unit> {
        val pageSize = pace.nextPageSize()
        val listed = mutableSetOf<String>()
        val books = mutableSetOf<String>()
        val totals = mutableSetOf<Int?>()
        var page = 0
        do {
            if (page > 0) pace.awaitTurn()
            val answer = session.call(serverId) { address, token ->
                api.items(address, token, libraryId, page, pageSize)
            }.getOrElse { return Result.failure(it) }
            val items = answer.results ?: return Result.failure(IOException("The answer has no books"))
            val found = items.mapNotNull { it.toBook(serverId, libraryId) }
            dao.storePage(serverId, found)
            books += found.map { it.itemId }
            totals += answer.total
            page++
            val hasNew = listed.addAll(items.mapNotNull { it.id })
        } while (hasNew && (answer.total == null || page * pageSize < answer.total))

        val total = totals.singleOrNull()
        if (total != null && listed.size >= total) {
            dao.removeMissing(serverId, dao.getItemIds(serverId, libraryId) - books)
        } else {
            Logger.info(TAG, "A library changed while it was read, no books removed")
        }
        return Result.success(Unit)
    }
}
