package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.local.entity.FastForwardMode
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.local.entity.SelectAsBackMode
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.BuiltinControlsState
import com.nendo.argosy.ui.screens.settings.BuiltinVideoState
import com.nendo.argosy.ui.screens.settings.ControllerPortChoiceUi
import com.nendo.argosy.ui.screens.settings.PlatformContext
import com.nendo.argosy.ui.screens.settings.PlatformLibretroState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.inPlatformContext
import com.nendo.argosy.ui.screens.settings.routeAdjustBuiltinGyroAimSensitivity
import com.nendo.argosy.ui.screens.settings.routeAdjustSpeedrunPanelWidth
import com.nendo.argosy.ui.screens.settings.routeResetAllPlatformControlSettings
import com.nendo.argosy.ui.screens.settings.routeSelectControllerType
import com.nendo.argosy.ui.screens.settings.routeShowControllerOrderModal
import com.nendo.argosy.ui.screens.settings.routeUpdatePlatformControlSetting
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val BUILTIN_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsBuiltinRouterKt"
private const val PLATFORM_ID = 7L

class BuiltinControlsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val selectResult = InputResult.handled(SoundType.SELECT)
    private val port = ControllerPortChoiceUi(
        port = 0,
        deviceIds = listOf(1, 5),
        deviceNames = listOf("Pad", "Analog"),
        selectedIndex = 0,
        autoIndex = 0
    )

    private val controllerKeys = listOf("controllerOrder", "inputMapping")
    private val motionKeys = listOf("motion", "gyroAimSensitivity", "gyroAimInvertX", "gyroAimInvertY")
    private val stickHeading = listOf("sticksSpacer", "sticksHeader")
    private val hotkeyKeys = listOf(
        "hotkeysSpacer", "hotkeysHeader",
        "hotkeys", "limitHotkeys", "confirmReturnHome", "toggleFastForward", "preserveFastForwardPitch"
    )
    private val speedrunKeys = listOf(
        "speedrunSpacer", "speedrunHeader", "speedrunStartOnReset", "speedrunPanelSide", "speedrunPanelWidth"
    )
    private val touchKeys = listOf(
        "touchControlsSpacer", "touchControlsHeader", "touchEnabled", "touchOpacityLandscape", "touchOpacityPortrait", "touchSizeScale",
        "touchHaptic", "touchFadeOnIdle", "touchSwapHanded", "touchLockOrientation", "touchMirror180",
        "touchColouredFaceButtons", "touchGenesis6Button", "touchCustomizeLayouts"
    )

    private fun global(controls: BuiltinControlsState = BuiltinControlsState()) = SettingsUiState(
        builtinVideo = BuiltinVideoState(availablePlatforms = listOf(PlatformContext(PLATFORM_ID, "SNES", "snes"))),
        builtinControls = controls
    )

    private fun platform(
        slug: String,
        stored: PlatformLibretroSettingsEntity? = null,
        controls: BuiltinControlsState = BuiltinControlsState()
    ) = SettingsUiState(
        builtinVideo = BuiltinVideoState(
            availablePlatforms = listOf(PlatformContext(PLATFORM_ID, slug, slug)),
            platformContextIndex = 1
        ),
        builtinControls = controls.inPlatformContext(slug, stored?.hasAnyControlOverrides() == true),
        platformLibretro = PlatformLibretroState(listOfNotNull(stored).associateBy { it.platformId })
    )

    private fun row(key: String, ui: SettingsUiState = global()) = SectionListHarness(
        SettingsSection.BUILTIN_CONTROLS,
        builtinControlsSettings,
        key,
        ui,
        parent = SettingsSection.BUILTIN_EMULATOR
    )

    @Test
    fun `the global page has no stick group, controller types or reset`() {
        assertEquals(
            listOf("controllersHeader") + controllerKeys + "rumble" + motionKeys + "selectAsBack" +
                hotkeyKeys + speedrunKeys + touchKeys,
            builtinControlsSettings.visibleKeys(global())
        )
    }

    @Test
    fun `platform pages show what the platform supports`() {
        assertEquals(
            listOf("controllersHeader") + controllerKeys + "selectAsBack" + stickHeading + "analogAsDpad" +
                hotkeyKeys + speedrunKeys + touchKeys,
            builtinControlsSettings.visibleKeys(platform("snes"))
        )
        val ports = BuiltinControlsState(controllerPorts = listOf(port, port.copy(port = 3)))
        val override = PlatformLibretroSettingsEntity(platformId = PLATFORM_ID, rumbleEnabled = false)
        assertEquals(
            listOf("controllersHeader") + controllerKeys + "controllerType0" + "controllerType3" + "rumble" +
                "selectAsBack" + stickHeading + "analogAsDpad" + "dpadAsAnalog" + hotkeyKeys + "resetAllToGlobal" +
                speedrunKeys + touchKeys,
            builtinControlsSettings.visibleKeys(platform("n64", override, ports))
        )
    }

    @Test
    fun `turning touch controls off leaves the rows that still apply`() {
        val off = global(BuiltinControlsState(touchEnabled = false))

        assertEquals(
            listOf("touchControlsHeader", "touchEnabled", "touchLockOrientation", "touchGenesis6Button"),
            builtinControlsSettings.visibleKeys(off).dropWhile { it != "touchControlsHeader" }
        )
    }

    @Test
    fun `search finds the global rows whichever platform the page was left on`() {
        val expected = builtinControlsSettings.focusableKeys(global())

        listOf(global(), platform("n64", controls = BuiltinControlsState(controllerPorts = listOf(port)))).forEach { ui ->
            val found = buildSettingsSearchIndex(ui).mapNotNull { it.target as? SettingsSearchTarget.Row }
                .filter { it.section == SettingsSection.BUILTIN_CONTROLS }
                .map { it.key }
            assertEquals(expected, found)
        }
    }

    private class Switch(val key: String, val isOn: (BuiltinControlsState) -> Boolean)

    private val switches = listOf(
        Switch("rumble") { it.rumbleEnabled },
        Switch("motion") { it.motionEnabled },
        Switch("gyroAimInvertX") { it.gyroAimInvertX },
        Switch("gyroAimInvertY") { it.gyroAimInvertY },
        Switch("limitHotkeys") { it.limitHotkeysToPlayer1 },
        Switch("confirmReturnHome") { it.confirmReturnHome },
        Switch("toggleFastForward") { it.fastForwardMode == FastForwardMode.TOGGLE },
        Switch("preserveFastForwardPitch") { it.fastForwardPreservePitch },
        Switch("speedrunStartOnReset") { it.speedrunStartOnReset },
        Switch("speedrunPanelSide") { it.speedrunPanelSide == "Left" },
        Switch("touchEnabled") { it.touchEnabled },
        Switch("touchHaptic") { it.touchHaptic },
        Switch("touchFadeOnIdle") { it.touchFadeOnIdle },
        Switch("touchSwapHanded") { it.touchSwapHanded },
        Switch("touchLockOrientation") { it.touchLockOrientation },
        Switch("touchMirror180") { it.touchMirror180 },
        Switch("touchColouredFaceButtons") { it.touchColouredFaceButtons },
        Switch("touchGenesis6Button") { it.touchGenesis6Button }
    )

    @Test
    fun `every switch flips on A, flips back and ignores Right`() {
        switches.forEach { switch ->
            val harness = row(switch.key)
            val before = switch.isOn(harness.state.value.builtinControls)

            assertEquals(switch.key, toggleResult, harness.handler.onConfirm())
            assertEquals(switch.key, !before, switch.isOn(harness.state.value.builtinControls))
            if (switch.key != "touchEnabled") {
                assertEquals(switch.key, toggleResult, harness.handler.onConfirm())
                assertEquals(switch.key, before, switch.isOn(harness.state.value.builtinControls))
            }
            assertEquals(switch.key, InputResult.UNHANDLED, row(switch.key).handler.onRight())
        }
    }

    @Test
    fun `touch opacity and size keep their value on A and step by five percent within their limits`() {
        class Percent(
            val key: String,
            val limits: IntRange,
            val read: (BuiltinControlsState) -> Float,
            val at: (Float) -> BuiltinControlsState
        )
        listOf(
            Percent("touchOpacityLandscape", 20..100, { it.touchOpacityLandscape }) {
                BuiltinControlsState(touchOpacityLandscape = it)
            },
            Percent("touchOpacityPortrait", 50..100, { it.touchOpacityPortrait }) {
                BuiltinControlsState(touchOpacityPortrait = it)
            },
            Percent("touchSizeScale", 70..140, { it.touchSizeScale }) { BuiltinControlsState(touchSizeScale = it) }
        ).forEach { setting ->
            fun at(percent: Int) = row(setting.key, global(setting.at(percent / 100f)))
            fun SectionListHarness.assertPercent(percent: Int) =
                assertEquals(setting.key, percent / 100f, setting.read(state.value.builtinControls), 0.0001f)

            at(85).confirms(silentResult) { assertPercent(85) }
            at(85).adjusts(1, InputResult.HANDLED) { assertPercent(90) }
            at(85).adjusts(-1, InputResult.HANDLED) { assertPercent(80) }
            at(setting.limits.last).adjusts(1, boundaryResult) { assertPercent(setting.limits.last) }
            at(setting.limits.first).adjusts(-1, boundaryResult) { assertPercent(setting.limits.first) }
        }
    }

    @Test
    fun `popup rows open their popup on A and ignore Right`() {
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeShowControllerOrderModal(any()) } returns Unit
            row("controllerOrder").confirms(selectResult) {
                verify(exactly = 1) { routeShowControllerOrderModal(vm) }
            }
        }
        val mapping = row("inputMapping")
        assertEquals(selectResult, mapping.handler.onConfirm())
        assertTrue(mapping.state.value.builtinControls.showInputMappingModal)
        val hotkeys = row("hotkeys")
        assertEquals(selectResult, hotkeys.handler.onConfirm())
        assertTrue(hotkeys.state.value.builtinControls.showHotkeysModal)
        val layouts = row("touchCustomizeLayouts")
        assertEquals(InputResult.HANDLED, layouts.handler.onConfirm())
        assertTrue(layouts.state.value.builtinControls.showTouchLayoutEditorModal)

        listOf("controllerOrder", "inputMapping", "hotkeys", "touchCustomizeLayouts").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `percent rows change only in edit mode and stop at either end`() {
        fun width(percent: Int) =
            row("speedrunPanelWidth", global(BuiltinControlsState(speedrunPanelWidthPercent = percent)))
        fun gyro(percent: Int) =
            row("gyroAimSensitivity", global(BuiltinControlsState(gyroAimSensitivity = percent)))
        fun SectionListHarness.panelWidth() = state.value.builtinControls.speedrunPanelWidthPercent
        fun SectionListHarness.sensitivity() = state.value.builtinControls.gyroAimSensitivity

        width(30).confirms(silentResult) { assertEquals(30, panelWidth()) }
        width(30).adjusts(1, InputResult.HANDLED) { assertEquals(35, panelWidth()) }
        width(30).adjusts(-1, InputResult.HANDLED) { assertEquals(25, panelWidth()) }
        width(40).adjusts(1, boundaryResult) { assertEquals(40, panelWidth()) }
        width(20).adjusts(-1, boundaryResult) { assertEquals(20, panelWidth()) }

        gyro(100).confirms(silentResult) { assertEquals(100, sensitivity()) }
        gyro(100).adjusts(1, InputResult.HANDLED) { assertEquals(125, sensitivity()) }
        gyro(100).adjusts(-1, InputResult.HANDLED) { assertEquals(75, sensitivity()) }
        gyro(300).adjusts(1, boundaryResult) { assertEquals(300, sensitivity()) }
        gyro(25).adjusts(-1, boundaryResult) { assertEquals(25, sensitivity()) }
    }

    @Test
    fun `touch steps past an end leave the percent alone`() {
        val harness = row(
            "speedrunPanelWidth",
            global(BuiltinControlsState(speedrunPanelWidthPercent = 40, gyroAimSensitivity = 25))
        )

        routeAdjustSpeedrunPanelWidth(harness.vm, 5)
        routeAdjustBuiltinGyroAimSensitivity(harness.vm, -25)

        assertEquals(40, harness.state.value.builtinControls.speedrunPanelWidthPercent)
        assertEquals(25, harness.state.value.builtinControls.gyroAimSensitivity)
    }

    @Test
    fun `select as back steps in edit mode and stays put at the ends`() {
        fun at(mode: SelectAsBackMode) = row("selectAsBack", global(BuiltinControlsState(selectAsBack = mode)))

        at(SelectAsBackMode.AUTO).confirms(silentResult) {
            assertEquals(SelectAsBackMode.AUTO, state.value.builtinControls.selectAsBack)
        }
        at(SelectAsBackMode.AUTO).adjusts(1, InputResult.HANDLED) {
            assertEquals(SelectAsBackMode.ON, state.value.builtinControls.selectAsBack)
        }
        at(SelectAsBackMode.AUTO).adjusts(-1, boundaryResult) {
            assertEquals(SelectAsBackMode.AUTO, state.value.builtinControls.selectAsBack)
        }
        at(SelectAsBackMode.OFF).adjusts(1, boundaryResult) {
            assertEquals(SelectAsBackMode.OFF, state.value.builtinControls.selectAsBack)
        }
        val focused = at(SelectAsBackMode.AUTO)
        focused.claim(ValueRowKind.Adjust)
        assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
        assertEquals(SelectAsBackMode.AUTO, focused.state.value.builtinControls.selectAsBack)
    }

    @Test
    fun `controller type steps its own port in edit mode and opens its list on A`() {
        val ui = platform("n64", controls = BuiltinControlsState(controllerPorts = listOf(port)))
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeSelectControllerType(any(), any(), any()) } returns Unit

            row("controllerType0", ui).adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSelectControllerType(vm, 0, 1) }
            }
            row("controllerType0", ui).adjusts(-1, boundaryResult) {
                verify(exactly = 0) { routeSelectControllerType(vm, any(), any()) }
            }
            row("controllerType0", ui).confirms(openListResult) {
                verify(exactly = 1) { vm.requestFocusedEnumPicker() }
                verify(exactly = 0) { routeSelectControllerType(vm, any(), any()) }
            }
        }
    }

    private class PlatformSwitch(
        val key: String,
        val field: String,
        val inherited: Boolean,
        val stored: PlatformLibretroSettingsEntity
    )

    @Test
    fun `platform switches flip the value in force and Y clears only an override`() {
        val none = PlatformLibretroSettingsEntity(platformId = PLATFORM_ID)
        val onN64 = listOf(
            PlatformSwitch("rumble", "rumbleEnabled", inherited = true, none.copy(rumbleEnabled = false)),
            PlatformSwitch("analogAsDpad", "analogAsDpad", inherited = false, none.copy(analogAsDpad = true)),
            PlatformSwitch("dpadAsAnalog", "dpadAsAnalog", inherited = false, none.copy(dpadAsAnalog = true))
        ).map { "n64" to it }
        val others = listOf(
            "gba" to PlatformSwitch("motion", "motionEnabled", inherited = true, none.copy(motionEnabled = false)),
            "snes" to PlatformSwitch("analogAsDpad", "analogAsDpad", inherited = true, none.copy(analogAsDpad = false))
        )
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeUpdatePlatformControlSetting(any(), any(), any()) } returns Unit

            (onN64 + others).forEach { (slug, switch) ->
                row(switch.key, platform(slug)).confirms(toggleResult) {
                    verify(exactly = 1) { routeUpdatePlatformControlSetting(vm, switch.field, !switch.inherited) }
                }
                row(switch.key, platform(slug, switch.stored)).confirms(toggleResult) {
                    verify(exactly = 1) { routeUpdatePlatformControlSetting(vm, switch.field, switch.inherited) }
                }

                val overridden = row(switch.key, platform(slug, switch.stored))
                assertTrue(switch.key, builtinControlsOverrideResettable(overridden.state.value))
                assertEquals(switch.key, InputResult.HANDLED, overridden.handler.onSecondaryAction())
                verify(exactly = 1) { routeUpdatePlatformControlSetting(overridden.vm, switch.field, null) }

                val inherited = row(switch.key, platform(slug))
                assertFalse(switch.key, builtinControlsOverrideResettable(inherited.state.value))
                assertEquals(switch.key, InputResult.UNHANDLED, inherited.handler.onSecondaryAction())
            }
        }
    }

    @Test
    fun `Y does nothing on the global page or on a row without a platform value`() {
        val stored = PlatformLibretroSettingsEntity(platformId = PLATFORM_ID, rumbleEnabled = false)
        assertEquals(InputResult.UNHANDLED, row("rumble").handler.onSecondaryAction())
        val hotkeys = row("hotkeys", platform("n64", stored))
        assertFalse(builtinControlsOverrideResettable(hotkeys.state.value))
        assertEquals(InputResult.UNHANDLED, hotkeys.handler.onSecondaryAction())
        assertEquals(InputResult.UNHANDLED, row("rumble").handler.onContextMenu())
    }

    @Test
    fun `reset all clears the platform's controls on A`() {
        val stored = PlatformLibretroSettingsEntity(platformId = PLATFORM_ID, rumbleEnabled = false)
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeResetAllPlatformControlSettings(any()) } returns Unit
            row("resetAllToGlobal", platform("n64", stored)).confirms(selectResult) {
                verify(exactly = 1) { routeResetAllPlatformControlSettings(vm) }
            }
        }
    }

    @Test
    fun `every focusable row is covered here`() {
        val ports = (0..3).map { port.copy(port = it) }
        val everything = SettingsUiState(
            builtinControls = BuiltinControlsState(
                controllerPorts = ports,
                showStickMappings = true,
                showDpadAsAnalog = true,
                showResetAll = true
            )
        )
        val covered = switches.map { it.key } + ports.map { "controllerType${it.port}" } + listOf(
            "controllerOrder", "inputMapping", "gyroAimSensitivity", "selectAsBack", "analogAsDpad", "dpadAsAnalog",
            "hotkeys", "resetAllToGlobal", "speedrunPanelWidth", "touchCustomizeLayouts",
            "touchOpacityLandscape", "touchOpacityPortrait", "touchSizeScale"
        )

        assertEquals(covered.toSet(), builtinControlsSettings.focusableKeys(everything).toSet())
    }

    @Test
    fun `shoulders step the platform being edited instead of jumping groups`() {
        stepsPlatformContext(row("controllerOrder"))
    }
}
