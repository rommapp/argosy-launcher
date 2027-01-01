package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import com.nendo.argosy.ui.gamesview.toCardUi
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.retro.RetroCovers
import com.nendo.argosy.ui.screens.home.retro.RetroFillsEffect
import com.nendo.argosy.ui.screens.home.retro.isHere
import com.nendo.argosy.ui.screens.library.LibraryGameUi
import com.nendo.argosy.ui.screens.library.toGamesViewGame
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val NAME_PAD = 2
private const val NAME_UP = 4
private const val CHECK_BOX = 7
private const val RUNNER_DOTS = 5
private const val RUNNER_PITCH = 3

/**
 * The games behind the grid. The cursor on [focusedIndex] is drawn while it [showsCursor], and pulses
 * while the covers are [active]. [repaired] are covers that were fetched again after failing.
 */
data class RetroTiles(
    val games: List<LibraryGameUi>,
    val focusedIndex: Int,
    val showsCursor: Boolean,
    val active: Boolean,
    val repaired: Map<Long, String>
)

/**
 * What touch does on the covers.
 */
data class RetroTileActions(val onTap: (Int) -> Unit, val onHold: (Int) -> Unit, val onDrag: () -> Unit)

private class NearbyTiles(val first: Int, val items: List<HomeRowItem.Game>)

fun LibraryGameUi.toRetroItem(): HomeRowItem.Game = HomeRowItem.Game(toGamesViewGame().toCardUi())

/**
 * The covers of one set of games, [columns] to a row.
 */
@Composable
fun RetroTileGrid(
    tiles: RetroTiles,
    shape: RetroLibraryShape,
    scroll: RetroScroll,
    covers: RetroCovers,
    indicatorFor: (Long) -> GameDownloadIndicator,
    actions: RetroTileActions,
    modifier: Modifier = Modifier
) {
    val columns = shape.columns
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val restingRing = LocalArgosyTheme.current.textFaint
    val pulse = rememberRetroPulse(accent, active = tiles.active && tiles.showsCursor)
    val nearby = rememberNearby(tiles.games, shape, scroll)
    LaunchedEffect(covers, nearby, tiles.repaired, shape.cover) { nearby.items.forEach { covers.prepare(it, shape.cover) } }
    RetroFillsEffect(covers, nearby.items, nearby.items) { item ->
        (item as? HomeRowItem.Game)?.let { indicatorFor(it.game.id) } ?: GameDownloadIndicator.NONE
    }
    val count by rememberUpdatedState(tiles.games.size)
    val currentActions by rememberUpdatedState(actions)
    fun indexAt(at: Offset, density: Float): Int? {
        val column = ((at.x / density).toInt() / shape.tileWidth).coerceIn(0, columns - 1)
        val row = ((at.y / density).toInt() + scroll.pixels) / shape.tileHeight
        return (row * columns + column).takeIf { it in 0 until count }
    }
    Canvas(
        modifier
            .clipToBounds()
            .pointerInput(scroll, shape) {
                detectTapGestures(
                    onTap = { at -> indexAt(at, density)?.let { currentActions.onTap(it) } },
                    onLongPress = { at -> indexAt(at, density)?.let { currentActions.onHold(it) } }
                )
            }
            .dragsRows(scroll) { currentActions.onDrag() }
    ) {
        covers.frame
        val painter = TilePainter(covers, lines, accent, shape.cover)
        nearby.items.forEachIndexed { place, item ->
            val index = nearby.first + place
            val y = index / columns * shape.tileHeight - scroll.pixels
            if (y <= -shape.tileHeight || y >= pixelHeight) return@forEachIndexed
            val ring = when {
                index != tiles.focusedIndex || !tiles.showsCursor -> null
                tiles.active -> pulse()
                else -> restingRing
            }
            with(painter) { tile(item, index % columns * shape.tileWidth, y, ring) }
        }
    }
}

@Composable
private fun rememberNearby(games: List<LibraryGameUi>, shape: RetroLibraryShape, scroll: RetroScroll): NearbyTiles {
    val columns = shape.columns
    val rows by remember(games, shape, scroll) {
        derivedStateOf { rowsAround(scroll.firstRow, shape.rows, rowCount(games.size, columns)) }
    }
    return remember(games, columns, rows) {
        val first = (rows.first * columns).coerceAtMost(games.size)
        val end = ((rows.last + 1) * columns).coerceIn(first, games.size)
        NearbyTiles(first, games.subList(first, end).map { it.toRetroItem() })
    }
}

private class TilePainter(
    private val covers: RetroCovers,
    private val lines: PixelLines,
    private val accent: RetroAccent,
    private val room: PixelCoverSize
) {
    fun DrawScope.tile(item: HomeRowItem.Game, x: Int, y: Int, ring: Color?) {
        val left = x + TILE_RIM
        val top = y + TILE_RIM
        val width = room.width
        val height = room.height
        if (ring != null) pixelRound(x, y, width + 2 * TILE_RIM, height + 2 * TILE_RIM, 3, ring)
        pixelRect(left, top, width, height, if (ring != null) accent.well else accent.ink.tile)
        val cover = covers.cover(item, room)
        val fill = covers.fill(item)
        if (cover != null) {
            val isGrey = !item.isHere && ring == null
            pixelCover(cover, left + (width - cover.width) / 2, top + (height - cover.height) / 2, isGrey, fill)
        } else if (item.game.coverPath == null) {
            val name = lines.fitting(item.game.title, PixelFont.LABEL, width - 2 * NAME_PAD)
            name.drawShadowed(this, left + (width - name.width) / 2, top + height / 2 - NAME_UP, if (ring != null) RetroColors.white else accent.ink.text)
        }
        covers.runnerAt(item, RUNNER_DOTS)?.let { lit ->
            val start = left + (width - RUNNER_DOTS * RUNNER_PITCH) / 2
            pixelRect(start - 1, top + height - CHECK_BOX, RUNNER_DOTS * RUNNER_PITCH + 1, CHECK_BOX, RetroColors.well)
            repeat(RUNNER_DOTS) { dot ->
                val color = if (dot == lit) accent.blockLight else RetroColors.empty
                pixelRect(start + dot * RUNNER_PITCH, top + height - CHECK_BOX + 3, RUNNER_PITCH - 1, RUNNER_PITCH - 1, color)
            }
        }
        if (item.game.isDownloaded && fill == null) {
            pixelRect(left + width - CHECK_BOX, top + height - CHECK_BOX, CHECK_BOX, CHECK_BOX, RetroColors.well)
            pixelMark(PixelMark.CHECK, left + width - CHECK_BOX + 1, top + height - CHECK_BOX + 1, RetroColors.good, shadow = false)
        }
    }
}
