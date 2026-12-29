package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.IconPack
import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.components.HomeLayoutSettingField
import com.nendo.argosy.ui.components.adjustHomeLayoutField
import com.nendo.argosy.ui.components.homeLayoutFieldsFor
import com.nendo.argosy.ui.components.isToggle
import com.nendo.argosy.ui.components.toggleHomeLayoutField
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.sections.input.SectionListInput
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SectionListInputTest {

    private val scope = settingsTestScope
    private val silent = silentResult
    private val toggled = toggleResult
    private val opensList = openListResult
    private val boundary = boundaryResult

    private val pack = IconPack(packageName = "pack.a", label = "Pack A")
    private val videoHome = DisplayState(
        homeLayout = HomeLayoutSettings(selected = HomeLayoutKind.CAROUSEL),
        surfaceBackdrop = BackdropConfig(enabled = true),
        homeBackground = HomeBackground.CUSTOM_IMAGE,
        homeArtBlur = 50,
        backgroundSaturation = 50,
        backgroundOpacity = 50,
        box3dCapableGames = 1,
        videoWallpaperEnabled = true,
        videoWallpaperMuted = true,
        videoWallpaperStyle = VideoWallpaperStyle.BEHIND_MENU,
        videoWallpaperDim = VideoWallpaperDim.LIGHT
    )

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private fun theme(key: String, display: DisplayState = DisplayState()) =
        SectionListHarness(SettingsSection.THEME, themeSettings, key, SettingsUiState(display = display))

    private fun home(key: String, display: DisplayState = videoHome) = SectionListHarness(
        SettingsSection.HOME_SCREEN,
        homeScreenSettings,
        key,
        SettingsUiState(display = display),
        parent = SettingsSection.PRESENTATION_PAGES
    )

    @Test
    fun `theme choices step in edit mode and stop at the ends`() {
        theme("theme", DisplayState(themeMode = ThemeMode.LIGHT)).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setThemeMode(scope, ThemeMode.DARK) }
        }
        theme("theme", DisplayState(themeMode = ThemeMode.LIGHT)).adjusts(-1, boundary) {
            verify(exactly = 0) { delegate.setThemeMode(any(), any()) }
        }
        theme("surfaceMaterial", DisplayState(surfaceMaterial = SurfaceMaterial.GLASS))
            .adjusts(-1, InputResult.HANDLED) {
                verify(exactly = 1) { delegate.setSurfaceMaterial(scope, SurfaceMaterial.TRANSLUCENT) }
            }
        theme("surfaceMaterial", DisplayState(surfaceMaterial = SurfaceMaterial.GLASS)).adjusts(1, boundary) {
            verify(exactly = 0) { delegate.setSurfaceMaterial(any(), any()) }
        }
    }

    @Test
    fun `theme accent, bleed and strength step in edit mode`() {
        theme("accentColor").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustHue(scope, -SettingsInputHandler.HUE_STEP) }
        }
        theme("tintBleed").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustSurfaceTintBleed(scope, 10) }
        }
        theme("surfaceMaterialStrength").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustSurfaceMaterialStrength(scope, -10) }
        }
    }

    @Test
    fun `theme bleed and strength stop at both ends with the boundary sound`() {
        val lowest = DisplayState(surfaceTintBleed = 0, surfaceMaterialStrength = 10)
        val highest = DisplayState(surfaceTintBleed = 100, surfaceMaterialStrength = 100)
        listOf("tintBleed", "surfaceMaterialStrength").forEach { key ->
            theme(key, lowest).adjusts(-1, boundary) { confirmVerified(delegate) }
            theme(key, highest).adjusts(1, boundary) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `a slider whose setter vibrates at its end gives only the boundary sound`() {
        home("blur", videoHome.copy(homeArtBlur = 100)).adjusts(1, boundary) {
            verify(exactly = 0) { vm.hapticManager }
            confirmVerified(delegate)
        }
        home("opacity", videoHome.copy(backgroundOpacity = 0)).adjusts(-1, boundary) {
            verify(exactly = 0) { vm.hapticManager }
            confirmVerified(delegate)
        }
    }

    @Test
    fun `an A press that reaches a value row changes nothing except the accent reset`() {
        listOf("theme", "tintBleed", "surfaceMaterial", "surfaceMaterialStrength").forEach { key ->
            theme(key).confirms(silent) { confirmVerified(delegate) }
        }
        theme("accentColor").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.resetToDefaultColor(scope) }
        }
        listOf(
            "homeBackground", "blur", "saturation", "opacity", "videoStyle", "videoDim",
            "newBadge", "homeBoxArt", "layoutSelector"
        ).forEach { key ->
            home(key).confirms(silent) {
                confirmVerified(delegate)
                verify(exactly = 0) { vm.setHomeLayout(any()) }
                verify(exactly = 0) { vm.setHomeBoxArt3d(any()) }
            }
        }
    }

    @Test
    fun `theme links open their sections`() {
        theme("backdrop").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToThemeBackdrop() } }
        theme("fonts").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToThemeFonts() } }
    }

    @Test
    fun `the icon pack row opens its list once a pack is installed`() {
        val installed = DisplayState(iconPacks = listOf(pack))

        theme("iconPack").confirms(silent) { verify(exactly = 0) { vm.requestEnumPicker(any()) } }
        theme("iconPack", installed).confirms(opensList) {
            verify(exactly = 1) { vm.requestEnumPicker("iconPack") }
        }
        assertEquals(boundary, theme("iconPack").handler.onRight())
        theme("iconPack", installed).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleIconPack(scope, 1) }
        }
    }

    @Test
    fun `picking from a list writes the picked option`() {
        val packs = theme("iconPack", DisplayState(iconPacks = listOf(pack), iconPack = "pack.a"))
        val games = home("recentNewGames", videoHome.copy(recentNewGamesLimit = 3))

        themeSettings.listChoice("iconPack").selectAt(packs.vm, packs.state.value, 0)
        homeScreenSettings.listChoice("recentNewGames").selectAt(games.vm, games.state.value, 4)

        verify(exactly = 1) { packs.delegate.setIconPack(scope, null) }
        verify(exactly = 1) { games.delegate.cycleRecentNewGamesLimit(scope, 3) }
    }

    @Test
    fun `home toggles flip on A and ignore Right`() {
        home("videoWallpaper").confirms(toggled) {
            verify(exactly = 1) { delegate.setVideoWallpaperEnabled(scope, false) }
        }
        home("videoMuted").confirms(toggled) { verify(exactly = 1) { delegate.setVideoWallpaperMuted(scope, false) } }
        home("installedOnly").confirms(toggled) { verify(exactly = 1) { delegate.setInstalledOnlyHome(scope, true) } }

        listOf("videoWallpaper", "videoMuted", "installedOnly", "customImage").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, home(key).handler.onRight())
        }
    }

    @Test
    fun `home lists open on A and cycle in edit mode`() {
        home("videoDelay").confirms(opensList) { verify(exactly = 1) { vm.requestEnumPicker("videoDelay") } }
        home("recentNewGames").confirms(opensList) { verify(exactly = 1) { vm.requestEnumPicker("recentNewGames") } }

        home("videoDelay").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleVideoWallpaperDelay(scope, -1) }
        }
        home("recentNewGames").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleRecentNewGamesLimit(scope, 1) }
        }
    }

    @Test
    fun `home actions run on A`() {
        home("customImage").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.openBackgroundPicker(scope) }
        }
        val customGrid = DisplayState(homeLayout = HomeLayoutSettings(selected = HomeLayoutKind.CUSTOM_GRID))
        home("editHome", customGrid).confirms(InputResult.handled(SoundType.SELECT)) {
            verify(exactly = 1) { vm.openHomeEditor() }
        }
        assertEquals(InputResult.UNHANDLED, home("editHome", customGrid).handler.onRight())
    }

    @Test
    fun `home sliders move ten percent in edit mode`() {
        home("blur").adjusts(1, InputResult.HANDLED) { verify(exactly = 1) { delegate.adjustHomeArtBlur(scope, 10) } }
        home("saturation").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackgroundSaturation(scope, -10) }
        }
        home("opacity").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackgroundOpacity(scope, 10) }
        }
    }

    @Test
    fun `home choices step in edit mode and stop at the ends`() {
        val gameArt = videoHome.copy(homeBackground = HomeBackground.GAME_ART)
        home("homeBackground", gameArt).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setHomeBackground(scope, HomeBackground.CUSTOM_IMAGE) }
        }
        home("homeBackground", gameArt).adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setHomeBackground(scope, HomeBackground.BACKDROP) }
        }
        home("homeBackground", videoHome.copy(homeBackground = HomeBackground.BACKDROP)).adjusts(-1, boundary) {
            confirmVerified(delegate)
        }
        home("videoStyle").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setVideoWallpaperStyle(scope, VideoWallpaperStyle.FULL_SCREEN) }
        }
        home("videoDim").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setVideoWallpaperDim(scope, VideoWallpaperDim.MEDIUM) }
        }
        home("newBadge").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setNewBadgePlacement(scope, NewBadgePlacement.LEFT) }
        }
        home("homeBoxArt").adjusts(1, InputResult.HANDLED) { verify(exactly = 1) { vm.setHomeBoxArt3d(true) } }

        listOf("homeBackground" to 1,"videoStyle" to 1, "videoDim" to -1, "newBadge" to -1, "homeBoxArt" to -1)
            .forEach { (key, direction) ->
                home(key).adjusts(direction, boundary) {
                    confirmVerified(delegate)
                    verify(exactly = 0) { vm.setHomeBoxArt3d(any()) }
                }
            }
    }

    @Test
    fun `the home style row steps through the layouts in edit mode`() {
        home("layoutSelector").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { vm.setHomeLayout(videoHome.homeLayout.copy(selected = HomeLayoutKind.AUTO_GRID)) }
        }
        home("layoutSelector").adjusts(-1, boundary) { verify(exactly = 0) { vm.setHomeLayout(any()) } }
    }

    @Test
    fun `every layout field toggles on A or steps in edit mode`() {
        HomeLayoutKind.entries.forEach { kind ->
            val layout = HomeLayoutSettings(selected = kind, autoGrid = GamesLayoutConfig())
            homeLayoutFieldsFor(kind).forEach { field -> assertLayoutField(layout, field) }
        }
    }

    @Test
    fun `the sections row opens the list of sections`() {
        home("homeSections").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToSection(SettingsSection.HOME_SECTIONS) }
        }
    }

    private fun assertLayoutField(layout: HomeLayoutSettings, field: HomeLayoutSettingField) {
        val key = "layoutField_${field.name}"
        val display = DisplayState(homeLayout = layout)
        if (field.isToggle) {
            home(key, display).confirms(toggled) {
                verify(exactly = 1) { vm.setHomeLayout(toggleHomeLayoutField(layout, field)) }
            }
            assertEquals(key, InputResult.UNHANDLED, home(key, display).handler.onRight())
            return
        }
        home(key, display).confirms(silent) { verify(exactly = 0) { vm.setHomeLayout(any()) } }
        home(key, display).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { vm.setHomeLayout(adjustHomeLayoutField(layout, field, 1)) }
        }
        val first = (1..HomeLayoutSettingField.entries.size)
            .fold(layout) { current, _ -> adjustHomeLayoutField(current, field, -1) }
        home(key, DisplayState(homeLayout = first)).adjusts(-1, boundary) {
            verify(exactly = 0) { vm.setHomeLayout(any()) }
        }
    }

    @Test
    fun `Left and Right outside edit mode never reach a value row`() {
        val cases = listOf(
            theme("theme") to ValueRowKind.Adjust,
            theme("accentColor") to ValueRowKind.Adjust,
            theme("tintBleed") to ValueRowKind.Adjust,
            theme("iconPack", DisplayState(iconPacks = listOf(pack))) to ValueRowKind.Picker,
            home("blur") to ValueRowKind.Adjust,
            home("videoStyle") to ValueRowKind.Adjust,
            home("videoDelay") to ValueRowKind.Picker,
            home("layoutSelector") to ValueRowKind.Adjust
        )
        cases.forEach { (harness, kind) ->
            harness.claim(kind)
            assertEquals(InputResult.UNHANDLED, harness.handler.onRight())
            assertEquals(InputResult.HANDLED, harness.handler.onLeft())
            confirmVerified(harness.delegate)
            verify(exactly = 0) { harness.vm.setHomeLayout(any()) }
        }
    }

    @Test
    fun `Left on a row without a value goes to the rail from theme and back from home`() {
        val fonts = theme("fonts")
        val toggle = home("installedOnly")

        fonts.handler.onLeft()
        toggle.handler.onLeft()

        assertTrue(fonts.state.value.railFocused)
        assertEquals(SettingsSection.PRESENTATION_PAGES, toggle.state.value.currentSection)
    }

    @Test
    fun `a group jump past the end is left unhandled in theme and swallowed in home`() {
        val vm = mockk<SettingsViewModel>(relaxed = true)
        every { vm.uiState } returns MutableStateFlow(SettingsUiState())
        every { vm.jumpToNextSection(any()) } returns false
        every { vm.jumpToPrevSection(any()) } returns true
        val inTheme = SectionListInput(vm, themeSettings, pastLastGroup = InputResult.UNHANDLED)
        val inHome = SectionListInput(vm, homeScreenSettings, pastLastGroup = InputResult.HANDLED)

        assertEquals(InputResult.UNHANDLED, inTheme.onNextSection())
        assertEquals(InputResult.HANDLED, inTheme.onPrevSection())
        assertEquals(InputResult.HANDLED, inHome.onNextSection())
    }

    @Test
    fun `every row answers A, and every value row answers Right`() {
        listOf(theme("theme"), home("blur")).forEach { harness ->
            harness.list.layout.allItems.filterIsInstance<SettingsRow>().forEach { row ->
                assertTrue(row.key, row.confirm(harness.vm, harness.state.value).handled)
                val adjusts = row.adjust(harness.vm, harness.state.value, 1).handled
                when (row) {
                    is SettingsRow.Choice<*>, is SettingsRow.ListChoice<*>,
                    is SettingsRow.Slider, is SettingsRow.Hue -> assertTrue(row.key, adjusts)
                    is SettingsRow.Toggle, is SettingsRow.CheckList<*>, is SettingsRow.Link, is SettingsRow.Action,
                    is SettingsRow.StatusAction -> assertFalse(row.key, adjusts)
                    is SettingsRow.Custom -> Unit
                }
            }
        }
    }
}
