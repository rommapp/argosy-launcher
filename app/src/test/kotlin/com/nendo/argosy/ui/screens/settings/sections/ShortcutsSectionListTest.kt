package com.nendo.argosy.ui.screens.settings.sections

import android.view.KeyEvent
import com.nendo.argosy.data.preferences.OverlayCombos
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.PermissionsSettingsDelegate
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ShortcutsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val permissions = mockk<PermissionsSettingsDelegate>(relaxed = true)

    private val everything = ControlsState(hasSecondaryDisplay = true)

    private val choices = listOf("selectLCombo", "selectRCombo", "selectSwap")
    private val switches = listOf("quickPanelInEmulators", "homeButtonInGames", "systemHotkeys")
    private val shortcuts = mapOf(
        "openNavigationKey" to UiShortcut.OPEN_NAVIGATION,
        "openQuickPanelKey" to UiShortcut.OPEN_QUICK_PANEL
    )
    private val combos = mapOf(
        "systemHomeCombo" to SystemHotkeyAction.HOME,
        "systemBackCombo" to SystemHotkeyAction.BACK,
        "systemQuickPanelCombo" to SystemHotkeyAction.QUICK_PANEL,
        "systemResumeCombo" to SystemHotkeyAction.RESUME,
        "systemScreenshotCombo" to SystemHotkeyAction.SCREENSHOT
    )

    private fun keys(controls: ControlsState) = shortcutsSettings.visibleKeys(SettingsUiState(controls = controls))

    private fun row(
        key: String,
        controls: ControlsState = everything,
        parent: SettingsSection? = null
    ): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.SHORTCUTS,
            shortcutsSettings,
            key,
            SettingsUiState(controls = controls),
            parent
        )
        every { harness.vm.permissionsDelegate } returns permissions
        return harness
    }

    @Test
    fun `the page lists shortcuts in Argosy, then in games and other apps`() {
        assertEquals(
            listOf(
                "inArgosyHeader", "selectLCombo", "selectRCombo", "openNavigationKey", "openQuickPanelKey",
                "selectSwap",
                "otherAppsSpacer", "otherAppsHeader", "systemHotkeysAccess", "quickPanelInEmulators",
                "homeButtonInGames", "systemHotkeys", "systemHomeCombo", "systemBackCombo",
                "systemQuickPanelCombo", "systemResumeCombo", "systemScreenshotCombo"
            ),
            keys(everything)
        )
    }

    @Test
    fun `screen swap needs a second screen and the combos need their switch`() {
        assertEquals(
            listOf("selectSwap"),
            keys(everything) - keys(everything.copy(hasSecondaryDisplay = false)).toSet()
        )
        assertEquals(
            combos.keys.toList(),
            keys(everything) - keys(everything.copy(systemHotkeysEnabled = false)).toSet()
        )
    }

    @Test
    fun `switches flip on A with the haptic of the new value`() {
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
    fun `the accessibility row opens the system settings on A`() {
        row("systemHotkeysAccess").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { permissions.openAccessibilitySettings() }
        }
        assertEquals(InputResult.UNHANDLED, row("systemHotkeysAccess").handler.onRight())
    }

    @Test
    fun `choices step in edit mode, write the stored values and stop at either end`() {
        row("selectLCombo").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setSelectLCombo(scope, "quick_settings") }
        }
        row("selectLCombo").adjusts(-1, boundaryResult) { confirmVerified(controls) }
        row("selectRCombo").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setSelectRCombo(scope, "none") }
        }
        row("selectSwap", everything.copy(selectSwapMode = SelectSwapMode.entries.first()))
            .adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { controls.setSelectSwapMode(scope, SelectSwapMode.entries[1]) }
            }
        choices.forEach { key ->
            row(key).confirms(silentResult) { confirmVerified(controls) }
            val focused = row(key)
            focused.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            confirmVerified(focused.controls)
        }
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
            systemScreenshotCombo = custom,
            overlayCombos = OverlayCombos(quickPanel = custom, resume = custom)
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
        (choices + switches + "systemHotkeysAccess").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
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
        assertNull(focusedShortcut(row("selectLCombo").state.value))
        assertNull(focusedSystemCombo(row("selectLCombo").state.value))
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            (choices + switches + shortcuts.keys + combos.keys + "systemHotkeysAccess").toSet(),
            shortcutsSettings.focusableKeys(SettingsUiState(controls = everything)).toSet()
        )
    }

    @Test
    fun `a group jump lands on the first row of each group and stops past either end`() {
        val state = SettingsUiState(controls = everything)
        val rows = shortcutsSettings.focusableKeys(state)

        assertEquals(
            listOf("selectLCombo", "systemHotkeysAccess"),
            shortcutsSettings.layout.buildSections(state).map { rows[it.focusStartIndex] }
        )
        row("selectLCombo", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
