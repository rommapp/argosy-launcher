package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope

    private val switches = listOf("quickNavigation", "navBarAutoHide")
    private val openers = listOf("gameButtons", "controls", "navBarPages", "drawerPages")

    private fun keys(controls: ControlsState) = navigationSettings.visibleKeys(SettingsUiState(controls = controls))

    private fun row(
        key: String,
        controls: ControlsState = ControlsState(),
        parent: SettingsSection? = null
    ) = SectionListHarness(
        SettingsSection.NAVIGATION,
        navigationSettings,
        key,
        SettingsUiState(controls = controls),
        parent
    )

    @Test
    fun `the page lists the gamepad links, then menus and the nav bar`() {
        assertEquals(
            listOf(
                "gamepadHeader", "gameButtons", "controls",
                "menusNavBarSpacer", "menusNavBarHeader", "quickNavigation", "navBarAutoHide", "navBarPages",
                "drawerPages", "menuWrap"
            ),
            keys(ControlsState())
        )
    }

    @Test
    fun `the nav bar rows follow quick navigation`() {
        assertEquals(
            listOf("navBarAutoHide", "navBarPages"),
            keys(ControlsState()) - keys(ControlsState(quickNavigation = false)).toSet()
        )
    }

    @Test
    fun `quick navigation flips on A with the haptic of the new value`() {
        row("quickNavigation").confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setQuickNavigation(scope, false) }
        }
        row("quickNavigation", ControlsState(quickNavigation = false)).confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { controls.setQuickNavigation(scope, true) }
        }
        switches.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `keeping the navigation bar writes the opposite of auto hide`() {
        row("navBarAutoHide", ControlsState(navBarAutoHide = true)).confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { controls.setNavBarAutoHide(scope, false) }
        }
        row("navBarAutoHide", ControlsState(navBarAutoHide = false)).confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setNavBarAutoHide(scope, true) }
        }
    }

    @Test
    fun `rows that open something do it on A and ignore Right`() {
        row("gameButtons").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToGameButtons() } }
        row("controls").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToControls() } }
        row("navBarPages").confirms(openListResult) { verify(exactly = 1) { controls.showNavRingModal() } }
        row("drawerPages").confirms(openListResult) { verify(exactly = 1) { controls.showDrawerPagesModal() } }
        openers.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `menu wrapping steps in edit mode and stops at either end`() {
        val first = ControlsState(menuWrapMode = MenuWrapMode.entries.first())
        row("menuWrap", first).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setMenuWrapMode(scope, MenuWrapMode.entries[1]) }
        }
        row("menuWrap", first).adjusts(-1, boundaryResult) { confirmVerified(controls) }
        row("menuWrap").confirms(silentResult) { confirmVerified(controls) }

        val outsideEditMode = row("menuWrap")
        outsideEditMode.claim(ValueRowKind.Adjust)
        assertEquals(InputResult.UNHANDLED, outsideEditMode.handler.onRight())
        confirmVerified(outsideEditMode.controls)
    }

    @Test
    fun `no row here answers Y`() {
        navigationSettings.focusableKeys(SettingsUiState()).forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            (openers + switches + "menuWrap").toSet(),
            navigationSettings.focusableKeys(SettingsUiState()).toSet()
        )
    }

    @Test
    fun `a group jump lands on the first row of each group and stops past either end`() {
        val state = SettingsUiState()
        val rows = navigationSettings.focusableKeys(state)

        assertEquals(
            listOf("gameButtons", "quickNavigation"),
            navigationSettings.layout.buildSections(state).map { rows[it.focusStartIndex] }
        )
        row("gameButtons", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
