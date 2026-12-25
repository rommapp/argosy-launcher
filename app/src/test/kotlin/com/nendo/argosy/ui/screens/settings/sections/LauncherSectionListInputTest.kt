package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.platform.PlatformSystemId
import com.nendo.argosy.data.preferences.BackdropEdgeStyle
import com.nendo.argosy.data.preferences.BackdropMotion
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BackdropVertexIcon
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.domain.model.PlayerCountBucket
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.PlatformEmulatorConfig
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class LauncherSectionListInputTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope

    private val drift = BackdropConfig(
        enabled = true,
        preset = BackdropPreset.HEX,
        motion = BackdropMotion.DRIFT,
        vertexIcons = BackdropVertexIcon.NONE
    )

    private fun backdrop(key: String, config: BackdropConfig = drift) = SectionListHarness(
        SettingsSection.THEME_BACKDROP,
        themeBackdropSettings,
        key,
        SettingsUiState(display = DisplayState(surfaceBackdrop = config)),
        parent = SettingsSection.THEME
    )

    private fun grip(key: String, mode: GripReserveMode = GripReserveMode.AUTO) = SectionListHarness(
        SettingsSection.CONTROLLER_GRIP,
        controllerGripSettings,
        key,
        SettingsUiState(display = DisplayState(gripReserveMode = mode, gripReservePercent = 20)),
        parent = SettingsSection.DISPLAYS
    )

    private fun library(
        key: String,
        display: DisplayState = DisplayState(box3dCapableGames = 1),
        platforms: List<PlatformEmulatorConfig> = emptyList()
    ) = SectionListHarness(
        SettingsSection.LIBRARY_VIEW,
        librarySettings,
        key,
        SettingsUiState(display = display, emulators = EmulatorState(platforms = platforms)),
        parent = SettingsSection.PRESENTATION_PAGES
    )

    @Test
    fun `the backdrop switch flips and reshuffle runs on A`() {
        backdrop("backdropEnabled").confirms(toggleResult) {
            verify(exactly = 1) { delegate.setBackdropEnabled(scope, false) }
        }
        backdrop("backdropReshuffle").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.reshuffleBackdropSeed(scope) }
        }
        assertEquals(InputResult.UNHANDLED, backdrop("backdropEnabled").handler.onRight())
        assertEquals(InputResult.UNHANDLED, backdrop("backdropReshuffle").handler.onRight())
    }

    @Test
    fun `backdrop lists open on A, cycle in edit mode and write the picked option`() {
        listOf("backdropPreset", "backdropEdgeLines").forEach { key ->
            backdrop(key).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
        }
        backdrop("backdropPreset").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleBackdropPreset(scope, -1) }
        }
        backdrop("backdropEdgeLines").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleBackdropEdgeStyle(scope, 1) }
        }
        val picked = backdrop("backdropPreset")
        themeBackdropSettings.listChoice("backdropPreset").selectAt(picked.vm, picked.state.value, 0)
        themeBackdropSettings.listChoice("backdropEdgeLines").selectAt(picked.vm, picked.state.value, 2)
        verify(exactly = 1) { picked.delegate.setBackdropPreset(scope, BackdropPreset.DOTS) }
        verify(exactly = 1) { picked.delegate.setBackdropEdgeStyle(scope, BackdropEdgeStyle.DASHED) }
    }

    @Test
    fun `backdrop sliders move one step in edit mode and A alone changes nothing`() {
        backdrop("backdropDensity").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackdropCellSize(scope, 8) }
        }
        backdrop("backdropScatter").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackdropScatter(scope, -10) }
        }
        backdrop("backdropScaleJitter").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackdropScaleJitter(scope, 10) }
        }
        backdrop("backdropStrength").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackdropStrength(scope, 10) }
        }
        backdrop("backdropMotionSpeed").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustBackdropMotionSpeed(scope, -25) }
        }
        listOf(
            "backdropDensity", "backdropScatter", "backdropScaleJitter", "backdropStrength", "backdropMotionSpeed",
            "backdropCornerIcons", "backdropMotion"
        ).forEach { key -> backdrop(key).confirms(silentResult) { confirmVerified(delegate) } }
    }

    @Test
    fun `backdrop sliders stop at both ends with the boundary sound`() {
        val lowest = drift.copy(cellSize = 16, scatter = 0, scaleJitter = 0, strength = 10, motionSpeed = 25)
        val highest = drift.copy(cellSize = 120, scatter = 200, scaleJitter = 200, strength = 100, motionSpeed = 200)
        listOf(
            "backdropDensity", "backdropScatter", "backdropScaleJitter", "backdropStrength", "backdropMotionSpeed"
        ).forEach { key ->
            backdrop(key, lowest).adjusts(-1, boundaryResult) { confirmVerified(delegate) }
            backdrop(key, highest).adjusts(1, boundaryResult) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `backdrop choices step in edit mode and stop at the ends`() {
        backdrop("backdropCornerIcons").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setBackdropVertexIcons(scope, BackdropVertexIcon.DOTS) }
        }
        backdrop("backdropCornerIcons").adjusts(-1, boundaryResult) { confirmVerified(delegate) }
        backdrop("backdropMotion").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setBackdropMotion(scope, BackdropMotion.OFF) }
        }
        backdrop("backdropMotion", drift.copy(motion = BackdropMotion.SWAY)).adjusts(1, boundaryResult) {
            confirmVerified(delegate)
        }
    }

    @Test
    fun `the drift direction opens its ring on A and turns with Left and Right directly`() {
        backdrop("backdropDriftAngle").confirms(openListResult) {
            verify(exactly = 1) { vm.requestEnumPicker("backdropDriftAngle") }
        }
        val right = backdrop("backdropDriftAngle")
        val left = backdrop("backdropDriftAngle")

        assertEquals(InputResult.HANDLED, right.handler.onRight())
        assertEquals(InputResult.HANDLED, left.handler.onLeft())

        verify(exactly = 1) { right.delegate.adjustBackdropDriftAngle(scope, 15f) }
        verify(exactly = 1) { left.delegate.adjustBackdropDriftAngle(scope, -15f) }
        assertEquals(SettingsSection.THEME_BACKDROP, left.state.value.currentSection)
    }

    @Test
    fun `controller grip rows`() {
        grip("gripMode").confirms(silentResult) { confirmVerified(delegate) }
        grip("gripMode").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setGripReserveMode(scope, GripReserveMode.ON) }
        }
        grip("gripMode").adjusts(1, boundaryResult) { confirmVerified(delegate) }
        grip("gripControllers").confirms(openListResult) {
            verify(exactly = 1) { delegate.showGripControllerModal() }
        }
        assertEquals(InputResult.UNHANDLED, grip("gripControllers").handler.onRight())
        grip("gripReservePercent").confirms(InputResult.HANDLED) { confirmVerified(delegate) }
        grip("gripReservePercent").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustGripReservePercent(scope, 2) }
        }
    }

    @Test
    fun `library choices step in edit mode and stop at the ends`() {
        library("libraryLayout").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryLayout(scope, LibraryLayout.LIST) }
        }
        library("libraryGridDensity").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setGridDensity(scope, GridDensity.COMPACT) }
        }
        library("libraryBoxArt").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryBoxArt3d(scope, true) }
        }
        library("libraryDefaultSource").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryDefaultSource(scope, "PLAYABLE") }
        }
        val compact = DisplayState(gridDensity = GridDensity.COMPACT)
        library("libraryGridDensity", compact).adjusts(1, boundaryResult) { confirmVerified(delegate) }
        listOf("libraryLayout", "libraryBoxArt", "libraryDefaultSource").forEach { key ->
            library(key).adjusts(-1, boundaryResult) { confirmVerified(delegate) }
        }
        listOf("libraryLayout", "libraryGridDensity", "libraryBoxArt", "libraryDefaultSource").forEach { key ->
            library(key).confirms(silentResult) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `an unknown stored source steps from all`() {
        library("libraryDefaultSource", DisplayState(libraryDefaultSource = "GONE")).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryDefaultSource(scope, "PLAYABLE") }
        }
    }

    @Test
    fun `library switches flip on A and ignore Right`() {
        library("sortInstalledFirst").confirms(toggleResult) {
            verify(exactly = 1) { delegate.setSortInstalledFirst(scope, true) }
        }
        library("sortFavoritesFirst").confirms(toggleResult) {
            verify(exactly = 1) { delegate.setSortFavoritesFirst(scope, true) }
        }
        listOf("sortInstalledFirst", "sortFavoritesFirst", "libraryDefaultRegion").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, library(key).handler.onRight())
        }
    }

    @Test
    fun `library lists open on A, even with a single platform option`() {
        listOf(
            "libraryDefaultSort", "libraryDefaultPlatform", "libraryDefaultRegion", "libraryDefaultPlayers"
        ).forEach { key ->
            library(key).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
        }
    }

    @Test
    fun `library lists cycle in edit mode and write the picked option`() {
        val platforms = listOf(
            platform(1, "Saturn", enabled = true),
            platform(2, "Arcade", enabled = true),
            platform(3, "Dreamcast", enabled = false)
        )
        library("libraryDefaultSort").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleLibraryDefaultSort(scope, 1) }
        }
        library("libraryDefaultPlayers").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleLibraryDefaultPlayers(scope, -1) }
        }
        library("libraryDefaultPlatform", platforms = platforms).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryDefaultPlatform(scope, 2L) }
        }
        library("libraryDefaultPlatform", platforms = platforms).adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryDefaultPlatform(scope, 1L) }
        }

        val picked = library("libraryDefaultSort", platforms = platforms)
        librarySettings.listChoice("libraryDefaultSort").selectAt(picked.vm, picked.state.value, 3)
        librarySettings.listChoice("libraryDefaultPlatform").selectAt(picked.vm, picked.state.value, 2)
        librarySettings.listChoice("libraryDefaultPlayers").selectAt(picked.vm, picked.state.value, 2)
        verify(exactly = 1) { picked.delegate.setLibraryDefaultSort(scope, SortOption.entries[3]) }
        verify(exactly = 1) { picked.delegate.setLibraryDefaultPlatform(scope, 1L) }
        verify(exactly = 1) { picked.delegate.setLibraryDefaultPlayers(scope, PlayerCountBucket.TWO) }
    }

    @Test
    fun `a platform on the server and on the device is listed once, whichever one is stored`() {
        val serverId = 25L
        val localId = -1020L
        fun state(stored: Long?) = SettingsUiState(
            display = DisplayState(libraryDefaultPlatformId = stored),
            emulators = EmulatorState(
                platforms = listOf(platform(localId, "Arcade", true), platform(serverId, "Arcade", true)),
                systemIds = listOf(PlatformSystemId(localId, serverId), PlatformSystemId(serverId, serverId))
            )
        )
        fun <T> SettingsRow.ListChoice<T>.shown(state: SettingsUiState) = options(state).indexOf(current(state))
        val row = librarySettings.listChoice("libraryDefaultPlatform")

        assertEquals(2, row.options(state(null)).size)
        assertEquals(0, row.shown(state(null)))
        assertEquals(1, row.shown(state(serverId)))
        assertEquals(1, row.shown(state(localId)))
    }

    @Test
    fun `default sort lists each order once and its direction has a row of its own`() {
        val sort = librarySettings.listChoice("libraryDefaultSort")
        val direction = librarySettings.item("libraryDefaultSortDirection") as SettingsRow.Choice<*>
        fun shown(display: DisplayState) =
            SettingsUiState(display = display).let { sort.current(it) to direction.current(it) }

        assertEquals(SortOption.entries, sort.options(SettingsUiState()))
        assertEquals(SortOption.TITLE to false, shown(DisplayState(libraryDefaultSort = "TITLE")))
        assertEquals(
            SortOption.TITLE to true,
            shown(DisplayState(libraryDefaultSort = "TITLE", libraryDefaultSortDescending = true))
        )
        assertEquals(SortOption.RATING to true, shown(DisplayState(libraryDefaultSort = "RATING")))
        assertEquals(SortOption.TITLE to false, shown(DisplayState(libraryDefaultSort = "GONE")))
        library("libraryDefaultSortDirection").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLibraryDefaultSortDescending(scope, true) }
        }
        library("libraryDefaultSortDirection").adjusts(-1, boundaryResult) {
            verify(exactly = 0) { delegate.setLibraryDefaultSortDescending(any(), any()) }
        }
    }

    @Test
    fun `Left and Right outside edit mode never reach a value row`() {
        listOf(
            backdrop("backdropPreset") to ValueRowKind.Picker,
            backdrop("backdropEdgeLines") to ValueRowKind.Picker,
            backdrop("backdropDensity") to ValueRowKind.Adjust,
            backdrop("backdropScatter") to ValueRowKind.Adjust,
            backdrop("backdropScaleJitter") to ValueRowKind.Adjust,
            backdrop("backdropStrength") to ValueRowKind.Adjust,
            backdrop("backdropCornerIcons") to ValueRowKind.Adjust,
            backdrop("backdropMotion") to ValueRowKind.Adjust,
            backdrop("backdropMotionSpeed") to ValueRowKind.Adjust,
            grip("gripMode") to ValueRowKind.Adjust,
            grip("gripReservePercent") to ValueRowKind.Adjust,
            library("libraryLayout") to ValueRowKind.Adjust,
            library("libraryGridDensity") to ValueRowKind.Adjust,
            library("libraryBoxArt") to ValueRowKind.Adjust,
            library("libraryDefaultSource") to ValueRowKind.Adjust,
            library("libraryDefaultSort") to ValueRowKind.Picker,
            library("libraryDefaultPlatform") to ValueRowKind.Picker,
            library("libraryDefaultPlayers") to ValueRowKind.Picker
        ).forEach { (harness, kind) ->
            harness.claim(kind)
            assertEquals(InputResult.UNHANDLED, harness.handler.onRight())
            assertEquals(InputResult.HANDLED, harness.handler.onLeft())
            confirmVerified(harness.delegate)
            assertFalse(harness.edit.editing)
        }
    }

    private fun platform(id: Long, name: String, enabled: Boolean) = PlatformEmulatorConfig(
        platform = PlatformEntity(
            id = id,
            slug = name.lowercase(),
            name = name,
            shortName = name,
            romExtensions = "",
            syncEnabled = enabled
        ),
        selectedEmulator = null,
        isUserConfigured = false,
        availableEmulators = emptyList()
    )
}
