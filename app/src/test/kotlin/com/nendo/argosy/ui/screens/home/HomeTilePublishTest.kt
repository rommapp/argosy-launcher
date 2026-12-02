package com.nendo.argosy.ui.screens.home

import android.content.Context
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.RaTileStatus
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTilePublishTest {

    private val gameTile = tile(1L, HomeTileTargetRef.Game(10L))
    private val mediaTile = tile(2L, HomeTileTargetRef.Media(itemId = "m1"))
    private val appTile = tile(3L, HomeTileTargetRef.App("com.example.app"))

    private fun tile(id: Long, target: HomeTileTargetRef) =
        HomeTile(id = id, pageIndex = 0, rect = TileRect(id.toInt(), 0), target = target)

    @Test
    fun `signed out leaves media tiles off and keeps the rest in order`() {
        assertEquals(listOf(gameTile, appTile), shownHomeTiles(listOf(gameTile, mediaTile, appTile), mediaShown = false))
    }

    @Test
    fun `signed in shows every stored tile`() {
        val stored = listOf(gameTile, mediaTile, appTile)

        assertEquals(stored, shownHomeTiles(stored, mediaShown = true))
    }

    @Test
    fun `the phase one snapshot carries the tiles with nothing resolved and every tile pending`() {
        val snapshot = phaseOneTilesSnapshot(HomeGridKind.PAGED, listOf(gameTile, appTile))

        assertEquals(HomeGridKind.PAGED, snapshot.gridKind)
        assertEquals(listOf(gameTile, appTile), snapshot.tiles)
        assertEquals(setOf(1L, 3L), snapshot.pendingTileIds)
        assertEquals(RaTileStatus(), snapshot.raTile)
        assertTrue(snapshot.tileGames.isEmpty())
        assertTrue(snapshot.tileCollections.isEmpty())
        assertTrue(snapshot.tileApps.isEmpty())
        assertTrue(snapshot.tileLibraryLinks.isEmpty())
        assertTrue(snapshot.tileStacks.isEmpty())
        assertTrue(snapshot.tileFolders.isEmpty())
        assertTrue(snapshot.tileShowcases.isEmpty())
        assertNull(snapshot.continueGameId)
        assertNull(snapshot.raTileSummary)
    }

    @Test
    fun `a tile is pending when its id is new or its target changed, not when it only moved`() {
        val resolved = mapOf(1L to gameTile.target, 3L to appTile.target)
        val moved = gameTile.copy(rect = TileRect(5, 5))
        val retargeted = appTile.copy(target = HomeTileTargetRef.App("com.example.other"))
        val added = tile(4L, HomeTileTargetRef.Game(11L))

        assertEquals(setOf(3L, 4L), pendingHomeTileIds(resolved, listOf(moved, retargeted, added)))
    }

    @Test
    fun `nothing is pending when every target was resolved`() {
        val resolved = mapOf(1L to gameTile.target, 3L to appTile.target)

        assertTrue(pendingHomeTileIds(resolved, listOf(gameTile, appTile)).isEmpty())
    }

    @Test
    fun `an unresolved pending tile draws blank and a resolved-absent tile draws missing`() {
        val context = mockk<Context>(relaxed = true).also {
            every { it.getString(any()) } returns "Missing"
        }
        val pending = gridState(pendingTileIds = setOf(1L)).tileContentFor(gameTile, context)!!
        val settled = gridState(pendingTileIds = emptySet()).tileContentFor(gameTile, context)!!

        assertFalse(pending.isMissing)
        assertEquals("", pending.label)
        assertTrue(settled.isMissing)
        assertEquals("Missing", settled.label)
    }

    @Test
    fun `a pending tile whose target is already known draws it`() {
        val context = mockk<Context>(relaxed = true)
        val state = gridState(pendingTileIds = setOf(3L)).copy(tileApps = mapOf("com.example.app" to "Example"))

        val content = state.tileContentFor(appTile, context)!!

        assertFalse(content.isMissing)
        assertEquals("Example", content.label)
    }

    private fun gridState(pendingTileIds: Set<Long>) = HomeUiState(
        customGrid = CustomGridState(tiles = listOf(gameTile, appTile)),
        pendingTileIds = pendingTileIds
    )
}
