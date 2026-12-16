package com.nendo.argosy.ui.screens.musicbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicBrowserSearchKeyboardTest {

    private fun track(id: Long) = MusicTrackUi(
        romFileId = id,
        romId = 1L,
        title = "Track $id",
        artistAlbum = null,
        durationLabel = null,
        fileName = "track$id.mp3",
        streamUrl = "",
        platformName = "SNES",
        gameName = "Game",
        trackNumber = null,
        disc = null,
        trackTitle = null
    )

    private fun state(focusedIndex: Int = MUSIC_BROWSER_SEARCH_INDEX, trackCount: Int = 3) = MusicBrowserState(
        tracks = (1..trackCount).map { track(it.toLong()) },
        focusedIndex = focusedIndex
    )

    @Test
    fun `confirm on the search stop opens the search keyboard`() {
        val searchStop = state()

        assertEquals(MusicBrowserConfirmAction.OPEN_SEARCH_KEYBOARD, searchStop.confirmAction())
        val opened = searchStop.openingSearchKeyboard()
        assertTrue(opened.showKeyboard)
        assertEquals(MUSIC_BROWSER_SEARCH_INDEX, opened.focusedIndex)
    }

    @Test
    fun `moving onto the search stop does not open the keyboard`() {
        val moved = state(focusedIndex = 0).movedFocus(-1)

        assertEquals(MUSIC_BROWSER_SEARCH_INDEX, moved.focusedIndex)
        assertFalse(moved.showKeyboard)
    }

    @Test
    fun `focus stops at the search stop and the last track`() {
        assertEquals(MUSIC_BROWSER_SEARCH_INDEX, state().movedFocus(-1).focusedIndex)
        assertEquals(2, state(focusedIndex = 2).movedFocus(1).focusedIndex)
        assertEquals(MUSIC_BROWSER_SEARCH_INDEX, state(trackCount = 0).movedFocus(1).focusedIndex)
    }

    @Test
    fun `confirm on a track confirms the track`() {
        assertEquals(MusicBrowserConfirmAction.TRACK, state(focusedIndex = 1).confirmAction())
    }

    @Test
    fun `an open facet picker and an error take confirm before the search stop`() {
        val picker = state().copy(facetPicker = FacetPickerUi(stage = FacetPickerStage.CHOOSER))
        assertEquals(MusicBrowserConfirmAction.FACET_PICKER, picker.confirmAction())

        val failed = state().copy(errorMessage = "offline")
        assertEquals(MusicBrowserConfirmAction.RETRY, failed.confirmAction())
    }

    @Test
    fun `closing the keyboard keeps focus on the search stop`() {
        val closed = state().openingSearchKeyboard().closingSearchKeyboard()

        assertFalse(closed.showKeyboard)
        assertEquals(MUSIC_BROWSER_SEARCH_INDEX, closed.focusedIndex)
    }
}
