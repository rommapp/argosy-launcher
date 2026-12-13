package com.nendo.argosy.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.nendo.argosy.ui.common.backdropArtPath
import com.nendo.argosy.ui.common.rememberResolvedBackgroundPath
import com.nendo.argosy.ui.common.rememberResolvedCoverPath

@Immutable
data class HomeBackgroundArt(val path: String, val isScreenshot: Boolean)

/**
 * The art Home draws behind [game], picked by [backdropArtPath].
 */
@Composable
fun rememberHomeBackgroundArt(game: HomeGameUi): HomeBackgroundArt? {
    val background = rememberResolvedBackgroundPath(game.id, game.backgroundPath)
    val cover = rememberResolvedCoverPath(game.id, game.coverPath)
    val chosen = backdropArtPath(background, cover) ?: return null
    return HomeBackgroundArt(chosen, game.backgroundIsScreenshotOrArt && chosen == background)
}
