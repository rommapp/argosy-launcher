package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.TilePickerEntry
import com.nendo.argosy.ui.gamesview.GamesViewConfirm
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import com.nendo.argosy.ui.screens.home.delegates.HomeNavigationDelegate
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVerticalInputTest {

    private val sectionChange = InputResult.handled(SoundType.SECTION_CHANGE)
    private val boundary = InputResult.handled(SoundType.BOUNDARY)

    private fun platform(slug: String) =
        HomePlatformUi(id = 1, slug = slug, name = slug, shortName = slug, displayName = slug, logoPath = null)

    @Test
    fun `up from the covers focuses the section list without changing section`() {
        val fixture = Fixture()

        assertEquals(sectionChange, fixture.handler().onUp())

        assertEquals(CarouselFocusRow.SECTIONS, fixture.state.value.carouselRow)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `left and right on the section list change section and leave the covers alone`() {
        val fixture = Fixture(HomeUiState(carouselRow = CarouselFocusRow.SECTIONS))
        val handler = fixture.handler()

        assertEquals(sectionChange, handler.onRight())
        assertEquals(2, fixture.row)
        assertEquals(sectionChange, handler.onLeft())
        assertEquals(1, fixture.row)

        verify(exactly = 0) { fixture.actions.nextGame() }
        verify(exactly = 0) { fixture.actions.previousGame() }
    }

    @Test
    fun `down and confirm on the section list both return to the covers`() {
        listOf<(HomeInputHandler) -> InputResult>({ it.onDown() }, { it.onConfirm() }).forEach { press ->
            val fixture = Fixture(HomeUiState(carouselRow = CarouselFocusRow.SECTIONS))

            assertEquals(sectionChange, press(fixture.handler()))

            assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
            assertEquals(1, fixture.row)
            verify(exactly = 0) { fixture.actions.activateGame(any()) }
        }
    }

    @Test
    fun `back on the section list returns to the covers before anything else`() {
        val fixture = Fixture(HomeUiState(carouselRow = CarouselFocusRow.SECTIONS))

        assertEquals(sectionChange, fixture.handler().onBack())

        assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
        verify(exactly = 0) { fixture.actions.scrollToFirst() }
    }

    @Test
    fun `with a second screen back goes to the dock, or nowhere without one, and never opens the drawer`() {
        var toggles = 0
        val withDock = Fixture(dockAvailable = true)
        assertEquals(sectionChange, withDock.handler(onDrawerToggle = { toggles++ }).onBack())
        assertEquals(true, withDock.state.value.appBarFocused)

        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.CUSTOM_GRID).forEach { layout ->
            val dockElsewhere = Fixture(HomeUiState(layoutKind = layout), dockOnPresentation = true)
            assertEquals(InputResult.UNHANDLED, dockElsewhere.handler(onDrawerToggle = { toggles++ }).onBack())
        }

        assertEquals(0, toggles)
    }

    @Test
    fun `back returns to the start of Home, then opens the drawer`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID, HomeLayoutKind.COLUMNS).forEach { layout ->
            var toggles = 0
            val fixture = Fixture(HomeUiState(layoutKind = layout))
            val handler = fixture.handler(onDrawerToggle = { toggles++ })
            every { fixture.actions.scrollToFirst() } returns true
            every { fixture.actions.resetColumnsFocus() } returns true

            handler.onBack()
            assertEquals("$layout", 0, toggles)

            every { fixture.actions.scrollToFirst() } returns false
            every { fixture.actions.resetColumnsFocus() } returns false
            assertEquals(InputResult.HANDLED, handler.onBack())

            assertEquals("$layout", 1, toggles)
        }
    }

    @Test
    fun `left and right on the covers step games and stop at an end without falling through`() {
        val fixture = Fixture()
        every { fixture.actions.nextGame() } returns true
        every { fixture.actions.previousGame() } returns false
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onRight())
        assertEquals(boundary, handler.onLeft())
        assertEquals(1, fixture.row)
    }

    @Test
    fun `the rows loop on a fresh press and stop when looping is off`() {
        val looping = Fixture()
        assertEquals(sectionChange, looping.handler(MenuWrapMode.AUTO).onDown())
        assertEquals(CarouselFocusRow.SECTIONS, looping.state.value.carouselRow)

        val wrapsUp = Fixture(HomeUiState(carouselRow = CarouselFocusRow.SECTIONS))
        assertEquals(sectionChange, wrapsUp.handler(MenuWrapMode.AUTO).onUp())
        assertEquals(CarouselFocusRow.COVERS, wrapsUp.state.value.carouselRow)

        val stopped = Fixture()
        assertEquals(boundary, stopped.handler(MenuWrapMode.OFF).onDown())
        assertEquals(CarouselFocusRow.COVERS, stopped.state.value.carouselRow)
        assertEquals(1, stopped.row)
    }

    @Test
    fun `select and a held confirm on the section list act on no game`() {
        val game = mockk<HomeGameUi>(relaxed = true)
        val fixture = Fixture(HomeUiState(recentGames = listOf(game), carouselRow = CarouselFocusRow.SECTIONS))
        every { fixture.actions.pressSelect(any()) } answers { firstArg<() -> Unit>().invoke() }
        val handler = fixture.handler()

        assertTrue(handler.onSelect().handled)
        assertTrue(handler.onLongConfirm().handled)
        assertTrue(handler.onTouchLongPress().handled)

        verify(exactly = 0) { fixture.actions.toggleGameMenu() }
        verify(exactly = 0) { fixture.actions.activateGame(any()) }
    }

    @Test
    fun `down from the covers focuses a drawn dock without changing section`() {
        listOf(0, 1).forEach { platform ->
            val fixture = Fixture(
                HomeUiState(platforms = listOf(mockk(), mockk()), currentRow = HomeRow.Platform(platform)),
                dockAvailable = true
            )

            assertEquals(sectionChange, fixture.handler().onDown())
            assertTrue(fixture.state.value.appBarFocused)
            assertEquals(1, fixture.row)
        }
    }

    @Test
    fun `with a drawn dock the three rows are walked in order and section and game hold`() {
        val selected = HomeUiState(
            platforms = listOf(mockk(), mockk()), currentRow = HomeRow.Platform(0), focusedGameIndex = 3
        )
        val fixture = Fixture(selected, dockAvailable = true)
        val handler = fixture.handler(MenuWrapMode.OFF)

        assertEquals(sectionChange, handler.onDown())
        assertTrue(fixture.state.value.appBarFocused)
        assertEquals(boundary, handler.onDown())
        assertEquals(sectionChange, handler.onUp())
        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
        assertEquals(sectionChange, handler.onUp())
        assertEquals(CarouselFocusRow.SECTIONS, fixture.state.value.carouselRow)
        assertEquals(boundary, handler.onUp())
        assertEquals(selected.currentRow, fixture.state.value.currentRow)
        assertEquals(selected.focusedGameIndex, fixture.state.value.focusedGameIndex)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `down from a drawn dock loops to the section list`() {
        val fixture = Fixture(HomeUiState(appBarFocused = true), dockAvailable = true)

        assertEquals(sectionChange, fixture.handler(MenuWrapMode.AUTO).onDown())

        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(CarouselFocusRow.SECTIONS, fixture.state.value.carouselRow)
    }

    @Test
    fun `dual screen triggers wrap tabs regardless of quick navigation and bumpers do not`() {
        for (quickNavigation in listOf(true, false)) {
            val fixture = Fixture(
                HomeUiState(platforms = listOf(platform("snes"), platform("gba")), currentRow = HomeRow.Platform(1)),
                dockAvailable = true
            )
            val navigation = HomeNavigationDelegate(mockk(), mockk())
            every { fixture.actions.quickNavigation() } returns quickNavigation
            every { fixture.actions.nextRow() } answers {
                val next = requireNotNull(navigation.nextRow(fixture.state.value))
                fixture.state.update { it.copy(currentRow = next.first, focusedGameIndex = next.second) }
            }
            val handler = fixture.handler()

            assertFalse(handler.onNextSection().handled)
            assertEquals(HomeRow.Platform(1), fixture.state.value.currentRow)
            val result = handler.onNextTrigger()

            assertEquals(sectionChange, result)
            assertEquals(HomeRow.Platform(0), fixture.state.value.currentRow)
            assertFalse(fixture.state.value.appBarFocused)
        }
    }

    @Test
    fun `with the dock on the second screen, down never focuses the dock`() {
        val fixture = Fixture(
            HomeUiState(platforms = listOf(mockk(), mockk()), currentRow = HomeRow.Platform(1)),
            dockOnPresentation = true
        )

        assertEquals(sectionChange, fixture.handler().onDown())
        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(CarouselFocusRow.SECTIONS, fixture.state.value.carouselRow)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `with the dock on the second screen, triggers keep moving tabs and bumpers do not`() {
        val fixture = Fixture(
            HomeUiState(platforms = listOf(platform("snes"), platform("gba")), currentRow = HomeRow.Platform(1)),
            dockOnPresentation = true
        )
        val navigation = HomeNavigationDelegate(mockk(), mockk())
        every { fixture.actions.quickNavigation() } returns false
        every { fixture.actions.nextRow() } answers {
            val next = requireNotNull(navigation.nextRow(fixture.state.value))
            fixture.state.update { it.copy(currentRow = next.first, focusedGameIndex = next.second) }
        }
        val handler = fixture.handler()

        assertFalse(handler.onNextSection().handled)
        assertEquals(HomeRow.Platform(1), fixture.state.value.currentRow)
        assertEquals(sectionChange, handler.onNextTrigger())
        assertEquals(HomeRow.Platform(0), fixture.state.value.currentRow)
        assertFalse(fixture.state.value.appBarFocused)
    }

    @Test
    fun `with the dock on the second screen, the games layout stops at its last line`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID), dockOnPresentation = true)
        every { fixture.actions.moveGames(GamesViewDirection.DOWN) } returns false
        val handler = fixture.handler()

        assertEquals(boundary, handler.onDown())
        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `a focused dock that is not drawn keeps its boundary and release behavior`() {
        val fixture = Fixture(HomeUiState(appBarFocused = true))
        val handler = fixture.handler()

        assertEquals(boundary, handler.onDown())
        assertTrue(fixture.state.value.appBarFocused)
        assertEquals(sectionChange, handler.onUp())
        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `an open game menu swallows up and down and never moves the focus rows`() {
        val fixture = Fixture(HomeUiState(showGameMenu = true))
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onDown())
        assertEquals(InputResult.HANDLED, handler.onUp())
        assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `the games layout moves through the navigator and its edges never change the door`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID))
        every { fixture.actions.moveGames(GamesViewDirection.RIGHT) } returns true
        every { fixture.actions.moveGames(GamesViewDirection.LEFT) } returns false
        every { fixture.actions.moveGames(GamesViewDirection.DOWN) } returns false
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onRight())
        assertEquals(boundary, handler.onLeft())
        assertEquals(boundary, handler.onDown())
        assertEquals(1, fixture.row)
    }

    @Test
    fun `left and right on the games switcher cycle the doors and confirm steps to the next`() {
        val onSwitcher = HomeUiState(
            layoutKind = HomeLayoutKind.AUTO_GRID,
            gamesFocus = GamesViewFocus(GamesViewRegion.SWITCHER)
        )
        val fixture = Fixture(onSwitcher)
        every { fixture.actions.confirmGames() } returns GamesViewConfirm.SWITCHER
        val handler = fixture.handler()

        assertEquals(sectionChange, handler.onRight())
        assertEquals(2, fixture.row)
        assertEquals(sectionChange, handler.onLeft())
        assertEquals(1, fixture.row)
        assertEquals(sectionChange, handler.onConfirm())
        assertEquals(2, fixture.row)
        verify(exactly = 0) { fixture.actions.moveGames(any()) }
        verify(exactly = 0) { fixture.actions.activateGame(any()) }
    }

    @Test
    fun `confirm, select and a hold off the games never reach a game`() {
        val onJumpList = HomeUiState(
            layoutKind = HomeLayoutKind.AUTO_GRID,
            gamesFocus = GamesViewFocus(GamesViewRegion.JUMP_LIST)
        )
        val fixture = Fixture(onJumpList)
        every { fixture.actions.confirmGames() } returns GamesViewConfirm.CONSUMED
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onConfirm())
        assertEquals(InputResult.HANDLED, handler.onLongConfirm())
        verify(exactly = 0) { fixture.actions.toggleGameMenu() }
        verify(exactly = 0) { fixture.actions.activateGame(any()) }
    }

    @Test
    fun `back returns focus to the games before anything else`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID))
        every { fixture.actions.backGames() } returns true

        assertEquals(InputResult.HANDLED, fixture.handler().onBack())

        verify(exactly = 0) { fixture.actions.scrollToFirst() }
    }

    @Test
    fun `a trigger that does not move doors jumps a group on the games layout`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID))
        every { fixture.actions.quickNavigation() } returns false
        every { fixture.actions.jumpGamesGroup(1) } returns true
        every { fixture.actions.jumpGamesGroup(-1) } returns false
        val handler = fixture.handler()

        assertEquals(sectionChange, handler.onNextTrigger())
        assertEquals(boundary, handler.onPrevTrigger())
        assertEquals(1, fixture.row)
    }

    @Test
    fun `dual screen games layout boundaries enter dock without changing tabs`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID), dockAvailable = true)
        every { fixture.actions.moveGames(any()) } returns false
        val handler = fixture.handler()

        assertEquals(boundary, handler.onUp())
        assertFalse(fixture.state.value.appBarFocused)
        assertEquals(sectionChange, handler.onDown())
        assertTrue(fixture.state.value.appBarFocused)
        assertEquals(1, fixture.row)
    }

    @Test
    fun `custom grid moves its own selection`() {
        val fixture = Fixture(HomeUiState(layoutKind = HomeLayoutKind.CUSTOM_GRID))
        var cellRow = 1
        every { fixture.actions.moveCustomGridFocus(GridDirection2D.UP) } answers {
            cellRow -= 1
            true
        }
        every { fixture.actions.moveCustomGridFocus(GridDirection2D.DOWN) } answers {
            cellRow += 1
            true
        }
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onUp())
        assertEquals(0, cellRow)
        assertEquals(InputResult.HANDLED, handler.onDown())
        assertEquals(1, cellRow)
        assertEquals(1, fixture.row)
        assertEquals(CarouselFocusRow.COVERS, fixture.state.value.carouselRow)
    }

    @Test
    fun `up and down leave the grid alone while the add tile prompt is open`() {
        val fixture = Fixture(
            HomeUiState(
                layoutKind = HomeLayoutKind.CUSTOM_GRID,
                customGrid = CustomGridState(
                    pendingAdd = TilePickerEntry(target = HomeTileTargetRef.Game(5L), title = "Game", subtitle = "")
                )
            )
        )
        val handler = fixture.handler()

        assertEquals(InputResult.HANDLED, handler.onUp())
        assertEquals(InputResult.HANDLED, handler.onDown())

        verify(exactly = 0) { fixture.actions.moveCustomGridFocus(any()) }
    }

    private class Fixture(
        initialState: HomeUiState = HomeUiState(),
        dockAvailable: Boolean = false,
        dockOnPresentation: Boolean = false
    ) {
        val state = MutableStateFlow(initialState)
        val actions = mockk<HomeInputActions>(relaxed = true)
        var row = 1

        init {
            every { actions.uiState } returns state
            every { actions.appBarIsDrawn() } returns dockAvailable
            every { actions.rowsFollowTriggers() } returns (dockAvailable || dockOnPresentation)
            every { actions.previousRow() } answers { row -= 1 }
            every { actions.nextRow() } answers { row += 1 }
            every { actions.setCarouselRow(any()) } answers {
                val target = firstArg<CarouselFocusRow>()
                state.update { it.copy(carouselRow = target) }
            }
            every { actions.focusAppBar() } answers {
                if (dockAvailable) state.update { it.copy(appBarFocused = true) }
                dockAvailable
            }
            every { actions.releaseAppBar() } answers {
                state.update { it.copy(appBarFocused = false) }
            }
        }

        fun handler(wrap: MenuWrapMode = MenuWrapMode.HARD_STOP, onDrawerToggle: () -> Unit = {}) = HomeInputHandler(
            actions = actions,
            isDefaultView = true,
            onGameSelect = {},
            onNavigateToDefault = {},
            onDrawerToggle = onDrawerToggle,
            wrapMode = { wrap }
        )
    }
}
