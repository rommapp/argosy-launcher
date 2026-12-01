package com.nendo.argosy.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoOverlayStyleTest {

    @Test
    fun `nothing stored shows everything but the description`() {
        val style = VideoOverlayStyle.fromJson(null)

        assertFalse(style.shows(VideoOverlayPart.DESCRIPTION))
        VideoOverlayPart.entries.filter { it != VideoOverlayPart.DESCRIPTION }.forEach {
            assertTrue(it.name, style.shows(it))
        }
        PresentationStat.entries.forEach { assertTrue(it.name, style.shows(it)) }
    }

    @Test
    fun `a style survives a round trip`() {
        val style = VideoOverlayStyle(
            hiddenParts = setOf(VideoOverlayPart.COVER, VideoOverlayPart.LOGO),
            hiddenStats = setOf(PresentationStat.PLAY_TIME, PresentationStat.GENRE)
        )

        assertEquals(style, VideoOverlayStyle.fromJson(style.toJson()))
    }

    @Test
    fun `turning everything back on survives a round trip`() {
        val style = VideoOverlayStyle(hiddenParts = emptySet(), hiddenStats = emptySet())

        assertEquals(style, VideoOverlayStyle.fromJson(style.toJson()))
    }

    @Test
    fun `unknown names are dropped and the rest are kept`() {
        val stored = """{"hiddenParts":["COVER","HOLOGRAM"],"hiddenStats":["GENRE","SOMETHING_NEWER"]}"""

        val style = VideoOverlayStyle.fromJson(stored)

        assertEquals(setOf(VideoOverlayPart.COVER), style.hiddenParts)
        assertEquals(setOf(PresentationStat.GENRE), style.hiddenStats)
    }

    @Test
    fun `unreadable text falls back to the defaults`() {
        assertEquals(VideoOverlayStyle(), VideoOverlayStyle.fromJson("not json"))
        assertEquals(VideoOverlayStyle(), VideoOverlayStyle.fromJson(""))
    }

    @Test
    fun `a missing list keeps that list's defaults`() {
        val style = VideoOverlayStyle.fromJson("""{"hiddenStats":["GENRE"]}""")

        assertEquals(VideoOverlayStyle.DEFAULT_HIDDEN_PARTS, style.hiddenParts)
        assertEquals(setOf(PresentationStat.GENRE), style.hiddenStats)
    }

    @Test
    fun `the logo shows only while the name does`() {
        assertTrue(VideoOverlayStyle().showsLogo())
        assertFalse(VideoOverlayStyle().withPart(VideoOverlayPart.NAME, false).showsLogo())
        assertFalse(VideoOverlayStyle().withPart(VideoOverlayPart.LOGO, false).showsLogo())
    }

    @Test
    fun `switching a part or stat off and on again restores it`() {
        val style = VideoOverlayStyle()

        val hidden = style.withPart(VideoOverlayPart.COVER, false).withStat(PresentationStat.ACHIEVEMENTS, false)
        assertFalse(hidden.shows(VideoOverlayPart.COVER))
        assertFalse(hidden.shows(PresentationStat.ACHIEVEMENTS))

        val restored = hidden.withPart(VideoOverlayPart.COVER, true).withStat(PresentationStat.ACHIEVEMENTS, true)
        assertEquals(style, restored)
    }
}
