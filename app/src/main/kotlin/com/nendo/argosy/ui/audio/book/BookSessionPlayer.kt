package com.nendo.argosy.ui.audio.book

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.nendo.argosy.R
import kotlin.math.roundToLong

private const val MS_PER_SECOND = 1000.0
private const val US_PER_SECOND = 1_000_000.0

/**
 * A place in a book as one of its chapters and the time into it.
 */
data class ChapterPlace(val chapterIndex: Int, val offsetMs: Long)

fun List<BookChapter>.placeOf(seconds: Double): ChapterPlace {
    val chapter = chapterAt(seconds) ?: return ChapterPlace(0, 0)
    val offset = (seconds - chapter.startSeconds).coerceIn(0.0, chapter.lengthSeconds)
    return ChapterPlace(chapter.index, (offset * MS_PER_SECOND).roundToLong())
}

/**
 * Shows the open book to Android as a playlist of its chapters, and passes presses on the lock screen
 * and on headphones to [books].
 */
@OptIn(UnstableApi::class)
class BookSessionPlayer(
    private val context: Context,
    private val books: AudiobookPlayer
) : SimpleBasePlayer(Looper.getMainLooper()) {

    fun refresh() = invalidateState()

    override fun getState(): State {
        val open = books.state.value
        val state = State.Builder()
            .setAvailableCommands(COMMANDS)
            .setSeekBackIncrementMs(SKIP_MS)
            .setSeekForwardIncrementMs(SKIP_MS)
        if (open == null) return state.build()
        val place = open.chapters.placeOf(books.position() ?: 0.0)
        return state
            .setPlaylist(playlistOf(open))
            .setCurrentMediaItemIndex(place.chapterIndex)
            .setContentPositionMs(place.offsetMs)
            .setPlaybackState(if (open.isLoading) Player.STATE_BUFFERING else Player.STATE_READY)
            .setPlayWhenReady(
                open.isPlaying || open.isLoading,
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
            )
            .setPlaybackParameters(PlaybackParameters(open.speed))
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) books.play() else books.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_BACK -> books.skip(-BOOK_SKIP_SECONDS)
            Player.COMMAND_SEEK_FORWARD -> books.skip(BOOK_SKIP_SECONDS)
            else -> books.state.value?.chapters?.getOrNull(mediaItemIndex)?.let { chapter ->
                val offsetMs = if (positionMs == C.TIME_UNSET) 0 else positionMs
                books.seekTo(chapter.startSeconds + offsetMs / MS_PER_SECOND)
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
        books.setSpeed(playbackParameters.speed)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        books.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()

    private fun playlistOf(open: BookPlaybackState): List<MediaItemData> {
        if (open.chapters.isEmpty()) return listOf(itemOf(open, null))
        return open.chapters.map { itemOf(open, it) }
    }

    private fun itemOf(open: BookPlaybackState, chapter: BookChapter?): MediaItemData {
        val metadata = MediaMetadata.Builder()
            .setTitle(chapter?.let(::nameOf) ?: open.title)
            .setArtist(open.title)
            .setAlbumTitle(open.title)
            .setAlbumArtist(open.author)
            .setArtworkUri(open.coverUrl?.let(Uri::parse))
            .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
            .build()
        val id = "${open.serverId}/${open.itemId}/${chapter?.index ?: 0}"
        return MediaItemData.Builder(id)
            .setMediaItem(MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata).build())
            .setMediaMetadata(metadata)
            .setIsSeekable(true)
            .setDurationUs(chapter?.let { (it.lengthSeconds * US_PER_SECOND).roundToLong() } ?: C.TIME_UNSET)
            .build()
    }

    private fun nameOf(chapter: BookChapter): String =
        chapter.title ?: context.getString(R.string.book_session_chapter_number, chapter.index + 1)

    private companion object {
        const val SKIP_MS = (BOOK_SKIP_SECONDS * MS_PER_SECOND).toLong()

        val COMMANDS: Player.Commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_METADATA
            )
            .build()
    }
}
