package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookLibraryEntity
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.local.entity.AudiobookSessionEntity
import com.nendo.argosy.data.local.entity.joinGenres
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfItemDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfLibraryDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfMediaDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfMetadataDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfProgressDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfProgressUpdate
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSessionDto
import java.time.Instant

private const val TALL_COVERS = 0

private val FIRST_SERIES = Regex("^(.+?) #([^,#]+)(?:, .*)?$")

internal fun AudiobookshelfLibraryDto.toLibrary(serverId: String): AudiobookLibraryEntity? =
    id?.let { AudiobookLibraryEntity(serverId, it, hasSquareCovers = settings?.coverAspectRatio != TALL_COVERS) }

internal fun AudiobookshelfItemDto.toBook(serverId: String, fallbackLibraryId: String? = null): AudiobookEntity? {
    val itemId = id ?: return null
    val library = libraryId ?: fallbackLibraryId ?: return null
    val media = media ?: return null
    if (isPodcast || !media.hasAudio) return null
    val metadata = media.metadata ?: AudiobookshelfMetadataDto()
    val title = metadata.title.orEmpty()
    val (seriesName, seriesSequence) = metadata.firstSeries()
    return AudiobookEntity(
        serverId = serverId,
        itemId = itemId,
        libraryId = library,
        mediaId = media.id,
        title = title,
        sortTitle = metadata.titleIgnorePrefix.orNullIfBlank() ?: title,
        subtitle = metadata.subtitle.orNullIfBlank(),
        author = metadata.authorName.orNullIfBlank(),
        authorSort = metadata.authorNameLF.orNullIfBlank(),
        narrator = metadata.narratorName.orNullIfBlank(),
        seriesName = seriesName,
        seriesSequence = seriesSequence,
        description = metadata.description.orNullIfBlank(),
        genres = joinGenres(metadata.genres.orEmpty().filterNotNull()),
        publishedYear = metadata.publishedYear?.trim()?.toIntOrNull(),
        language = metadata.language.orNullIfBlank(),
        durationSeconds = media.duration ?: media.tracks.orEmpty().sumOf { it.duration ?: 0.0 },
        sizeBytes = media.size,
        addedAt = addedAt?.let(Instant::ofEpochMilli),
        updatedAt = updatedAt?.let(Instant::ofEpochMilli)
    )
}

internal fun AudiobookshelfMediaDto.toFiles(serverId: String, itemId: String): List<AudiobookFileEntity>? {
    var nextOffset = 0.0
    return tracks?.sortedBy { it.index ?: Int.MAX_VALUE }?.mapIndexedNotNull { position, track ->
        val duration = track.duration ?: 0.0
        val startOffset = track.startOffset ?: nextOffset
        nextOffset = startOffset + duration
        val ino = track.ino.orNullIfBlank() ?: track.contentUrl?.substringAfterLast('/').orNullIfBlank()
        ino?.let {
            AudiobookFileEntity(
                serverId = serverId,
                itemId = itemId,
                ino = it,
                fileIndex = track.index ?: (position + 1),
                mimeType = track.mimeType,
                durationSeconds = duration,
                startOffsetSeconds = startOffset,
                sizeBytes = track.metadata?.size
            )
        }
    }
}

internal fun AudiobookshelfMediaDto.toChapters(serverId: String, itemId: String): List<AudiobookChapterEntity>? =
    chapters?.sortedBy { it.start ?: 0.0 }?.mapIndexed { position, chapter ->
        val start = chapter.start ?: 0.0
        AudiobookChapterEntity(
            serverId = serverId,
            itemId = itemId,
            chapterIndex = position,
            startSeconds = start,
            endSeconds = chapter.end ?: start,
            title = chapter.title.orEmpty()
        )
    }

internal fun AudiobookshelfProgressDto.toProgress(serverId: String): AudiobookProgressEntity? {
    val itemId = libraryItemId ?: return null
    if (episodeId != null) return null
    return AudiobookProgressEntity(
        serverId = serverId,
        itemId = itemId,
        currentTimeSeconds = currentTime ?: 0.0,
        durationSeconds = duration ?: 0.0,
        isFinished = isFinished == true,
        isHidden = hideFromContinueListening == true,
        lastUpdate = Instant.ofEpochMilli(lastUpdate ?: 0L)
    )
}

internal fun AudiobookProgressEntity.toUpdate() = AudiobookshelfProgressUpdate(
    isFinished = isFinished,
    lastUpdate = lastUpdate.toEpochMilli(),
    duration = durationSeconds,
    currentTime = currentTimeSeconds,
    progress = when {
        isFinished -> 1.0
        durationSeconds > 0 -> (currentTimeSeconds / durationSeconds).coerceIn(0.0, 1.0)
        else -> 0.0
    },
    hideFromContinueListening = isHidden
)

internal fun AudiobookSessionEntity.toDto() = AudiobookshelfSessionDto(
    id = id,
    libraryId = libraryId,
    libraryItemId = itemId,
    bookId = mediaId,
    mediaMetadata = AudiobookshelfMetadataDto(title = title, authorName = author),
    displayTitle = title,
    displayAuthor = author,
    duration = durationSeconds,
    timeListening = listenedSeconds,
    startTime = startTimeSeconds,
    currentTime = currentTimeSeconds,
    startedAt = startedAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli()
)

private val AudiobookshelfMediaDto.hasAudio: Boolean
    get() = (numTracks ?: tracks?.size) != 0

private fun AudiobookshelfMetadataDto.firstSeries(): Pair<String?, String?> {
    series?.firstOrNull()?.let { return it.name.orNullIfBlank() to it.sequence.orNullIfBlank() }
    val name = seriesName.orNullIfBlank() ?: return null to null
    val match = FIRST_SERIES.find(name) ?: return name to null
    return match.groupValues[1] to match.groupValues[2].trim()
}

private fun String?.orNullIfBlank(): String? = this?.takeIf { it.isNotBlank() }
