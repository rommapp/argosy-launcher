package com.nendo.argosy.data.model

import com.nendo.argosy.data.preferences.NoticeCorner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The corner key predates the overlay. Devices upgrading from earlier builds, and settings backups
 * those builds exported, hold the English labels or the old enum names, so reading accepts all of
 * them for as long as those files exist.
 */
class GameOverlayLayoutTest {

    @Test
    fun `current tokens read back as themselves`() {
        NoticeCorner.entries.forEach { assertEquals(it, overlayCornerFromStored(it.token)) }
    }

    @Test
    fun `enum names and labels written by earlier builds still read`() {
        assertEquals(NoticeCorner.TOP_START, overlayCornerFromStored("TOP_LEFT"))
        assertEquals(NoticeCorner.TOP_END, overlayCornerFromStored("TOP_RIGHT"))
        assertEquals(NoticeCorner.BOTTOM_START, overlayCornerFromStored("BOTTOM_LEFT"))
        assertEquals(NoticeCorner.BOTTOM_END, overlayCornerFromStored("BOTTOM_RIGHT"))
        assertEquals(NoticeCorner.TOP_START, overlayCornerFromStored("Top Left"))
        assertEquals(NoticeCorner.TOP_END, overlayCornerFromStored("Top Right"))
        assertEquals(NoticeCorner.BOTTOM_START, overlayCornerFromStored("Bottom Left"))
        assertEquals(NoticeCorner.BOTTOM_END, overlayCornerFromStored("Bottom Right"))
    }

    @Test
    fun `unknown and missing corners fall back rather than throw`() {
        assertEquals(NoticeCorner.TOP_START, overlayCornerFromStored(null))
        assertEquals(NoticeCorner.TOP_START, overlayCornerFromStored(""))
        assertEquals(NoticeCorner.TOP_START, overlayCornerFromStored("Haut Gauche"))
    }

    @Test
    fun `unknown detail and style tokens fall back to the defaults`() {
        assertEquals(OverlayDetail.COMPACT, OverlayDetail.fromToken("wide"))
        assertEquals(OverlayStyle.PILL, OverlayStyle.fromToken(null))
        OverlayDetail.entries.forEach { assertEquals(it, OverlayDetail.fromToken(it.token)) }
        OverlayStyle.entries.forEach { assertEquals(it, OverlayStyle.fromToken(it.token)) }
    }

    @Test
    fun `picking a corner drops a dragged position and keeps the floating choice`() {
        val dragged = OverlayGroupPlacement(NoticeCorner.TOP_START, floating = false, offsetX = 0.3f, offsetY = 0.2f)
        assertEquals(
            OverlayGroupPlacement(NoticeCorner.BOTTOM_END, floating = false),
            dragged.atCorner(NoticeCorner.BOTTOM_END)
        )
    }

    @Test
    fun `the performance group shows only in expanded detail with a meter on`() {
        val expanded = GameOverlayLayout(detail = OverlayDetail.EXPANDED)
        assertTrue(expanded.showsPerformanceGroup)
        assertFalse(GameOverlayLayout().showsPerformanceGroup)
        assertFalse(expanded.copy(showCpuGpu = false, showFramePacing = false).showsPerformanceGroup)
        assertTrue(expanded.copy(showCpuGpu = false).showsPerformanceGroup)
    }

    @Test
    fun `a placement edit touches only its own group`() {
        val moved = OverlayGroupPlacement(NoticeCorner.BOTTOM_END, offsetY = 0.1f)
        val layout = GameOverlayLayout().withPlacement(OverlayGroup.PERFORMANCE, moved)
        assertEquals(moved, layout.placement(OverlayGroup.PERFORMANCE))
        assertEquals(GameOverlayLayout().stats, layout.placement(OverlayGroup.STATS))
    }
}
