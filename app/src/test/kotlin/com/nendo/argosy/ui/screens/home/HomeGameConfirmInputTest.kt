package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.preferences.GameConfirmAction
import com.nendo.argosy.domain.model.HomeColumnLabel
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.input.ConfirmSource
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GAME_ID = 42L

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
        setting: GameConfirmAction,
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
            confirmAction = { setting },
            confirmSource = { source }
        )
        return Pressed(handler, actions, details)
    }

    @Test
    fun `set to play, confirm plays in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val press = pressed(state, GameConfirmAction.PLAY)

            assertTrue("$kind", press.handler.onConfirm().handled)

            verify(exactly = 1) { press.actions.activateGame(game) }
            assertEquals("$kind", emptyList<Long>(), press.details)
        }
    }

    @Test
    fun `set to details, confirm opens details in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val press = pressed(state, GameConfirmAction.DETAILS)

            assertTrue("$kind", press.handler.onConfirm().handled)

            verify(exactly = 0) { press.actions.activateGame(any()) }
            verify(exactly = 1) { press.actions.setNavigationContext(listOf(GAME_ID)) }
            assertEquals("$kind", listOf(GAME_ID), press.details)
        }
    }

    @Test
    fun `a held gamepad confirm runs the other action in every row layout`() {
        rowLayouts.forEach { (kind, state) ->
            val whenPlay = pressed(state, GameConfirmAction.PLAY)
            assertTrue("$kind", whenPlay.handler.onLongConfirm().handled)
            assertEquals("$kind", listOf(GAME_ID), whenPlay.details)
            verify(exactly = 0) { whenPlay.actions.activateGame(any()) }

            val whenDetails = pressed(state, GameConfirmAction.DETAILS)
            assertTrue("$kind", whenDetails.handler.onLongConfirm().handled)
            assertEquals("$kind", emptyList<Long>(), whenDetails.details)
            verify(exactly = 1) { whenDetails.actions.activateGame(game) }

            verify(exactly = 0) { whenPlay.actions.toggleGameMenu() }
            verify(exactly = 0) { whenDetails.actions.toggleGameMenu() }
        }
    }

    @Test
    fun `a held remote confirm, a long press and select open options under either setting`() {
        rowLayouts.forEach { (kind, state) ->
            GameConfirmAction.entries.forEach { setting ->
                val presses = listOf<(HomeInputHandler) -> Unit>(
                    { it.onLongConfirm() },
                    { it.onTouchLongPress() },
                    { it.onSelect() }
                )
                presses.forEach { press ->
                    val pressed = pressed(state, setting, source = ConfirmSource.REMOTE)

                    press(pressed.handler)

                    verify(exactly = 1) { pressed.actions.toggleGameMenu() }
                    verify(exactly = 0) { pressed.actions.activateGame(any()) }
                    assertEquals("$kind $setting", emptyList<Long>(), pressed.details)
                }
            }
        }
    }

    @Test
    fun `a long press opens options even when the last confirm came from a gamepad`() {
        val press = pressed(rowLayouts.getValue(HomeLayoutKind.CAROUSEL), GameConfirmAction.PLAY)

        press.handler.onTouchLongPress()

        verify(exactly = 1) { press.actions.toggleGameMenu() }
        assertEquals(emptyList<Long>(), press.details)
    }

    @Test
    fun `a held confirm behind the open options menu does nothing`() {
        val state = rowLayouts.getValue(HomeLayoutKind.CAROUSEL).copy(showGameMenu = true)
        val press = pressed(state, GameConfirmAction.PLAY)

        assertTrue(press.handler.onLongConfirm().handled)

        assertEquals(emptyList<Long>(), press.details)
        verify(exactly = 0) { press.actions.toggleGameMenu() }
        verify(exactly = 0) { press.actions.activateGame(any()) }
    }

    @Test
    fun `the custom grid plays its exact game on confirm and opens details when set to`() {
        val play = pressed(gridState, GameConfirmAction.PLAY)
        play.handler.onConfirm()
        verify(exactly = 1) { play.actions.activateExactGame(game) }
        assertEquals(emptyList<Long>(), play.details)

        val details = pressed(gridState, GameConfirmAction.DETAILS)
        details.handler.onConfirm()
        verify(exactly = 0) { details.actions.activateExactGame(any()) }
        assertEquals(listOf(GAME_ID), details.details)
    }

    @Test
    fun `a held gamepad confirm on a grid game runs the other action and never the tile hold`() {
        val whenPlay = pressed(gridState, GameConfirmAction.PLAY)
        whenPlay.handler.onLongConfirm()
        assertEquals(listOf(GAME_ID), whenPlay.details)
        verify(exactly = 0) { whenPlay.actions.holdGridCell() }

        val whenDetails = pressed(gridState, GameConfirmAction.DETAILS)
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
            val pressed = pressed(gridState, GameConfirmAction.PLAY, source = ConfirmSource.REMOTE)

            press(pressed.handler)

            verify(exactly = 1) { pressed.actions.toggleGameMenu() }
            verify(exactly = 0) { pressed.actions.holdGridCell() }
        }
    }

    @Test
    fun `the details button no longer opens a grid game`() {
        val press = pressed(gridState, GameConfirmAction.PLAY)

        press.handler.onContextMenu()

        assertEquals(emptyList<Long>(), press.details)
    }
}
