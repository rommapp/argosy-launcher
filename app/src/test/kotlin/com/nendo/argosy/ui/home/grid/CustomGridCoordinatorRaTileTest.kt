package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.RaTileStatus
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RA_TILE_ID = 1L

class CustomGridCoordinatorRaTileTest {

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

    private fun focusedRaTile(rect: TileRect, status: RaTileStatus) {
        state = CustomGridState(
            tiles = listOf(
                HomeTile(RA_TILE_ID, 0, rect, HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY))
            ),
            columns = 4,
            rows = 2,
            raTiles = mapOf(RA_TILE_ID to status)
        )
    }

    @Test
    fun `a press on the account tile never engages it at any size`() {
        listOf(TileRect(0, 0), TileRect(0, 0, 2, 1), TileRect(0, 0, 1, 2), TileRect(0, 0, 2, 2)).forEach { rect ->
            focusedRaTile(rect, RaTileStatus(signedIn = true, latestUnlockGame = "Metroid"))

            assertFalse(coordinator.engageFocusedTile())
            assertNull(state.engagedTileId)
        }
    }

    @Test
    fun `a press on a followed game tile never engages it`() {
        focusedRaTile(TileRect(0, 0, 2, 2), RaTileStatus(signedIn = true, tracksGame = true))

        assertFalse(coordinator.engageFocusedTile())
        assertNull(state.engagedTileId)
    }

    @Test
    fun `the account tile with an unlock offers its achievements on confirm`() {
        focusedRaTile(TileRect(0, 0, 2, 2), RaTileStatus(signedIn = true, latestUnlockGame = "Metroid"))

        assertEquals(R.string.ui_custom_grid_confirm_achievements, state.confirmLabelRes)
        assertFalse(state.opensRaAchievementsOnSecondary)
    }

    @Test
    fun `the account tile with no unlock offers the library on confirm`() {
        focusedRaTile(TileRect(0, 0, 2, 2), RaTileStatus(signedIn = true))

        assertEquals(R.string.ui_custom_grid_confirm_library, state.confirmLabelRes)
    }

    @Test
    fun `a followed game tile plays on confirm and opens achievements on the secondary action at every size`() {
        listOf(TileRect(0, 0), TileRect(0, 0, 2, 2)).forEach { rect ->
            focusedRaTile(rect, RaTileStatus(signedIn = true, tracksGame = true))

            assertEquals(R.string.ui_custom_grid_confirm_play, state.confirmLabelRes)
            assertTrue(state.opensRaAchievementsOnSecondary)
        }
    }
}
