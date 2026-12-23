package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.preferences.BackdropMotion
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.screens.settings.ArgosyKeyboardSettingsState
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.PermissionsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherSectionListRowsTest {

    private fun ui(display: DisplayState = DisplayState()) = SettingsUiState(display = display)

    private fun backdrop(config: BackdropConfig) =
        themeBackdropSettings.visibleKeys(ui(DisplayState(surfaceBackdrop = config)))

    private fun library(display: DisplayState) = librarySettings.visibleKeys(ui(display))

    @Test
    fun `audio is two rows without a heading`() {
        assertEquals(listOf("sounds", "music"), audioSettings.visibleKeys(ui()))
        assertEquals(listOf(null), audioSettings.layout.buildSections(ui()).map { it.name })
    }

    @Test
    fun `backdrop off shows the switch alone`() {
        assertEquals(listOf("patternHeader", "backdropEnabled"), backdrop(BackdropConfig(enabled = false)))
    }

    @Test
    fun `backdrop rows follow the motion`() {
        val pattern = listOf(
            "patternHeader", "backdropEnabled", "backdropPreset", "backdropDensity", "backdropScatter",
            "backdropScaleJitter", "backdropStrength", "backdropReshuffle"
        )
        val layers = listOf(
            "layersSpacer", "layersHeader", "backdropEdgeLines", "backdropCornerIcons", "backdropMotion"
        )
        fun lattice(motion: BackdropMotion) =
            backdrop(BackdropConfig(enabled = true, preset = BackdropPreset.HEX, motion = motion))

        assertEquals(pattern + layers, lattice(BackdropMotion.OFF))
        assertEquals(pattern + layers + "backdropMotionSpeed", lattice(BackdropMotion.SWAY))
        assertEquals(
            pattern + layers + listOf("backdropMotionSpeed", "backdropDriftAngle"),
            lattice(BackdropMotion.DRIFT)
        )
    }

    @Test
    fun `cover glow keeps only the preset and its strength`() {
        assertEquals(
            listOf("patternHeader", "backdropEnabled", "backdropPreset", "backdropStrength"),
            backdrop(BackdropConfig(enabled = true, preset = BackdropPreset.COVER_GLOW, motion = BackdropMotion.DRIFT))
        )
    }

    @Test
    fun `controller grip rows follow the mode without a heading`() {
        fun grip(mode: GripReserveMode) =
            controllerGripSettings.visibleKeys(ui(DisplayState(gripReserveMode = mode)))

        assertEquals(listOf("gripMode"), grip(GripReserveMode.OFF))
        assertEquals(listOf("gripMode", "gripReservePercent"), grip(GripReserveMode.ON))
        assertEquals(listOf("gripMode", "gripControllers", "gripReservePercent"), grip(GripReserveMode.AUTO))
    }

    @Test
    fun `library rows follow the layout and the 3D box art offer`() {
        val defaults = listOf(
            "libraryDefaultsHeader", "libraryDefaultSort", "sortInstalledFirst", "sortFavoritesFirst",
            "libraryDefaultPlatform", "libraryDefaultSource", "libraryDefaultRegion", "libraryDefaultPlayers"
        )
        val grid = listOf("libraryLayoutHeader", "libraryLayout", "libraryGridDensity")

        assertEquals(grid + defaults, library(DisplayState()))
        assertEquals(grid + "libraryBoxArt" + defaults, library(DisplayState(box3dCapableGames = 1)))
        assertEquals(grid + "libraryBoxArt" + defaults, library(DisplayState(libraryBoxArt3d = true)))
        assertEquals(
            listOf("libraryLayoutHeader", "libraryLayout") + defaults,
            library(DisplayState(libraryLayout = LibraryLayout.LIST, box3dCapableGames = 1))
        )
    }

    @Test
    fun `interface rows on a phone that is not the home app`() {
        assertEquals(
            listOf(
                "generalHeader", "language", "reducedMotion", "uiScale", "hideSystemNavigationBar",
                "hideSystemStatusBar", "controllerGrip", "screenOrientation", "filePicker",
                "screensHeader", "homeScreen", "libraryView", "boxArt", "lockScreenArt", "homeApp", "keyboardSize",
                "statusBarHeader", "statusClock", "statusBattery", "statusNetwork", "compactStatusBar",
                "recapsHeader", "preLaunchRecaps", "monthlyRecap",
                "notificationsHeader", "notifications", "noticeCorner", "notifyDownloadsFinished", "notifyBattery",
                "notifyCharging", "notifyControllers",
                "overlayHeader", "overlayEnabled"
            ),
            interfaceSettings.visibleKeys(ui())
        )
    }

    @Test
    fun `interface rows with every optional row on screen`() {
        val state = SettingsUiState(
            display = DisplayState(
                dualScreenEnabled = true,
                hasSecondaryDisplay = true,
                isDefaultHome = true,
                notificationsEnabled = false
            ),
            permissions = PermissionsState(
                snapshot = PermissionSnapshot(
                    availability = mapOf(ArgosyPermission.LIVE_WALLPAPER to PermissionAvailability.GRANTED),
                    relevant = setOf(ArgosyPermission.LIVE_WALLPAPER)
                )
            ),
            argosyKeyboard = ArgosyKeyboardSettingsState(status = ArgosyKeyboardStatus.OFF),
            overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = true))
        )
        val keys = interfaceSettings.visibleKeys(state)

        assertEquals(
            listOf(
                "screensHeader", "homeScreen", "libraryView", "boxArt", "presentation", "lockScreenArt",
                "lockScreenStyle", "homeAppLocked", "argosyKeyboard", "keyboardSize"
            ),
            keys.dropWhile { it != "screensHeader" }.takeWhile { it != "statusBarHeader" }
        )
        assertEquals(
            listOf(
                "notificationsHeader", "notifications", "noticeCorner", "notifyBattery",
                "overlayHeader", "overlayEnabled", "overlayEditor"
            ),
            keys.dropWhile { it != "notificationsHeader" }
        )
    }

    @Test
    fun `every focusable item is a row and no key repeats`() {
        listOf(
            audioSettings, themeBackdropSettings, controllerGripSettings, librarySettings, interfaceSettings
        ).forEach { section ->
            val items = section.layout.allItems
            assertTrue(items.filter(section.layout.isFocusable).all { it is SettingsRow })
            assertEquals(items.map { it.key }.distinct(), items.map { it.key })
        }
    }
}
