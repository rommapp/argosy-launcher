package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.inPixels
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.screens.home.retro.RetroCovers
import com.nendo.argosy.ui.screens.library.LibraryCellUi
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import kotlin.math.roundToInt

private const val COVER_PITCH = 116
private const val SIDE = 12
private const val BIG = 4
private const val SPRITE_SIDE = 12
private const val LINE_HEIGHT = 16
private const val BODY_GAP = 6

/**
 * What the big window shows of the console under the hand: the picture picked for its card, some of
 * its covers, or a drawing when it has neither.
 */
@Composable
fun RetroConsolePreview(cell: LibraryCellUi, art: CardArt?, width: Int, covers: RetroCovers, modifier: Modifier = Modifier) {
    val accent = LocalRetroAccent.current
    val artSize = if (width >= PixelCoverSize.SCENE.width + SIDE) PixelCoverSize.SCENE else PixelCoverSize.FOCUSED
    LaunchedEffect(covers, art, artSize, cell.fanCoverPaths) {
        if (art != null) {
            covers.preparePicture(art.path, artSize)
        } else {
            cell.fanCoverPaths.forEach { covers.preparePicture(it, PixelCoverSize.RESTING) }
        }
    }
    Canvas(modifier.clipToBounds()) {
        when {
            art != null -> covers.picture(art.path, artSize)?.let { framed(it, pixelWidth / 2) }
            cell.fanCoverPaths.isEmpty() -> drawing(if (cell.isMedia) PixelSprite.TV else PixelSprite.BOOKS, accent)
            else -> fan(cell.fanCoverPaths.map { covers.picture(it, PixelCoverSize.RESTING) })
        }
    }
}

private fun DrawScope.framed(cover: PixelCover, middle: Int) {
    val left = middle - cover.width / 2
    val top = (pixelHeight - cover.height) / 2
    pixelRect(left - 1, top - 1, cover.width + 2, cover.height + 2, RetroColors.shadow)
    pixelCover(cover, left, top, grey = false, fill = null)
}

private fun DrawScope.fan(covers: List<PixelCover?>) {
    val steps = (covers.size - 1).coerceAtLeast(1)
    val pitch = minOf(COVER_PITCH, (pixelWidth - PixelCoverSize.RESTING.width - 2 * SIDE) / steps)
    val first = (pixelWidth - pitch * (covers.size - 1)) / 2
    covers.indices.reversed().forEach { index -> covers[index]?.let { framed(it, first + index * pitch) } }
}

private fun DrawScope.drawing(sprite: PixelSprite, accent: RetroAccent) = inPixels(density.roundToInt() * BIG) {
    pixelSprite(sprite, (pixelWidth - SPRITE_SIDE) / 2, (pixelHeight - SPRITE_SIDE) / 2, SpriteInk(accent = accent.block))
}

/**
 * A few centered lines in place of a window's content. [body] may be blank.
 */
@Composable
fun RetroMessage(title: String, body: String, modifier: Modifier = Modifier) {
    val lines = LocalPixelLines.current
    val bodyColor = LocalArgosyTheme.current.textSecondary
    Canvas(modifier) {
        val room = pixelWidth - 2 * SIDE
        fun wrapped(text: String) = wrapText(text) { lines.line(it, PixelFont.BODY).width <= room }
            .map { lines.fitting(it, PixelFont.BODY, room) }
        val titles = wrapped(title)
        val bodies = wrapped(body)
        val gap = if (bodies.isEmpty()) 0 else BODY_GAP
        var y = (pixelHeight - (titles.size + bodies.size) * LINE_HEIGHT - gap) / 2
        titles.forEach { line ->
            line.drawShadowed(this, (pixelWidth - line.width) / 2, y, RetroColors.white)
            y += LINE_HEIGHT
        }
        y += gap
        bodies.forEach { line ->
            line.drawShadowed(this, (pixelWidth - line.width) / 2, y, bodyColor)
            y += LINE_HEIGHT
        }
    }
}
