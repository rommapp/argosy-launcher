package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.input.GamepadEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputTourInputHandlerTest {

    private class FakeSettings : InputTourSettings {
        val icons = mutableListOf<String>()
        val panelWrites = mutableListOf<Boolean>()
        var accessibilityOpened = 0
        var serviceRefreshes = 0

        override fun writeButtonIcons(icons: String) {
            this.icons += icons
        }

        override fun writeQuickPanelInEmulators(enabled: Boolean) {
            panelWrites += enabled
        }

        override fun openAccessibilitySettings() {
            accessibilityOpened++
        }

        override fun refreshAccessibilityService() {
            serviceRefreshes++
        }
    }

    private val settings = FakeSettings()
    private val exits = mutableListOf<String>()
    private val tour = InputTourController(settings)
    private val handler = InputTourInputHandler(
        tour = tour,
        onFinish = { exits += "done" },
        onOpenControls = { exits += "controls" }
    )

    private val state get() = tour.state.value

    private fun showCard(card: TourCard) {
        tour.showCard(card.ordinal)
    }

    private fun game(id: Long, title: String) = TourGame(id, title, "SNES", coverPath = null, playMinutes = 0, backgroundPath = null)

    private val sampleLibrary = TourLibrary(
        sections = (0 until 5).map { index ->
            TourSection(labelRes = null, name = "Row $index", games = listOf(game(index.toLong(), "Game $index")))
        },
        games = listOf(
            "Alpha", "Axiom", "Banjo", "Bravo", "Castle", "Chrono", "Delta", "Echo", "Fable", "Frogger",
            "Gamma", "Ico", "Kirby", "Lumines", "Metroid", "Mother", "Okami", "Sonic", "Star Fox", "Tetris"
        ).mapIndexed { index, title -> game(100L + index, title) }
    )

    private fun sync(quickNavigation: Boolean = true, quickPanelInEmulators: Boolean = false) {
        tour.syncSettings(
            ControlsGuideState(quickNavigation = quickNavigation),
            ControllerProfile.ICONS_POSITION,
            quickPanelInEmulators
        )
    }

    @Test
    fun `the tour opens on the intro card with Next as its only control`() {
        assertEquals(TourCard.INTRO, state.card)
        assertEquals(listOf(TourFocus.NEXT), state.focusables)
        assertEquals(SoundType.BOUNDARY, handler.onLeft().soundOverride)
        assertEquals(SoundType.BOUNDARY, handler.onUp().soundOverride)
        assertEquals(TourFocus.NEXT, state.focus)
    }

    @Test
    fun `reopening the tour returns to the intro card and the Everywhere view`() {
        showCard(TourCard.FACE_BUTTONS)
        tour.chooseView(TOUR_VIEWS.indexOf(GameButtonView.LIBRARY))
        tour.open(sampleLibrary)
        assertEquals(TourCard.INTRO, state.card)
        assertNull(state.guide.view)
        assertEquals(sampleLibrary, state.library)
    }

    @Test
    fun `a lit button on the gamepad jumps from the intro to its card`() {
        handler.onNextSection()
        assertEquals(TourCard.SHOULDERS, state.card)
        tour.open(sampleLibrary)
        handler.onPrevTrigger()
        assertEquals(TourCard.TRIGGERS, state.card)
        tour.open(sampleLibrary)
        handler.onLeftStickClick()
        assertEquals(TourCard.QUICK_MENU, state.card)
        tour.open(sampleLibrary)
        handler.onRightStickClick()
        assertEquals(TourCard.QUICK_PANEL, state.card)
        tour.open(sampleLibrary)
        handler.onContextMenu()
        assertEquals(TourCard.FACE_BUTTONS, state.card)
        assertEquals(TourFocus.NEXT, state.focus)
    }

    @Test
    fun `A on the intro still runs Next and B still stays`() {
        handler.onConfirm()
        assertEquals(TourCard.FACE_BUTTONS, state.card)
        tour.open(sampleLibrary)
        handler.onBack()
        assertEquals(TourCard.INTRO, state.card)
    }

    @Test
    fun `a tap on a lit button of the intro drawing jumps to its card`() {
        tour.tapPad(InputButton.B)
        assertEquals(TourCard.FACE_BUTTONS, state.card)
        tour.open(sampleLibrary)
        tour.tapPad(InputButton.RT)
        assertEquals(TourCard.TRIGGERS, state.card)
        tour.open(sampleLibrary)
        tour.tapPad(InputButton.SELECT)
        assertEquals(TourCard.INTRO, state.card)
    }

    @Test
    fun `a tap on the drawing of a later card presses it`() {
        tour.open(sampleLibrary)
        sync(quickNavigation = false)
        showCard(TourCard.SHOULDERS)
        val start = state.section
        tour.tapPad(InputButton.RB)
        assertEquals(TourCard.SHOULDERS, state.card)
        assertEquals(start + 1, state.section)
        assertEquals(InputButton.RB, state.pulse?.button)
    }

    @Test
    fun `an empty library leaves every demo still`() {
        tour.open(TourLibrary())
        sync(quickNavigation = false)
        showCard(TourCard.SHOULDERS)
        handler.onNextSection()
        assertEquals(0, state.section)
        showCard(TourCard.TRIGGERS)
        handler.onNextTrigger()
        assertEquals(0, state.listRow)
        sync(quickNavigation = true)
        showCard(TourCard.SHOULDERS)
        handler.onNextSection()
        assertEquals(0, state.listRow)
    }

    @Test
    fun `a library offered after opening replaces the empty one and restarts the demos`() {
        tour.open(TourLibrary())
        tour.offerLibrary(sampleLibrary)
        assertEquals(sampleLibrary, state.library)
        assertEquals(2, state.section)
        assertEquals(sampleLibrary.games.size / 2, state.listRow)
    }

    @Test
    fun `the section strip opens on its middle section so the shoulders can step both ways`() {
        tour.open(sampleLibrary)
        sync(quickNavigation = false)
        showCard(TourCard.SHOULDERS)
        assertEquals(2, state.section)
        handler.onPrevSection()
        assertEquals(1, state.section)
        tour.open(sampleLibrary.copy(sections = sampleLibrary.sections.take(4)))
        assertEquals(1, state.section)
    }

    @Test
    fun `B on the intro card stays there`() {
        val result = handler.onBack()
        assertEquals(TourCard.INTRO, state.card)
        assertEquals(SoundType.BOUNDARY, result.soundOverride)
        assertTrue(result.handled)
        assertEquals(emptyList<String>(), exits)
    }

    @Test
    fun `B on Face Buttons goes back to the intro`() {
        showCard(TourCard.FACE_BUTTONS)
        val result = handler.onBack()
        assertEquals(TourCard.INTRO, state.card)
        assertEquals(null, result.soundOverride)
        assertEquals(emptyList<String>(), exits)
    }

    @Test
    fun `B on the third card goes back one card`() {
        showCard(TourCard.TRIGGERS)
        handler.onBack()
        assertEquals(TourCard.SHOULDERS, state.card)
        assertEquals(TourFocus.NEXT, state.focus)
    }

    @Test
    fun `A on Next walks the cards in order`() {
        val seen = mutableListOf(state.card)
        repeat(TourCard.entries.size - 1) {
            handler.onConfirm()
            seen += state.card
        }
        assertEquals(TourCard.entries, seen)
        assertEquals(emptyList<String>(), exits)
    }

    @Test
    fun `A on Back in the footer goes back a card`() {
        showCard(TourCard.TRIGGERS)
        handler.onLeft()
        assertEquals(TourFocus.BACK, state.focus)
        handler.onConfirm()
        assertEquals(TourCard.SHOULDERS, state.card)
    }

    @Test
    fun `A on Done on Quick Panel dismisses the tour`() {
        showCard(TourCard.QUICK_PANEL)
        assertEquals(TourFocus.NEXT, state.focus)
        handler.onConfirm()
        assertEquals(listOf("done"), exits)
    }

    @Test
    fun `A on Controls on Quick Panel opens the Controls page`() {
        showCard(TourCard.QUICK_PANEL)
        handler.onLeft()
        assertEquals(TourFocus.CONTROLS, state.focus)
        handler.onConfirm()
        assertEquals(listOf("controls"), exits)
    }

    @Test
    fun `no card before Quick Panel offers Controls`() {
        TourCard.entries.filter { it != TourCard.QUICK_PANEL }.forEach { card ->
            assertTrue(TourFocus.CONTROLS !in InputTourState(card = card).footer)
        }
    }

    @Test
    fun `Up and Down move between the icon pill, the view pill and the footer on Face Buttons`() {
        showCard(TourCard.FACE_BUTTONS)
        handler.onUp()
        assertEquals(TourFocus.VIEW, state.focus)
        handler.onUp()
        assertEquals(TourFocus.ICONS, state.focus)
        assertEquals(SoundType.BOUNDARY, handler.onUp().soundOverride)
        handler.onDown()
        assertEquals(TourFocus.VIEW, state.focus)
        handler.onDown()
        assertEquals(TourFocus.NEXT, state.focus)
        assertEquals(SoundType.BOUNDARY, handler.onDown().soundOverride)
    }

    @Test
    fun `the icon pill on Face Buttons writes the real setting and stops at both ends`() {
        sync()
        showCard(TourCard.FACE_BUTTONS)
        handler.onUp()
        handler.onUp()
        assertEquals(TourFocus.ICONS, state.focus)

        assertEquals(SoundType.BOUNDARY, handler.onLeft().soundOverride)
        assertEquals(emptyList<String>(), settings.icons)

        handler.onRight()
        handler.onRight()
        assertEquals(listOf(ControllerProfile.ICONS_LETTERS, ControllerProfile.ICONS_SHAPES), settings.icons)
        assertEquals(ControllerProfile.ICONS_SHAPES, state.buttonIcons)

        assertEquals(SoundType.BOUNDARY, handler.onRight().soundOverride)
        assertEquals(2, settings.icons.size)
        assertEquals(TourFocus.ICONS, state.focus)
    }

    @Test
    fun `A on a pill does nothing`() {
        showCard(TourCard.FACE_BUTTONS)
        handler.onUp()
        val result = handler.onConfirm()
        assertEquals(SoundType.SILENT, result.soundOverride)
        assertEquals(TourCard.FACE_BUTTONS, state.card)
        assertEquals(emptyList<String>(), exits)
    }

    @Test
    fun `the view pill switches the table the callouts read and writes nothing`() {
        sync()
        showCard(TourCard.FACE_BUTTONS)
        handler.onUp()
        assertEquals(TourFocus.VIEW, state.focus)
        assertNull(state.guide.view)
        assertEquals(SoundType.BOUNDARY, handler.onLeft().soundOverride)

        handler.onRight()
        assertEquals(GameButtonView.HOME, state.guide.view)
        handler.onRight()
        handler.onRight()
        assertEquals(GameButtonView.COLLECTIONS, state.guide.view)
        assertEquals(SoundType.BOUNDARY, handler.onRight().soundOverride)

        assertEquals(emptyList<String>(), settings.icons)
        assertEquals(emptyList<Boolean>(), settings.panelWrites)
    }

    @Test
    fun `a settings update keeps the view the tour chose`() {
        showCard(TourCard.FACE_BUTTONS)
        tour.chooseView(TOUR_VIEWS.indexOf(GameButtonView.HOME))
        sync(quickNavigation = false)
        assertEquals(GameButtonView.HOME, state.guide.view)
        assertFalse(state.guide.quickNavigation)
    }

    @Test
    fun `Up and Down move between the toggle row and the footer on Quick Panel`() {
        showCard(TourCard.QUICK_PANEL)
        handler.onUp()
        assertEquals(TourFocus.PANEL_TOGGLE, state.focus)
        assertEquals(SoundType.BOUNDARY, handler.onUp().soundOverride)
        assertEquals(SoundType.BOUNDARY, handler.onLeft().soundOverride)
        handler.onDown()
        assertEquals(TourFocus.NEXT, state.focus)
    }

    @Test
    fun `A on the toggle row flips Quick Panel in Other Emulators`() {
        sync(quickPanelInEmulators = false)
        tour.syncAccessibilityService(true)
        showCard(TourCard.QUICK_PANEL)
        handler.onUp()

        val on = handler.onConfirm()
        assertTrue(state.quickPanelInEmulators)
        assertEquals(SoundType.TOGGLE, on.soundOverride)
        handler.onConfirm()
        assertFalse(state.quickPanelInEmulators)

        assertEquals(listOf(true, false), settings.panelWrites)
        assertEquals(0, settings.accessibilityOpened)
        assertEquals(TourCard.QUICK_PANEL, state.card)
        assertEquals(emptyList<String>(), exits)
    }

    @Test
    fun `turning the row on with the service off shows the service line, and A then opens the system screen`() {
        sync(quickPanelInEmulators = false)
        tour.syncAccessibilityService(false)
        showCard(TourCard.QUICK_PANEL)
        handler.onUp()

        assertFalse(state.panelServiceOff)
        handler.onConfirm()
        assertTrue(state.quickPanelInEmulators)
        assertTrue(state.panelServiceOff)

        handler.onConfirm()
        assertEquals(1, settings.accessibilityOpened)
        assertEquals(listOf(true), settings.panelWrites)
        assertTrue(state.quickPanelInEmulators)
    }

    @Test
    fun `the service line clears once the service is back on`() {
        sync(quickPanelInEmulators = true)
        tour.syncAccessibilityService(false)
        assertTrue(state.panelServiceOff)
        tour.syncAccessibilityService(true)
        assertFalse(state.panelServiceOff)
    }

    @Test
    fun `a tap on the row from the footer flips the setting and moves focus onto the row`() {
        sync(quickPanelInEmulators = false)
        tour.syncAccessibilityService(true)
        showCard(TourCard.QUICK_PANEL)
        assertEquals(TourFocus.NEXT, state.focus)

        assertEquals(true, tour.togglePanelInEmulators())
        assertEquals(TourFocus.PANEL_TOGGLE, state.focus)
        assertEquals(listOf(true), settings.panelWrites)
        handler.onDown()
        assertEquals(TourFocus.NEXT, state.focus)
    }

    @Test
    fun `a tap on the row in the warning state opens the system screen and leaves the setting on`() {
        sync(quickPanelInEmulators = true)
        tour.syncAccessibilityService(false)
        showCard(TourCard.QUICK_PANEL)

        assertNull(tour.togglePanelInEmulators())
        assertEquals(1, settings.accessibilityOpened)
        assertEquals(emptyList<Boolean>(), settings.panelWrites)
        assertTrue(state.quickPanelInEmulators)
        assertEquals(TourFocus.PANEL_TOGGLE, state.focus)
    }

    @Test
    fun `the row only answers on the Quick Panel card`() {
        showCard(TourCard.QUICK_MENU)
        assertNull(tour.togglePanelInEmulators())
        assertEquals(emptyList<Boolean>(), settings.panelWrites)
        assertEquals(0, settings.accessibilityOpened)
    }

    @Test
    fun `the row reads the player's setting`() {
        sync(quickPanelInEmulators = true)
        assertTrue(state.quickPanelInEmulators)
        sync(quickPanelInEmulators = false)
        assertFalse(state.quickPanelInEmulators)
    }

    @Test
    fun `with Quick Navigation off the shoulders step sections and the triggers jump a letter`() {
        tour.open(sampleLibrary)
        sync(quickNavigation = false)
        showCard(TourCard.SHOULDERS)
        assertEquals("Gamma", sampleLibrary.games[state.listRow].title)
        handler.onNextSection()
        assertEquals(3, state.section)
        assertEquals("Gamma", sampleLibrary.games[state.listRow].title)

        showCard(TourCard.TRIGGERS)
        handler.onNextTrigger()
        assertEquals("Ico", sampleLibrary.games[state.listRow].title)
        handler.onPrevTrigger()
        handler.onPrevTrigger()
        assertEquals("Fable", sampleLibrary.games[state.listRow].title)
        assertEquals(3, state.section)
    }

    @Test
    fun `with Quick Navigation on the shoulders step a page and the triggers step sections`() {
        tour.open(sampleLibrary)
        sync(quickNavigation = true)
        showCard(TourCard.SHOULDERS)
        val row = state.listRow
        handler.onNextSection()
        assertEquals(row + TOUR_LIST_PAGE, state.listRow)
        assertEquals(2, state.section)
        handler.onNextSection()
        assertEquals(sampleLibrary.games.lastIndex, state.listRow)

        showCard(TourCard.TRIGGERS)
        handler.onNextTrigger()
        assertEquals(3, state.section)
        assertEquals(sampleLibrary.games.lastIndex, state.listRow)
    }

    @Test
    fun `holding B pulses its hold line and B arms the hold`() {
        assertTrue(handler.armsHold(GamepadEvent.Back))
        assertFalse(handler.armsHold(GamepadEvent.Confirm))
        showCard(TourCard.FACE_BUTTONS)
        handler.onLongBack()
        assertEquals(InputButton.B, state.pulse?.button)
        assertEquals(true, state.pulse?.hold)
        assertEquals(TourCard.FACE_BUTTONS, state.card)
    }

    @Test
    fun `Select and holds on the intro stay on the intro`() {
        handler.onLongConfirm()
        handler.onLongBack()
        handler.onSelect()
        assertEquals(TourCard.INTRO, state.card)
    }

    @Test
    fun `holding A pulses its hold line without moving on`() {
        showCard(TourCard.FACE_BUTTONS)
        handler.onLongConfirm()
        assertEquals(InputButton.A, state.pulse?.button)
        assertEquals(true, state.pulse?.hold)
        assertEquals(TourCard.FACE_BUTTONS, state.card)
    }

    @Test
    fun `shoulders stop the demo loop`() {
        tour.open(sampleLibrary)
        showCard(TourCard.SHOULDERS)
        handler.onNextSection()
        assertTrue(state.touched)
        val after = state
        tour.autoStep()
        assertEquals(after, state)
    }

    @Test
    fun `every button is claimed so nothing reaches Home`() {
        listOf(
            handler.onMenu(), handler.onSelect(), handler.onLeftStickClick(), handler.onRightStickClick(),
            handler.onPrevTrigger(), handler.onNextTrigger(), handler.onContextMenu(), handler.onSecondaryAction(),
            handler.onRightStickUp(), handler.onRightStickDown(), handler.onLongSelect()
        ).forEach { assertTrue(it.handled) }
    }
}
