package com.nendo.argosy.ui.screens.music

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.ui.input.InputResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicContentsInputTest {

    private val viewModel = mockk<MusicViewModel>(relaxed = true)
    private val state = MutableStateFlow(MusicUiState(sources = setOf(MusicSourceKind.NAVIDROME)))
    private var listeningOpened = 0
    private val handler = MusicInputHandler(
        viewModel = viewModel,
        onExit = {},
        onOpenSettings = {},
        onOpenListening = { listeningOpened++ }
    )
    private val boundary = InputResult.handled(SoundType.BOUNDARY)

    init {
        every { viewModel.uiState } returns state
        every { viewModel.playContentsColumn() } returns true
    }

    private val album = MusicAlbum(
        key = "navidrome:album:1",
        source = MusicSourceKind.NAVIDROME,
        id = "1",
        title = "Album",
        artist = null,
        artistId = null,
        year = null,
        genre = null,
        trackCount = 2,
        durationSec = 0,
        art = null,
        playCount = 0,
        downloaded = false
    )

    private val tracks = listOf(fixtureTrack("a"), fixtureTrack("b"), fixtureTrack("c"))

    @Test
    fun `X in a grouped column plays the whole column`() {
        state.value = state.value.copy(
            contents = MusicContentsUiState(
                column = fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:1"),
                albums = listOf(album),
                isLoading = false
            )
        )
        assertEquals(InputResult.HANDLED, handler.onContextMenu())
        verify(exactly = 1) { viewModel.playContentsColumn() }
    }

    @Test
    fun `X in a playlist column does nothing`() {
        state.value = state.value.copy(
            contents = MusicContentsUiState(column = fixtureColumn(), tracks = tracks, isLoading = false)
        )
        assertEquals(boundary, handler.onContextMenu())
        verify(exactly = 0) { viewModel.playContentsColumn() }
    }

    @Test
    fun `X with no column open still opens the filter`() {
        assertEquals(InputResult.HANDLED, handler.onContextMenu())
        verify(exactly = 0) { viewModel.playContentsColumn() }
        verify(exactly = 1) { viewModel.actions.openFilter() }
    }

    @Test
    fun `confirm on the header opens the focused button`() {
        state.value = state.value.copy(zone = MusicZone.HEADER, headerButton = MusicHeaderButton.LISTENING)
        assertEquals(InputResult.HANDLED, handler.onConfirm())
        assertEquals(1, listeningOpened)
        state.value = state.value.copy(headerButton = MusicHeaderButton.SEARCH)
        assertEquals(InputResult.HANDLED, handler.onConfirm())
        verify(exactly = 1) { viewModel.search.open() }
    }

    @Test
    fun `back from the tab row returns to the columns without leaving`() {
        state.value = state.value.copy(zone = MusicZone.TABS)
        assertEquals(InputResult.HANDLED, handler.onBack())
        verify(exactly = 1) { viewModel.focusColumns() }
    }

    @Test
    fun `the shoulders step the groupings and the triggers jump`() {
        every { viewModel.quickNavigationEnabled } returns MutableStateFlow(false)
        every { viewModel.jumpSection(any()) } returns true
        assertEquals(InputResult.HANDLED, handler.onNextSection())
        verify(exactly = 1) { viewModel.cycleGrouping(1) }
        assertEquals(InputResult.HANDLED, handler.onNextTrigger())
        verify(exactly = 1) { viewModel.jumpSection(1) }
    }

    @Test
    fun `search results narrow by kind and group by kind`() {
        val album = MusicSearchHit(MusicSearchKind.ALBUMS, fixtureColumn(kind = MusicColumnKind.ALBUM, key = "album:1"))
        val artist = MusicSearchHit(MusicSearchKind.ARTISTS, fixtureColumn(kind = MusicColumnKind.ARTIST, key = "artist:1"))
        val search = MusicSearchUiState(
            query = "road",
            hits = listOf(artist, album),
            status = MusicSearchStatus.READY,
            zone = MusicSearchZone.GRID,
            columns = 4
        )
        assertEquals(listOf(MusicSearchKind.ALBUMS, MusicSearchKind.ARTISTS), search.groups.map { it.first })
        assertEquals(listOf(null, MusicSearchKind.ALBUMS, MusicSearchKind.ARTISTS), search.kinds)
        assertEquals(1, search.moved(0, 1)?.index)
        val stepped = search.kindStepped(1)
        assertEquals(MusicSearchKind.ALBUMS, stepped?.kind)
        assertEquals(listOf(album), stepped?.visibleHits)
        assertEquals(MusicSearchZone.KINDS, search.moved(0, -1)?.zone)
    }

    @Test
    fun `focus on the playing track follows the next one`() {
        val contents = MusicContentsUiState(column = fixtureColumn(), tracks = tracks, trackIndex = 0, isLoading = false)
        val followed = contents.followingPlaying(tracks[0].key, tracks[1].key, listFocused = true)
        assertEquals(1, followed.trackIndex)
    }

    @Test
    fun `focus on another track stays put`() {
        val contents = MusicContentsUiState(column = fixtureColumn(), tracks = tracks, trackIndex = 2, isLoading = false)
        val followed = contents.followingPlaying(tracks[0].key, tracks[1].key, listFocused = true)
        assertEquals(2, followed.trackIndex)
    }

    @Test
    fun `an unfocused column does not follow`() {
        val contents = MusicContentsUiState(column = fixtureColumn(), tracks = tracks, trackIndex = 0, isLoading = false)
        val followed = contents.followingPlaying(tracks[0].key, tracks[1].key, listFocused = false)
        assertEquals(0, followed.trackIndex)
    }

    @Test
    fun `a new playing track outside the column leaves focus alone`() {
        val contents = MusicContentsUiState(column = fixtureColumn(), tracks = tracks, trackIndex = 0, isLoading = false)
        val followed = contents.followingPlaying(tracks[0].key, "navidrome:track:zzz", listFocused = true)
        assertEquals(0, followed.trackIndex)
    }
}
