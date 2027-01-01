package com.nendo.argosy.ui.audio.book

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.nendo.argosy.data.audiobook.AudiobookDetails
import com.nendo.argosy.data.audiobook.AudiobookFileAccess
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject

private const val TAG = "BookOutput"

/**
 * Plays the audio files of one book as a whole. Used on the main thread.
 */
interface BookOutput {
    interface Listener {
        fun onPlayingChanged(isPlaying: Boolean)
        fun onLoadingChanged(isLoading: Boolean)
        fun onEnded()
        fun onFailed()
    }

    val position: FilePosition

    fun play()
    fun pause()
    fun seekTo(position: FilePosition)
    fun setSpeed(speed: Float)
    fun setVolume(volume: Float)
    fun release()

    interface Factory {
        suspend fun open(book: AudiobookDetails, start: FilePosition, listener: Listener): BookOutput
    }
}

@OptIn(UnstableApi::class)
class StreamingBookOutputFactory @Inject constructor(
    @ApplicationContext private val context: Context,
    private val files: AudiobookFileAccess
) : BookOutput.Factory {

    override suspend fun open(
        book: AudiobookDetails,
        start: FilePosition,
        listener: BookOutput.Listener
    ): BookOutput {
        val addresses = files.addressesOf(book)
        if (addresses.isEmpty()) throw IOException("The book has no audio files")
        val http = OkHttpDataSource.Factory(files.clientFor(book.book.serverId))
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http), extractors))
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                false
            )
            .build()
        player.addListener(PlayerEvents(listener))
        player.setMediaItems(addresses.map { MediaItem.fromUri(Uri.parse(it)) }, start.fileIndex, start.offsetMs)
        player.prepare()
        return StreamingBookOutput(player)
    }

    private class PlayerEvents(private val listener: BookOutput.Listener) : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = listener.onPlayingChanged(isPlaying)

        override fun onPlaybackStateChanged(playbackState: Int) {
            listener.onLoadingChanged(playbackState == Player.STATE_BUFFERING)
            if (playbackState == Player.STATE_ENDED) listener.onEnded()
        }

        override fun onPlayerError(error: PlaybackException) {
            Logger.warn(TAG, "Playback stopped: ${error.errorCodeName}")
            listener.onFailed()
        }
    }
}

private class StreamingBookOutput(private val player: ExoPlayer) : BookOutput {
    override val position: FilePosition
        get() = FilePosition(player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0))

    override fun play() {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    override fun pause() = player.pause()

    override fun seekTo(position: FilePosition) = player.seekTo(position.fileIndex, position.offsetMs)

    override fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)

    override fun setVolume(volume: Float) {
        player.volume = volume
    }

    override fun release() = player.release()
}
