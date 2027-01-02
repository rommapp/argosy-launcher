package com.nendo.argosy.ui.components.resumeplayer

import com.nendo.argosy.data.music.analysis.TrackAnalysis
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.audio.PlaybackPosition
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookChapter
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.asPlayback
import com.nendo.argosy.ui.components.nowplaying.isNowPlayingScreen
import com.nendo.argosy.ui.components.nowplaying.nowPlayingPill
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookOrMusicTransportTest {

    private class Music : ResumePlayerTransport {
        val calls = mutableListOf<String>()
        override val book = MutableStateFlow<BookPlaybackState?>(null)
        override val hasSquareBookCovers: Flow<Boolean> = flowOf(false)
        override val playback = MutableStateFlow(AmbientPlaybackState(trackTitle = "Song", count = 1, isPlaying = true))
        override val analysis: Flow<TrackAnalysis?> = flowOf(mockk())
        override val stage: Flow<ResumeStagePreferences> = flowOf(ResumeStagePreferences())
        override fun positionSnapshot() = PlaybackPosition(7, 70)
        override suspend fun togglePlayPause() { calls += "toggle" }
        override suspend fun skipNext() { calls += "next" }
        override suspend fun skipPrevious() { calls += "previous" }
        override suspend fun playAt(position: Int) { calls += "play $position" }
    }

    private val book = BookPlaybackState(
        serverId = "s", itemId = "b", title = "Ash", author = "Ann Lee", coverUrl = "https://books.example/cover",
        durationSeconds = 300.0,
        chapters = listOf(BookChapter(0, "One", 0.0, 100.0), BookChapter(1, null, 100.0, 300.0)),
        chapterIndex = 1,
        isPlaying = true
    )
    private val open = MutableStateFlow<BookPlaybackState?>(null)
    private val player = mockk<AudiobookPlayer>(relaxed = true) {
        every { state } returns open
        every { position() } returns 150.0
    }
    private val music = Music()
    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val transport = BookOrMusicTransport(music, player, flowOf(true), scope)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `music shows until a book opens, and again once it closes`() = runTest {
        assertEquals("Song", transport.playback.value.trackTitle)
        assertEquals(PlaybackPosition(7, 70), transport.positionSnapshot())

        open.value = book
        assertEquals("Ash", transport.playback.value.trackTitle)
        assertEquals("Ann Lee", transport.playback.value.artist)
        assertEquals(PlaybackPosition(50_000, 200_000), transport.positionSnapshot())
        assertNull(transport.analysis.first())

        open.value = null
        assertEquals("Song", transport.playback.value.trackTitle)
    }

    @Test
    fun `the buttons drive the book while one is open and never the music`() = runTest {
        open.value = book
        transport.togglePlayPause()
        transport.skipNext()
        transport.skipPrevious()
        transport.playAt(1)

        verify(exactly = 1) { player.togglePlay() }
        verify(exactly = 1) { player.skip(30.0) }
        verify(exactly = 1) { player.skip(-30.0) }
        verify(exactly = 1) { player.playChapter(1) }
        assertTrue(music.calls.isEmpty())

        open.value = null
        transport.skipNext()
        transport.playAt(3)
        assertEquals(listOf("next", "play 3"), music.calls)
    }

    @Test
    fun `the chapters are the running order, and a nameless one has no title`() {
        val playback = book.asPlayback()

        assertEquals(listOf("One", ""), playback.tracks.map { it.title })
        assertEquals(listOf(100, 200), playback.tracks.map { it.durationSec })
        assertEquals(1, playback.index)
        assertEquals("https://books.example/cover", (playback.art as MusicArt.Remote).url)
    }

    @Test
    fun `the pill names the book while it plays or loads and goes away on a pause`() {
        assertEquals("Ash", nowPlayingPill(book.asPlayback(), suppressed = false)?.title)
        assertEquals(false, nowPlayingPill(book.copy(isPlaying = false, isLoading = true).asPlayback(), suppressed = false)?.playing)
        assertNull(nowPlayingPill(book.copy(isPlaying = false).asPlayback(), suppressed = false))
    }

    @Test
    fun `the pill is left out on the screen it would open`() {
        assertTrue(isNowPlayingScreen("audiobook/s/b", isBookOpen = true))
        assertFalse(isNowPlayingScreen("audiobooks", isBookOpen = true))
        assertFalse(isNowPlayingScreen("now_playing", isBookOpen = true))
        assertTrue(isNowPlayingScreen("now_playing", isBookOpen = false))
        assertFalse(isNowPlayingScreen("audiobook/s/b", isBookOpen = false))
    }
}
