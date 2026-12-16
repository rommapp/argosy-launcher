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
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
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
    private val displayPreferences = mockk<DisplayPreferencesRepository>(relaxed = true)
    private val controlsPreferences = mockk<ControlsPreferencesRepository>(relaxed = true)

    private fun preferences(prefs: UserPreferences) = mockk<UserPreferencesRepository>(relaxed = true) {
        every { userPreferences } returns flowOf(prefs)
    }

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

    private fun QuickSettingsController.input(): InputHandler =
        createInputHandler(onDismiss = {}, onOpenDeviceAccess = null, onOpenRoute = null)

    private fun QuickSettingsController.onRail(): InputHandler {
        focusItem(QuickSettingsItem.UISounds)
        return input().also { it.onRight() }
    }

    private class PageHandler(private val right: InputResult) : InputHandler {
        var ups = 0
        var lefts = 0

        override fun onUp(): InputResult {
            ups++
            return InputResult.HANDLED
        }

        override fun onLeft(): InputResult {
            lefts++
            return InputResult.HANDLED
        }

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
    fun `Right on a row with no horizontal control moves to the rail`() = runTest {
        val controller = controller()
        controller.focusItem(QuickSettingsItem.UISounds)

        assertEquals(InputResult.HANDLED, controller.input().onRight())

        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `Right on a slider below its last value steps it and stays on the row`() = runTest {
        val repository = preferences(UserPreferences(display = DisplayPreferences(ambientLedEnabled = true, ambientLedBrightness = 40)))
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Led)

        controller.input().onRight()
        runCurrent()

        coVerify { displayPreferences.setAmbientLedBrightness(45) }
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `Right on a slider at its last value moves to the rail`() = runTest {
        val repository = preferences(
            UserPreferences(
                display = DisplayPreferences(ambientLedEnabled = true, ambientLedBrightness = LedBrightnessSteps.MAX)
            )
        )
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Led)

        controller.input().onRight()
        runCurrent()

        coVerify(exactly = 0) { displayPreferences.setAmbientLedBrightness(any()) }
        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `Right on a switched slider that is off moves to the rail`() = runTest {
        val repository = preferences(UserPreferences(display = DisplayPreferences(ambientLedEnabled = false, ambientLedBrightness = 40)))
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Led)

        controller.input().onRight()
        runCurrent()

        coVerify(exactly = 0) { displayPreferences.setAmbientLedBrightness(any()) }
        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `Right on a pill below its last option moves the pill and stays on the row`() = runTest {
        val repository = preferences(UserPreferences(display = DisplayPreferences(themeMode = ThemeMode.LIGHT)))
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Theme)

        controller.input().onRight()
        runCurrent()

        coVerify { displayPreferences.setThemeMode(ThemeMode.DARK) }
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `Right on a pill at its last option moves to the rail`() = runTest {
        val repository = preferences(UserPreferences(display = DisplayPreferences(themeMode = QUICK_THEME_ORDER.last())))
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Theme)

        controller.input().onRight()
        runCurrent()

        coVerify(exactly = 0) { displayPreferences.setThemeMode(any()) }
        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `Left on a pill at its first option stays on the row`() = runTest {
        val repository = preferences(UserPreferences(display = DisplayPreferences(themeMode = QUICK_THEME_ORDER.first())))
        val controller = controller(repository)
        controller.focusItem(QuickSettingsItem.Theme)

        assertEquals(boundary, controller.input().onLeft())

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a held Right at the last value stays on the row`() = runTest {
        val controller = controller(preferences(UserPreferences(display = DisplayPreferences(themeMode = QUICK_THEME_ORDER.last()))))
        controller.focusItem(QuickSettingsItem.Theme)

        InputDispatcher.currentIsRepeat = true
        val result = try {
            controller.input().onRight()
        } finally {
            InputDispatcher.currentIsRepeat = false
        }

        assertEquals(boundary, result)
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `Left on the rail returns to the row it left`() = runTest {
        val controller = controller()
        val input = controller.onRail()
        val row = controller.focusIndex.value

        assertEquals(InputResult.HANDLED, input.onLeft())

        assertFalse(controller.railFocused.value)
        assertEquals(row, controller.focusIndex.value)
    }

    @Test
    fun `Confirm on the rail returns to the rows without acting on a row`() = runTest {
        val repository = preferences(UserPreferences())
        val controller = controller(repository)
        val input = controller.onRail()

        assertEquals(InputResult.HANDLED, input.onConfirm())
        runCurrent()

        assertFalse(controller.railFocused.value)
        coVerify(exactly = 0) { controlsPreferences.setSoundEnabled(any()) }
    }

    @Test
    fun `Right on the rail has nowhere to go`() = runTest {
        val controller = controller()
        val input = controller.onRail()

        assertEquals(boundary, input.onRight())

        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `Up and Down on the rail show the neighbouring page and keep the rail focused`() = runTest {
        val controller = controller()
        val pages = quickSettingsVisiblePages(controller.state.value)
        val start = pages.indexOf(QuickSettingsPage.QUICK)
        val input = controller.onRail()

        input.onDown()
        assertEquals(pages[start + 1], controller.activePage())
        assertTrue(controller.railFocused.value)

        input.onUp()
        assertEquals(QuickSettingsPage.QUICK, controller.activePage())
        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `the rail stops at its ends when menus do not wrap`() = runTest {
        val controller = controller(wrapMode = MenuWrapMode.OFF)
        val pages = quickSettingsVisiblePages(controller.state.value)
        val input = controller.onRail()
        controller.selectPage(pages.last())

        assertEquals(boundary, input.onDown())

        assertEquals(pages.last(), controller.activePage())
    }

    @Test
    fun `the rail wraps at its ends when menus wrap`() = runTest {
        val controller = controller(wrapMode = MenuWrapMode.HARD_STOP)
        val pages = quickSettingsVisiblePages(controller.state.value)
        val input = controller.onRail()
        controller.selectPage(pages.last())

        input.onDown()

        assertEquals(pages.first(), controller.activePage())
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
        assertEquals(0, controller.focusIndex.value)
    }

    @Test
    fun `the shoulders step pages from the rail and leave focus on the rail`() = runTest {
        val controller = controller()
        val pages = quickSettingsVisiblePages(controller.state.value)
        val start = pages.indexOf(QuickSettingsPage.QUICK)
        val input = controller.onRail()

        input.onNextSection()

        assertEquals(pages[(start + 1).mod(pages.size)], controller.activePage())
        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `a tap on a rail page shows it and focuses its rows`() = runTest {
        val controller = controller()
        controller.onRail()

        controller.openPage(QuickSettingsPage.POWER)

        assertEquals(QuickSettingsPage.POWER, controller.activePage())
        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a tap on a row takes focus back from the rail`() = runTest {
        val controller = controller()
        controller.onRail()

        controller.focusItem(QuickSettingsItem.Theme)

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `opening the panel starts on the rows`() = runTest {
        val controller = controller()
        controller.onRail()

        controller.setOpen(true)

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a page whose control moved keeps focus on its row`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = InputResult.HANDLED))

        assertEquals(InputResult.HANDLED, router.onRight())

        assertFalse(controller.railFocused.value)
    }

    @Test
    fun `a page whose control is at its last value hands Right to the rail`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = boundary))

        assertEquals(InputResult.HANDLED, router.onRight())

        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `a page row with no horizontal control hands Right to the rail`() = runTest {
        val controller = controller()
        val router = controller.connectionsRouter(PageHandler(right = InputResult.UNHANDLED))

        assertEquals(InputResult.HANDLED, router.onRight())

        assertTrue(controller.railFocused.value)
    }

    @Test
    fun `the rail takes the d-pad ahead of the page while it holds focus`() = runTest {
        val controller = controller()
        val page = PageHandler(right = InputResult.UNHANDLED)
        val router = controller.connectionsRouter(page)
        val pages = quickSettingsVisiblePages(controller.state.value)
        val start = pages.indexOf(QuickSettingsPage.CONNECTIONS)
        router.onRight()

        router.onUp()

        assertEquals(0, page.ups)
        assertEquals(pages[start - 1], controller.activePage())
    }

    @Test
    fun `Left on the rail returns to the page without reaching its handler`() = runTest {
        val controller = controller()
        val page = PageHandler(right = InputResult.UNHANDLED)
        val router = controller.connectionsRouter(page)
        router.onRight()

        router.onLeft()

        assertEquals(0, page.lefts)
        assertFalse(controller.railFocused.value)
        assertEquals(QuickSettingsPage.CONNECTIONS, controller.activePage())
    }
}
