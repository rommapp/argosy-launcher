package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelBox
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RETRO_CARD_FOOT
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroCardSize
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.cardCover
import com.nendo.argosy.ui.retro.fadedTo
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sign

private const val SHOULDER = 18
private const val FOOT = RETRO_CARD_FOOT
private const val BLOCKS = 10
private const val RUNNER_BLOCKS = 3
private const val BLOCK_PITCH = 4
private const val CUP_BAR = 24
private const val CUP_LEFT = 55
private const val PLATE_ICON = 16
private const val PLATE_LIFT = 16
private const val PLATE_MARGIN = 20
private const val ASIDE_LEFT = 104
private const val SCATTER = 420f
private val NOT_DIGITS = Regex("\\D+")

/**
 * The row the cards draw: its [items], the one under the cursor and whether it holds focus.
 * [saveCounts] are the saves of the games that were counted.
 */
data class RetroCards(
    val items: List<HomeRowItem>,
    val focusedIndex: Int,
    val active: Boolean,
    val saveCounts: Map<Long, Int> = emptyMap()
) {
    val loops: Boolean get() = items.size >= RETRO_LOOP_FROM

    /**
     * The places on a grid [width] wide with cards of [size], with the focused one first and the
     * farthest last.
     */
    fun around(width: Int, size: RetroCardSize): List<Int> {
        if (items.isEmpty()) return emptyList()
        val reach = ceil(width / 2f / size.pitch).toInt() + 1
        val near = (0..reach).flatMap { listOf(focusedIndex + it, focusedIndex - it) }
        return near.mapNotNull { index -> if (loops) index.mod(items.size) else index.takeIf { it in items.indices } }.distinct()
    }
}

/**
 * Where a row of cards of [size] stands. [lift] is how far the drawer under it has raised it, and
 * [aside] goes to 1 as its preview pushes the focused card left and the others away. As [leave] goes to
 * 1, the others move off the screen and only the focused cover is left, at [launchCenterY].
 */
class RetroStage(
    val size: RetroCardSize,
    val centerY: Int,
    val launchCenterY: Int,
    val lift: () -> Float,
    val aside: () -> Float,
    val leave: () -> Float
)

private class Card(offset: Float, middle: Int, stage: RetroStage) {
    private val push = stage.aside() * (if (offset == 0f) (ASIDE_LEFT - middle).toFloat() else offset * SCATTER) +
        stage.leave() * offset * SCATTER
    val bare = if (abs(offset) < 0.5f) stage.leave() else 0f
    val grow = 1 - abs(offset).coerceAtMost(1f)
    private val size = stage.size
    val width = size.restWidth + (grow * (size.width - size.restWidth)).roundToInt()
    val height = size.restHeight + (grow * (size.height - size.restHeight)).roundToInt()
    val left = (middle + offset * size.pitch +sign(offset) * (1 - grow) * SHOULDER + push - width / 2f).roundToInt()
    val top = stage.centerY + (stage.leave() * (stage.launchCenterY - stage.centerY)).roundToInt() -
        stage.lift().roundToInt() - height / 2

    operator fun contains(at: Offset): Boolean =
        at.x >= left && at.x < left + width && at.y >= top && at.y < top + height
}

/**
 * One row of game cards on [stage], with the focused one larger in the middle.
 */
@Composable
fun RetroCardRow(
    cards: RetroCards,
    position: RetroRowPosition,
    covers: RetroCovers,
    stage: RetroStage,
    skin: RetroSkin,
    actions: RetroHomeActions,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val pulse = rememberRetroPulse(accent, active = cards.active)
    val playersLabel = stringResource(R.string.retro_home_card_players)
    val current by rememberUpdatedState(cards)
    val currentActions by rememberUpdatedState(actions)
    fun indexAt(at: Offset, width: Int, step: Float): Int? =
        current.around((width / step).roundToInt(), stage.size).firstOrNull { index ->
            Offset(at.x / step, at.y / step) in Card(position.offsetOf(index), (width / step / 2).roundToInt(), stage)
        }
    Canvas(
        modifier
            .fillMaxSize()
            .pointerInput(position, stage) {
                detectTapGestures(
                    onTap = { at -> indexAt(at, size.width, density)?.let { currentActions.onTap(it) } },
                    onLongPress = { at -> indexAt(at, size.width, density)?.let { currentActions.onHold(it) } }
                )
            }
            .pointerInput(position, stage) {
                var travelled = 0f
                detectHorizontalDragGestures(onDragStart = { travelled = 0f }) { change, amount ->
                    change.consume()
                    travelled += amount
                    val pitch = stage.size.pitch * density
                    if (abs(travelled) >= pitch / 2) {
                        currentActions.onSwipe(if (travelled < 0) 1 else -1)
                        travelled -= sign(travelled) * pitch
                    }
                }
            }
    ) {
        covers.frame
        val painter = CardPainter(cards, covers, skin, accent, lines, playersLabel, stage.size)
        cards.around(pixelWidth, stage.size)
            .map { it to position.offsetOf(it) }
            .sortedByDescending { abs(it.second) }
            .forEach { (index, offset) ->
                val card = Card(offset, pixelWidth / 2, stage)
                if (card.left < pixelWidth && card.left + card.width > 0) {
                    with(painter) { draw(index, card, pulse().takeIf { index == cards.focusedIndex }) }
                }
            }
    }
}

private class CardPainter(
    private val cards: RetroCards,
    private val covers: RetroCovers,
    private val skin: RetroSkin,
    private val accent: RetroAccent,
    private val lines: PixelLines,
    private val playersLabel: String,
    private val cardSize: RetroCardSize
) {
    fun DrawScope.draw(index: Int, card: Card, ring: Color?) {
        val item = cards.items.getOrNull(index) ?: return
        val shownRing = ring?.takeIf { cards.active }
        val text = if (shownRing != null) RetroColors.white else accent.ink.text
        fadedTo(1 - card.bare) {
            frame(card, shownRing)
            foot(item, card, text)
        }
        picture(item, card, text)
    }

    private fun DrawScope.frame(card: Card, ring: Color?) {
        val on = ring != null
        val rim = if (on) 2 else 0
        val x = card.left
        val y = card.top
        val width = card.width
        val height = card.height
        pixelRound(x + 3, y + 4, width, height, 4, RetroColors.cast)
        pixelRound(x - rim, y - rim, width + 2 * rim, height + 2 * rim, 4, if (on) accent.deep else RetroColors.well)
        pixelRound(x + 1 - rim, y + 1 - rim, width - 2 + 2 * rim, height - 2 + 2 * rim, 4, ring ?: skin.low)
        pixelRound(x + 3, y + 3, width - 6, height - 6, 3, if (on) accent.fill else accent.ink.card)
        pixelRect(x + 4, y + 5, width - 8, height - FOOT, if (on) accent.well else accent.ink.cardWell)
    }

    private fun DrawScope.picture(item: HomeRowItem, card: Card, text: Color) {
        val big = if (card.grow > 0.5f) covers.cover(item, cardSize.cover) else null
        val cover = big ?: covers.cover(item, cardSize.restCover)
        if (cover == null) {
            if (!covers.hasPicture(item)) fadedTo(1 - card.bare) { nameplate(item, card, text) }
            return
        }
        val place = PixelBox(card.left, card.top, card.width, card.height)
        cardCover(cover, place, card.bare, grey = !item.isHere, fill = covers.fill(item))
    }

    private fun DrawScope.nameplate(item: HomeRowItem, card: Card, text: Color) {
        val name = when (item) {
            is HomeRowItem.Game -> item.game.title
            is HomeRowItem.Media -> item.media.title
            is HomeRowItem.ViewAll, is HomeRowItem.Section -> return
        }
        val middle = card.top + 5 + (card.height - FOOT) / 2
        pixelSprite(PixelSprite.PAD, card.left + (card.width - PLATE_ICON) / 2, middle - PLATE_LIFT, SpriteInk(accent = skin.pattern))
        val line = lines.fitting(name, PixelFont.BODY, card.width - PLATE_MARGIN)
        line.drawShadowed(this, card.left + (card.width - line.width) / 2, middle, text)
    }

    private fun DrawScope.foot(item: HomeRowItem, card: Card, text: Color) {
        val x = card.left
        val y = card.top + card.height - 20
        val width = card.width
        val wide = card.grow > 0.5f
        val fill = covers.fill(item)
        val game = (item as? HomeRowItem.Game)?.game
        val runner = covers.runnerAt(item, BLOCKS + RUNNER_BLOCKS)
        when {
            runner != null -> blocks(x + 9, y + 4) { it in runner - RUNNER_BLOCKS until runner }
            fill != null -> blocks(ceil(fill.dropped * BLOCKS).toInt(), x + 9, y + 4)
            !item.isHere -> pixelMark(PixelMark.DOWNLOAD, x + 9, y + 4, text)
            game != null -> {
                blocks(cards.saveCounts[game.id] ?: 0, x + 9, y + 4)
                if (wide && game.achievementCount > 0) trophies(game, x + CUP_LEFT, y + 1)
            }
            item is HomeRowItem.Media && item.media.progressFraction > 0f ->
                bar(x + 9, y + 4, width - 18, item.media.progressFraction)
        }
        if (game != null) players(game, x + width - 24, y, text)
    }

    private fun DrawScope.blocks(lit: Int, x: Int, y: Int) = blocks(x, y) { it < lit }

    private inline fun DrawScope.blocks(x: Int, y: Int, isLit: (Int) -> Boolean) = repeat(BLOCKS) { index ->
        val left = x + index * BLOCK_PITCH
        pixelRect(left, y, BLOCK_PITCH - 1, 6, RetroColors.well)
        if (isLit(index)) {
            pixelRect(left, y, BLOCK_PITCH - 1, 6, accent.block)
            pixelRect(left, y, BLOCK_PITCH - 1, 1, accent.blockLight)
        } else {
            pixelRect(left + 1, y + 1, BLOCK_PITCH - 3, 4, RetroColors.empty)
        }
    }

    private fun DrawScope.trophies(game: HomeGameUi, x: Int, y: Int) {
        pixelSprite(PixelSprite.CUP, x, y, SpriteInk(accent = accent.block))
        bar(x + 14, y + 3, CUP_BAR, game.earnedAchievementCount / game.achievementCount.toFloat())
    }

    private fun DrawScope.bar(x: Int, y: Int, width: Int, share: Float) {
        pixelRect(x, y, width, 5, RetroColors.well)
        pixelRect(x + 1, y + 1, ((width - 2) * share.coerceIn(0f, 1f)).roundToInt(), 3, RetroColors.signal)
    }

    private fun DrawScope.players(game: HomeGameUi, x: Int, y: Int, text: Color) {
        val most = game.players?.split(NOT_DIGITS)?.mapNotNull { it.toIntOrNull() }?.maxOrNull() ?: return
        pixelSprite(PixelSprite.PAD, x, y + 2, SpriteInk(accent = skin.pattern))
        val line = lines.line(playersLabel.format(most), PixelFont.LABEL)
        line.drawShadowed(this, x - 3 - line.width, y + 2, text)
    }
}
