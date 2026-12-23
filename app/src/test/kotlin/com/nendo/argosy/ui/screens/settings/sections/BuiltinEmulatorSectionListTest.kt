package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ARCHITECTURE_OPTIONS
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.EmulatorSettingsDelegate
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinArchitecture
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinLibretroEnabled
import com.nendo.argosy.ui.screens.settings.routeSetIngameMenuTwoColumn
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val BUILTIN_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsBuiltinRouterKt"

class BuiltinEmulatorSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val emulator = mockk<EmulatorSettingsDelegate>(relaxed = true)

    private val rows = listOf(
        "builtin_toggle", "builtin_architecture", "builtin_video", "builtin_controls", "builtin_saves",
        "builtin_cores", "builtin_core_options", "builtin_two_column_menu", "builtin_overlay", "builtin_overlay_editor"
    )

    private fun ui(
        builtin: Boolean = true,
        overlay: Boolean = true,
        architecture: String = ARCHITECTURE_OPTIONS.first()
    ) = SettingsUiState(
        emulators = EmulatorState(builtinLibretroEnabled = builtin, architectureDisplay = architecture),
        overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = overlay))
    )

    private fun row(key: String, ui: SettingsUiState = ui()): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.BUILTIN_EMULATOR,
            builtinEmulatorSettings,
            key,
            ui,
            parent = SettingsSection.THEME
        )
        every { harness.vm.emulatorDelegate } returns emulator
        return harness
    }

    @Test
    fun `rows and the overlay heading follow the built-in switch and the overlay switch`() {
        val heading = "builtin_overlay_header"
        val everything = rows.take(8) + heading + rows.drop(8)

        assertEquals(everything, builtinEmulatorSettings.visibleKeys(ui()))
        assertEquals(everything - "builtin_overlay_editor", builtinEmulatorSettings.visibleKeys(ui(overlay = false)))
        assertEquals(listOf("builtin_toggle"), builtinEmulatorSettings.visibleKeys(ui(builtin = false)))
    }

    @Test
    fun `every focusable row is covered here and found by search`() {
        assertEquals(rows, builtinEmulatorSettings.focusableKeys(ui()))
        val found = buildSettingsSearchIndex(ui()).map { it.target }
        rows.forEach { key ->
            assertTrue(key, SettingsSearchTarget.Row(SettingsSection.BUILTIN_EMULATOR, key) in found)
        }
    }

    @Test
    fun `the built-in and two column switches flip on A with the default sound`() {
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeSetBuiltinLibretroEnabled(any(), any()) } returns Unit
            every { routeSetIngameMenuTwoColumn(any(), any()) } returns Unit

            row("builtin_toggle").confirms(InputResult.HANDLED) {
                verify(exactly = 1) { routeSetBuiltinLibretroEnabled(vm, false) }
            }
            row("builtin_two_column_menu").confirms(InputResult.HANDLED) {
                verify(exactly = 1) { routeSetIngameMenuTwoColumn(vm, true) }
            }
        }
    }

    @Test
    fun `turning the built-in emulator off keeps focus on its switch`() {
        val harness = row("builtin_toggle")

        routeSetBuiltinLibretroEnabled(harness.vm, false)

        assertFalse(harness.state.value.emulators.builtinLibretroEnabled)
        assertEquals(0, harness.state.value.focusedIndex)
    }

    @Test
    fun `the overlay switch flips on A with the toggle sound and haptic`() {
        val harness = row("builtin_overlay")
        val edit = slot<(GameOverlayLayout) -> GameOverlayLayout>()
        every { harness.vm.editOverlay(capture(edit)) } returns Unit

        harness.confirms(InputResult.toggled(false)) {}

        assertEquals(GameOverlayLayout(enabled = false), edit.captured(GameOverlayLayout(enabled = true)))
    }

    @Test
    fun `architecture steps in edit mode, stops at the ends and does nothing on A alone`() {
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeSetBuiltinArchitecture(any(), any()) } returns Unit
            val options = ARCHITECTURE_OPTIONS

            row("builtin_architecture").confirms(silentResult) {
                verify(exactly = 0) { routeSetBuiltinArchitecture(vm, any()) }
            }
            row("builtin_architecture").adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSetBuiltinArchitecture(vm, options[1]) }
            }
            row("builtin_architecture").adjusts(-1, boundaryResult) {
                verify(exactly = 0) { routeSetBuiltinArchitecture(vm, any()) }
            }
            row("builtin_architecture", ui(architecture = options.last())).adjusts(1, boundaryResult) {
                verify(exactly = 0) { routeSetBuiltinArchitecture(vm, any()) }
            }
            val focused = row("builtin_architecture")
            focused.claim(ValueRowKind.Adjust)
            assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
            verify(exactly = 0) { routeSetBuiltinArchitecture(focused.vm, any()) }
        }
    }

    @Test
    fun `page rows open their page on A`() {
        val opens = mapOf<String, EmulatorSettingsDelegate.() -> Unit>(
            "builtin_video" to { navigateToBuiltinVideo(settingsTestScope) },
            "builtin_controls" to { navigateToBuiltinControls(settingsTestScope) },
            "builtin_saves" to { navigateToBuiltinSaves(settingsTestScope) },
            "builtin_cores" to { navigateToCoreManagement(settingsTestScope) },
            "builtin_core_options" to { navigateToCoreOptions(settingsTestScope) }
        )
        opens.forEach { (key, open) ->
            row(key).confirms(InputResult.HANDLED) { verify(exactly = 1) { emulator.open() } }
        }
        row("builtin_overlay_editor").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToGameOverlay() }
        }
    }

    @Test
    fun `rows without a value ignore Right, X and Y`() {
        (rows - "builtin_architecture").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `the page is one group, so shoulders have nowhere to jump`() {
        assertEquals(1, builtinEmulatorSettings.layout.buildSections(ui()).size)
        row("builtin_toggle").swallowsGroupJumpsPastTheEnds()
    }
}
