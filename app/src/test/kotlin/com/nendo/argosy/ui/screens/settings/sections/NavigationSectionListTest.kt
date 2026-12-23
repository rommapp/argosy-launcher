package com.nendo.argosy.ui.screens.settings.sections

import android.view.KeyEvent
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.PermissionsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersDelegate
import com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersUi
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeAdjustVibrationStrength
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class NavigationSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val virtual = mockk<VirtualControllersDelegate>(relaxed = true)
    private val permissions = mockk<PermissionsSettingsDelegate>(relaxed = true)

    private val everything = ControlsState(
        controllerProfileSaved = true,
        hasSecondaryDisplay = true,
        virtualControllers = VirtualControllersUi(
            available = true,
            enabled = false,
            gatekeeper = true,
            restoreOwed = true
        )
    )

    private val choices = listOf("layout", "buttonIcons", "menuWrap", "selectLCombo", "selectRCombo", "selectSwap")
    private val switches = listOf(
        "virtualControllers", "swapAB", "swapXY", "swapStartSelect", "ignoreControllerTouchpad", "haptic",
        "quickNavigation", "navBarAutoHide", "homeButtonInGames", "quickPanelInEmulators", "systemHotkeys"
    )
    private val openers = listOf(
        "virtualControllersCloseGame", "emulatorBindings", "restoreEmulatorControls", "forgetController",
        "checkButtons", "controls", "gameButtons", "drawerPages", "navBarPages", "systemHotkeysAccess"
    )
    private val combos = mapOf(
        "systemHomeCombo" to SystemHotkeyAction.HOME,
        "systemBackCombo" to SystemHotkeyAction.BACK,
        "systemScreenshotCombo" to SystemHotkeyAction.SCREENSHOT
    )
    private val shortcuts = mapOf(
        "openNavigationKey" to UiShortcut.OPEN_NAVIGATION,
        "openQuickPanelKey" to UiShortcut.OPEN_QUICK_PANEL
    )

    private fun keys(controls: ControlsState) = navigationSettings.visibleKeys(SettingsUiState(controls = controls))

    private fun row(
        key: String,
        controls: ControlsState = everything,
        parent: SettingsSection? = null
    ): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.NAVIGATION,
            navigationSettings,
            key,
            SettingsUiState(controls = controls),
            parent
        )
        every { harness.vm.virtualControllers } returns virtual
        every { harness.vm.permissionsDelegate } returns permissions
        return harness
    }

    @Test
    fun `without virtual controllers the list opens on the controller heading and no spacer`() {
        assertEquals(
            listOf(
                "controllerHeader", "layout", "buttonIcons", "swapAB", "swapXY", "swapStartSelect", "checkButtons",
                "ignoreControllerTouchpad",
                "feedbackSpacer", "feedbackHeader", "haptic", "vibration",
                "menusSpacer", "menusHeader", "controls", "gameButtons", "menuWrap", "drawerPages",
                "selectLCombo", "selectRCombo",
                "navBarSpacer", "navBarHeader", "quickNavigation", "navBarAutoHide", "navBarPages",
                "shortcutsSpacer", "shortcutsHeader", "openNavigationKey", "openQuickPanelKey",
                "systemSpacer", "systemHeader", "systemHotkeysAccess", "homeButtonInGames", "quickPanelInEmulators",
                "systemHotkeys", "systemHomeCombo", "systemBackCombo", "systemScreenshotCombo"
            ),
            keys(ControlsState())
        )
    }

    @Test
    fun `virtual controllers add their group on top and a spacer below it`() {
        assertEquals(
            listOf(
                "virtualControllersHeader", "virtualControllers", "virtualControllersCloseGame",
                "virtualControllersStatus", "emulatorBindings", "restoreEmulatorControls",
                "controllerSpacer", "controllerHeader"
            ),
            keys(everything).take(8)
        )
        val running = keys(everything.copy(virtualControllers = VirtualControllersUi(available = true, enabled = true)))
        assertFalse("virtualControllersCloseGame" in running)
        assertFalse("restoreEmulatorControls" in running)
    }

    @Test
    fun `dependent rows follow their switches and the second screen`() {
        val off = keys(
            everything.copy(
                hapticEnabled = false,
                quickNavigation = false,
                systemHotkeysEnabled = false,
                hasSecondaryDisplay = false,
                controllerProfileSaved = false
            )
        )
        val on = keys(everything)

        (listOf("vibration", "navBarAutoHide", "navBarPages", "selectSwap", "forgetController") + combos.keys)
            .forEach { key ->
                assertFalse(key, key in off)
                assertTrue(key, key in on)
            }
    }

    @Test
    fun `switches flip on A with the haptic of the new value`() {
        row("swapAB").confirms(InputResult.toggled(true)) { verify(exactly = 1) { controls.setSwapAB(scope, true) } }
        row("swapXY").confirms(InputResult.toggled(true)) { verify(exactly = 1) { controls.setSwapXY(scope, true) } }
        row("swapStartSelect").confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { controls.setSwapStartSelect(scope, true) }
        }
        row("ignoreControllerTouchpad").confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setIgnoreControllerTouchpad(scope, false) }
        }
        row("quickNavigation").confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setQuickNavigation(scope, false) }
        }
        row("homeButtonInGames").confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setHomeButtonInGames(scope, false) }
        }
        row("systemHotkeys").confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setSystemHotkeysEnabled(scope, false) }
        }
        val turnedOn = !SettingsUiState().display.quickPanelInEmulators
        row("quickPanelInEmulators").confirms(InputResult.toggled(turnedOn)) {
            verify(exactly = 1) { vm.setQuickPanelInEmulators(turnedOn) }
        }
        switches.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `turning haptics off is silent and turning them on clicks`() {
        row("haptic").confirms(InputResult.toggled(false, SoundType.SILENT)) {
            verify(exactly = 1) { controls.setHapticEnabled(scope, false) }
        }
        row("haptic", everything.copy(hapticEnabled = false)).confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { controls.setHapticEnabled(scope, true) }
        }
    }

    @Test
    fun `keeping the navigation bar writes the opposite of auto hide`() {
        row("navBarAutoHide").confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { controls.setNavBarAutoHide(scope, false) }
        }
        row("navBarAutoHide", everything.copy(navBarAutoHide = false)).confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { controls.setNavBarAutoHide(scope, true) }
        }
    }

    @Test
    fun `the virtual controllers switch opens a dialog going on and toggles going off`() {
        row("virtualControllers").confirms(openListResult) { verify(exactly = 1) { virtual.toggle() } }
        val on = everything.copy(virtualControllers = VirtualControllersUi(available = true, enabled = true))
        row("virtualControllers", on).confirms(InputResult.toggled(false)) {
            verify(exactly = 2) { virtual.toggle() }
        }
        row("virtualControllersStatus").confirms(silentResult) { confirmVerified(virtual) }
        assertEquals(InputResult.UNHANDLED, row("virtualControllersStatus").handler.onRight())
    }

    @Test
    fun `rows that open or run something do it on A and ignore Right`() {
        row("virtualControllersCloseGame").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { virtual.closeGameAndTurnOff() }
        }
        row("emulatorBindings").confirms(openListResult) { verify(exactly = 1) { virtual.openBindingsList() } }
        row("restoreEmulatorControls").confirms(InputResult.HANDLED) { verify(exactly = 1) { virtual.restoreNow() } }
        row("forgetController").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { controls.forgetActiveController(scope) }
        }
        row("checkButtons").confirms(openListResult) { verify(exactly = 1) { vm.openButtonCheck() } }
        row("controls").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToControls() } }
        row("gameButtons").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToGameButtons() } }
        row("drawerPages").confirms(openListResult) { verify(exactly = 1) { controls.showDrawerPagesModal() } }
        row("navBarPages").confirms(openListResult) { verify(exactly = 1) { controls.showNavRingModal() } }
        row("systemHotkeysAccess").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { permissions.openAccessibilitySettings() }
        }
        openers.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `choices step in edit mode and stop at either end`() {
        row("layout").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setControllerLayout(scope, "xbox") }
        }
        val icons = ControlsSettingsDelegate.ICON_OPTIONS
        row("buttonIcons", everything.copy(buttonIcons = icons.first())).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setButtonIcons(scope, icons[1]) }
        }
        row("selectLCombo").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setSelectLCombo(scope, "quick_settings") }
        }
        row("selectRCombo").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setSelectRCombo(scope, "none") }
        }
        row("menuWrap", everything.copy(menuWrapMode = MenuWrapMode.entries.first())).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setMenuWrapMode(scope, MenuWrapMode.entries[1]) }
        }
        row("selectSwap", everything.copy(selectSwapMode = SelectSwapMode.entries.first()))
            .adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { controls.setSelectSwapMode(scope, SelectSwapMode.entries[1]) }
            }
        row("layout").adjusts(-1, boundaryResult) { confirmVerified(controls) }
        choices.forEach { key ->
            row(key).confirms(silentResult) { confirmVerified(controls) }
            val focused = row(key)
            focused.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            confirmVerified(focused.controls)
        }
    }

    @Test
    fun `vibration strength moves by one stored step`() {
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeAdjustVibrationStrength(any(), any()) } returns Unit
            row("vibration").adjusts(-1, InputResult.HANDLED) {
                verify(exactly = 1) { routeAdjustVibrationStrength(vm, -ControlsPreferences.HAPTIC_STRENGTH_STEP) }
            }
        }
        row("vibration").confirms(silentResult) { confirmVerified(controls) }
        val slider = navigationSettings.item("vibration") as SettingsRow.Slider
        assertEquals(6, slider.value(SettingsUiState(controls = everything.copy(vibrationStrength = 0.5f))))
        assertEquals(1..11, slider.range)
    }

    @Test
    fun `shortcut rows record on A and clear on Y`() {
        shortcuts.forEach { (key, shortcut) ->
            row(key).confirms(openListResult) { verify(exactly = 1) { controls.startShortcutCapture(shortcut) } }
            val cleared = row(key)
            assertEquals(key, InputResult.HANDLED, cleared.handler.onSecondaryAction())
            verify(exactly = 1) { cleared.controls.clearShortcutKey(scope, shortcut) }
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onContextMenu())
        }
    }

    @Test
    fun `combo rows record on A and reset on Y only when custom`() {
        val custom = listOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
        val recorded = everything.copy(
            systemHomeCombo = custom,
            systemBackCombo = custom,
            systemScreenshotCombo = custom
        )
        combos.forEach { (key, action) ->
            row(key).confirms(openListResult) { verify(exactly = 1) { controls.startSystemComboCapture(action) } }
            val reset = row(key, recorded)
            assertEquals(key, InputResult.HANDLED, reset.handler.onSecondaryAction())
            verify(exactly = 1) { reset.controls.resetSystemCombo(scope, action) }
            val untouched = row(key)
            assertEquals(key, InputResult.UNHANDLED, untouched.handler.onSecondaryAction())
            confirmVerified(untouched.controls)
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
        assertEquals(InputResult.UNHANDLED, row("swapAB").handler.onSecondaryAction())
    }

    @Test
    fun `the footer reads the shortcut or combo of the focused row`() {
        shortcuts.forEach { (key, shortcut) ->
            val state = row(key).state.value
            assertEquals(shortcut, focusedShortcut(state))
            assertNull(focusedSystemCombo(state))
        }
        combos.forEach { (key, action) ->
            val state = row(key).state.value
            assertEquals(action, focusedSystemCombo(state))
            assertNull(focusedShortcut(state))
        }
        assertNull(focusedShortcut(row("swapAB").state.value))
        assertNull(focusedSystemCombo(row("swapAB").state.value))
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            navigationSettings.focusableKeys(SettingsUiState(controls = everything)).toSet(),
            (choices + switches + openers + shortcuts.keys + combos.keys + "virtualControllersStatus" + "vibration")
                .toSet()
        )
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("layout", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
