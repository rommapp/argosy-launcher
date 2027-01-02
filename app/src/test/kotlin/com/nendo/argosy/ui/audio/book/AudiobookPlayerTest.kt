package com.nendo.argosy.ui.audio.book

import com.nendo.argosy.data.audiobook.AudiobookDetails
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.local.entity.AudiobookChapterEntity
import com.nendo.argosy.data.local.entity.AudiobookEntity
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.model.AudiobookListening
import com.nendo.argosy.data.model.AudiobookPosition
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.GameSessionAudio
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AudiobookPlayerTest {

    private val positions = mutableListOf<AudiobookPosition>()
    private val heard = mutableListOf<AudiobookListening>()
    private val musicStarted = slot<(() -> Unit)?>()
    private val output = FakeOutput()
    private var leftAt: AudiobookProgressEntity? = null
    private val music = mockk<AmbientAudioManager>(relaxed = true) {
        every { onMusicStarted = captureNullable(musicStarted) } returns Unit
    }
    private val servers = MutableStateFlow(listOf(AudiobookServer("s", "https://books.example", "reader", null, false)))
    private val repository = mockk<AudiobookRepository>(relaxed = true) {
        every { servers } returns this@AudiobookPlayerTest.servers
        every { observeBook("s", "b") } answers { flowOf(AudiobookDetails(book, files, chapters, leftAt)) }
        coEvery { refreshContinueListening("s") } returns Result.success(Unit)
        coEvery { recordPosition("s", "b", any()) } answers { positions += thirdArg<AudiobookPosition>() }
        coEvery { recordListening("s", "b", any()) } answers { heard += thirdArg<AudiobookListening>() }
    }

    private val book = AudiobookEntity(
        serverId = "s", itemId = "b", libraryId = "l", mediaId = null, title = "Book", sortTitle = "Book",
        subtitle = null, author = "Author", authorSort = null, narrator = null, seriesName = null,
        seriesSequence = null, description = null, genres = null, publishedYear = null, language = null,
        durationSeconds = 600.0, sizeBytes = null, addedAt = null, updatedAt = null
    )
    private val files = listOf(
        AudiobookFileEntity("s", "b", "1", 1, null, 200.0, 0.0, null),
        AudiobookFileEntity("s", "b", "2", 2, null, 400.0, 200.0, null)
    )
    private val chapters = listOf(
        AudiobookChapterEntity("s", "b", 0, 0.0, 300.0, "One"),
        AudiobookChapterEntity("s", "b", 1, 300.0, 600.0, "Two")
    )

    private inner class FakeOutput : BookOutput, BookOutput.Factory {
        var listener: BookOutput.Listener? = null
        var heardVolume = -1f
        var heardSpeed = -1f
        var released = false
        var fails = false
        override var position = FilePosition(0, 0)

        override suspend fun open(book: AudiobookDetails, start: FilePosition, listener: BookOutput.Listener): BookOutput {
            if (fails) throw IOException()
            position = start
            this.listener = listener
            released = false
            return this
        }

        override fun play() = listener!!.onPlayingChanged(true)
        override fun pause() = listener!!.onPlayingChanged(false)
        override fun seekTo(position: FilePosition) {
            this.position = position
        }

        override fun setSpeed(speed: Float) {
            heardSpeed = speed
        }

        override fun setVolume(volume: Float) {
            heardVolume = volume
        }

        override fun release() {
            released = true
        }
    }

    private fun TestScope.player() = AudiobookPlayer(
        repository, output, music, TestScope(UnconfinedTestDispatcher(testScheduler)).also { scopes += it }
    ) { currentTime }

    private val scopes = mutableListOf<TestScope>()

    private fun progressAt(seconds: Double, isFinished: Boolean = false, speed: Float? = null) {
        leftAt = AudiobookProgressEntity("s", "b", seconds, 600.0, isFinished = isFinished, speed = speed)
    }

    private fun game(builtIn: Boolean) = GameSessionAudio(
        isBuiltIn = builtIn, canDrawOverlays = false, externalQuickPanelEnabled = false,
        accessibilityServiceEnabled = false, musicVolumePercent = 60, bookVolumePercent = 80
    )

    @Test
    fun `a book opens where it was left, at its own speed, with music silent`() = runTest {
        progressAt(350.0, speed = 1.5f)
        val player = player()

        player.start("s", "b")

        val state = player.state.value!!
        assertEquals(FilePosition(1, 150_000), output.position)
        assertEquals(1.5f, output.heardSpeed)
        assertEquals("Two", state.chapter?.title)
        assertTrue(state.isPlaying)
        verify(exactly = 1) { music.holdSilence() }
        player.close()
    }

    @Test
    fun `a finished book starts over`() = runTest {
        progressAt(600.0, isFinished = true)
        val player = player()

        player.start("s", "b")

        assertEquals(FilePosition(0, 0), output.position)
        player.close()
    }

    @Test
    fun `listening keeps the position and the time heard, and pausing sends both`() = runTest {
        val player = player()
        player.start("s", "b")

        advanceTimeBy(5_100)
        output.position = FilePosition(0, 5_000)
        player.pause()

        assertEquals(5.0, positions.last().seconds, 0.0)
        assertEquals(5.1, heard.last().listenedSeconds, 0.01)
        assertEquals(1, heard.map { it.id }.toSet().size)
        coVerify { repository.sendPending("s") }
        player.close()
    }

    @Test
    fun `starting music closes the book and keeps its place`() = runTest {
        val player = player()
        player.start("s", "b")
        advanceTimeBy(2_000)
        output.position = FilePosition(1, 1_000)

        musicStarted.captured!!.invoke()

        assertNull(player.state.value)
        assertTrue(output.released)
        assertEquals(201.0, positions.last().seconds, 0.0)
        verify(exactly = 1) { music.releaseSilence() }
    }

    @Test
    fun `the end of the book marks it finished`() = runTest {
        val player = player()
        player.start("s", "b")
        advanceTimeBy(2_000)
        output.position = FilePosition(1, 400_000)

        output.listener!!.onEnded()

        assertTrue(positions.last().isFinished)
        player.close()
    }

    @Test
    fun `marking the open book finished closes it and nothing takes the mark back`() = runTest {
        val player = player()
        player.start("s", "b")
        advanceTimeBy(2_000)
        output.position = FilePosition(0, 30_000)

        player.finish()

        assertNull(player.state.value)
        assertTrue(output.released)
        assertTrue(positions.last().isFinished)
        verify(exactly = 1) { music.releaseSilence() }
    }

    @Test
    fun `a book plays on in a game music plays through, at its own volume`() = runTest {
        val player = player()
        player.start("s", "b")
        assertEquals(1f, output.heardVolume)

        player.setGameSession(game(builtIn = true))
        assertTrue(player.state.value!!.isPlaying)
        assertEquals(0.8f, output.heardVolume)

        player.setGameSession(null)
        assertEquals(1f, output.heardVolume)
        player.close()
    }

    @Test
    fun `a game the quick menu can't open over pauses the book`() = runTest {
        val player = player()
        player.start("s", "b")

        player.setGameSession(game(builtIn = false))

        assertFalse(player.state.value!!.isPlaying)
        player.close()
    }

    @Test
    fun `the sleep timer pauses after its time`() = runTest {
        val player = player()
        player.start("s", "b")
        player.setSleepTimer(SleepTimer.Countdown(3))

        advanceTimeBy(2_500)
        assertTrue(player.state.value!!.isPlaying)
        advanceTimeBy(1_000)

        assertFalse(player.state.value!!.isPlaying)
        assertNull(player.state.value!!.sleepTimer)
        player.close()
    }

    @Test
    fun `the sleep timer waits for the end of the chapter`() = runTest {
        progressAt(290.0)
        val player = player()
        player.start("s", "b")
        player.setSleepTimer(SleepTimer.EndOfChapter)

        advanceTimeBy(1_500)
        assertTrue(player.state.value!!.isPlaying)
        output.position = FilePosition(1, 100_500)
        advanceTimeBy(1_000)

        assertFalse(player.state.value!!.isPlaying)
        player.close()
    }

    @Test
    fun `a book that doesn't open says so, and music comes back once it is closed`() = runTest {
        output.fails = true
        val player = player()

        player.start("s", "b")
        assertTrue(player.state.value!!.hasFailed)
        player.close()

        verify(exactly = 1) { music.releaseSilence() }
    }

    @Test
    fun `signing out of its server closes the book and keeps the place`() = runTest {
        val player = player()
        player.start("s", "b")
        advanceTimeBy(2_000)
        output.position = FilePosition(0, 40_000)

        servers.value = emptyList()

        assertNull(player.state.value)
        assertTrue(output.released)
        assertEquals(40.0, positions.last().seconds, 0.0)
        verify(exactly = 1) { music.releaseSilence() }
    }

    @Test
    fun `a server that wants a new sign-in leaves the book open`() = runTest {
        val player = player()
        player.start("s", "b")

        servers.value = servers.value.map { it.copy(needsSignIn = true) }

        assertTrue(player.state.value!!.isPlaying)
        player.close()
    }

    @Test
    fun `speed stays in its range and is kept for the book`() = runTest {
        val player = player()
        player.start("s", "b")

        player.setSpeed(9f)
        assertEquals(MAX_BOOK_SPEED, output.heardSpeed)
        player.setSpeed(1f)

        coVerify { repository.setSpeed("s", "b", 3f) }
        coVerify { repository.setSpeed("s", "b", null) }
        player.close()
    }
}
