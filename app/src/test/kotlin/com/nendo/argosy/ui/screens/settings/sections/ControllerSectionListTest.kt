package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class ControllerSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val virtual = mockk<VirtualControllersDelegate>(relaxed = true)

    private val everything = ControlsState(
        controllerProfileSaved = true,
        virtualControllers = VirtualControllersUi(
            available = true,
            enabled = false,
            gatekeeper = true,
            restoreOwed = true
        )
    )

    private val choices = listOf("layout", "buttonIcons")
    private val switches = listOf(
        "swapAB", "swapXY", "swapStartSelect", "haptic", "ignoreControllerTouchpad", "virtualControllers"
    )
    private val openers = listOf(
        "checkButtons", "forgetController", "virtualControllersCloseGame", "emulatorBindings",
        "restoreEmulatorControls"
    )

    private fun keys(controls: ControlsState) = controllerSettings.visibleKeys(SettingsUiState(controls = controls))

    private fun row(
        key: String,
        controls: ControlsState = everything,
        parent: SettingsSection? = null
    ): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.CONTROLLER,
            controllerSettings,
            key,
            SettingsUiState(controls = controls),
            parent
        )
        every { harness.vm.virtualControllers } returns virtual
        return harness
    }

    @Test
    fun `without virtual controllers the page ends on the touchpad row and no spacer`() {
        assertEquals(
            listOf(
                "thisControllerHeader", "layout", "buttonIcons", "swapAB", "swapXY", "swapStartSelect",
                "checkButtons",
                "vibrationTouchpadSpacer", "vibrationTouchpadHeader", "haptic", "vibration",
                "ignoreControllerTouchpad"
            ),
            keys(ControlsState())
        )
    }

    @Test
    fun `virtual controllers add their group at the end`() {
        assertEquals(
            listOf(
                "virtualControllersSpacer", "virtualControllersHeader", "virtualControllers",
                "virtualControllersCloseGame", "virtualControllersStatus", "emulatorBindings",
                "restoreEmulatorControls"
            ),
            keys(everything).takeLast(7)
        )
        val running = keys(everything.copy(virtualControllers = VirtualControllersUi(available = true, enabled = true)))
        assertFalse("virtualControllersCloseGame" in running)
        assertFalse("restoreEmulatorControls" in running)
    }

    @Test
    fun `dependent rows follow the haptic switch and the saved profile`() {
        val off = keys(everything.copy(hapticEnabled = false, controllerProfileSaved = false))
        val on = keys(everything)

        listOf("vibration", "forgetController").forEach { key ->
            assertFalse(key, key in off)
            assertTrue(key, key in on)
        }
        assertEquals("forgetController", on[on.indexOf("checkButtons") + 1])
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
        row("checkButtons").confirms(openListResult) { verify(exactly = 1) { vm.openButtonCheck() } }
        row("forgetController").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { controls.forgetActiveController(scope) }
        }
        row("virtualControllersCloseGame").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { virtual.closeGameAndTurnOff() }
        }
        row("emulatorBindings").confirms(openListResult) { verify(exactly = 1) { virtual.openBindingsList() } }
        row("restoreEmulatorControls").confirms(InputResult.HANDLED) { verify(exactly = 1) { virtual.restoreNow() } }
        openers.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `choices step in edit mode and stop at either end`() {
        row("layout").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setControllerLayout(scope, "xbox") }
        }
        row("layout").adjusts(-1, boundaryResult) { confirmVerified(controls) }
        val icons = ControlsSettingsDelegate.ICON_OPTIONS
        row("buttonIcons", everything.copy(buttonIcons = icons.first())).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setButtonIcons(scope, icons[1]) }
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
    fun `vibration strength moves by one stored step`() {
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeAdjustVibrationStrength(any(), any()) } returns Unit
            row("vibration").adjusts(-1, InputResult.HANDLED) {
                verify(exactly = 1) { routeAdjustVibrationStrength(vm, -ControlsPreferences.HAPTIC_STRENGTH_STEP) }
            }
        }
        row("vibration").confirms(silentResult) { confirmVerified(controls) }
        val slider = controllerSettings.item("vibration") as SettingsRow.Slider
        assertEquals(6, slider.value(SettingsUiState(controls = everything.copy(vibrationStrength = 0.5f))))
        assertEquals(1..11, slider.range)
    }

    @Test
    fun `no row here answers Y`() {
        controllerSettings.focusableKeys(SettingsUiState(controls = everything)).forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            (choices + switches + openers + "virtualControllersStatus" + "vibration").toSet(),
            controllerSettings.focusableKeys(SettingsUiState(controls = everything)).toSet()
        )
    }

    @Test
    fun `a group jump lands on the first row of each group and stops past either end`() {
        val state = SettingsUiState(controls = everything)
        val rows = controllerSettings.focusableKeys(state)

        assertEquals(
            listOf("layout", "haptic", "virtualControllers"),
            controllerSettings.layout.buildSections(state).map { rows[it.focusStartIndex] }
        )
        row("layout", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
