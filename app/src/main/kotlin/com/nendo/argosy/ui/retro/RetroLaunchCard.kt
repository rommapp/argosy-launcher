package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.wallpaper.LockScreenText
import kotlin.math.roundToInt

/**
 * How large the cards of the Home row are: the one under the cursor, and the ones at rest, whose
 * middles are [pitch] apart.
 */
enum class RetroCardSize(
    val width: Int,
    val height: Int,
    val restWidth: Int,
    val restHeight: Int,
    val pitch: Int,
    val cover: PixelCoverSize,
    val restCover: PixelCoverSize
) {
    NORMAL(154, 166, 114, 128, 124, PixelCoverSize.FOCUSED, PixelCoverSize.RESTING),
    TALL(250, 276, 176, 200, 206, PixelCoverSize.TALL_FOCUSED, PixelCoverSize.TALL_RESTING);

    companion object {
        private const val TALL_FROM = 600

        /**
         * The size for a screen [height] grid pixels tall.
         */
        fun on(height: Int): RetroCardSize = if (height >= TALL_FROM) TALL else NORMAL
    }
}

/**
 * How much of a card's height isn't its picture.
 */
const val RETRO_CARD_FOOT = 31

private const val PICTURE_TOP = 5
private const val TITLE_UP = 24
private const val BELOW_GAP = 12
private const val WIDEST = 504
private const val MARGIN = 20
private const val PLATE_HEIGHT = 35
private const val PAD = 7
private const val HUG = 14
private const val FADE_STEPS = 5
private const val OPAQUE = 255

/**
 * Where the title and the card of a starting game stand on a screen [height] tall: the title's top
 * and the card's middle.
 */
class RetroLaunchSpot(height: Int) {
    val size = RetroCardSize.on(height)
    val titleTop = height / 2 - TITLE_UP - size.cover.height / 2
    val cardCenter = height / 2 + 34
}

/**
 * The [cover] in its place on [card]. [bare] is how much of the card's frame is gone, from 0 to 1.
 */
fun DrawScope.cardCover(cover: PixelCover, card: PixelBox, bare: Float, grey: Boolean = false, fill: PixelFill? = null) {
    val left = card.left + (card.width - cover.width) / 2
    val top = card.top + PICTURE_TOP + (card.height - RETRO_CARD_FOOT - cover.height) / 2
    if (bare > 0f) {
        val cast = RetroColors.cast
        pixelRect(left + 2, top + 3, cover.width + 2, cover.height + 2, cast.copy(alpha = cast.alpha * bare))
    }
    pixelRect(left - 1, top - 1, cover.width + 2, cover.height + 2, RetroColors.shadow)
    pixelCover(cover, left, top, grey, fill)
}

/**
 * A place on the pixel grid.
 */
data class PixelBox(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Draws [block] with [share] of its strength, in a few flat steps.
 */
fun DrawScope.fadedTo(share: Float, block: DrawScope.() -> Unit) {
    val alpha = (share * FADE_STEPS).roundToInt() * OPAQUE / FADE_STEPS
    if (alpha == 0) return
    if (alpha == OPAQUE) return block()
    drawIntoCanvas { it.nativeCanvas.saveLayerAlpha(null, alpha) }
    block()
    drawIntoCanvas { it.nativeCanvas.restore() }
}

/**
 * [title] on its white plate at [top]. The plate goes from its whole width to the title's own as
 * [hug] goes from 0 to 1.
 */
fun DrawScope.titlePlate(title: String, top: Int, lines: PixelLines, edge: Color, hug: Float) {
    val widest = minOf(WIDEST, pixelWidth - 2 * MARGIN)
    val split = LockScreenText.splitTitle(title)
    val name = nameLine(lines, split.name, widest - 2 * PAD)
    val series = split.series?.let { lines.fitting(it, PixelFont.LABEL, widest - 2 * PAD) }
    val snug = (maxOf(name.width, series?.width ?: 0) + 2 * HUG).coerceAtMost(widest)
    val width = widest - ((widest - snug) * hug).roundToInt()
    val left = (pixelWidth - width) / 2
    pixelRound(left + 2, top + 2, width, PLATE_HEIGHT, 4, RetroColors.well)
    pixelRound(left, top, width, PLATE_HEIGHT, 4, edge)
    pixelRound(left + 1, top + 1, width - 2, PLATE_HEIGHT - 2, 4, RetroColors.paper)
    pixelRect(left + 4, top + 30, width - 8, 2, RetroColors.paperLow)
    series?.drawTo(this, (pixelWidth - series.width) / 2, top + 2, RetroColors.paperSeries)
    val drop = (if (series != null) 12 else 8) + if (name.font != PixelFont.HEADLINE) 3 else 0
    name.drawTo(this, (pixelWidth - name.width) / 2, top + drop, RetroColors.paperInk)
}

private fun nameLine(lines: PixelLines, name: String, width: Int): PixelLine =
    lines.line(name, PixelFont.HEADLINE).takeIf { it.width <= width } ?: lines.fitting(name, PixelFont.BODY, width)

/**
 * A starting game in the middle of the screen, where Home leaves it: [title] on its plate and the
 * cover at [coverPath]. [below] goes under them at the app's normal size.
 */
@Composable
fun RetroLaunchCard(coverPath: String?, title: String?, modifier: Modifier = Modifier, below: @Composable () -> Unit) {
    val store = rememberPixelCoverStore()
    val normalSize = LocalDensity.current
    PixelGrid(modifier) {
        val lines = LocalPixelLines.current
        val spot = RetroLaunchSpot(maxHeight.value.roundToInt())
        val size = spot.size
        val top = spot.cardCenter - size.height / 2
        LaunchedEffect(store, coverPath, size) { coverPath?.let { store.prepare(it, size.cover) } }
        Canvas(Modifier.fillMaxSize()) {
            val left = (pixelWidth / 2 - size.width / 2f).roundToInt()
            (store.cover(coverPath, size.cover) ?: keptLaunchCover(coverPath, size.cover))?.let { cover ->
                cardCover(cover, PixelBox(left, top, size.width, size.height), bare = 1f)
            }
            if (title != null) titlePlate(title, spot.titleTop, lines, RetroColors.well, hug = 1f)
        }
        Box(
            Modifier.offset(y = (top + size.height - RETRO_CARD_FOOT + PICTURE_TOP + BELOW_GAP).dp).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            CompositionLocalProvider(LocalDensity provides normalSize, content = below)
        }
    }
}
