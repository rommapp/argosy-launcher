package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.ui.components.AppLaunchTarget
import com.nendo.argosy.ui.gameoptions.GameOptionGroup
import com.nendo.argosy.ui.gameoptions.GameOptionIcon
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionText
import com.nendo.argosy.ui.screens.stream.noStreamLaunch
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun testPlayOptions() = GamePlayOptions.Factory(
    gameRepository = mockk(relaxed = true),
    downloadFileStatusRepository = mockk(relaxed = true),
    downloadIndicatorSource = mockk(relaxed = true),
    siblingChoice = mockk(relaxed = true),
    streamLaunch = noStreamLaunch()
)

class GamePlayOptionsTest {
    private val options = testPlayOptions().create(mockk(relaxed = true))

    private val requests = mutableListOf<GamePlayRequest>()
    private val route = PlayGameRoute { requests += it }

    private fun run(id: GameOptionId, slot: Int = 0, rows: GamePlayRows = GamePlayRows()) {
        val row = GameOptionRow(
            id = id,
            group = GameOptionGroup.PLAY,
            label = GameOptionText(),
            icon = GameOptionIcon.PLAY,
            slot = slot
        )
        options.handlers(GAME_ID, rows, route).getValue(id)(row)
    }

    @Test
    fun `play and resume may stream, and download never does`() {
        run(GameOptionId.PLAY)
        run(GameOptionId.RESUME)
        run(GameOptionId.DOWNLOAD)

        assertEquals(
            listOf(
                GamePlayRequest(GAME_ID),
                GamePlayRequest(GAME_ID),
                GamePlayRequest(GAME_ID, allowStream = false)
            ),
            requests
        )
    }

    @Test
    fun `play on screen starts the game on that row's display`() {
        val rows = GamePlayRows(
            screens = listOf(AppLaunchTarget(displayId = 0, number = 1), AppLaunchTarget(displayId = 7, number = 2))
        )

        run(GameOptionId.PLAY_ON_DISPLAY, slot = 1, rows = rows)

        assertEquals(listOf(GamePlayRequest(GAME_ID, displayId = 7)), requests)
    }

    @Test
    fun `stream opens the stream sheet without starting the game`() {
        run(GameOptionId.STREAM)

        verify(exactly = 1) { options.streamLauncher.open(GAME_ID) }
        assertTrue(requests.isEmpty())
    }

    private companion object {
        const val GAME_ID = 7L
    }
}
