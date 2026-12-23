package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenVideoRowsTest {

    private val homeVideoLayouts = listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.COLUMNS)

    private fun rows(
        kind: HomeLayoutKind,
        enabled: Boolean = true,
        style: VideoWallpaperStyle = VideoWallpaperStyle.FULL_SCREEN,
        dualScreen: Boolean = false
    ): List<String?> {
        val state = SettingsUiState(
            display = DisplayState(
                homeLayout = HomeLayoutSettings(selected = kind),
                videoWallpaperEnabled = enabled,
                videoWallpaperStyle = style,
                dualScreenEnabled = dualScreen,
                hasSecondaryDisplay = dualScreen
            )
        )
        val layout = homeScreenSettings.layout
        return (0..layout.maxFocusIndex(state)).map { layout.itemAtFocusIndex(it, state)?.key }
    }

    @Test
    fun `the style row shows on carousel and columns once video is on`() {
        homeVideoLayouts.forEach { layout ->
            assertTrue(rows(layout).contains("videoStyle"))
            assertFalse(rows(layout, enabled = false).contains("videoStyle"))
        }
    }

    @Test
    fun `the dimming row shows only for the behind the menu style`() {
        homeVideoLayouts.forEach { layout ->
            assertFalse(rows(layout).contains("videoDim"))
            assertTrue(rows(layout, style = VideoWallpaperStyle.BEHIND_MENU).contains("videoDim"))
            assertFalse(rows(layout, enabled = false, style = VideoWallpaperStyle.BEHIND_MENU).contains("videoDim"))
        }
    }

    @Test
    fun `a grid that plays video only on the second screen shows neither row`() {
        val items = rows(HomeLayoutKind.AUTO_GRID, style = VideoWallpaperStyle.BEHIND_MENU, dualScreen = true)

        assertTrue(items.contains("videoWallpaper"))
        assertFalse(items.contains("videoStyle"))
        assertFalse(items.contains("videoDim"))
    }
}
