package com.nendo.argosy.ui.screens.home

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileArtSlot
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.TileLook
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TILE_ID = 1L
private const val COVER_GAME = 5L
private const val FRONT_GAME = 6L
private const val PICTURE_GAME = 7L

class HomeCoverGameTest {

    private fun game(id: Long, tint: Color) = HomeGameUi(
        id = id,
        title = "Game $id",
        platformId = 7,
        platformSlug = "snes",
        platformDisplayName = "SNES",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true,
        isRommGame = true,
        isSteamGame = false,
        needsInstall = false,
        gradientColors = tint to tint
    )

    private val games = mapOf(
        COVER_GAME to game(COVER_GAME, Color.Red),
        FRONT_GAME to game(FRONT_GAME, Color.Green),
        PICTURE_GAME to game(PICTURE_GAME, Color.Blue)
    )

    private fun state(target: HomeTileTargetRef, stacked: Boolean) = HomeUiState(
        layoutKind = HomeLayoutKind.CUSTOM_GRID,
        customGrid = CustomGridState(
            tiles = listOf(HomeTile(TILE_ID, 0, TileRect(0, 0), target)),
            columns = 4,
            rows = 2,
            libraryStackSizes = if (stacked) mapOf(TILE_ID to 1) else emptyMap()
        ),
        tileGames = games,
        tileStacks = if (stacked) mapOf(TILE_ID to listOf(FRONT_GAME)) else emptyMap(),
        tileLibraryLinks = mapOf(TILE_ID to LibraryLinkTileUi(gameCount = 1, coverGameId = COVER_GAME))
    )

    private fun HomeUiState.coverGameId(): Long? = coverGameOf(customGrid.tiles.single())?.id

    @Test
    fun `a stacked library link takes its colours from the card in front`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK)

        assertEquals(FRONT_GAME, state(link, stacked = true).coverGameId())
    }

    @Test
    fun `a library link showing its cover takes its colours from that cover's game`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, look = TileLook.COVER)

        assertEquals(COVER_GAME, state(link, stacked = false).coverGameId())
    }

    @Test
    fun `a library link switched to its cover ignores the stack it resolved before`() {
        val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, look = TileLook.COVER)

        assertEquals(COVER_GAME, state(link, stacked = true).coverGameId())
    }

    @Test
    fun `a chosen cover picture of a game's art takes that game's colours`() {
        val link = HomeTileTargetRef.Feature(
            FeatureTileKind.LIBRARY_LINK,
            coverSource = TileImageSource.GameArt(PICTURE_GAME, TileArtSlot.COVER),
            look = TileLook.COVER
        )

        assertEquals(PICTURE_GAME, state(link, stacked = false).coverGameId())
    }

    @Test
    fun `a chosen picture from a file belongs to no game`() {
        val link = HomeTileTargetRef.Feature(
            FeatureTileKind.LIBRARY_LINK,
            coverSource = TileImageSource.File("/p.png"),
            look = TileLook.COVER
        )

        assertNull(state(link, stacked = false).coverGameId())
    }
}
