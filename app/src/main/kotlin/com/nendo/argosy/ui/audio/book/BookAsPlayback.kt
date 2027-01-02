package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicQueueTrack
import com.nendo.argosy.domain.model.MusicTrackSource
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.audio.PlaybackPosition

private const val MS_PER_SECOND = 1000L

/**
 * The open book in the form the small players draw: the book as what plays and its chapters as the
 * running order. A chapter without a name has an empty title.
 */
fun BookPlaybackState.asPlayback(): AmbientPlaybackState = AmbientPlaybackState(
    trackTitle = title,
    artist = author,
    art = coverUrl?.let { MusicArt.Remote(url = it, cacheKey = it) },
    durationMs = chapter?.lengthMs,
    index = chapterIndex,
    count = chapters.size.coerceAtLeast(1),
    tracks = chapters.map { chapter ->
        MusicQueueTrack(
            id = chapter.index.toString(),
            source = MusicTrackSource.Local(""),
            title = chapter.title.orEmpty(),
            durationSec = chapter.lengthSeconds.toInt()
        )
    },
    isPlaying = isPlaying,
    userPaused = !isPlaying && !isLoading,
    sourceId = "book:$serverId/$itemId"
)

/**
 * The place at [seconds] from the start of the book, within its chapter.
 */
fun BookPlaybackState.chapterPosition(seconds: Double): PlaybackPosition {
    val place = chapters.placeOf(seconds)
    return PlaybackPosition(place.offsetMs, chapters.getOrNull(place.chapterIndex)?.lengthMs ?: 0L)
}

private val BookChapter.lengthMs: Long get() = (lengthSeconds * MS_PER_SECOND).toLong()
