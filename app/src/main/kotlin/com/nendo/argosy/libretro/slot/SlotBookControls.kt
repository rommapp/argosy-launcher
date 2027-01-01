package com.nendo.argosy.libretro.slot

import android.os.Bundle
import android.os.SystemClock
import androidx.core.os.bundleOf
import com.nendo.argosy.ui.audio.book.BookControls
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val REFRESH_TIMEOUT_MS = 20_000L

/**
 * A slot process's [BookControls]: the book is the main process's as [SlotBookRelay] last sent it,
 * and every press runs there.
 */
class SlotBookControls(private val link: RemoteGameSessionLink, scope: CoroutineScope) : BookControls {

    override val state: StateFlow<BookPlaybackState?> =
        link.book.map { it?.book }.stateIn(scope, SharingStarted.Eagerly, link.book.value?.book)

    override fun position(): Double? = link.book.value?.positionAt(SystemClock.elapsedRealtime())

    override fun start(serverId: String, itemId: String, fromSeconds: Double?) =
        call(BookCall.Start(serverId, itemId, fromSeconds))

    override fun togglePlay() = call(BookCall.TogglePlay)

    override fun skip(seconds: Double) = call(BookCall.Skip(seconds))

    override fun playChapter(index: Int) = call(BookCall.Chapter(index))

    override fun setSpeed(speed: Float) = call(BookCall.Speed(speed))

    override fun setSleepTimer(timer: SleepTimer?) = call(BookCall.Sleep(timer))

    override fun setGameVolume(percent: Int) = call(BookCall.GameVolume(percent))

    override fun close() = call(BookCall.Close)

    override suspend fun refreshInProgress(): Boolean =
        link.request(SlotProtocol.BOOK_REFRESH, Bundle(), REFRESH_TIMEOUT_MS)?.getBoolean(SlotProtocol.KEY_OK) ?: false

    private fun call(call: BookCall) =
        link.post(SlotProtocol.BOOK_CALL, bundleOf(SlotProtocol.KEY_TEXT to BookWire.toText(call)))
}
