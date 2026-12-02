package com.nendo.argosy.ui.components

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicChooserOfferTest {

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))
    private val film = HomeTile(id = 2L, pageIndex = 1, rect = TileRect(0, 0), target = HomeTileTargetRef.Media("m1"))
    private val clip = HomeTile(id = 3L, pageIndex = 1, rect = TileRect(1, 0), target = HomeTileTargetRef.LocalMedia("/v.mp4"))

    private fun grid(tiles: List<HomeTile>, settings: Map<Int, GridPageSettings> = emptyMap()) = CustomGridState(
        tiles = tiles,
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 2,
        storedPages = 2,
        pageSettings = settings
    )

    private fun music(page: Int) = PageChooserState(kind = PageChooserKind.MUSIC, page = page)

    @Test
    fun `a page with a media tile offers its video sound`() {
        assertTrue(grid(listOf(game, film)).offersTileAudio(music(1)))
        assertTrue(grid(listOf(game, clip)).offersTileAudio(music(1)))
    }

    @Test
    fun `a page with no media tile does not`() {
        assertFalse(grid(listOf(game, film)).offersTileAudio(music(0)))
        assertFalse(grid(emptyList()).offersTileAudio(music(0)))
    }

    @Test
    fun `a page already playing a video tile's sound keeps the row so its choice stays visible`() {
        val playing = grid(listOf(game), mapOf(0 to GridPageSettings(audioKind = PageAudioKind.TILE)))

        assertTrue(playing.offersTileAudio(music(0)))
    }
}
