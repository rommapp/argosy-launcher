package com.nendo.argosy.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookLibraryEntity
import kotlinx.coroutines.flow.Flow

private const val IDS_PER_QUERY = 500

@Dao
interface AudiobookDao {

    @Query(
        "SELECT * FROM audiobooks WHERE serverId IN (:serverIds) " +
            "ORDER BY sortTitle COLLATE NOCASE, serverId, itemId"
    )
    fun observeLibrary(serverIds: List<String>): Flow<List<AudiobookEntity>>

    @Query(
        "SELECT EXISTS(SELECT 1 FROM audiobook_libraries l WHERE l.serverId IN (:serverIds) " +
            "AND l.hasSquareCovers = 0 AND EXISTS(SELECT 1 FROM audiobooks b " +
            "WHERE b.serverId = l.serverId AND b.libraryId = l.libraryId))"
    )
    fun observeHasTallCovers(serverIds: List<String>): Flow<Boolean>

    @Upsert
    suspend fun upsertLibraries(libraries: List<AudiobookLibraryEntity>)

    @Query("DELETE FROM audiobook_libraries WHERE serverId = :serverId")
    suspend fun deleteLibraries(serverId: String)

    @Transaction
    suspend fun replaceLibraries(serverId: String, libraries: List<AudiobookLibraryEntity>) {
        deleteLibraries(serverId)
        upsertLibraries(libraries)
    }

    @Query("SELECT * FROM audiobooks WHERE serverId = :serverId AND itemId = :itemId")
    fun observeBook(serverId: String, itemId: String): Flow<AudiobookEntity?>

    @Query("SELECT * FROM audiobook_files WHERE serverId = :serverId AND itemId = :itemId ORDER BY fileIndex")
    fun observeFiles(serverId: String, itemId: String): Flow<List<AudiobookFileEntity>>

    @Query("SELECT * FROM audiobook_chapters WHERE serverId = :serverId AND itemId = :itemId ORDER BY chapterIndex")
    fun observeChapters(serverId: String, itemId: String): Flow<List<AudiobookChapterEntity>>

    @Query("SELECT * FROM audiobooks WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun getBook(serverId: String, itemId: String): AudiobookEntity?

    @Query("SELECT * FROM audiobooks WHERE serverId = :serverId AND itemId IN (:itemIds)")
    suspend fun getBooks(serverId: String, itemIds: List<String>): List<AudiobookEntity>

    @Query("SELECT * FROM audiobook_files WHERE serverId = :serverId AND itemId = :itemId ORDER BY fileIndex")
    suspend fun getFiles(serverId: String, itemId: String): List<AudiobookFileEntity>

    @Query("SELECT itemId FROM audiobooks WHERE serverId = :serverId AND libraryId = :libraryId")
    suspend fun getItemIds(serverId: String, libraryId: String): List<String>

    @Query("SELECT itemId FROM audiobooks WHERE serverId = :serverId ORDER BY updatedAt DESC, itemId LIMIT :limit")
    suspend fun getLatestItemIds(serverId: String, limit: Int): List<String>

    @Query("SELECT DISTINCT libraryId FROM audiobooks WHERE serverId = :serverId")
    suspend fun getLibraryIds(serverId: String): List<String>

    @Query("SELECT itemId FROM audiobook_downloads WHERE serverId = :serverId")
    suspend fun getItemIdsWithDownload(serverId: String): List<String>

    @Query("SELECT * FROM audiobook_downloads WHERE serverId = :serverId AND itemId = :itemId AND state = 'DONE'")
    suspend fun getFinishedDownload(serverId: String, itemId: String): AudiobookDownloadEntity?

    @Query("UPDATE audiobook_files SET localPath = :path WHERE serverId = :serverId AND itemId = :itemId AND ino = :ino")
    suspend fun setLocalPath(serverId: String, itemId: String, ino: String, path: String)

    @Query("UPDATE audiobook_files SET localPath = NULL WHERE serverId = :serverId AND itemId = :itemId")
    suspend fun clearLocalPaths(serverId: String, itemId: String)

    @Upsert
    suspend fun upsertBooks(books: List<AudiobookEntity>)

    @Upsert
    suspend fun upsertFiles(files: List<AudiobookFileEntity>)

    @Upsert
    suspend fun upsertChapters(chapters: List<AudiobookChapterEntity>)

    @Query("DELETE FROM audiobooks WHERE serverId = :serverId AND itemId IN (:itemIds)")
    suspend fun deleteBooks(serverId: String, itemIds: List<String>)

    @Query("DELETE FROM audiobook_files WHERE serverId = :serverId AND itemId IN (:itemIds)")
    suspend fun deleteFiles(serverId: String, itemIds: List<String>)

    @Query("DELETE FROM audiobook_chapters WHERE serverId = :serverId AND itemId IN (:itemIds)")
    suspend fun deleteChapters(serverId: String, itemIds: List<String>)

    @Query("DELETE FROM audiobooks WHERE serverId = :serverId")
    suspend fun deleteAllBooks(serverId: String)

    @Query("DELETE FROM audiobook_files WHERE serverId = :serverId")
    suspend fun deleteAllFiles(serverId: String)

    @Query("DELETE FROM audiobook_chapters WHERE serverId = :serverId")
    suspend fun deleteAllChapters(serverId: String)

    @Transaction
    suspend fun deleteServer(serverId: String) {
        deleteAllBooks(serverId)
        deleteAllFiles(serverId)
        deleteAllChapters(serverId)
        deleteLibraries(serverId)
    }

    /**
     * Stores a page of a server's list. A book unchanged on the server keeps its row, which can hold
     * more than the list tells.
     */
    @Transaction
    suspend fun storePage(serverId: String, books: List<AudiobookEntity>) {
        val stored = getBooks(serverId, books.map { it.itemId }).associateBy { it.itemId }
        upsertBooks(
            books.filter { book ->
                val known = stored[book.itemId]
                known == null || book.updatedAt == null ||
                    book.updatedAt != known.updatedAt || book.libraryId != known.libraryId
            }
        )
    }

    /**
     * Stores one book with its files and chapters. A file keeps its download, and a null list leaves
     * the stored one as it is. A book on this device keeps the files and chapters it was downloaded
     * with after the server's files change.
     */
    @Transaction
    suspend fun storeDetails(
        book: AudiobookEntity,
        files: List<AudiobookFileEntity>?,
        chapters: List<AudiobookChapterEntity>?
    ) {
        upsertBooks(listOf(book))
        if (files != null) {
            val stored = getFiles(book.serverId, book.itemId).associateBy { it.ino }
            val hasOtherFiles = files.map { it.ino }.toSet() != stored.keys
            if (hasOtherFiles && getFinishedDownload(book.serverId, book.itemId) != null) return
            deleteFiles(book.serverId, listOf(book.itemId))
            upsertFiles(
                files.map { file -> file.copy(localPath = stored[file.ino]?.localPath) }
            )
        }
        if (chapters != null) {
            deleteChapters(book.serverId, listOf(book.itemId))
            upsertChapters(chapters)
        }
    }

    /**
     * Removes books the server doesn't have, except those on this device or on their way here.
     */
    @Transaction
    suspend fun removeMissing(serverId: String, itemIds: Collection<String>) {
        val kept = getItemIdsWithDownload(serverId).toSet()
        itemIds.filterNot { it in kept }.chunked(IDS_PER_QUERY).forEach { ids ->
            deleteBooks(serverId, ids)
            deleteFiles(serverId, ids)
            deleteChapters(serverId, ids)
        }
    }
}
