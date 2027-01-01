package com.nendo.argosy.libretro.slot

import android.os.SystemClock
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Lets the games running in their own processes show and steer the main process's audiobook. Called
 * on the main thread only.
 */
class SlotBookRelay(
    private val player: AudiobookPlayer,
    private val clock: () -> Long
) {
    @Inject
    constructor(player: AudiobookPlayer) : this(player, SystemClock::elapsedRealtime)

    interface Slots {
        fun live(): Set<Int>

        /**
         * Sends the book in the player, or null when it was closed.
         */
        fun onBook(slotIndex: Int, book: String?)
    }

    private lateinit var slots: Slots
    private val sentChapters = mutableMapOf<Int, List<BookChapter>>()

    fun start(scope: CoroutineScope, slots: Slots) {
        this.slots = slots
        scope.launch {
            combine(player.state, player.jumps) { _, _ -> }.collect { slots.live().forEach(::sendTo) }
        }
    }

    fun onRegistered(slotIndex: Int) {
        sentChapters -= slotIndex
        sendTo(slotIndex)
    }

    fun onSlotGone(slotIndex: Int) {
        sentChapters -= slotIndex
    }

    fun onCall(text: String) {
        val call = runCatching { BookWire.toCall(text) }.getOrNull()
        if (call == null) Logger.warn(TAG, "A game sent a book call nobody knows") else call.runOn(player)
    }

    suspend fun refresh(): Boolean = player.refreshInProgress()

    private fun sendTo(slotIndex: Int) {
        val book = player.state.value
        if (book == null) {
            sentChapters -= slotIndex
            slots.onBook(slotIndex, null)
            return
        }
        val isNew = sentChapters[slotIndex] != book.chapters
        sentChapters[slotIndex] = book.chapters
        slots.onBook(slotIndex, BookWire.toText(BookSnapshot(book, player.position(), clock()), hasChapters = isNew))
    }

    private companion object {
        const val TAG = "SlotBookRelay"
    }
}
