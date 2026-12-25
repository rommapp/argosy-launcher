package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionListRowsTest {

    private val artRows = listOf("backgroundHeader", "homeBackground", "blur", "saturation", "opacity")
    private val railRows = listOf(
        "layoutField_RAIL_RECOMMENDATIONS",
        "layoutField_RAIL_MEDIA_LIBRARIES",
        "layoutField_RAIL_CONTINUE_WATCHING",
        "layoutField_RAIL_NEXT_UP"
    )
    private val carouselRows = listOf(
        "layoutHeader", "layoutPreview", "layoutSelector",
        "layoutField_CAROUSEL_DATA_LEVEL", "layoutField_PLATFORM_BADGE", "layoutField_CAROUSEL_COUNT",
        "contentHeader", "installedOnly", "recentNewGames", "newBadge"
    ) + railRows

    private fun keys(section: SettingsSectionList, display: DisplayState = DisplayState()): List<String> =
        section.layout.visibleItems(SettingsUiState(display = display)).map { it.key }

    private fun homeKeys(display: DisplayState) = keys(homeScreenSettings, display)

    private fun display(kind: HomeLayoutKind) = DisplayState(
        homeLayout = HomeLayoutSettings(selected = kind),
        surfaceBackdrop = BackdropConfig(enabled = false)
    )

    @Test
    fun `theme keeps its rows, headings and spacers in order`() {
        assertEquals(
            listOf(
                "appearanceHeader", "theme", "accentColor", "tintBleed",
                "surfacesSpacer", "surfacesHeader", "surfaceMaterial", "surfaceMaterialStrength",
                "identitySpacer", "identityHeader", "backdrop", "fonts", "iconPack"
            ),
            keys(themeSettings)
        )
    }

    @Test
    fun `theme group jumps land on the first row of each group`() {
        val groups = themeSettings.layout.buildSections(SettingsUiState())

        assertEquals(listOf(0 to 2, 3 to 4, 5 to 7), groups.map { it.focusStartIndex to it.focusEndIndex })
        assertEquals(listOf(0 to 3, 4 to 7, 8 to 12), groups.map { it.listStartIndex to it.listEndIndex })
    }

    @Test
    fun `carousel home rows`() {
        assertEquals(
            carouselRows + artRows + listOf("videoHeader", "videoWallpaper"),
            homeKeys(display(HomeLayoutKind.CAROUSEL))
        )
    }

    @Test
    fun `the preview takes no focus and the style row is first`() {
        val state = SettingsUiState(display = display(HomeLayoutKind.CAROUSEL))

        assertEquals("layoutSelector", homeScreenSettings.layout.itemAtFocusIndex(0, state)?.key)
    }

    @Test
    fun `games home rows follow the grid and list modes`() {
        val content = listOf("contentHeader", "installedOnly", "recentNewGames") + railRows
        val top = listOf("layoutHeader", "layoutPreview", "layoutSelector")
        val grid = display(HomeLayoutKind.AUTO_GRID)
        val list = grid.copy(
            homeLayout = grid.homeLayout.copy(autoGrid = GamesLayoutConfig(mode = GamesLayoutMode.LIST))
        )

        assertEquals(
            top + listOf(
                "layoutField_GAMES_MODE", "layoutField_GAMES_DENSITY", "layoutField_SCROLL_AXIS",
                "layoutField_GAMES_COUNT", "layoutField_SHOW_TITLES", "layoutField_GAMES_PANE"
            ) + content + artRows,
            homeKeys(grid)
        )
        assertEquals(
            top + listOf("layoutField_GAMES_MODE", "layoutField_GAMES_COUNT", "layoutField_GAMES_PANE") +
                content + artRows,
            homeKeys(list)
        )
    }

    @Test
    fun `custom grid home rows leave only the layout group`() {
        assertEquals(
            listOf("layoutHeader", "layoutPreview", "layoutSelector", "editHome"),
            homeKeys(display(HomeLayoutKind.CUSTOM_GRID))
        )
    }

    @Test
    fun `columns home rows`() {
        assertEquals(
            listOf(
                "layoutHeader", "layoutPreview", "layoutSelector",
                "layoutField_COLUMNS_INFO_BAND", "layoutField_COLUMNS_COUNT", "homeColumns",
                "layoutField_COLUMNS_PLATFORMS",
                "contentHeader", "installedOnly", "layoutField_RAIL_CONTINUE_WATCHING", "layoutField_RAIL_NEXT_UP",
                "videoHeader", "videoWallpaper"
            ),
            homeKeys(display(HomeLayoutKind.COLUMNS))
        )
    }

    @Test
    fun `the box art row shows for games with a 3D box or while 3D is on`() {
        val base = display(HomeLayoutKind.CUSTOM_GRID)
        val expected = listOf("layoutHeader", "layoutPreview", "layoutSelector", "editHome", "homeBoxArt")

        assertEquals(expected, homeKeys(base.copy(box3dCapableGames = 1)))
        assertEquals(expected, homeKeys(base.copy(homeLayout = base.homeLayout.copy(boxArt3d = true))))
    }

    @Test
    fun `background rows follow the choice, with Theme's backdrop on or off`() {
        val expected = mapOf(
            HomeBackground.BACKDROP to listOf("backgroundHeader", "homeBackground"),
            HomeBackground.GAME_ART to artRows,
            HomeBackground.CUSTOM_IMAGE to
                listOf("backgroundHeader", "homeBackground", "customImage", "blur", "saturation", "opacity")
        )

        assertEquals(HomeBackground.entries.toSet(), expected.keys)
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).forEach { kind ->
            listOf(true, false).forEach { backdropEnabled ->
                expected.forEach { (choice, rows) ->
                    val shown = homeKeys(
                        display(kind).copy(
                            surfaceBackdrop = BackdropConfig(enabled = backdropEnabled),
                            homeBackground = choice
                        )
                    )
                    assertEquals(
                        "$kind, $choice, backdrop $backdropEnabled",
                        rows,
                        shown.dropWhile { it != "backgroundHeader" }.takeWhile { it != "videoHeader" }
                    )
                }
            }
        }
    }

    @Test
    fun `video rows follow the switch, the style and a second screen`() {
        val on = display(HomeLayoutKind.CAROUSEL).copy(videoWallpaperEnabled = true)
        val grid = display(HomeLayoutKind.AUTO_GRID).copy(videoWallpaperEnabled = true)
        fun video(display: DisplayState) = homeKeys(display).dropWhile { it != "videoHeader" }

        assertEquals(
            listOf("videoHeader", "videoWallpaper", "videoDelay", "videoMuted", "videoStyle"),
            video(on.copy(videoWallpaperStyle = VideoWallpaperStyle.FULL_SCREEN))
        )
        assertEquals(
            listOf("videoHeader", "videoWallpaper", "videoDelay", "videoMuted", "videoStyle", "videoDim"),
            video(on.copy(videoWallpaperStyle = VideoWallpaperStyle.BEHIND_MENU))
        )
        assertEquals(emptyList<String>(), video(grid))
        assertEquals(
            listOf("videoHeader", "videoWallpaper", "videoDelay", "videoMuted"),
            video(grid.copy(dualScreenEnabled = true, hasSecondaryDisplay = true))
        )
    }

    @Test
    fun `each row's focus index follows rows that appear and disappear above it`() {
        val layout = homeScreenSettings.layout
        fun indexOfVideoRow(background: HomeBackground): Int {
            val state = SettingsUiState(display = display(HomeLayoutKind.CAROUSEL).copy(homeBackground = background))
            val indices = layout.focusIndices(layout.visibleItems(state))

            assertEquals(layout.focusableItems(state).associateWith { layout.focusIndexOf(it, state) }, indices)
            return indices.entries.first { it.key.key == "videoWallpaper" }.value
        }

        assertEquals(
            indexOfVideoRow(HomeBackground.BACKDROP) + listOf("blur", "saturation", "opacity").size,
            indexOfVideoRow(HomeBackground.GAME_ART)
        )
    }

    @Test
    fun `every focusable item is a row and no key repeats`() {
        listOf(themeSettings, homeScreenSettings).forEach { section ->
            val items = section.layout.allItems
            assertTrue(items.filter(section.layout.isFocusable).all { it is SettingsRow })
            assertEquals(items.map { it.key }.distinct(), items.map { it.key })
        }
    }
}
