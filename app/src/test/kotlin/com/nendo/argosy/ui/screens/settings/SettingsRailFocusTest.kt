package com.nendo.argosy.ui.screens.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.frame.settingsFrameLayout
import com.nendo.argosy.ui.screens.settings.frame.SettingsRailRow
import com.nendo.argosy.ui.screens.settings.frame.settingsRailRows
import com.nendo.argosy.ui.theme.AspectRatioClass
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRailFocusTest {

    private fun viewModelOn(state: MutableStateFlow<SettingsUiState>): SettingsViewModel {
        val vm = mockk<SettingsViewModel>()
        every { vm._uiState } returns state
        return vm
    }

    private fun rows(section: SettingsSection, focus: Int = 0) = SettingsUiState(
        currentSection = section,
        railEntry = settingsRailEntryFor(section) ?: SettingsRailEntry.THEME,
        focusedIndex = focus,
        railFocused = false
    )

    @Test
    fun `settings opens on the rail with the first section's rows beside it`() {
        val opened = SettingsUiState()

        assertTrue(opened.railFocused)
        assertEquals(SettingsRailEntry.THEME, opened.railEntry)
        assertEquals(SettingsSection.THEME, opened.currentSection)
        assertTrue(opened.isRailRoot)
    }

    @Test
    fun `a section opened from outside settings marks the rail entry that owns it`() {
        assertEquals(SettingsRailEntry.ROMM, settingsRailParentOf(SettingsSection.ACCOUNTS))
        assertEquals(SettingsRailEntry.NAVIGATION, settingsRailParentOf(SettingsSection.CONTROLS))
        SettingsSection.entries.filter { settingsRailEntryFor(it) != null }.forEach { section ->
            assertNull(settingsRailParentOf(section))
        }
    }

    @Test
    fun `the rail lists every top-level section once under its group`() {
        val entries = settingsRailEntries(SettingsUiState(performanceProfiles = PerformanceProfilesState(available = true)))
        val sections = entries.map { it.section }.filter { it != SettingsSection.MAIN }

        assertEquals(sections.distinct(), sections)
        assertEquals(SettingsRailEntry.SEARCH, entries.first())
        assertEquals(
            SettingsRailGroup.entries.toList(),
            settingsRailRows(entries).filterIsInstance<SettingsRailRow.Header>().map { it.group }
        )
    }

    @Test
    fun `the launcher group runs from theme and presentation to displays`() {
        assertEquals(
            listOf(
                SettingsRailEntry.THEME,
                SettingsRailEntry.PRESENTATION,
                SettingsRailEntry.INTERFACE,
                SettingsRailEntry.CONTROLLER,
                SettingsRailEntry.NAVIGATION,
                SettingsRailEntry.SHORTCUTS,
                SettingsRailEntry.AUDIO,
                SettingsRailEntry.DISPLAYS
            ),
            settingsRailEntries(SettingsUiState()).filter { it.group == SettingsRailGroup.LAUNCHER }
        )
        assertEquals(SettingsRailEntry.PRESENTATION, settingsRailEntryFor(SettingsSection.PRESENTATION_PAGES))
        assertNull(settingsRailEntryFor(SettingsSection.PRESENTATION))
        assertEquals(SettingsRailEntry.CONTROLLER, settingsRailEntryFor(SettingsSection.CONTROLLER))
        assertEquals(SettingsRailEntry.NAVIGATION, settingsRailEntryFor(SettingsSection.NAVIGATION))
        assertEquals(SettingsRailEntry.SHORTCUTS, settingsRailEntryFor(SettingsSection.SHORTCUTS))
    }

    @Test
    fun `performance profiles leaves the rail on a device that cannot tune`() {
        val entries = settingsRailEntries(SettingsUiState())

        assertFalse(SettingsRailEntry.PERFORMANCE_PROFILES in entries)
        assertEquals(
            SettingsRailEntry.PLATFORMS,
            SettingsUiState(railEntry = SettingsRailEntry.DRIVERS).railNeighbour(1)
        )
    }

    @Test
    fun `separate rail presses each show their section at once`() {
        val state = MutableStateFlow(SettingsUiState())
        val vm = viewModelOn(state)

        assertEquals(InputResult.HANDLED, routeRailStep(vm, 1, nowMs = 1_000))
        assertEquals(SettingsSection.PRESENTATION_PAGES, state.value.currentSection)

        routeRailStep(vm, 1, nowMs = 1_200)
        assertEquals(SettingsSection.INTERFACE, state.value.currentSection)
        assertTrue(state.value.railFocused)
        assertFalse(state.value.railAhead)
    }

    @Test
    fun `a quick run along the rail holds the rows until it settles`() {
        val state = MutableStateFlow(SettingsUiState())
        val vm = viewModelOn(state)

        routeRailStep(vm, 1, nowMs = 1_000)
        routeRailStep(vm, 1, nowMs = 1_100)

        assertEquals(SettingsRailEntry.INTERFACE, state.value.railEntry)
        assertEquals(SettingsSection.PRESENTATION_PAGES, state.value.currentSection)
        assertTrue(state.value.railAhead)

        routeRailSettle(vm)

        assertEquals(SettingsSection.INTERFACE, state.value.currentSection)
        assertEquals(0, state.value.focusedIndex)
        assertTrue(state.value.railFocused)
        assertFalse(state.value.railAhead)
    }

    @Test
    fun `entering the rows before the rail settles enters the highlighted section`() {
        val state = MutableStateFlow(SettingsUiState())
        val vm = viewModelOn(state)

        routeRailStep(vm, 1, nowMs = 1_000)
        routeRailStep(vm, 1, nowMs = 1_100)
        routeRailEnterRows(vm)

        assertEquals(SettingsSection.INTERFACE, state.value.currentSection)
        assertFalse(state.value.railFocused)
    }

    @Test
    fun `stepping the rail from the rows keeps focus in the rows`() {
        val state = MutableStateFlow(rows(SettingsSection.INTERFACE, focus = 6))

        routeRailStep(viewModelOn(state), 1)

        assertEquals(SettingsSection.CONTROLLER, state.value.currentSection)
        assertEquals(0, state.value.focusedIndex)
        assertFalse(state.value.railFocused)
    }

    @Test
    fun `the rail stops at either end`() {
        val first = SettingsUiState(railEntry = SettingsRailEntry.SEARCH)
        val last = SettingsUiState(railEntry = SettingsRailEntry.ABOUT)

        assertNull(first.railNeighbour(-1))
        assertNull(last.railNeighbour(1))
        assertEquals(SettingsRailEntry.ABOUT, first.railNeighbour(-1, wrap = true))
        assertEquals(SettingsRailEntry.SEARCH, last.railNeighbour(1, wrap = true))
    }

    @Test
    fun `a step past the end of the rail sounds the boundary and moves nothing`() {
        val state = MutableStateFlow(
            SettingsUiState(railEntry = SettingsRailEntry.ABOUT, currentSection = SettingsSection.ABOUT)
        )

        val result = routeRailStep(viewModelOn(state), 1)

        assertEquals(SoundType.BOUNDARY, result.soundOverride)
        assertEquals(SettingsRailEntry.ABOUT, state.value.railEntry)
    }

    @Test
    fun `entering the rows moves focus off the rail and returning puts it back`() {
        val state = MutableStateFlow(SettingsUiState())
        val vm = viewModelOn(state)

        routeRailEnterRows(vm)
        assertFalse(state.value.railFocused)
        assertEquals(SettingsSection.THEME, state.value.currentSection)

        assertTrue(routeRailFocus(vm))
        assertTrue(state.value.railFocused)
        assertFalse(routeRailFocus(vm))
    }

    @Test
    fun `android settings has no rows to enter`() {
        val state = MutableStateFlow(SettingsUiState().railSelected(SettingsRailEntry.DEVICE_SETTINGS))

        val result = routeRailEnterRows(viewModelOn(state))

        assertEquals(SoundType.BOUNDARY, result.soundOverride)
        assertTrue(state.value.railFocused)
    }

    @Test
    fun `stepping from rows onto android settings puts focus on the rail`() {
        val stepped = rows(SettingsSection.MANAGED_INSTALLERS, focus = 1).railSelected(SettingsRailEntry.DEVICE_SETTINGS)

        assertTrue(stepped.railFocused)
        assertFalse(rows(SettingsSection.THEME).railSelected(SettingsRailEntry.ABOUT).railFocused)
    }

    @Test
    fun `a sub-section keeps focus off the rail until it is popped`() {
        val sub = rows(SettingsSection.PRESENTATION_PAGES, focus = 2).pushedSection(SettingsSection.BOX_ART)

        assertFalse(sub.isRailRoot)
        assertFalse(sub.railReturned().railFocused)
        assertTrue(sub.poppedSection()!!.railReturned().railFocused)
    }

    @Test
    fun `opening a sub-section from the rail moves focus into the rows`() {
        val opened = SettingsUiState().pushedSection(SettingsSection.THEME_BACKDROP)

        assertFalse(opened.railFocused)
        assertEquals(SettingsRailEntry.THEME, opened.railEntry)
    }

    @Test
    fun `left on a row that moved its control stays on the row`() {
        assertEquals(RowLeftOutcome.STAY, rowLeftOutcome(moved = true, isRepeat = false, isRailRoot = true))
        assertEquals(RowLeftOutcome.STAY, rowLeftOutcome(moved = true, isRepeat = false, isRailRoot = false))
    }

    @Test
    fun `left on a row with nothing to move returns to the rail from a top-level section`() {
        assertEquals(RowLeftOutcome.RAIL, rowLeftOutcome(moved = false, isRepeat = false, isRailRoot = true))
    }

    @Test
    fun `left on a row with nothing to move goes back from a sub-section`() {
        assertEquals(RowLeftOutcome.BACK, rowLeftOutcome(moved = false, isRepeat = false, isRailRoot = false))
    }

    @Test
    fun `a held left never leaves the row`() {
        assertEquals(RowLeftOutcome.STAY, rowLeftOutcome(moved = false, isRepeat = true, isRailRoot = true))
        assertEquals(RowLeftOutcome.STAY, rowLeftOutcome(moved = false, isRepeat = true, isRailRoot = false))
    }

    @Test
    fun `an unhandled press and a boundary press both count as nothing moved`() {
        assertFalse(rowPressMoved(handled = false, boundary = false))
        assertFalse(rowPressMoved(handled = true, boundary = true))
        assertTrue(rowPressMoved(handled = true, boundary = false))
    }

    @Test
    fun `an unhandled left on a switch row hands focus to the rail`() {
        val state = MutableStateFlow(rows(SettingsSection.NAVIGATION, focus = 2))

        val result = routeSettleRowLeft(viewModelOn(state), InputResult.UNHANDLED)

        assertEquals(InputResult.HANDLED, result)
        assertTrue(state.value.railFocused)
        assertEquals(2, state.value.focusedIndex)
    }

    @Test
    fun `a left that moved focus between a row's buttons keeps focus on the row`() {
        val state = MutableStateFlow(rows(SettingsSection.NAVIGATION, focus = 2))

        val result = routeSettleRowLeft(viewModelOn(state), InputResult.HANDLED)

        assertEquals(InputResult.HANDLED, result)
        assertFalse(state.value.railFocused)
    }

    @Test
    fun `a left on a row already on its first button hands focus to the rail`() {
        val state = MutableStateFlow(rows(SettingsSection.NAVIGATION, focus = 2))

        routeSettleRowLeft(viewModelOn(state), InputResult.handled(SoundType.BOUNDARY))

        assertTrue(state.value.railFocused)
    }

    @Test
    fun `section stepping moves the rail from the rail and from top-level rows only`() {
        assertTrue(stepsRail(SettingsUiState()))
        assertTrue(stepsRail(rows(SettingsSection.THEME)))
        assertFalse(stepsRail(rows(SettingsSection.PRESENTATION_PAGES).pushedSection(SettingsSection.BOX_ART)))
        assertFalse(stepsRail(rows(SettingsSection.NETWORK_BLUETOOTH)))
        assertTrue(stepsRail(rows(SettingsSection.NETWORK_BLUETOOTH).copy(railFocused = true)))
    }

    @Test
    fun `rows draw no focus while the rail holds it`() {
        assertEquals(NO_ROW_FOCUS, SettingsUiState(focusedIndex = 3).withRailFocusHidingRowFocus().focusedIndex)
        assertEquals(3, rows(SettingsSection.THEME, focus = 3).withRailFocusHidingRowFocus().focusedIndex)
    }

    @Test
    fun `a deep link lands in the rows of its section`() {
        val state = MutableStateFlow(SettingsUiState())

        routeStartAtSection(viewModelOn(state), SettingsSection.ABOUT)

        assertFalse(state.value.railFocused)
        assertTrue(state.value.openedAtSection)
        assertEquals(SettingsRailEntry.ABOUT, state.value.railEntry)
        assertFalse(state.value.railSelected(SettingsRailEntry.THEME).openedAtSection)
    }

    @Test
    fun `the rail stays at 4 by 3 and gives way inside box art`() {
        val wide = settingsFrameLayout(AspectRatioClass.WIDE, 1280.dp, 720.dp, SettingsSection.BOX_ART, railFocused = false, hasParent = true)
        val standard = settingsFrameLayout(AspectRatioClass.STANDARD, 960.dp, 720.dp, SettingsSection.THEME, railFocused = false, hasParent = false)
        val boxArt = settingsFrameLayout(AspectRatioClass.STANDARD, 960.dp, 720.dp, SettingsSection.BOX_ART, railFocused = false, hasParent = true)

        assertTrue(wide.railVisible)
        assertFalse(wide.narrow)
        assertTrue(standard.railVisible)
        assertTrue(standard.narrow)
        assertFalse(standard.crumbVisible)
        assertFalse(boxArt.railVisible)
        assertTrue(boxArt.crumbVisible)
    }

    @Test
    fun `a portrait screen shows the rail or the rows, whichever holds focus`() {
        assertOnePane(AspectRatioClass.TALL, 720.dp, 1280.dp)
    }

    @Test
    fun `a screen too narrow for two columns shows the rail or the rows`() {
        assertOnePane(AspectRatioClass.STANDARD, 470.dp, 360.dp)
    }

    @Test
    fun `a square screen shows the rail or the rows, and 5 by 4 keeps both`() {
        assertOnePane(AspectRatioClass.STANDARD, 720.dp, 720.dp)
        val fiveByFour = settingsFrameLayout(AspectRatioClass.STANDARD, 900.dp, 720.dp, SettingsSection.THEME, railFocused = false, hasParent = false)
        assertTrue(fiveByFour.railVisible)
        assertTrue(fiveByFour.columnVisible)
    }

    private fun assertOnePane(aspect: AspectRatioClass, width: Dp, height: Dp) {
        val onRail = settingsFrameLayout(aspect, width, height, SettingsSection.THEME, railFocused = true, hasParent = false)
        val onRows = settingsFrameLayout(aspect, width, height, SettingsSection.THEME, railFocused = false, hasParent = false)

        assertTrue(onRail.railVisible)
        assertFalse(onRail.columnVisible)
        assertFalse(onRows.railVisible)
        assertTrue(onRows.columnVisible)
        assertTrue(onRows.crumbVisible != onRows.titleNamesSection)
    }

    @Test
    fun `a short screen names the section in the title where the rail is hidden`() {
        val rows = settingsFrameLayout(AspectRatioClass.STANDARD, 444.dp, 333.dp, SettingsSection.THEME, railFocused = false, hasParent = true)
        val rail = settingsFrameLayout(AspectRatioClass.STANDARD, 444.dp, 333.dp, SettingsSection.THEME, railFocused = true, hasParent = false)

        assertTrue(rows.titleNamesSection)
        assertFalse(rows.crumbVisible)
        assertFalse(rail.titleNamesSection)
    }

    @Test
    fun `a short wide screen keeps the rail and names a sub-page beside it`() {
        val subPage = settingsFrameLayout(AspectRatioClass.WIDE, 692.dp, 389.dp, SettingsSection.THEME, railFocused = false, hasParent = true)

        assertTrue(subPage.short)
        assertTrue(subPage.railVisible)
        assertFalse(subPage.titleNamesSection)
        assertTrue(subPage.crumbVisible)
    }

    @Test
    fun `a tall enough one-pane screen keeps its title and its breadcrumb`() {
        val square = settingsFrameLayout(AspectRatioClass.STANDARD, 620.dp, 620.dp, SettingsSection.THEME, railFocused = false, hasParent = false)

        assertFalse(square.short)
        assertFalse(square.titleNamesSection)
        assertTrue(square.crumbVisible)
    }
}
