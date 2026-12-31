package com.nendo.argosy.ui.screens.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.isTitleCardPick
import com.nendo.argosy.ui.common.backdropArtPath
import com.nendo.argosy.ui.common.landscapeArtSource
import com.nendo.argosy.ui.common.rememberResolvedArt
import com.nendo.argosy.ui.common.rememberResolvedBackgroundPath
import com.nendo.argosy.ui.common.rememberResolvedCoverPath

@Immutable
data class HomeBackgroundArt(
    val path: String,
    val isScreenshot: Boolean,
    val isTitleCard: Boolean = false,
    val focusX: Float? = null
)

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

/**
 * The art Columns draws for [game], in its column and across the screen at launch. Art the player
 * picked is always kept. Null while the game's files are still being measured.
 */
@Composable
fun rememberHomeColumnArt(game: HomeGameUi): HomeBackgroundArt? {
    val stored = rememberResolvedArt(game.id)
    stored?.columnsPath?.let { path ->
        return HomeBackgroundArt(path, isScreenshot = false, isTitleCardPick(path), stored.columnsFocusX)
    }
    val plain = rememberHomeBackgroundArt(game)
    val picked = stored?.overriddenSlots?.contains(ArtSlot.BACKGROUND) == true
    val cover = rememberResolvedCoverPath(game.id, game.coverPath)?.takeIf { it.startsWith("/") }
    val background = plain?.path?.takeIf { it.startsWith("/") && it != cover }
    if (picked || cover == null) return plain
    val context = LocalContext.current
    val source = remember(context) { landscapeArtSource(context) }
    var resolved by remember(source, game.id, background, cover) {
        mutableStateOf(source.peek(background, cover) to false)
    }
    LaunchedEffect(source, game.id, background, cover) {
        resolved = source.resolve(game.id, background, cover) to true
    }
    val (art, isSettled) = resolved
    return when {
        art == null -> plain.takeIf { isSettled }
        art.isTitleCard -> HomeBackgroundArt(art.path, isScreenshot = false, isTitleCard = true)
        else -> plain
    }
}
