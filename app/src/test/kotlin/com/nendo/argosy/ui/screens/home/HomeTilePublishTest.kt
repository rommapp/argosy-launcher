package com.nendo.argosy.ui.screens.home

import android.content.Context
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.RaFeaturedMode
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.RaTileStatus
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
        assertTrue(snapshot.raTiles.isEmpty())
        assertTrue(snapshot.tileGames.isEmpty())
        assertTrue(snapshot.tileCollections.isEmpty())
        assertTrue(snapshot.tileApps.isEmpty())
        assertTrue(snapshot.tileLibraryLinks.isEmpty())
        assertTrue(snapshot.tileStacks.isEmpty())
        assertTrue(snapshot.tileFolders.isEmpty())
        assertTrue(snapshot.tileShowcases.isEmpty())
        assertNull(snapshot.continueGameId)
        assertTrue(snapshot.raTileSummaries.isEmpty())
    }

    @Test
    fun `each RetroAchievements tile gets the content for its own pick`() = runTest {
        val requests = mutableListOf<Set<Long?>>()
        val summaries = resolveRaTileSummaries(
            listOf(gameTile, raTile(20L, pick = 5L), raTile(21L, pick = 6L), raTile(22L, pick = null))
        ) { picks ->
            requests += picks
            picks.associateWith { raContent(it) }
        }

        assertEquals(listOf(setOf(5L, 6L, null)), requests)
        assertEquals(5L, (summaries[20L] as RaTileContent.TrackedGame).gameId)
        assertEquals(6L, (summaries[21L] as RaTileContent.TrackedGame).gameId)
        assertTrue(summaries[22L] is RaTileContent.Account)
        assertEquals(setOf(20L, 21L, 22L), summaries.keys)
    }

    @Test
    fun `tiles sharing a pick share one build`() = runTest {
        val requests = mutableListOf<Set<Long?>>()
        val summaries = resolveRaTileSummaries(listOf(raTile(20L, pick = 5L), raTile(21L, pick = 5L))) { picks ->
            requests += picks
            picks.associateWith { raContent(it) }
        }

        assertEquals(listOf(setOf<Long?>(5L)), requests)
        assertSame(summaries[20L], summaries[21L])
    }

    @Test
    fun `a page without a RetroAchievements tile loads nothing`() = runTest {
        var calls = 0
        val summaries = resolveRaTileSummaries(listOf(gameTile, appTile)) {
            calls++
            emptyMap()
        }

        assertEquals(0, calls)
        assertTrue(summaries.isEmpty())
    }

    @Test
    fun `signed out leaves every RetroAchievements tile without content`() = runTest {
        val summaries = resolveRaTileSummaries(listOf(raTile(20L, pick = 5L), raTile(21L, pick = null))) {
            emptyMap()
        }

        assertTrue(summaries.isEmpty())
        assertEquals(RaTileStatus(), gridState(emptySet()).customGrid.raTileStatusOf(20L))
    }

    @Test
    fun `a changed pick makes that tile pending and the next resolve gives it the new content`() = runTest {
        val before = raTile(20L, pick = 5L)
        val untouched = raTile(21L, pick = 6L)
        val after = before.copy(target = (before.target as HomeTileTargetRef.Feature).copy(pickedGameId = 7L))
        val resolved = mapOf(before.id to before.target, untouched.id to untouched.target)

        assertEquals(setOf(20L), pendingHomeTileIds(resolved, listOf(after, untouched)))
        val summaries = resolveRaTileSummaries(listOf(after, untouched)) { picks ->
            picks.associateWith { raContent(it) }
        }
        assertEquals(7L, (summaries[20L] as RaTileContent.TrackedGame).gameId)
        assertEquals(6L, (summaries[21L] as RaTileContent.TrackedGame).gameId)
    }

    @Test
    fun `grid statuses follow each tile's own content`() {
        val statuses = raTileStatuses(mapOf(20L to raContent(5L), 22L to raContent(null)))

        assertTrue(statuses.getValue(20L).tracksGame)
        assertFalse(statuses.getValue(22L).tracksGame)
        assertTrue(statuses.values.all { it.signedIn })
        assertNull(statuses[21L])
    }

    @Test
    fun `each RetroAchievements tile draws its own summary`() {
        val tracked = raTile(20L, pick = 5L)
        val account = raTile(22L, pick = null)
        val trackedContent = raContent(5L)
        val accountContent = raContent(null)
        val state = HomeUiState(
            layoutKind = com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID,
            customGrid = CustomGridState(tiles = listOf(tracked, account)),
            raTileSummaries = mapOf(tracked.id to trackedContent, account.id to accountContent)
        )
        val context = mockk<Context>(relaxed = true)

        assertSame(trackedContent, state.tileContentFor(tracked, context)!!.ra?.content)
        assertSame(accountContent, state.tileContentFor(account, context)!!.ra?.content)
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
    fun `a pending feature tile with nothing resolved draws blank, not its empty wording`() {
        val context = mockk<Context>(relaxed = true).also {
            every { it.getString(any()) } returns "Nothing played yet"
        }
        val continueTile = tile(5L, HomeTileTargetRef.Feature(FeatureTileKind.CONTINUE))

        val pending = gridState(pendingTileIds = setOf(5L)).tileContentFor(continueTile, context)!!
        val settled = gridState(pendingTileIds = emptySet()).tileContentFor(continueTile, context)!!

        assertEquals("", pending.label)
        assertEquals("Nothing played yet", settled.label)
    }

    @Test
    fun `a pending tile whose target is already known draws it`() {
        val context = mockk<Context>(relaxed = true)
        val state = gridState(pendingTileIds = setOf(3L)).copy(tileApps = mapOf("com.example.app" to "Example"))

        val content = state.tileContentFor(appTile, context)!!

        assertFalse(content.isMissing)
        assertEquals("Example", content.label)
    }

    private fun raTile(id: Long, pick: Long?) =
        tile(id, HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY, pickedGameId = pick))

    private fun raContent(pick: Long?): RaTileContent = if (pick == null) {
        RaTileContent.Account(
            username = "nendo",
            featuredMode = RaFeaturedMode.SOFTCORE,
            points = 0,
            unlocks = 0,
            latestUnlock = null,
            recentUnlocks = emptyList(),
            latestGameEarned = 0,
            latestGameTotal = 0
        )
    } else {
        RaTileContent.TrackedGame(
            username = "nendo",
            featuredMode = RaFeaturedMode.SOFTCORE,
            points = 0,
            unlocks = 0,
            latestUnlock = null,
            gameId = pick,
            gameTitle = "Game $pick",
            gameCoverPath = null,
            total = 0,
            nextLocked = emptyList(),
            mastered = false
        )
    }

    private fun gridState(pendingTileIds: Set<Long>) = HomeUiState(
        customGrid = CustomGridState(tiles = listOf(gameTile, appTile)),
        pendingTileIds = pendingTileIds
    )
}
