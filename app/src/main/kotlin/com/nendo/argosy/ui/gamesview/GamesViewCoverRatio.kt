package com.nendo.argosy.ui.gamesview

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.common.fitCover
import com.nendo.argosy.ui.common.rememberBox3dAspectRatio
import com.nendo.argosy.ui.common.rememberStoredCoverAspectRatio
import com.nendo.argosy.ui.theme.LocalBoxArtStyle

@Composable
internal fun rememberTileArtRatio(game: GamesViewGame, state: GamesViewState): Float {
    val fallback = LocalBoxArtStyle.current.aspectRatio
    return game.box3dPath?.takeIf { state.settings.boxArt3d }
        ?.let { rememberBox3dAspectRatio(it, fallback) }
        ?: rememberStoredCoverAspectRatio(state.coverOverrides[game.id] ?: game.coverPath, game.id, fallback)
}

@Composable
internal fun Modifier.wholeTileArt(game: GamesViewGame, state: GamesViewState): Modifier =
    if (LocalBoxArtStyle.current.nativeAspectRatio) fitCover(rememberTileArtRatio(game, state)) else this
