package com.nendo.argosy.libretro.slot

import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.SleepTimer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SlotBookRelayTest {

    private val book = BookPlaybackState(
        serverId = "s",
        itemId = "i",
        title = "Three Chapters",
        author = null,
        coverUrl = "http://host/cover",
        durationSeconds = 600.0,
        chapters = listOf(BookChapter(0, "Opening", 0.0, 90.0), BookChapter(1, null, 90.0, 600.0)),
        chapterIndex = 1,
        isPlaying = true,
        speed = 1.5f,
        sleepTimer = SleepTimer.EndOfChapter,
        isInGame = true
    )
    private val playing = MutableStateFlow<BookPlaybackState?>(book)
    private val jumps = MutableStateFlow(0)
    private val player = mockk<AudiobookPlayer>(relaxed = true).also {
        every { it.state } returns playing
        every { it.jumps } returns jumps
        every { it.position() } returns 100.0
    }
    private val sent = mutableListOf<String?>()
    private val slots = object : SlotBookRelay.Slots {
        override fun live() = setOf(1)
        override fun onBook(slotIndex: Int, book: String?) {
            sent += book
        }
    }

    private fun received(): BookSnapshot? =
        sent.fold(null as BookSnapshot?) { last, text -> text?.let { BookWire.toSnapshot(it, last) } }

    @Test
    fun `a game sees the book as it is in the main process`() = runTest(UnconfinedTestDispatcher()) {
        SlotBookRelay(player) { 5_000L }.start(backgroundScope, slots)

        assertEquals(BookSnapshot(book, 100.0, 5_000L), received())
    }

    @Test
    fun `chapters are sent once and kept while the rest changes`() = runTest(UnconfinedTestDispatcher()) {
        SlotBookRelay(player) { 5_000L }.start(backgroundScope, slots)
        playing.value = book.copy(sleepTimer = SleepTimer.Countdown(30), isPlaying = false)

        assertEquals(false, sent.last()!!.contains("chapters"))
        assertEquals(playing.value, received()?.book)
    }

    @Test
    fun `a game that joins again gets the chapters again`() = runTest(UnconfinedTestDispatcher()) {
        val relay = SlotBookRelay(player) { 5_000L }
        relay.start(backgroundScope, slots)
        sent.clear()
        relay.onRegistered(1)

        assertEquals(book, received()?.book)
    }

    @Test
    fun `a closed book is gone in the game too`() = runTest(UnconfinedTestDispatcher()) {
        SlotBookRelay(player) { 5_000L }.start(backgroundScope, slots)
        playing.value = null

        assertNull(received())
    }

    @Test
    fun `a playing book counts on from where it was sent`() {
        val snapshot = BookSnapshot(book, 100.0, 5_000L)

        assertEquals(115.0, snapshot.positionAt(15_000L)!!, 0.001)
        assertEquals(600.0, snapshot.positionAt(5_000_000L)!!, 0.001)
        assertEquals(100.0, snapshot.copy(book = book.copy(isPlaying = false)).positionAt(15_000L)!!, 0.001)
        assertNull(snapshot.copy(positionSeconds = null).positionAt(15_000L))
    }

    @Test
    fun `every press in a game runs on the one player`() {
        val calls = listOf(
            BookCall.Start("s", "i", null),
            BookCall.Start("s", "i", 12.5),
            BookCall.TogglePlay,
            BookCall.Skip(-30.0),
            BookCall.Chapter(3),
            BookCall.Speed(1.5f),
            BookCall.Sleep(null),
            BookCall.Sleep(SleepTimer.Countdown(900)),
            BookCall.Sleep(SleepTimer.EndOfChapter),
            BookCall.GameVolume(40),
            BookCall.Close
        )
        assertEquals(calls, calls.map { BookWire.toCall(BookWire.toText(it)) })

        val relay = SlotBookRelay(player) { 0L }
        calls.forEach { relay.onCall(BookWire.toText(it)) }
        relay.onCall("not a call")

        verify(exactly = 1) {
            player.start("s", "i", 12.5)
            player.togglePlay()
            player.skip(-30.0)
            player.playChapter(3)
            player.setSpeed(1.5f)
            player.setSleepTimer(SleepTimer.EndOfChapter)
            player.setGameVolume(40)
            player.close()
        }
    }
}
