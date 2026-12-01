package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.VideoOverlayPart
import com.nendo.argosy.domain.model.VideoOverlayStyle
import com.nendo.argosy.ui.components.OverlayBlockState
import com.nendo.argosy.ui.components.overlayBlockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoOverlaySectionTest {

    private val logo = VideoOverlayItem.Part(VideoOverlayPart.LOGO)

    @Test
    fun `every part and every stat has a row`() {
        val rows = videoOverlayLayout.focusableItems(VideoOverlayStyle())

        assertEquals(VideoOverlayPart.entries.size + PRESENTATION_MENU_STATS.size, rows.size)
        assertEquals(videoOverlayMaxFocusIndex(VideoOverlayStyle()), rows.size - 1)
    }

    @Test
    fun `the logo row hides while the name is off`() {
        val noName = VideoOverlayStyle().withPart(VideoOverlayPart.NAME, false)

        assertTrue(logo in videoOverlayLayout.focusableItems(VideoOverlayStyle()))
        assertFalse(logo in videoOverlayLayout.focusableItems(noName))
    }

    @Test
    fun `right turns a row on and left turns it off`() {
        val stat = VideoOverlayItem.Stat(PresentationStat.ACHIEVEMENTS)
        val part = VideoOverlayItem.Part(VideoOverlayPart.DESCRIPTION)
        val style = VideoOverlayStyle()

        assertTrue(toggleVideoOverlayItem(style, part, shown = true)!!.shows(VideoOverlayPart.DESCRIPTION))
        assertFalse(toggleVideoOverlayItem(style, stat, shown = false)!!.shows(PresentationStat.ACHIEVEMENTS))
        assertEquals(style, toggleVideoOverlayItem(style, stat, shown = true))
    }

    @Test
    fun `headers toggle nothing`() {
        val header = VideoOverlayItem.ALL.first { it is VideoOverlayItem.Header }

        assertNull(toggleVideoOverlayItem(VideoOverlayStyle(), header, shown = true))
    }

    @Test
    fun `focus lands on the rows in order`() {
        val style = VideoOverlayStyle()

        assertEquals(VideoOverlayItem.Part(VideoOverlayPart.COVER), videoOverlayItemAtFocusIndex(0, style))
        assertEquals(
            VideoOverlayItem.Stat(PRESENTATION_MENU_STATS.last()),
            videoOverlayItemAtFocusIndex(videoOverlayMaxFocusIndex(style), style)
        )
    }

    @Test
    fun `the preview outlines a focused part that is switched off`() {
        assertEquals(OverlayBlockState.FOCUSED, overlayBlockState(shown = true, focused = true))
        assertEquals(OverlayBlockState.GHOST, overlayBlockState(shown = false, focused = true))
        assertEquals(OverlayBlockState.RESTING, overlayBlockState(shown = true, focused = false))
        assertNull(overlayBlockState(shown = false, focused = false))
    }
}
