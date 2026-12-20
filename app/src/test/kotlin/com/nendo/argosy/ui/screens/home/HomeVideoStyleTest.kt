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
    fun `a menu stops the full screen clip but not the behind the menu one`() {
        assertTrue(homeVideoPreviewBlocked(overlayOpen = false, menuOpen = true, style = VideoWallpaperStyle.FULL_SCREEN))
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
}
