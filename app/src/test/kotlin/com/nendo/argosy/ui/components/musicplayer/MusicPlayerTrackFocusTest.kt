package com.nendo.argosy.ui.components.musicplayer

import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.model.AudiobookServer
import com.nendo.argosy.data.music.analysis.TrackAnalysisStore
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.NowPlayingPreferences
import com.nendo.argosy.data.preferences.NowPlayingPreferencesRepository
import com.nendo.argosy.domain.model.MusicQueueTrack
import com.nendo.argosy.domain.model.MusicTrackSource
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.components.musicplayer.book.QuickBookRow
import com.nendo.argosy.ui.input.InputResult
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MusicPlayerTrackFocusTest {

    private val playback = MutableStateFlow(queue(index = 2))
    private val book = MutableStateFlow<BookPlaybackState?>(null)
    private val servers = MutableStateFlow(emptyList<AudiobookServer>())
    private lateinit var viewModel: MusicPlayerViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val audio = mockk<AmbientAudioManager>(relaxed = true)
        every { audio.playback } returns playback
        val controls = mockk<ControlsPreferencesRepository>(relaxed = true)
        every { controls.preferences } returns flowOf(ControlsPreferences(ambientAudioEnabled = true))
        val nowPlaying = mockk<NowPlayingPreferencesRepository>(relaxed = true)
        every { nowPlaying.preferences } returns flowOf(NowPlayingPreferences())
        val analysis = mockk<TrackAnalysisStore>(relaxed = true)
        every { analysis.analysis(any()) } returns MutableStateFlow(null)
        val bookPlayer = mockk<AudiobookPlayer>(relaxed = true)
        every { bookPlayer.state } returns book
        val audiobooks = mockk<AudiobookRepository>(relaxed = true)
        every { audiobooks.servers } returns servers
        every { audiobooks.continueListening } returns flowOf(emptyList())
        viewModel = MusicPlayerViewModel(
            ambientAudioManager = audio,
            controlsPreferences = controls,
            nowPlayingPreferences = nowPlaying,
            ambientMusicSwitch = mockk(relaxed = true),
            library = mockk(relaxed = true),
            musicPlayback = mockk(relaxed = true),
            analysisStore = analysis,
            audiobookPlayer = bookPlayer,
            audiobooks = audiobooks
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun queue(index: Int, sourceId: String = "album:a"): AmbientPlaybackState {
        val tracks = (0 until 5).map { MusicQueueTrack(id = "t$it", source = MusicTrackSource.Local("/t$it"), title = "T$it") }
        return AmbientPlaybackState(index = index, count = tracks.size, tracks = tracks, sourceId = sourceId)
    }

    private val input by lazy { MusicPlayerInputHandler(viewModel, onOpenMusic = null) }

    private fun pressDownToAddTracks() {
        assertEquals(MusicPlayerRow.TRANSPORT, state.focusedRow)
        repeat(3) { input.onDown() }
        assertEquals(MusicPlayerRow.ADD_TRACKS, state.focusedRow)
    }

    private fun enterTracks() {
        pressDownToAddTracks()
        input.onDown()
    }

    private val state get() = viewModel.uiState.value

    @Test
    fun `first entry lands on the playing track`() {
        enterTracks()
        assertEquals(MusicPlayerRow.TRACKS, state.focusedRow)
        assertEquals(2, state.trackFocus)
    }

    @Test
    fun `re-entry restores the cursor the user left`() {
        enterTracks()
        viewModel.moveRow(1)
        viewModel.moveRow(1)
        viewModel.leaveTrackList()
        enterTracks()
        assertEquals(4, state.trackFocus)
    }

    @Test
    fun `re-entry after a skip lands on the playing track`() {
        enterTracks()
        viewModel.moveRow(1)
        viewModel.moveRow(1)
        viewModel.leaveTrackList()
        playback.value = queue(index = 3)
        enterTracks()
        assertEquals(3, state.trackFocus)
    }

    @Test
    fun `left exits to the transport keeping its button`() {
        viewModel.focusTransport(MusicTransportButton.NEXT)
        enterTracks()
        assertEquals(true, viewModel.moveHorizontal(-1))
        assertEquals(MusicPlayerRow.TRANSPORT, state.focusedRow)
        assertEquals(MusicTransportButton.NEXT, state.transportButton)
    }

    @Test
    fun `right on a track moves nothing so the panel rail can take it`() {
        enterTracks()
        assertEquals(false, viewModel.moveHorizontal(1))
        assertEquals(MusicPlayerRow.TRACKS, state.focusedRow)
    }

    @Test
    fun `right on the add tracks row moves nothing so the panel rail can take it`() {
        pressDownToAddTracks()
        assertEquals(InputResult.UNHANDLED, input.onRight())
        assertEquals(MusicPlayerRow.ADD_TRACKS, state.focusedRow)
    }

    @Test
    fun `the audiobooks row sits between add tracks and the track list while signed in`() {
        servers.value = listOf(mockk(relaxed = true))
        pressDownToAddTracks()
        input.onDown()
        assertEquals(MusicPlayerRow.AUDIOBOOKS, state.focusedRow)
        input.onDown()
        assertEquals(MusicPlayerRow.TRACKS, state.focusedRow)
        repeat(3) { input.onUp() }
        assertEquals(MusicPlayerRow.AUDIOBOOKS, state.focusedRow)
        input.onUp()
        assertEquals(MusicPlayerRow.ADD_TRACKS, state.focusedRow)
    }

    @Test
    fun `a book takes the page over and closing it gives the music rows back`() {
        book.value = BookPlaybackState("s", "b", "Book", null, null, 600.0, emptyList())
        input.onDown()
        assertEquals(QuickBookRow.SPEED, viewModel.books.state.value.row)
        assertEquals(MusicPlayerRow.TRANSPORT, state.focusedRow)

        book.value = null
        input.onDown()
        assertEquals(MusicPlayerRow.NOW_PLAYING, state.focusedRow)
    }

    @Test
    fun `focus on the playing track follows a skip`() {
        enterTracks()
        playback.value = queue(index = 3)
        assertEquals(3, state.trackFocus)
    }

    @Test
    fun `focus on another track stays put across a skip`() {
        enterTracks()
        viewModel.moveRow(1)
        viewModel.moveRow(1)
        playback.value = queue(index = 3)
        assertEquals(4, state.trackFocus)
    }

    @Test
    fun `an unfocused track list does not follow`() {
        pressDownToAddTracks()
        val before = state.trackFocus
        playback.value = queue(index = 3)
        assertEquals(MusicPlayerRow.ADD_TRACKS, state.focusedRow)
        assertEquals(before, state.trackFocus)
    }
}
