package com.nendo.argosy.ui.components

import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.ActiveControllerProfile
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.hardware.LEDController
import com.nendo.argosy.hardware.LedBrightnessSteps
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.ui.components.activity.QuickActivityController
import com.nendo.argosy.ui.components.activity.QuickActivityState
import com.nendo.argosy.ui.components.power.QuickPowerController
import com.nendo.argosy.ui.components.power.QuickPowerState
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickSettingsRailFocusTest {

    private val boundary = InputResult.handled(SoundType.BOUNDARY)
    private val stay = InputResult.handled(SoundType.SILENT)
    private val displayPreferences = mockk<DisplayPreferencesRepository>(relaxed = true)
    private val controlsPreferences = mockk<ControlsPreferencesRepository>(relaxed = true)

    private fun preferences(prefs: UserPreferences) = mockk<UserPreferencesRepository>(relaxed = true) {
        every { userPreferences } returns flowOf(prefs)
    }

    private fun led(enabled: Boolean, level: Int) =
        preferences(UserPreferences(display = DisplayPreferences(ambientLedEnabled = enabled, ambientLedBrightness = level)))

    private fun TestScope.controller(
        repository: UserPreferencesRepository = preferences(UserPreferences()),
        wrapMode: MenuWrapMode = MenuWrapMode.OFF
    ): QuickSettingsController {
        val controller = QuickSettingsController(
            preferencesRepository = repository,
            displayPreferencesRepository = displayPreferences,
            controlsPreferencesRepository = controlsPreferences,
            syncPreferencesRepository = mockk<SyncPreferencesRepository>(relaxed = true),
            activeControllerProfiles = mockk<ActiveControllerProfiles>(relaxed = true) {
                every { active } returns flowOf(
                    ActiveControllerProfile(controllerId = null, profile = ControllerProfile(), saved = false)
                )
            },
            brightnessController = mockk(relaxed = true),
            volumeController = mockk(relaxed = true),
            performanceResolver = mockk(relaxed = true),
            performanceStore = mockk(relaxed = true),
            tuningControls = PerformanceTuningControls.Unavailable,
            overlayLayouts = overlayLayoutsOf(),
            overlayCanDrag = true,
            refreshController = mockk(relaxed = true),
            hardwareStatsReader = mockk(relaxed = true),
            ledController = mockk<LEDController>(relaxed = true) { every { isAvailable } returns true },
            socialRepository = mockk<SocialRepository>(relaxed = true) {
                every { connectionState } returns MutableStateFlow(SocialConnectionState.Disconnected)
            },
            hapticManager = mockk(relaxed = true),
            soundManager = mockk(relaxed = true),
            quickFriends = mockk(relaxed = true),
            power = mockk<QuickPowerController>(relaxed = true) {
                every { state } returns MutableStateFlow(QuickPowerState())
            },
            activity = mockk<QuickActivityController>(relaxed = true) {
                every { state } returns MutableStateFlow(QuickActivityState())
            },
            wrapMode = { wrapMode },
            scope = backgroundScope,
            deviceDispatcher = StandardTestDispatcher(testScheduler)
        )
        backgroundScope.launch { controller.state.collect {} }
        runCurrent()
        return controller
    }

    private fun QuickSettingsController.input(onDismiss: () -> Unit = {}): InputHandler =
        createInputHandler(onDismiss = onDismiss, onOpenDeviceAccess = null, onOpenRoute = null)

    private fun QuickSettingsController.focusValueRow(item: QuickSettingsItem) {
        focusItem(item)
        valueEdit.claim(Any(), ValueRowKind.Adjust)
    }

    private class PageHandler(private val right: InputResult) : InputHandler {
        override fun onRight(): InputResult = right
    }

    private fun QuickSettingsController.connectionsRouter(page: PageHandler): QuickSettingsInputRouter {
        selectPage(QuickSettingsPage.CONNECTIONS)
        return QuickSettingsInputRouter(
            panelHandler = input(),
            pageHandlers = mapOf(QuickSettingsPage.CONNECTIONS to page),
            controller = this
        )
    }

    @Test
    fun `Right on a row with no horizontal control stays on the row`() = runTest {
        val controller = controller()
        controller.focusItem(QuickSettingsItem.UISounds)

        assertEquals(stay, controller.input().onRight())

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a focused value row draws as edited with no A press`() = runTest {
        val controller = controller(led(enabled = true, level = 40))

        controller.focusValueRow(QuickSettingsItem.Led)

        assertTrue(controller.valueEdit.editing)
    }

    @Test
    fun `Right on a slider steps it directly and stays on the row`() = runTest {
        val controller = controller(led(enabled = true, level = 40))
        controller.focusValueRow(QuickSettingsItem.Led)

        controller.input().onRight()
        runCurrent()

        coVerify { displayPreferences.setAmbientLedBrightness(45) }
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `Right on a slider at its last value holds the row`() = runTest {
        val controller = controller(led(enabled = true, level = LedBrightnessSteps.MAX))
        controller.focusValueRow(QuickSettingsItem.Led)

        controller.input().onRight()
        runCurrent()

        coVerify(exactly = 0) { displayPreferences.setAmbientLedBrightness(any()) }
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `Right on a pill moves the selection directly`() = runTest {
        val controller = controller(preferences(UserPreferences(display = DisplayPreferences(themeMode = ThemeMode.LIGHT))))
        controller.focusValueRow(QuickSettingsItem.Theme)

        controller.input().onRight()
        runCurrent()

        coVerify { displayPreferences.setThemeMode(ThemeMode.DARK) }
    }

    @Test
    fun `Back on a value row closes the panel`() = runTest {
        val controller = controller(led(enabled = true, level = 40))
        controller.focusValueRow(QuickSettingsItem.Led)
        var dismissed = false

        controller.input(onDismiss = { dismissed = true }).onBack()

        assertTrue(dismissed)
    }

    @Test
    fun `the shoulders step pages from the rows and wrap`() = runTest {
        val controller = controller()
        val pages = quickSettingsVisiblePages(controller.state.value)
        val start = pages.indexOf(QuickSettingsPage.QUICK)
        val input = controller.input()

        input.onNextSection()
        assertEquals(pages[(start + 1).mod(pages.size)], controller.activePage())
        assertFalse(controller.railFocused.value)

        input.onPrevSection()
        input.onPrevSection()
        assertEquals(pages[(start - 1).mod(pages.size)], controller.activePage())
    }

    @Test
    fun `a page whose control moved keeps focus on its row`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = InputResult.HANDLED))

        assertEquals(InputResult.HANDLED, router.onRight())

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a page whose control is at its last value keeps focus on its row`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = boundary))

        assertEquals(boundary, router.onRight())

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a page row with no horizontal control keeps focus on its row`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = InputResult.UNHANDLED))

        router.onRight()

        assertFalse(controller.railFocused.value)
        assertEquals(QuickSettingsPage.CONNECTIONS, controller.activePage())
    }

    @Test
    fun `a tap on a rail page shows it and focuses its rows`() = runTest {
        val controller = controller()

        controller.openPage(QuickSettingsPage.POWER)

        assertEquals(QuickSettingsPage.POWER, controller.activePage())
        assertFalse(controller.railFocused.value)
    }
}
