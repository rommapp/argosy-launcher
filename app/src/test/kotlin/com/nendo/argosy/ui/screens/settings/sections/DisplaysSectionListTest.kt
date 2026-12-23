package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlScreenNumbers
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.LaunchTargetScreens
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.StorageState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeNavigateToControllerGrip
import com.nendo.argosy.ui.screens.settings.routeNavigateToPresentation
import com.nendo.argosy.ui.screens.settings.routePopSection
import com.nendo.argosy.ui.screens.settings.routeSelectDockPin
import com.nendo.argosy.ui.screens.settings.routeSelectNavigationMenu
import com.nendo.argosy.ui.screens.settings.routeSetDisplayRoleOverride
import com.nendo.argosy.ui.screens.settings.routeSetDualScreenEnabled
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"
private const val SCREENS_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsScreensRouterKt"

class DisplaysSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope

    private val everything = DisplayState(
        lidSleepSupported = true,
        dualScreenEnabled = true,
        hasSecondaryDisplay = true,
        hasPhysicalSecondaryDisplay = true,
        dualScreenMatchSizeAvailable = true,
        ambientLedAvailable = true,
        launchTargetScreens = LaunchTargetScreens(primary = 1, presentation = 2)
    )

    private val screenRows = listOf(
        "screenHeader", "screenOrientation", "controllerGrip", "hideSystemNavigationBar", "hideSystemStatusBar"
    )
    private val lists = listOf(
        "screenOrientation", "dimAfter", "displayRoles", "navigationMenu", "dock", "gamesTarget", "appsTarget"
    )
    private val switches = listOf(
        "hideSystemNavigationBar", "hideSystemStatusBar", "screenDimmer", "lidSleep", "dualScreenEnabled",
        "dualScreenMatchSize"
    )
    private val links = listOf(
        "controllerGrip", "presentation", "screenLayout", "ambientLedSettings", "byPlatformAndApp"
    )

    private fun keys(display: DisplayState) = displaysSettings.visibleKeys(SettingsUiState(display = display))

    private fun row(
        key: String,
        display: DisplayState = everything,
        storage: StorageState = StorageState(screenDimmerLevel = 50),
        parent: SettingsSection? = null
    ) = SectionListHarness(
        SettingsSection.DISPLAYS,
        displaysSettings,
        key,
        SettingsUiState(display = display, storage = storage),
        parent
    )

    private fun pick(harness: SectionListHarness, key: String, index: Int) =
        displaysSettings.listChoice(key).selectAt(harness.vm, harness.state.value, index)

    @After
    fun tearDown() {
        InputDispatcher.currentIsRepeat = false
    }

    @Test
    fun `a single screen device shows the screen rows, the dimmer and the dual screen switch`() {
        assertEquals(
            screenRows + listOf(
                "screenSafetySpacer", "screenSafetyHeader", "screenDimmer", "dimAfter", "dimLevel",
                "displaysSpacer", "displaysHeader", "dualScreenEnabled"
            ),
            keys(DisplayState())
        )
    }

    @Test
    fun `every row is on screen in order`() {
        assertEquals(
            screenRows + listOf(
                "screenSafetySpacer", "screenSafetyHeader", "screenDimmer", "dimAfter", "dimLevel", "lidSleep",
                "displaysSpacer", "displaysHeader", "dualScreenEnabled", "displayRoles", "navigationMenu", "dock",
                "dualScreenMatchSize", "presentation", "screenLayout", "ambientLedSettings",
                "displayTargetsSpacer", "displayTargetsHeader", "gamesTarget", "appsTarget", "byPlatformAndApp"
            ),
            keys(everything)
        )
    }

    @Test
    fun `the role rows need a usable second screen and the target rows a physical one`() {
        val roleRows = listOf("displayRoles", "navigationMenu", "dock")
        val targetRows = listOf("screenLayout", "gamesTarget", "appsTarget", "byPlatformAndApp")

        val unusable = keys(everything.copy(hasSecondaryDisplay = false))
        val switchedOff = keys(everything.copy(dualScreenEnabled = false))
        val singleScreen = keys(everything.copy(hasPhysicalSecondaryDisplay = false))

        roleRows.forEach { key ->
            assertFalse(key, key in unusable)
            assertFalse(key, key in switchedOff)
            assertTrue(key, key in singleScreen)
        }
        targetRows.forEach { key ->
            assertTrue(key, key in unusable)
            assertTrue(key, key in switchedOff)
            assertFalse(key, key in singleScreen)
        }
        assertTrue("dualScreenMatchSize" in unusable)
        assertFalse("dualScreenMatchSize" in switchedOff)
        assertFalse("dualScreenMatchSize" in keys(everything.copy(dualScreenMatchSizeAvailable = false)))
    }

    @Test
    fun `the second screen link needs dual screen on and a second display to draw on`() {
        val noSecondDisplay = everything.copy(hasSecondaryDisplay = false, hasPhysicalSecondaryDisplay = false)

        assertTrue("presentation" in keys(everything))
        assertFalse("presentation" in keys(everything.copy(dualScreenEnabled = false)))
        assertFalse("presentation" in keys(everything.copy(hasSecondaryDisplay = false)))
        assertFalse("presentation" in keys(noSecondDisplay))
    }

    @Test
    fun `back from controller grip and second screen returns to the row that opened it`() {
        val grip = row("controllerGrip")
        val secondScreen = row("presentation")
        every { grip.vm.navigateToControllerGrip() } answers { routeNavigateToControllerGrip(grip.vm) }
        every { secondScreen.vm.navigateToPresentation() } answers { routeNavigateToPresentation(secondScreen.vm) }

        listOf(
            grip to SettingsSection.CONTROLLER_GRIP,
            secondScreen to SettingsSection.PRESENTATION
        ).forEach { (harness, opened) ->
            val focus = harness.state.value.focusedIndex
            harness.handler.onConfirm()
            assertEquals(opened, harness.state.value.currentSection)

            assertTrue(routePopSection(harness.vm))
            assertEquals(SettingsSection.DISPLAYS, harness.state.value.currentSection)
            assertEquals(focus, harness.state.value.focusedIndex)
        }
    }

    @Test
    fun `screen orientation steps in edit mode and writes the picked option`() {
        row("screenOrientation").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleScreenOrientation(scope, -1) }
        }
        val picked = row("screenOrientation")
        pick(picked, "screenOrientation", 1)
        verify(exactly = 1) { picked.delegate.setScreenOrientation(scope, ScreenOrientationMode.LANDSCAPE) }
    }

    @Test
    fun `switches flip on A with the default sound and ignore Right`() {
        row("hideSystemNavigationBar").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setHideSystemNavigationBar(scope, !everything.hideSystemNavigationBar) }
        }
        row("hideSystemStatusBar").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setHideSystemStatusBar(scope, !everything.hideSystemStatusBar) }
        }
        row("screenDimmer").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { storage.toggleScreenDimmer(scope) }
        }
        row("lidSleep").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setLidSleepEnabled(scope, false) }
        }
        row("dualScreenMatchSize").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setDualScreenMatchSize(scope, true) }
        }
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeSetDualScreenEnabled(any(), any()) } returns Unit
            row("dualScreenEnabled").confirms(InputResult.HANDLED) {
                verify(exactly = 1) { routeSetDualScreenEnabled(vm, false) }
            }
        }
        switches.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `links open their sections on A and ignore Right`() {
        row("controllerGrip").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToControllerGrip() } }
        row("presentation").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToPresentation() } }
        row("screenLayout").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToScreens() } }
        row("ambientLedSettings").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToAmbientLed() } }
        row("byPlatformAndApp").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToLaunchTargets() } }
        links.forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `lists open on A and never step outside edit mode`() {
        lists.forEach { key ->
            row(key).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
            val focused = row(key)
            focused.claim(ValueRowKind.Picker)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            assertEquals(key, InputResult.HANDLED, focused.handler.onLeft())
            assertTrue(focused.state.value.railFocused)
            confirmVerified(focused.delegate, focused.storage)
        }
    }

    @Test
    fun `the dimmer values step in edit mode and a picked time is written`() {
        row("dimAfter").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { storage.adjustScreenDimmerTimeout(scope, 1) }
        }
        row("dimLevel").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { storage.adjustScreenDimmerLevel(scope, -1) }
        }
        row("dimLevel").confirms(silentResult) { confirmVerified(storage) }

        val fromTwo = row("dimAfter", storage = StorageState(screenDimmerTimeoutMinutes = 2))
        val fromTen = row("dimAfter", storage = StorageState(screenDimmerTimeoutMinutes = 10))
        pick(fromTwo, "dimAfter", 4)
        pick(fromTen, "dimAfter", 0)
        verify(exactly = 1) { fromTwo.storage.adjustScreenDimmerTimeout(scope, 3) }
        verify(exactly = 1) { fromTen.storage.adjustScreenDimmerTimeout(scope, -9) }
    }

    @Test
    fun `display roles step once per press and a held press changes nothing`() {
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeSetDisplayRoleOverride(any(), any()) } returns Unit

            row("displayRoles").adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSetDisplayRoleOverride(vm, DisplayRoleOverride.SWAPPED) }
            }
            val picked = row("displayRoles")
            pick(picked, "displayRoles", 2)
            verify(exactly = 1) { routeSetDisplayRoleOverride(picked.vm, DisplayRoleOverride.STANDARD) }

            InputDispatcher.currentIsRepeat = true
            row("displayRoles").adjusts(1, silentResult) {
                verify(exactly = 0) { routeSetDisplayRoleOverride(vm, any()) }
            }
        }
    }

    private fun <T> SettingsRow.ListChoice<T>.labels(context: Context, state: SettingsUiState): List<String> =
        options(state).map { optionLabel(context, it) }

    @Test
    fun `the control screen choices are named by screen number`() {
        val context = mockk<Context> {
            every { getString(R.string.settings_displays_display_roles_auto) } returns "Auto"
            listOf(1, 3).forEach { number ->
                every { getString(R.string.settings_displays_display_roles_screen, number) } returns "Screen $number"
            }
        }
        val display = everything.copy(controlScreens = ControlScreenNumbers(standard = 3, swapped = 1))

        assertEquals(
            listOf("Auto", "Screen 1", "Screen 3"),
            displaysSettings.listChoice("displayRoles").labels(context, SettingsUiState(display = display))
        )
    }

    @Test
    fun `the navigation menu and dock step in edit mode and write the picked option`() {
        withStaticMock(SCREENS_ROUTER_KT) {
            every { routeSelectNavigationMenu(any(), any()) } returns Unit
            every { routeSelectDockPin(any(), any()) } returns Unit

            row("navigationMenu").adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSelectNavigationMenu(vm, 1) }
            }
            row("dock").adjusts(-1, InputResult.HANDLED) { verify(exactly = 1) { routeSelectDockPin(vm, 1) } }

            val picked = row("dock")
            pick(picked, "navigationMenu", 1)
            pick(picked, "dock", 0)
            verify(exactly = 1) { routeSelectNavigationMenu(picked.vm, 1) }
            verify(exactly = 1) { routeSelectDockPin(picked.vm, 0) }
        }
    }

    @Test
    fun `launch targets step in edit mode and write the picked option`() {
        row("gamesTarget").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setGamesLaunchTarget(scope, EmulatorDisplayTarget.PRIMARY) }
        }
        row("appsTarget").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.setAppsLaunchTarget(scope, EmulatorDisplayTarget.PRIMARY) }
        }
        val picked = row("gamesTarget")
        pick(picked, "gamesTarget", 1)
        pick(picked, "appsTarget", 0)
        verify(exactly = 1) { picked.delegate.setGamesLaunchTarget(scope, EmulatorDisplayTarget.PRIMARY) }
        verify(exactly = 1) { picked.delegate.setAppsLaunchTarget(scope, EmulatorDisplayTarget.PRESENTATION) }
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            displaysSettings.focusableKeys(SettingsUiState(display = everything)).toSet(),
            (lists + switches + links + "dimLevel").toSet()
        )
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("screenDimmer", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
