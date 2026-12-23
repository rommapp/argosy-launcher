package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.preferences.FilePickerMode
import com.nendo.argosy.data.preferences.LockScreenStyle
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSnapshot
import com.nendo.argosy.ime.ArgosyKeyboardStatus
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ArgosyKeyboardSettingsState
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.PermissionsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.routeSetAppLanguage
import com.nendo.argosy.ui.screens.settings.sections.input.SectionListInput
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val ABOUT_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsAboutRouterKt"

class InterfaceSectionListInputTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope

    private val everything = SettingsUiState(
        display = DisplayState(dualScreenEnabled = true, hasSecondaryDisplay = true),
        permissions = PermissionsState(
            snapshot = PermissionSnapshot(
                availability = mapOf(ArgosyPermission.LIVE_WALLPAPER to PermissionAvailability.GRANTED),
                relevant = setOf(ArgosyPermission.LIVE_WALLPAPER)
            )
        ),
        overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = true))
    )

    private val listRows = listOf(
        "language", "uiScale", "screenOrientation", "filePicker", "lockScreenStyle", "keyboardSize", "noticeCorner"
    )

    private class Switch(
        val key: String,
        val isOn: (DisplayState) -> Boolean,
        val write: (DisplaySettingsDelegate, CoroutineScope, Boolean) -> Unit
    )

    private class Link(val key: String, val open: (SettingsViewModel) -> Unit)

    private val switches = listOf(
        Switch("reducedMotion", { it.reduceAnimations }, DisplaySettingsDelegate::setReduceAnimations),
        Switch(
            "hideSystemNavigationBar",
            { it.hideSystemNavigationBar },
            DisplaySettingsDelegate::setHideSystemNavigationBar
        ),
        Switch("hideSystemStatusBar", { it.hideSystemStatusBar }, DisplaySettingsDelegate::setHideSystemStatusBar),
        Switch("lockScreenArt", { it.lockScreen.showsArt }, DisplaySettingsDelegate::setLockScreenArt),
        Switch("homeApp", { it.homeAppAvailable }, DisplaySettingsDelegate::setHomeAppAvailable),
        Switch("statusClock", { it.showStatusClock }, DisplaySettingsDelegate::setShowStatusClock),
        Switch("statusBattery", { it.showStatusBattery }, DisplaySettingsDelegate::setShowStatusBattery),
        Switch("statusNetwork", { it.showStatusNetwork }, DisplaySettingsDelegate::setShowStatusNetwork),
        Switch("compactStatusBar", { it.compactStatusBar }, DisplaySettingsDelegate::setCompactStatusBar),
        Switch("preLaunchRecaps", { it.preLaunchRecaps }, DisplaySettingsDelegate::setPreLaunchRecaps),
        Switch("monthlyRecap", { it.monthlyRecap }, DisplaySettingsDelegate::setMonthlyRecap),
        Switch("notifications", { it.notificationsEnabled }, DisplaySettingsDelegate::setNotificationsEnabled),
        Switch(
            "notifyDownloadsFinished",
            { it.notifyDownloadsFinished },
            DisplaySettingsDelegate::setNotifyDownloadsFinished
        ),
        Switch("notifyBattery", { it.notifyBattery }, DisplaySettingsDelegate::setNotifyBattery),
        Switch("notifyCharging", { it.notifyCharging }, DisplaySettingsDelegate::setNotifyCharging),
        Switch("notifyControllers", { it.notifyControllers }, DisplaySettingsDelegate::setNotifyControllers)
    )

    private val links = listOf(
        Link("controllerGrip") { it.navigateToControllerGrip() },
        Link("homeScreen") { it.navigateToHomeScreen() },
        Link("libraryView") { it.navigateToLibraryView() },
        Link("boxArt") { it.navigateToBoxArt() },
        Link("presentation") { it.navigateToPresentation() },
        Link("overlayEditor") { it.navigateToGameOverlay() }
    )

    private fun row(key: String, ui: SettingsUiState = everything) =
        SectionListHarness(SettingsSection.INTERFACE, interfaceSettings, key, ui)

    private fun keyboard(status: ArgosyKeyboardStatus) = row(
        "argosyKeyboard",
        SettingsUiState(
            display = DisplayState(isDefaultHome = true),
            argosyKeyboard = ArgosyKeyboardSettingsState(status = status)
        )
    )

    @Test
    fun `switches write the flipped value on A with the default sound and ignore Right`() {
        switches.forEach { switch ->
            val turnedOn = !switch.isOn(everything.display)
            row(switch.key).confirms(InputResult.HANDLED) {
                verify(exactly = 1) { switch.write(delegate, scope, turnedOn) }
                confirmVerified(delegate)
            }
            assertEquals(switch.key, InputResult.UNHANDLED, row(switch.key).handler.onRight())
        }
    }

    @Test
    fun `the overlay switch flips on A with the toggle sound and haptic`() {
        val harness = row("overlayEnabled")
        val edit = slot<(GameOverlayLayout) -> GameOverlayLayout>()
        every { harness.vm.editOverlay(capture(edit)) } returns Unit

        harness.confirms(InputResult.toggled(false)) {}

        assertEquals(GameOverlayLayout(enabled = false), edit.captured(GameOverlayLayout(enabled = true)))
        assertEquals(InputResult.UNHANDLED, row("overlayEnabled").handler.onRight())
    }

    @Test
    fun `links open their sections on A and ignore Right`() {
        links.forEach { link ->
            row(link.key).confirms(InputResult.HANDLED) { verify(exactly = 1) { link.open(vm) } }
            assertEquals(link.key, InputResult.UNHANDLED, row(link.key).handler.onRight())
        }
    }

    @Test
    fun `lists open on A and never step outside edit mode`() {
        listRows.forEach { key ->
            row(key).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
            val focused = row(key)
            focused.claim(ValueRowKind.Picker)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            assertEquals(key, InputResult.HANDLED, focused.handler.onLeft())
            assertTrue(focused.state.value.railFocused)
            confirmVerified(focused.delegate, focused.keyboard)
        }
    }

    @Test
    fun `lists cycle in edit mode`() {
        row("uiScale").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleUiScaleStep(scope, 1) }
        }
        row("screenOrientation").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleScreenOrientation(scope, -1) }
        }
        row("filePicker").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleFilePicker(scope, 1) }
        }
        row("lockScreenStyle").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleLockScreenStyle(scope, 1) }
        }
        row("noticeCorner").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleNoticeCorner(scope, -1) }
        }
        row("keyboardSize").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { keyboard.cycleSize(scope, 1) }
        }
    }

    @Test
    fun `picking from a list writes the picked option`() {
        val harness = row("uiScale")
        fun pick(key: String, index: Int) =
            interfaceSettings.listChoice(key).selectAt(harness.vm, harness.state.value, index)

        pick("uiScale", 2)
        pick("screenOrientation", 1)
        pick("filePicker", 0)
        pick("lockScreenStyle", 2)
        pick("noticeCorner", 0)
        pick("keyboardSize", 1)

        verify(exactly = 1) { harness.delegate.setUiScaleStep(scope, UiScaleStep.LARGE) }
        verify(exactly = 1) { harness.delegate.setScreenOrientation(scope, ScreenOrientationMode.LANDSCAPE) }
        verify(exactly = 1) { harness.delegate.setFilePicker(scope, FilePickerMode.BUILT_IN) }
        verify(exactly = 1) { harness.delegate.setLockScreenStyle(scope, LockScreenStyle.GAME_HALL) }
        verify(exactly = 1) { harness.delegate.setNoticeCorner(scope, NoticeCorner.TOP_START) }
        verify(exactly = 1) { harness.keyboard.setSize(scope, SystemKeyboardSize.HALF_SCREEN) }
    }

    @Test
    fun `the language row cycles and picks by language tag`() {
        val tags = mutableListOf<String>()
        mockkStatic(ABOUT_ROUTER_KT)
        try {
            every { routeSetAppLanguage(any(), capture(tags)) } returns Unit
            row("language").adjusts(1, InputResult.HANDLED) {}
            val harness = row("language")
            interfaceSettings.listChoice("language").selectAt(harness.vm, harness.state.value, 2)

            assertEquals(listOf("en", "fr"), tags)
        } finally {
            unmockkStatic(ABOUT_ROUTER_KT)
        }
    }

    @Test
    fun `the keyboard row activates on A until Argosy's keyboard is the active one`() {
        listOf(ArgosyKeyboardStatus.OFF, ArgosyKeyboardStatus.ENABLED).forEach { status ->
            keyboard(status).confirms(InputResult.HANDLED) { verify(exactly = 1) { keyboard.activate(scope) } }
        }
        keyboard(ArgosyKeyboardStatus.ACTIVE).confirms(silentResult) { confirmVerified(keyboard) }
        assertEquals(InputResult.UNHANDLED, keyboard(ArgosyKeyboardStatus.OFF).handler.onRight())
    }

    @Test
    fun `every focusable interface row is covered here`() {
        val covered = switches.map { it.key } + listRows + links.map { it.key } +
            listOf("overlayEnabled", "argosyKeyboard")

        assertEquals(
            interfaceSettings.layout.allItems.filter(interfaceSettings.layout.isFocusable).map { it.key }.toSet(),
            covered.toSet()
        )
    }

    @Test
    fun `a group jump past the end is left unhandled`() {
        val vm = mockk<SettingsViewModel>(relaxed = true)
        every { vm.uiState } returns MutableStateFlow(SettingsUiState())
        every { vm.jumpToNextSection(any()) } returns false
        val input = SectionListInput(vm, interfaceSettings, pastLastGroup = InputResult.UNHANDLED)

        assertEquals(InputResult.UNHANDLED, input.onNextSection())
    }
}
