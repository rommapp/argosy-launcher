package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.screens.stream.StreamOffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeGameMenuStreamTest {

    private val game = homeGame()
    private val offer = StreamOffer(containerLabel = "Box", isLive = false)

    private fun ids(stream: StreamOffer?) =
        homeOptionRows(homeMenuState(game).copy(gameMenuStream = stream), game).map { it.id }

    @Test
    fun `the stream row sits after download and details`() {
        assertEquals(
            listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.STREAM, GameOptionId.FAVORITE),
            ids(offer).take(4)
        )
    }

    @Test
    fun `stream mode puts stream on top and download second`() {
        assertEquals(
            listOf(GameOptionId.STREAM, GameOptionId.DOWNLOAD, GameOptionId.DETAILS, GameOptionId.FAVORITE),
            ids(offer.copy(leads = true)).take(4)
        )
    }

    @Test
    fun `no stream row without an offer`() {
        val rows = ids(null)

        assertFalse(rows.contains(GameOptionId.STREAM))
        assertEquals(listOf(GameOptionId.PLAY, GameOptionId.DETAILS, GameOptionId.FAVORITE), rows.take(3))
    }

    @Test
    fun `the menu ends on hide then home settings with or without the stream row`() {
        val end = listOf(GameOptionId.HIDE, GameOptionId.HOME_SETTINGS)

        assertEquals(end, ids(offer).takeLast(2))
        assertEquals(end, ids(offer.copy(leads = true)).takeLast(2))
        assertEquals(end, ids(null).takeLast(2))
    }

    @Test
    fun `the menu opens on details when confirm plays and on the play row when it opens details`() {
        val state = homeMenuState(game).copy(gameMenuStream = offer.copy(leads = true))

        assertEquals(GameOptionId.DETAILS, homeOpeningRow(state, game, GameButtonAction.PLAY).id)
        assertEquals(GameOptionId.STREAM, homeOpeningRow(state, game, GameButtonAction.DETAILS).id)
    }
}
