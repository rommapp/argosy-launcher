package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.DisplayState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenVideoRowsTest {

    private val homeVideoLayouts = listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.COLUMNS)

    private fun rows(
        layout: HomeLayoutKind,
        enabled: Boolean = true,
        style: VideoWallpaperStyle = VideoWallpaperStyle.FULL_SCREEN,
        dualScreen: Boolean = false
    ): List<HomeScreenItem?> {
        val state = DisplayState(
            homeLayout = HomeLayoutSettings(selected = layout),
            videoWallpaperEnabled = enabled,
            videoWallpaperStyle = style,
            dualScreenEnabled = dualScreen,
            hasSecondaryDisplay = dualScreen
        )
        return (0..homeScreenMaxFocusIndex(state)).map { homeScreenItemAtFocusIndex(it, state) }
    }

    @Test
    fun `the style row shows on carousel and columns once video is on`() {
        homeVideoLayouts.forEach { layout ->
            assertTrue(rows(layout).contains(HomeScreenItem.VideoStyle))
            assertFalse(rows(layout, enabled = false).contains(HomeScreenItem.VideoStyle))
        }
    }

    @Test
    fun `the dimming row shows only for the behind the menu style`() {
        homeVideoLayouts.forEach { layout ->
            assertFalse(rows(layout).contains(HomeScreenItem.VideoDim))
            assertTrue(rows(layout, style = VideoWallpaperStyle.BEHIND_MENU).contains(HomeScreenItem.VideoDim))
            assertFalse(
                rows(layout, enabled = false, style = VideoWallpaperStyle.BEHIND_MENU).contains(HomeScreenItem.VideoDim)
            )
        }
    }

    @Test
    fun `the frame row shows only for the framed style on the carousel`() {
        assertTrue(rows(HomeLayoutKind.CAROUSEL, style = VideoWallpaperStyle.FRAMED).contains(HomeScreenItem.VideoFrame))
        assertFalse(rows(HomeLayoutKind.CAROUSEL).contains(HomeScreenItem.VideoFrame))
        assertFalse(rows(HomeLayoutKind.COLUMNS, style = VideoWallpaperStyle.FRAMED).contains(HomeScreenItem.VideoFrame))
        assertFalse(
            rows(HomeLayoutKind.CAROUSEL, enabled = false, style = VideoWallpaperStyle.FRAMED)
                .contains(HomeScreenItem.VideoFrame)
        )
    }

    @Test
    fun `the video info row shows wherever the caption does`() {
        homeVideoLayouts.forEach { layout ->
            assertTrue(rows(layout).contains(HomeScreenItem.VideoOverlay))
            assertFalse(rows(layout, enabled = false).contains(HomeScreenItem.VideoOverlay))
            assertFalse(rows(layout, style = VideoWallpaperStyle.BEHIND_MENU).contains(HomeScreenItem.VideoOverlay))
        }
        assertTrue(rows(HomeLayoutKind.CAROUSEL, style = VideoWallpaperStyle.FRAMED).contains(HomeScreenItem.VideoOverlay))
        assertFalse(rows(HomeLayoutKind.AUTO_GRID, dualScreen = true).contains(HomeScreenItem.VideoOverlay))
        assertFalse(rows(HomeLayoutKind.CUSTOM_GRID, dualScreen = true).contains(HomeScreenItem.VideoOverlay))
    }

    @Test
    fun `a grid that plays video only on the second screen shows neither row`() {
        val items = rows(HomeLayoutKind.AUTO_GRID, style = VideoWallpaperStyle.BEHIND_MENU, dualScreen = true)

        assertTrue(items.contains(HomeScreenItem.VideoWallpaper))
        assertFalse(items.contains(HomeScreenItem.VideoStyle))
        assertFalse(items.contains(HomeScreenItem.VideoDim))
    }
}
