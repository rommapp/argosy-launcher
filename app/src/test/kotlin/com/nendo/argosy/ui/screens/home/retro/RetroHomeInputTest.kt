package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.DrawerItem
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.RetroBarFocus
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroHomeInputTest {

    private val sectionChange = InputResult.handled(SoundType.SECTION_CHANGE)
    private val boundary = InputResult.handled(SoundType.BOUNDARY)
    private val fromHome = InputResult.handled(SoundType.TOGGLE)

    private inner class Fixture(
        games: Int = 40,
        focused: Int = 0,
        row: CarouselFocusRow = CarouselFocusRow.COVERS,
        quickNavigation: Boolean = false
    ) {
        val opened = mutableListOf<String>()
        val moves = mutableListOf<Int>()
        val bar = RetroBarFocus()
        val state = MutableStateFlow(
            HomeUiState(
                layoutKind = HomeLayoutKind.RETRO,
                currentRow = HomeRow.Steam,
                steamGames = List(games) { game(it) },
                focusedGameIndex = focused,
                carouselRow = row
            )
        )
        val home = mockk<InputHandler>().also {
            every { it.onUp() } returns fromHome
            every { it.onDown() } returns fromHome
            every { it.onLeft() } returns fromHome
            every { it.onRight() } returns fromHome
            every { it.onConfirm() } returns fromHome
            every { it.onBack() } returns fromHome
            every { it.onMenu() } returns fromHome
            every { it.onContextMenu() } returns fromHome
            every { it.onPrevTrigger() } returns fromHome
            every { it.onNextTrigger() } returns fromHome
        }
        val actions = mockk<HomeInputActions>(relaxed = true).also {
            every { it.uiState } returns state
            every { it.quickNavigation() } returns quickNavigation
            every { it.rowsFollowTriggers() } returns false
            every { it.appBarIsDrawn() } returns false
        }
        private val pages = AppPages(
            items = listOf(Screen.Home.route, Screen.Social.route, Screen.Library.route).map { DrawerItem(it, 0) },
            open = { opened += it },
            openQuickPanel = { opened += "panel" }
        )
        var drawerOpens = false
        val input = RetroHomeInput(home, actions, bar, { moves += it }, { drawerOpens }) { pages }
    }

    private fun game(index: Int) = mockk<HomeGameUi>(relaxed = true).also {
        every { it.title } returns "${'A' + index / 10} $index"
        every { it.sortTitle } returns "${'A' + index / 10} $index"
    }

    @Test
    fun `up from the platforms reaches the top bar on Home, and down leaves it`() {
        val fixture = Fixture(row = CarouselFocusRow.SECTIONS)

        assertEquals(sectionChange, fixture.input.onUp())
        assertEquals(0, fixture.bar.slot.value)
        assertEquals(boundary, fixture.input.onUp())
        assertEquals(sectionChange, fixture.input.onDown())
        assertNull(fixture.bar.slot.value)
        verify(exactly = 0) { fixture.home.onUp() }
    }

    @Test
    fun `up from the games is Home's own`() {
        val fixture = Fixture()

        assertEquals(fromHome, fixture.input.onUp())
        assertNull(fixture.bar.slot.value)
    }

    @Test
    fun `the top bar steps through the pages to the clock and stops there`() {
        val fixture = Fixture()
        fixture.bar.focus(0)

        assertEquals(boundary, fixture.input.onLeft())
        repeat(3) { assertEquals(InputResult.HANDLED, fixture.input.onRight()) }
        assertEquals(3, fixture.bar.slot.value)
        assertEquals(boundary, fixture.input.onRight())
    }

    @Test
    fun `confirm on the top bar opens the page, stays for Home, and opens the quick panel on the clock`() {
        listOf(0 to emptyList(), 2 to listOf(Screen.Library.route), 3 to listOf("panel")).forEach { (slot, expected) ->
            val fixture = Fixture()
            fixture.bar.focus(slot)

            fixture.input.onConfirm()

            assertEquals(expected, fixture.opened)
            assertNull(fixture.bar.slot.value)
            verify(exactly = 0) { fixture.home.onConfirm() }
        }
    }

    @Test
    fun `game buttons do nothing while the top bar has focus`() {
        val fixture = Fixture()
        fixture.bar.focus(1)

        assertEquals(boundary, fixture.input.onContextMenu())
        verify(exactly = 0) { fixture.home.onContextMenu() }
    }

    @Test
    fun `back leaves the top bar before anything else, and the menu button still opens the menu`() {
        val fixture = Fixture()
        fixture.bar.focus(1)

        assertEquals(sectionChange, fixture.input.onBack())
        verify(exactly = 0) { fixture.home.onBack() }

        fixture.bar.focus(1)
        assertEquals(fromHome, fixture.input.onMenu())
        assertNull(fixture.bar.slot.value)
    }

    @Test
    fun `a row of six games goes round and a shorter one doesn't`() {
        val last = Fixture(games = 6, focused = 5)
        last.input.onRight()
        val first = Fixture(games = 6, focused = 0)
        first.input.onLeft()
        val short = Fixture(games = 5, focused = 4)
        short.input.onRight()

        assertEquals(listOf(0), last.moves)
        assertEquals(listOf(5), first.moves)
        assertEquals(emptyList<Int>(), short.moves)
        verify { short.home.onRight() }
    }

    @Test
    fun `a swipe moves the games even while the platforms or the top bar have focus`() {
        val fixture = Fixture(row = CarouselFocusRow.SECTIONS)
        every { fixture.actions.setCarouselRow(any()) } answers {
            fixture.state.value = fixture.state.value.copy(carouselRow = firstArg())
        }
        fixture.bar.focus(1)
        every { fixture.home.onRight() } answers {
            assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
            fromHome
        }

        fixture.input.swipeGames(1)

        assertNull(fixture.bar.slot.value)
        verify(exactly = 1) { fixture.home.onRight() }
    }

    @Test
    fun `a menu over the row keeps the row where it is`() {
        val fixture = Fixture(games = 6, focused = 5)
        fixture.state.value = fixture.state.value.copy(showGameMenu = true)

        assertEquals(fromHome, fixture.input.onRight())
        assertEquals(emptyList<Int>(), fixture.moves)
    }

    @Test
    fun `the triggers jump to the first game of the next letter`() {
        val fixture = Fixture(focused = 12)

        assertEquals(sectionChange, fixture.input.onNextTrigger())
        assertEquals(sectionChange, fixture.input.onPrevTrigger())
        assertEquals(listOf(20, 0), fixture.moves)
    }

    @Test
    fun `the triggers stay put in a short row and change platforms with Quick Navigation`() {
        val short = Fixture(games = 20)
        assertEquals(boundary, short.input.onNextTrigger())
        assertEquals(emptyList<Int>(), short.moves)

        val quick = Fixture(quickNavigation = true)
        assertEquals(fromHome, quick.input.onNextTrigger())
        assertEquals(emptyList<Int>(), quick.moves)
    }

    @Test
    fun `down on a game opens the drawer`() {
        val fixture = Fixture()
        fixture.drawerOpens = true

        assertEquals(InputResult.handled(SoundType.OPEN_MODAL), fixture.input.onDown())
        verify(exactly = 0) { fixture.home.onDown() }
    }

    @Test
    fun `down where the drawer has nothing goes to the dock, or nowhere without one`() {
        val fixture = Fixture()

        assertEquals(boundary, fixture.input.onDown())

        every { fixture.actions.appBarIsDrawn() } returns true
        assertEquals(fromHome, fixture.input.onDown())
    }
}
