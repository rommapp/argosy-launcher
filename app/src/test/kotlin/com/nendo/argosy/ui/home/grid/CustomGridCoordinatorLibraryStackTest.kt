package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STACK_TILE_ID = 1L
private const val GAMES = 10
private const val ALL_GAMES_CARD = GAMES

class CustomGridCoordinatorLibraryStackTest {

    private var state = CustomGridState()

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = null,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val stackTile = HomeTile(
        id = STACK_TILE_ID,
        pageIndex = 0,
        rect = TileRect(0, 0),
        target = HomeTileTargetRef.Feature(
            kind = FeatureTileKind.LIBRARY_LINK,
            libraryLink = LibraryLinkFilters()
        )
    )

    private fun focusedOnStack(games: Int = GAMES, remembered: Int? = null) {
        state = CustomGridState(
            tiles = listOf(stackTile),
            columns = 4,
            rows = 2,
            libraryStackSizes = mapOf(STACK_TILE_ID to games),
            libraryStackPositions = remembered?.let { mapOf(STACK_TILE_ID to it) }.orEmpty()
        )
    }

    @Test
    fun `a press on a stack with games engages it on its first card`() {
        focusedOnStack()

        assertTrue(coordinator.engageFocusedTile())
        assertEquals(STACK_TILE_ID, state.engagedTileId)
        assertEquals(0, state.engagedIndex)
        assertTrue(state.engagedLibraryStack)
    }

    @Test
    fun `engaging restores the card the stack was left on`() {
        focusedOnStack(remembered = 4)

        coordinator.engageFocusedTile()

        assertEquals(4, state.engagedIndex)
    }

    @Test
    fun `a remembered card past the end of a shorter list engages on the last card`() {
        focusedOnStack(remembered = 50)

        coordinator.engageFocusedTile()

        assertEquals(ALL_GAMES_CARD, state.engagedIndex)
    }

    @Test
    fun `a stack with no games does not engage`() {
        focusedOnStack(games = 0)

        assertFalse(coordinator.engageFocusedTile())
        assertNull(state.engagedTileId)
    }

    @Test
    fun `stepping stops at the first card instead of wrapping`() {
        focusedOnStack()
        coordinator.engageFocusedTile()

        assertFalse(coordinator.stepLibraryStack(-1))
        assertEquals(0, state.engagedIndex)
    }

    @Test
    fun `stepping stops at the all games card instead of wrapping`() {
        focusedOnStack(remembered = ALL_GAMES_CARD)
        coordinator.engageFocusedTile()

        assertFalse(coordinator.stepLibraryStack(1))
        assertEquals(ALL_GAMES_CARD, state.engagedIndex)
    }

    @Test
    fun `the card a stack is left on is where it opens next time`() {
        focusedOnStack(remembered = 3)
        coordinator.engageFocusedTile()

        assertTrue(coordinator.stepLibraryStack(1))
        assertTrue(coordinator.disengageTile())
        assertNull(state.engagedTileId)
        assertEquals(4, state.libraryStackPosition(STACK_TILE_ID))

        coordinator.engageFocusedTile()
        assertEquals(4, state.engagedIndex)
    }

    @Test
    fun `a tap moves the stack to that card and a tap on the top card moves nothing`() {
        focusedOnStack()
        coordinator.engageFocusedTile()

        assertTrue(coordinator.moveLibraryStackTo(6))
        assertEquals(6, state.engagedIndex)
        assertFalse(coordinator.moveLibraryStackTo(6))
    }

    @Test
    fun `a jump moves the engaged stack a span at a time and stops at either end`() {
        focusedOnStack(games = 25, remembered = 3)
        coordinator.engageFocusedTile()
        val span = com.nendo.argosy.ui.theme.generated.ComponentDefaults.LibraryStack.jumpSpan

        assertTrue(coordinator.jumpLibraryStack(1))
        assertEquals(3 + span, state.engagedIndex)
        assertEquals(3 + span, state.libraryStackPosition(STACK_TILE_ID))
        assertTrue(coordinator.jumpLibraryStack(1))
        assertTrue(coordinator.jumpLibraryStack(1))
        assertEquals(25, state.engagedIndex)
        assertFalse(coordinator.jumpLibraryStack(1))
        assertTrue(coordinator.jumpLibraryStack(-1))
        assertEquals(25 - span, state.engagedIndex)
    }

    @Test
    fun `a jump does nothing to a stack that is not engaged`() {
        focusedOnStack(games = 25)

        assertFalse(coordinator.jumpLibraryStack(1))
        assertEquals(0, state.libraryStackPosition(STACK_TILE_ID))
    }

    @Test
    fun `a library link in its cover look has no stack to engage`() {
        state = CustomGridState(
            tiles = listOf(
                stackTile.copy(
                    target = (stackTile.target as HomeTileTargetRef.Feature)
                        .copy(look = com.nendo.argosy.domain.model.TileLook.COVER)
                )
            ),
            columns = 4,
            rows = 2
        )

        assertFalse(coordinator.engageFocusedTile())
        assertEquals(R.string.ui_custom_grid_confirm_open, state.confirmLabelRes)
    }

    @Test
    fun `a list that shrinks pulls the remembered and engaged card back inside it`() {
        focusedOnStack(remembered = 8)
        coordinator.engageFocusedTile()

        coordinator.setLibraryStacks(mapOf(STACK_TILE_ID to 3))

        assertEquals(3, state.libraryStackPositions[STACK_TILE_ID])
        assertEquals(3, state.engagedIndex)
        assertEquals(STACK_TILE_ID, state.engagedTileId)
    }

    @Test
    fun `a list that grows keeps the remembered card`() {
        focusedOnStack(remembered = 5)

        coordinator.setLibraryStacks(mapOf(STACK_TILE_ID to 40))

        assertEquals(5, state.libraryStackPosition(STACK_TILE_ID))
    }

    @Test
    fun `an engaged stack whose filter stops matching lets go of the d-pad`() {
        focusedOnStack()
        coordinator.engageFocusedTile()

        coordinator.setLibraryStacks(mapOf(STACK_TILE_ID to 0))

        assertNull(state.engagedTileId)
        assertFalse(state.engagedLibraryStack)
    }

    @Test
    fun `only a game card on top reports a game index`() {
        focusedOnStack(remembered = 2)
        coordinator.engageFocusedTile()
        assertEquals(2, state.engagedLibraryStackGameIndex)

        coordinator.moveLibraryStackTo(ALL_GAMES_CARD)
        assertNull(state.engagedLibraryStackGameIndex)
    }

    @Test
    fun `the confirm hint browses a stack with games and opens the library for an empty one`() {
        focusedOnStack()
        assertEquals(R.string.ui_custom_grid_confirm_browse, state.confirmLabelRes)

        focusedOnStack(games = 0)
        assertEquals(R.string.ui_custom_grid_confirm_open, state.confirmLabelRes)
    }
}
