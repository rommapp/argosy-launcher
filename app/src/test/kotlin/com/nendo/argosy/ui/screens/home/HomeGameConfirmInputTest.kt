package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.domain.model.HomeColumnLabel
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.input.ConfirmSource
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GAME_ID = 42L

private val PLAY_ON_A = GameButtons()

private val DETAILS_ON_A = checkNotNull(
    GameButtons().withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)
        ?.withGlobal(GameButtons.A_HOLD, GameButtonAction.PLAY)
)

class HomeGameConfirmInputTest {

    private val game = HomeGameUi(
        id = GAME_ID,
        title = "Game",
        platformId = 1L,
        platformSlug = "snes",
        platformDisplayName = "Super Nintendo",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true
    )

    private val rowLayouts = mapOf(
        HomeLayoutKind.CAROUSEL to HomeUiState(recentGames = listOf(game)),
        HomeLayoutKind.AUTO_GRID to HomeUiState(layoutKind = HomeLayoutKind.AUTO_GRID, recentGames = listOf(game)),
        HomeLayoutKind.COLUMNS to HomeUiState(
            layoutKind = HomeLayoutKind.COLUMNS,
            columns = ColumnsState(
                columns = listOf(
                    HomeColumnUi(
                        id = "theme:CONTINUE",
                        label = HomeColumnLabel.Theme(HomeColumnTheme.CONTINUE),
                        items = listOf(HomeRowItem.Game(game))
                    )
                ),
                isLoaded = true
            )
        )
    )

    private val gridState = HomeUiState(
        layoutKind = HomeLayoutKind.CUSTOM_GRID,
        customGrid = CustomGridState(
            tiles = listOf(HomeTile(1L, 0, TileRect(0, 0), HomeTileTargetRef.Game(GAME_ID)))
        ),
        tileGames = mapOf(GAME_ID to game)
    )

    private class Pressed(val handler: HomeInputHandler, val actions: HomeInputActions, val details: MutableList<Long>)

    private fun pressed(
        state: HomeUiState,
        buttons: GameButtons,
        source: ConfirmSource = ConfirmSource.GAMEPAD
    ): Pressed {
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(state)
        every { actions.engageFocusedTile() } returns false
        every { actions.pressSelect(any()) } answers { firstArg<() -> Unit>().invoke() }
        val details = mutableListOf<Long>()
        val handler = HomeInputHandler(
            actions = actions,
            isDefaultView = true,
            onGameSelect = { details += it },
            onNavigateToDefault = {},
            onDrawerToggle = {},
            gameButtons = { buttons },
            confirmSource = { source }
        )
        return Pressed(handler, actions, details)
    }

    @Test
    fun `with play on A, confirm plays in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val press = pressed(state, PLAY_ON_A)

            assertTrue("$kind", press.handler.onConfirm().handled)

            verify(exactly = 1) { press.actions.activateGame(game) }
            assertEquals("$kind", emptyList<Long>(), press.details)
        }
    }

    @Test
    fun `with details on A, confirm opens details in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val press = pressed(state, DETAILS_ON_A)

            assertTrue("$kind", press.handler.onConfirm().handled)

            verify(exactly = 0) { press.actions.activateGame(any()) }
            verify(exactly = 1) { press.actions.setNavigationContext(listOf(GAME_ID)) }
            assertEquals("$kind", listOf(GAME_ID), press.details)
        }
    }

    @Test
    fun `a held gamepad confirm runs the A hold binding in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val whenPlay = pressed(state, PLAY_ON_A)
            assertTrue("$kind", whenPlay.handler.onLongConfirm().handled)
            assertEquals("$kind", listOf(GAME_ID), whenPlay.details)
            verify(exactly = 0) { whenPlay.actions.activateGame(any()) }

            val whenDetails = pressed(state, DETAILS_ON_A)
            assertTrue("$kind", whenDetails.handler.onLongConfirm().handled)
            assertEquals("$kind", emptyList<Long>(), whenDetails.details)
            verify(exactly = 1) { whenDetails.actions.activateGame(game) }

            verify(exactly = 0) { whenPlay.actions.toggleGameMenu() }
            verify(exactly = 0) { whenDetails.actions.toggleGameMenu() }
        }
    }

    @Test
    fun `a held remote confirm, a long press and select open options under either table`() {
        rowLayouts.forEach { (kind, state) ->
            listOf(PLAY_ON_A, DETAILS_ON_A).forEach { buttons ->
                val presses = listOf<(HomeInputHandler) -> Unit>(
                    { it.onLongConfirm() },
                    { it.onTouchLongPress() },
                    { it.onSelect() }
                )
                presses.forEach { press ->
                    val pressed = pressed(state, buttons, source = ConfirmSource.REMOTE)

                    press(pressed.handler)

                    verify(exactly = 1) { pressed.actions.toggleGameMenu() }
                    verify(exactly = 0) { pressed.actions.activateGame(any()) }
                    assertEquals("$kind", emptyList<Long>(), pressed.details)
                }
            }
        }
    }

    @Test
    fun `by default Y opens details and X favourites the focused game in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val y = pressed(state, PLAY_ON_A)
            assertTrue("$kind", y.handler.onSecondaryAction().handled)
            assertEquals("$kind", listOf(GAME_ID), y.details)

            val x = pressed(state, PLAY_ON_A)
            assertTrue("$kind", x.handler.onContextMenu().handled)
            verify(exactly = 1) { x.actions.toggleFavoriteGame(GAME_ID) }
            assertEquals("$kind", emptyList<Long>(), x.details)
        }
    }

    @Test
    fun `a home override binds a face button hold and arms it only on home`() {
        val buttons = checkNotNull(
            PLAY_ON_A.withOverride(GameButtonView.HOME, GameButtons.X_HOLD, GameButtonAction.ADD_TO_COLLECTION)
        )
        val press = pressed(rowLayouts.getValue(HomeLayoutKind.CAROUSEL), buttons)

        assertTrue(press.handler.armsHold(GamepadEvent.ContextMenu))
        assertFalse(press.handler.armsHold(GamepadEvent.SecondaryAction))

        assertTrue(press.handler.onLongContextMenu().handled)
        verify(exactly = 1) { press.actions.openAddToCollection(GAME_ID) }
        verify(exactly = 0) { press.actions.toggleFavoriteGame(any()) }
    }

    @Test
    fun `view settings on a face button opens home's view settings`() {
        val buttons = checkNotNull(
            PLAY_ON_A.withOverride(GameButtonView.HOME, GameButtons.Y_PRESS, GameButtonAction.VIEW_SETTINGS)
        )
        val press = pressed(rowLayouts.getValue(HomeLayoutKind.AUTO_GRID), buttons)

        assertTrue(press.handler.onSecondaryAction().handled)

        verify(exactly = 1) { press.actions.openViewSettings() }
        assertEquals(emptyList<Long>(), press.details)
    }

    @Test
    fun `search on a face button opens the game search`() {
        val buttons = checkNotNull(PLAY_ON_A.withGlobal(GameButtons.X_PRESS, GameButtonAction.SEARCH))
        val press = pressed(rowLayouts.getValue(HomeLayoutKind.AUTO_GRID), buttons)

        assertTrue(press.handler.onContextMenu().handled)

        verify(exactly = 1) { press.actions.openGameSearch() }
        verify(exactly = 0) { press.actions.toggleFavoriteGame(any()) }
    }

    @Test
    fun `a long press opens options even when the last confirm came from a gamepad`() {
        val press = pressed(rowLayouts.getValue(HomeLayoutKind.CAROUSEL), PLAY_ON_A)

        press.handler.onTouchLongPress()

        verify(exactly = 1) { press.actions.toggleGameMenu() }
        assertEquals(emptyList<Long>(), press.details)
    }

    @Test
    fun `a held confirm behind the open options menu does nothing`() {
        val state = rowLayouts.getValue(HomeLayoutKind.CAROUSEL).copy(showGameMenu = true)
        val press = pressed(state, PLAY_ON_A)

        assertTrue(press.handler.onLongConfirm().handled)

        assertEquals(emptyList<Long>(), press.details)
        verify(exactly = 0) { press.actions.toggleGameMenu() }
        verify(exactly = 0) { press.actions.activateGame(any()) }
    }

    @Test
    fun `the custom grid plays its exact game on confirm and opens details when set to`() {
        val play = pressed(gridState, PLAY_ON_A)
        play.handler.onConfirm()
        verify(exactly = 1) { play.actions.activateExactGame(game) }
        assertEquals(emptyList<Long>(), play.details)

        val details = pressed(gridState, DETAILS_ON_A)
        details.handler.onConfirm()
        verify(exactly = 0) { details.actions.activateExactGame(any()) }
        assertEquals(listOf(GAME_ID), details.details)
    }

    @Test
    fun `options on A opens the game menu on a grid game instead of playing it`() {
        val optionsOnA = checkNotNull(
            PLAY_ON_A.withGlobal(GameButtons.A_PRESS, GameButtonAction.OPTIONS)
        )
        val press = pressed(gridState, optionsOnA)

        press.handler.onConfirm()

        verify(exactly = 1) { press.actions.toggleGameMenu() }
        verify(exactly = 0) { press.actions.activateExactGame(any()) }
        verify(exactly = 0) { press.actions.launchGame(any(), any()) }
    }

    @Test
    fun `a held gamepad confirm on a grid game runs the A hold binding and never the tile hold`() {
        val whenPlay = pressed(gridState, PLAY_ON_A)
        whenPlay.handler.onLongConfirm()
        assertEquals(listOf(GAME_ID), whenPlay.details)
        verify(exactly = 0) { whenPlay.actions.holdGridCell() }

        val whenDetails = pressed(gridState, DETAILS_ON_A)
        whenDetails.handler.onLongConfirm()
        verify(exactly = 1) { whenDetails.actions.activateExactGame(game) }
        verify(exactly = 0) { whenDetails.actions.holdGridCell() }
    }

    @Test
    fun `a held remote confirm, a long press and select on a grid game open options`() {
        val presses = listOf<(HomeInputHandler) -> Unit>(
            { it.onLongConfirm() },
            { it.onTouchLongPress() },
            { it.onSelect() }
        )
        presses.forEach { press ->
            val pressed = pressed(gridState, PLAY_ON_A, source = ConfirmSource.REMOTE)

            press(pressed.handler)

            verify(exactly = 1) { pressed.actions.toggleGameMenu() }
            verify(exactly = 0) { pressed.actions.holdGridCell() }
        }
    }

    @Test
    fun `by default X favourites a grid game and Y opens its details`() {
        val x = pressed(gridState, PLAY_ON_A)
        x.handler.onContextMenu()
        verify(exactly = 1) { x.actions.toggleFavoriteGame(GAME_ID) }
        assertEquals(emptyList<Long>(), x.details)

        val y = pressed(gridState, PLAY_ON_A)
        y.handler.onSecondaryAction()
        assertEquals(listOf(GAME_ID), y.details)
    }
}
