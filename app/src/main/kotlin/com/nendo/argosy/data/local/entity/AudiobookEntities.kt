package com.nendo.argosy.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nendo.argosy.data.model.AudiobookDownloadState
import java.time.Instant

private const val GENRE_SEPARATOR = "\n"

/**
 * One account on one Audiobookshelf server. [username] is null for an address nobody has signed in
 * to yet, and [needsSignIn] is true once the server has ended the sign-in. [secondAddress] is another
 * way to the same server.
 */
@Entity(tableName = "audiobook_servers")
data class AudiobookServerEntity(
    @PrimaryKey
    val id: String,
    val address: String,
    val username: String?,
    val version: String?,
    val needsSignIn: Boolean,
    val addedAt: Instant,
    val secondAddress: String? = null
) {
    override fun toString(): String = "AudiobookServerEntity(version=$version, needsSignIn=$needsSignIn)"
}

@Entity(tableName = "audiobook_libraries", primaryKeys = ["serverId", "libraryId"])
data class AudiobookLibraryEntity(
    val serverId: String,
    val libraryId: String,
    val hasSquareCovers: Boolean
)

@Entity(
    tableName = "audiobooks",
    primaryKeys = ["serverId", "itemId"],
    indices = [Index("serverId", "libraryId")]
)
data class AudiobookEntity(
    val serverId: String,
    val itemId: String,
    val libraryId: String,
    val mediaId: String?,
    val title: String,
    val sortTitle: String,
    val subtitle: String?,
    val author: String?,
    val authorSort: String?,
    val narrator: String?,
    val seriesName: String?,
    val seriesSequence: String?,
    val description: String?,
    val genres: String?,
    val publishedYear: Int?,
    val language: String?,
    val durationSeconds: Double,
    val sizeBytes: Long?,
    val addedAt: Instant?,
    val updatedAt: Instant?
)

fun joinGenres(genres: List<String>): String? =
    genres.filter { it.isNotBlank() }.joinToString(GENRE_SEPARATOR).takeIf { it.isNotEmpty() }

val AudiobookEntity.genreList: List<String>
    get() = genres?.split(GENRE_SEPARATOR).orEmpty()

/**
 * One audio file of a book. [localPath] is set once the whole file is on this device.
 */
@Entity(tableName = "audiobook_files", primaryKeys = ["serverId", "itemId", "ino"])
data class AudiobookFileEntity(
    val serverId: String,
    val itemId: String,
    val ino: String,
    val fileIndex: Int,
    val mimeType: String?,
    val durationSeconds: Double,
    val startOffsetSeconds: Double,
    val sizeBytes: Long?,
    val localPath: String? = null
)

/**
 * A book on this device or on its way here. [failure] is a stored
 * [com.nendo.argosy.data.download.DownloadFailureReason], and the part fields describe the file that
 * is half done. A null [folder] is the book's place on internal storage.
 */
@Entity(tableName = "audiobook_downloads", primaryKeys = ["serverId", "itemId"])
data class AudiobookDownloadEntity(
    val serverId: String,
    val itemId: String,
    val state: AudiobookDownloadState,
    val queuedAt: Instant,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val failure: String? = null,
    val partIno: String? = null,
    val partValidator: String? = null,
    val partTotalBytes: Long? = null,
    val folder: String? = null
)

data class AudiobookDownloadRow(
    @Embedded val download: AudiobookDownloadEntity,
    val title: String,
    val author: String?
)

@Entity(tableName = "audiobook_chapters", primaryKeys = ["serverId", "itemId", "chapterIndex"])
data class AudiobookChapterEntity(
    val serverId: String,
    val itemId: String,
    val chapterIndex: Int,
    val startSeconds: Double,
    val endSeconds: Double,
    val title: String
)

/**
 * Where a book was left. [isPending] marks a position the server hasn't been told about, and [speed]
 * is this device's own choice, null for normal speed.
 */
@Entity(tableName = "audiobook_progress", primaryKeys = ["serverId", "itemId"], indices = [Index("serverId", "isPending")])
data class AudiobookProgressEntity(
    val serverId: String,
    val itemId: String,
    val currentTimeSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val isFinished: Boolean = false,
    val isHidden: Boolean = false,
    val lastUpdate: Instant = Instant.EPOCH,
    val isPending: Boolean = false,
    val speed: Float? = null
)

/**
 * A stretch of listening the server hasn't been told about.
 */
@Entity(tableName = "audiobook_sessions", indices = [Index("serverId")])
data class AudiobookSessionEntity(
    @PrimaryKey
    val id: String,
    val serverId: String,
    val itemId: String,
    val libraryId: String,
    val mediaId: String?,
    val title: String,
    val author: String?,
    val durationSeconds: Double,
    val startTimeSeconds: Double,
    val currentTimeSeconds: Double,
    val listenedSeconds: Double,
    val startedAt: Instant,
    val updatedAt: Instant
)

data class AudiobookInProgress(
    @Embedded val book: AudiobookEntity,
    @Embedded(prefix = "progress_") val progress: AudiobookProgressEntity
)
