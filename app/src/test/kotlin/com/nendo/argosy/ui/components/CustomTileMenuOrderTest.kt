package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomTileMenuOrderTest {

    private val game = HomeTileTargetRef.Game(7L)

    private fun stateWith(target: HomeTileTargetRef?) = CustomGridState(
        tiles = target?.let { listOf(HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = it)) }.orEmpty(),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 4,
        storedPages = 2
    )

    private fun stateWithHidden(): CustomGridState = CustomGridState(
        tiles = listOf(
            HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = game),
            HomeTile(id = 2L, pageIndex = 0, rect = TileRect(6, 0), target = HomeTileTargetRef.Game(8L))
        ),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 4,
        storedPages = 2
    )

    @Test
    fun `the hold menu lists only the edit home row after its screens`() {
        assertEquals(listOf(CustomTileMenuAction.EDIT_HOME), stateWith(game).menuActions)
    }

    @Test
    fun `a row with games lists its full list first and edit home last`() {
        val row = stateWith(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK))
            .copy(libraryStackSizes = mapOf(1L to 24))

        assertEquals(24, row.focusedStackGameCount)
        assertEquals(
            listOf(CustomTileMenuAction.OPEN_ALL, CustomTileMenuAction.EDIT_HOME),
            row.menuActions
        )
        assertEquals(CustomTileMenuAction.OPEN_ALL, row.menuActionAt(0))
        assertEquals(CustomTileMenuAction.EDIT_HOME, row.menuActionAt(row.menuEntryCount - 1))
    }

    @Test
    fun `a row with no games lists only edit home`() {
        val row = stateWith(HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK))

        assertEquals(0, row.focusedStackGameCount)
        assertEquals(listOf(CustomTileMenuAction.EDIT_HOME), row.menuActions)
    }

    @Test
    fun `the hidden list counts the hidden tiles alone`() {
        val state = stateWithHidden().copy(showMenu = true, menuListsHidden = true)

        assertEquals(listOf(2L), state.hiddenTiles.map { it.id })
        assertTrue(state.menuActions.isEmpty())
        assertEquals(1, state.menuEntryCount)
    }

    @Test
    fun `a hidden tile is never drawn or focused`() {
        val state = stateWithHidden()

        assertEquals(listOf(1L), state.tilesOnPage(0).map { it.id })
        assertNull(state.tileAt(GridCell(3, 0)))
    }

    /**
     * A press on a library link opens the library. Reading the play wording off "not the
     * RetroAchievements tile" promised a launch the press does not perform.
     */
    @Test
    fun `a library link offers to open, not to play`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)
        val random = HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME)

        assertEquals(
            com.nendo.argosy.R.string.ui_custom_grid_confirm_open,
            stateWith(link).confirmLabelRes
        )
        assertEquals(
            com.nendo.argosy.R.string.ui_custom_grid_confirm_play,
            stateWith(random).confirmLabelRes
        )
    }
}
