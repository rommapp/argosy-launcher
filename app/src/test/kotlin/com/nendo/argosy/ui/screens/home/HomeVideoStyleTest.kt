package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVideoStyleTest {

    private fun playing(kind: HomeLayoutKind, style: VideoWallpaperStyle) = HomeUiState(
        layoutKind = kind,
        videoPreviewPhase = VideoPreviewPhase.PLAYING,
        videoWallpaperStyle = style
    )

    @Test
    fun `the home screen starts in the full screen style`() {
        assertEquals(VideoWallpaperStyle.FULL_SCREEN, HomeUiState().videoWallpaperStyle)
    }

    @Test
    fun `a menu stops the full screen and framed clips but not the behind the menu one`() {
        assertTrue(homeVideoPreviewBlocked(overlayOpen = false, menuOpen = true, style = VideoWallpaperStyle.FULL_SCREEN))
        assertTrue(homeVideoPreviewBlocked(overlayOpen = false, menuOpen = true, style = VideoWallpaperStyle.FRAMED))
        assertFalse(homeVideoPreviewBlocked(overlayOpen = false, menuOpen = true, style = VideoWallpaperStyle.BEHIND_MENU))
    }

    @Test
    fun `launch steps and other overlays stop the clip in both styles`() {
        VideoWallpaperStyle.entries.forEach { style ->
            assertTrue(homeVideoPreviewBlocked(overlayOpen = true, menuOpen = false, style = style))
            assertTrue(homeVideoPreviewBlocked(overlayOpen = true, menuOpen = true, style = style))
        }
    }

    @Test
    fun `nothing open blocks neither style`() {
        VideoWallpaperStyle.entries.forEach { style ->
            assertFalse(homeVideoPreviewBlocked(overlayOpen = false, menuOpen = false, style = style))
        }
    }

    @Test
    fun `the carousel keeps its header and footer while the clip plays behind the menu`() {
        val behind = playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.BEHIND_MENU)

        assertTrue(behind.isVideoPreviewActive)
        assertFalse(behind.isVideoFullScreen)
        assertFalse(behind.videoChromeHidden)
    }

    @Test
    fun `the full screen carousel clip still hides the header and footer`() {
        val full = playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.FULL_SCREEN)

        assertTrue(full.isVideoFullScreen)
        assertTrue(full.videoChromeHidden)
    }

    @Test
    fun `the framed carousel clip hides the header and footer like full screen`() {
        val framed = playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.FRAMED)

        assertTrue(framed.videoFramed)
        assertTrue(framed.isVideoFullScreen)
        assertTrue(framed.videoChromeHidden)
    }

    @Test
    fun `only the carousel draws the frame`() {
        assertFalse(playing(HomeLayoutKind.COLUMNS, VideoWallpaperStyle.FRAMED).videoFramed)
        assertFalse(playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.FULL_SCREEN).videoFramed)
    }

    @Test
    fun `only a layout that offers framed frames the clip`() {
        HomeLayoutKind.entries.forEach { kind ->
            assertEquals(
                VideoWallpaperStyle.FRAMED in videoStylesFor(kind),
                framesVideo(VideoWallpaperStyle.FRAMED, kind)
            )
            assertFalse(framesVideo(VideoWallpaperStyle.FULL_SCREEN, kind))
            assertFalse(framesVideo(VideoWallpaperStyle.BEHIND_MENU, kind))
        }
    }

    @Test
    fun `columns offers every style but framed`() {
        assertEquals(VideoWallpaperStyle.entries, videoStylesFor(HomeLayoutKind.CAROUSEL))
        assertFalse(videoStylesFor(HomeLayoutKind.COLUMNS).contains(VideoWallpaperStyle.FRAMED))
    }

    @Test
    fun `nothing is full screen before the clip plays`() {
        VideoWallpaperStyle.entries.forEach { style ->
            val loading = HomeUiState(
                layoutKind = HomeLayoutKind.CAROUSEL,
                videoPreviewPhase = VideoPreviewPhase.LOADING,
                videoWallpaperStyle = style
            )
            assertFalse(loading.isVideoFullScreen)
        }
    }

    @Test
    fun `the home art stays behind a framed clip and fades for the others`() {
        assertFalse(playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.FRAMED).videoHidesHomeArt)
        assertTrue(playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.FULL_SCREEN).videoHidesHomeArt)
        assertTrue(playing(HomeLayoutKind.CAROUSEL, VideoWallpaperStyle.BEHIND_MENU).videoHidesHomeArt)
        assertTrue(playing(HomeLayoutKind.COLUMNS, VideoWallpaperStyle.FRAMED).videoHidesHomeArt)
        assertFalse(HomeUiState(layoutKind = HomeLayoutKind.CAROUSEL).videoHidesHomeArt)
    }
}
