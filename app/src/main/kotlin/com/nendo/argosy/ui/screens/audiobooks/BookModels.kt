package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.genreList
import java.io.File

data class BookKey(val serverId: String, val itemId: String)

/**
 * An audiobook as the Audiobooks page lists it. [positionSeconds] is where it was left, and
 * [serverName] is set for a book that another server has too.
 */
data class BookUi(
    val key: BookKey,
    val title: String,
    val sortTitle: String,
    val author: String?,
    val authorSort: String?,
    val narrator: String?,
    val seriesName: String?,
    val seriesSequence: String?,
    val description: String?,
    val genres: List<String>,
    val year: Int?,
    val durationSeconds: Double,
    val addedAtMillis: Long,
    val coverUrl: String?,
    val positionSeconds: Double = 0.0,
    val isFinished: Boolean = false,
    val isOnDevice: Boolean = false,
    val serverName: String? = null
) {
    val isStarted: Boolean get() = !isFinished && positionSeconds > 0

    val progressFraction: Float
        get() = if (durationSeconds > 0) (positionSeconds / durationSeconds).coerceIn(0.0, 1.0).toFloat() else 0f

    val secondsLeft: Double get() = (durationSeconds - positionSeconds).coerceAtLeast(0.0)
}

/**
 * The books of one series or one author, in reading order.
 */
data class BookGroupUi(val name: String, val books: List<BookUi>) {
    val durationSeconds: Double get() = books.sumOf { it.durationSeconds }
}

sealed interface BookTile {
    val key: String

    data class Book(val book: BookUi) : BookTile {
        override val key: String get() = "book:${book.key.serverId}/${book.key.itemId}"
    }

    data class Group(val group: BookGroupUi) : BookTile {
        override val key: String get() = groupKey(group.name)
    }

    companion object {
        fun groupKey(name: String): String = "group:$name"
    }
}

/**
 * Every book of the servers signed in to, and the ones being listened to with the latest first.
 */
data class BookShelves(val books: List<BookUi> = emptyList(), val listening: List<BookUi> = emptyList())

internal fun bookShelvesOf(
    library: List<AudiobookEntity>,
    progress: List<AudiobookProgressEntity>,
    onDevice: Map<BookKey, File> = emptyMap(),
    servers: List<BookServerUi> = emptyList(),
    coverUrl: (AudiobookEntity, bookFolder: File?) -> String?
): BookShelves {
    val byKey = progress.associateBy { BookKey(it.serverId, it.itemId) }
    val names = servers.associate { it.id to it.name }
    val onSeveral = if (names.isEmpty()) emptySet() else library.onSeveralServers()
    val books = library.map { book ->
        val key = BookKey(book.serverId, book.itemId)
        val bookFolder = onDevice[key]
        book.toBookUi(byKey[key], coverUrl(book, bookFolder)).copy(
            isOnDevice = bookFolder != null,
            serverName = names[book.serverId].takeIf { book.work in onSeveral }
        )
    }
    val listening = books.filter { it.isStarted && byKey[it.key]?.isHidden != true }
        .sortedByDescending { byKey[it.key]?.lastUpdate }
    return BookShelves(books, listening)
}

private val AudiobookEntity.work: Pair<String, String?> get() = title.lowercase() to author?.lowercase()

private fun List<AudiobookEntity>.onSeveralServers(): Set<Pair<String, String?>> =
    groupBy({ it.work }, { it.serverId }).filterValues { it.toSet().size > 1 }.keys

internal fun AudiobookEntity.toBookUi(progress: AudiobookProgressEntity?, coverUrl: String?) = BookUi(
    key = BookKey(serverId, itemId),
    title = title,
    sortTitle = sortTitle,
    author = author,
    authorSort = authorSort,
    narrator = narrator,
    seriesName = seriesName,
    seriesSequence = seriesSequence,
    description = description,
    genres = genreList,
    year = publishedYear,
    durationSeconds = durationSeconds,
    addedAtMillis = addedAt?.toEpochMilli() ?: 0L,
    coverUrl = coverUrl,
    positionSeconds = progress?.currentTimeSeconds ?: 0.0,
    isFinished = progress?.isFinished == true
)
