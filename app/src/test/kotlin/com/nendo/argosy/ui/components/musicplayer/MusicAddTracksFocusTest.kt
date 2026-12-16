package com.nendo.argosy.ui.components.musicplayer

import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.ui.screens.music.MusicSearchHit
import com.nendo.argosy.ui.screens.music.MusicSearchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicAddTracksFocusTest {

    private fun column(key: String, kind: MusicColumnKind) = MusicColumn(
        key = key,
        kind = kind,
        title = key,
        sources = setOf(MusicSourceKind.ROMM),
        albumCount = 1,
        trackCount = 3,
        durationSec = 0,
        heroArt = null,
        photo = null,
        sleeves = emptyList(),
        hiddenAlbumCount = 0,
        sleeveTitles = emptyList()
    )

    private val hits = listOf(
        MusicSearchHit(MusicSearchKind.ALBUMS, column("a1", MusicColumnKind.ALBUM)),
        MusicSearchHit(MusicSearchKind.ALBUMS, column("a2", MusicColumnKind.ALBUM)),
        MusicSearchHit(MusicSearchKind.ARTISTS, column("r1", MusicColumnKind.ARTIST))
    )

    private fun recent(focus: AddTracksFocus) = MusicAddTracksUi(
        recent = listOf(AddTracksItem.Launcher),
        status = AddTracksStatus.READY,
        focus = focus
    )

    private fun searching(focus: AddTracksFocus, kind: MusicSearchKind? = null) = MusicAddTracksUi(
        query = "a",
        kind = kind,
        hits = hits,
        status = AddTracksStatus.READY,
        focus = focus
    )

    @Test
    fun `recent shows while nothing is searched and hits once a query is submitted`() {
        assertEquals(listOf<AddTracksItem>(AddTracksItem.Launcher), recent(AddTracksFocus(AddTracksZone.GRID)).items)
        assertEquals(3, searching(AddTracksFocus(AddTracksZone.GRID)).items.size)
    }

    @Test
    fun `a kind narrows the hits`() {
        val view = searching(AddTracksFocus(AddTracksZone.GRID), MusicSearchKind.ARTISTS)
        assertEquals(listOf("ARTISTS:r1"), view.items.map { it.key })
    }

    @Test
    fun `up from the grid reaches the search field when no kinds show`() {
        val next = recent(AddTracksFocus(AddTracksZone.GRID)).focusAfter(0, -1, 3)
        assertEquals(AddTracksFocus(AddTracksZone.SEARCH), next)
    }

    @Test
    fun `up from the grid reaches the selected kind when searching`() {
        val view = searching(AddTracksFocus(AddTracksZone.GRID), MusicSearchKind.ARTISTS)
        val next = view.focusAfter(0, -1, 3)
        assertEquals(AddTracksFocus(AddTracksZone.KINDS, MusicAddTracksUi.KINDS.indexOf(MusicSearchKind.ARTISTS)), next)
    }

    @Test
    fun `up from the search field reaches the open music button`() {
        val next = recent(AddTracksFocus(AddTracksZone.SEARCH)).focusAfter(0, -1, 3)
        assertEquals(AddTracksFocus(AddTracksZone.HEADER, MusicAddTracksUi.HEADER_OPEN_MUSIC), next)
    }

    @Test
    fun `the header has two stops and no way further up`() {
        val view = recent(AddTracksFocus(AddTracksZone.HEADER, MusicAddTracksUi.HEADER_OPEN_MUSIC))
        assertEquals(AddTracksFocus(AddTracksZone.HEADER, MusicAddTracksUi.HEADER_BACK), view.focusAfter(-1, 0, 3))
        assertNull(view.focusAfter(1, 0, 3))
        assertNull(view.focusAfter(0, -1, 3))
    }

    @Test
    fun `down from the search field stays put while nothing is listed`() {
        val view = MusicAddTracksUi(status = AddTracksStatus.LOADING)
        assertNull(view.focusAfter(0, 1, 3))
    }

    @Test
    fun `a failed load leaves one stop to retry on`() {
        val view = MusicAddTracksUi(status = AddTracksStatus.FAILED)
        assertEquals(AddTracksFocus(AddTracksZone.GRID), view.focusAfter(0, 1, 3))
    }

    @Test
    fun `right at the end of a grid row moves nothing`() {
        val view = searching(AddTracksFocus(AddTracksZone.GRID, 2))
        assertNull(view.focusAfter(1, 0, 3))
    }
}
