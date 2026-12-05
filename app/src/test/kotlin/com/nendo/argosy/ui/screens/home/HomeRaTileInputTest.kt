package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.RaFeaturedMode
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.domain.model.RaUnlock
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.common.RaAchievementTarget
import com.nendo.argosy.ui.common.toGridStatus
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

private const val TILE_ID = 1L
private const val FOLLOWED_GAME = 5L
private const val NEWEST_GAME = 6L
private const val NEWEST_UNLOCK = 30L
private const val FOLLOWED_UNLOCK = 40L

class HomeRaTileInputTest {

    private val account = RaTileContent.Account(
        username = "nendo",
        featuredMode = RaFeaturedMode.SOFTCORE,
        points = 30,
        unlocks = 2,
        latestUnlock = unlock(NEWEST_UNLOCK, NEWEST_GAME),
        recentUnlocks = listOf(unlock(NEWEST_UNLOCK, NEWEST_GAME), unlock(NEWEST_UNLOCK - 1, FOLLOWED_GAME)),
        latestGameEarned = 1,
        latestGameTotal = 10
    )

    private val followed = RaTileContent.TrackedGame(
        username = "nendo",
        featuredMode = RaFeaturedMode.HARDCORE,
        points = 40,
        unlocks = 1,
        latestUnlock = unlock(FOLLOWED_UNLOCK, FOLLOWED_GAME),
        gameId = FOLLOWED_GAME,
        gameTitle = "Metroid",
        gameCoverPath = null,
        total = 10,
        nextLocked = emptyList(),
        mastered = false
    )

    private fun state(content: RaTileContent?, rect: TileRect = TileRect(0, 0, 2, 2)) = HomeUiState(
        layoutKind = HomeLayoutKind.CUSTOM_GRID,
        customGrid = CustomGridState(
            tiles = listOf(HomeTile(TILE_ID, 0, rect, HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY))),
            columns = 4,
            rows = 2,
            raTiles = mapOf(TILE_ID to content.toGridStatus())
        ),
        raTileSummaries = listOfNotNull(content?.let { TILE_ID to it }).toMap()
    )

    private fun handler(state: HomeUiState): Pair<HomeInputHandler, HomeInputActions> {
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(state)
        every { actions.engageFocusedTile() } returns false
        return HomeInputHandler(actions, true, {}, {}, {}) to actions
    }

    @Test
    fun `confirm on the account tile opens the newest unlock's game on that unlock`() {
        val (handler, actions) = handler(state(account))

        handler.onConfirm()

        verify(exactly = 1) { actions.openGameAchievements(RaAchievementTarget(NEWEST_GAME, NEWEST_UNLOCK)) }
        verify(exactly = 0) { actions.navigateToLibrary(any(), any()) }
    }

    @Test
    fun `confirm on the account tile opens achievements at every size`() {
        listOf(TileRect(0, 0), TileRect(0, 0, 2, 1), TileRect(0, 0, 1, 2)).forEach { rect ->
            val (handler, actions) = handler(state(account, rect))

            handler.onConfirm()

            verify(exactly = 1) { actions.openGameAchievements(RaAchievementTarget(NEWEST_GAME, NEWEST_UNLOCK)) }
        }
    }

    @Test
    fun `confirm on an account with no unlocks opens the library`() {
        val empty = account.copy(unlocks = 0, latestUnlock = null, recentUnlocks = emptyList())
        val (handler, actions) = handler(state(empty))

        handler.onConfirm()

        verify(exactly = 1) { actions.navigateToLibrary(null, null) }
        verify(exactly = 0) { actions.openGameAchievements(any()) }
    }

    @Test
    fun `confirm on the followed game tile plays the game`() {
        val (handler, actions) = handler(state(followed))

        handler.onConfirm()

        verify(exactly = 1) { actions.launchGame(FOLLOWED_GAME) }
        verify(exactly = 0) { actions.openGameAchievements(any()) }
    }

    @Test
    fun `the secondary action on the followed game tile opens its achievements on the latest unlock`() {
        val (handler, actions) = handler(state(followed, TileRect(0, 0)))

        handler.onSecondaryAction()

        verify(exactly = 1) { actions.openGameAchievements(RaAchievementTarget(FOLLOWED_GAME, FOLLOWED_UNLOCK)) }
    }

    @Test
    fun `the secondary action on the account tile opens nothing`() {
        val (handler, actions) = handler(state(account))

        handler.onSecondaryAction()

        verify(exactly = 0) { actions.openGameAchievements(any()) }
    }

    @Test
    fun `confirm on a signed out tile opens sign in`() {
        val (handler, actions) = handler(state(null))

        handler.onConfirm()

        verify(exactly = 1) { actions.openRaSignIn() }
        verify(exactly = 0) { actions.openGameAchievements(any()) }
    }

    @Test
    fun `the d-pad on an RA tile moves grid focus rather than stepping inside the tile`() {
        val (handler, actions) = handler(state(account))

        handler.onRight()
        handler.onLeft()

        verify(exactly = 1) { actions.moveCustomGridFocus(GridDirection2D.RIGHT) }
        verify(exactly = 1) { actions.moveCustomGridFocus(GridDirection2D.LEFT) }
        verify(exactly = 0) { actions.seekEngagedTile(any()) }
    }

    private fun unlock(raId: Long, gameId: Long) = RaUnlock(
        raId = raId,
        title = "Achievement $raId",
        description = null,
        points = 10,
        badgePath = null,
        unlockedAt = 1_000L + raId,
        hardcore = false,
        gameId = gameId,
        gameTitle = "Game $gameId",
        gameCoverPath = null
    )
}
