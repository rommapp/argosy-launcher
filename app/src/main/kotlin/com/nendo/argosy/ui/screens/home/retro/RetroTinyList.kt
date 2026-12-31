package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroInk
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.theme.loopingFloat
import kotlin.math.roundToInt

const val RETRO_TINY_LIST_HEIGHT = 30

private const val MOST = 22
private const val PITCH = 16
private const val THUMB = 14
private const val LIST_TOP = 12
private const val ENDS_ROOM = 90
private const val BOB_MS = 1066

private class TinyLayout(cards: RetroCards, private val group: RetroGroup?, label: PixelLine?, width: Int) {
    private val whole = group?.range ?: cards.items.indices
    private val count = minOf(whole.count(), MOST, (width - 2 * ENDS_ROOM) / PITCH).coerceAtLeast(1)
    private val first = (cards.focusedIndex - count / 2).coerceIn(whole.first, (whole.last + 1 - count).coerceAtLeast(whole.first))
    val shown = first until (first + count).coerceAtMost(whole.last + 1)
    val labelWidth = label?.let { it.width + 12 } ?: 0
    private val total = labelWidth + count * PITCH + 6
    val listLeft = (width - total) / 2 + labelWidth + 4
    val left = listLeft - labelWidth - 6
    val right = listLeft + count * PITCH

    fun thumbLeft(index: Int): Int = listLeft + (index - shown.first) * PITCH

    fun indexAt(x: Int): Int? = (shown.first + (x - listLeft).floorDiv(PITCH)).takeIf { x >= listLeft && it in shown }
}

/**
 * Every game of the row, or of the letter the focused one is under, as tiny covers. The ends name
 * the letters on either side.
 */
@Composable
fun RetroTinyList(
    cards: RetroCards,
    groups: List<RetroGroup>,
    position: RetroRowPosition,
    covers: RetroCovers,
    skin: RetroSkin,
    actions: RetroHomeActions,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val group = groups.firstOrNull { cards.focusedIndex in it.range }
    val bob = rememberRetroBob()
    val currentCards by rememberUpdatedState(cards)
    val currentActions by rememberUpdatedState(actions)
    val nearby = shownThumbs(cards, group)
    LaunchedEffect(covers, nearby) { nearby.forEach { covers.prepare(it, PixelCoverSize.THUMB) } }
    fun layoutFor(cards: RetroCards, width: Int) = TinyLayout(cards, group, group?.let { lines.line(it.label, PixelFont.BODY) }, width)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(RETRO_TINY_LIST_HEIGHT.dp)
            .pointerInput(group) {
                detectTapGestures { at ->
                    val x = (at.x / density).roundToInt()
                    val layout = layoutFor(currentCards, (size.width / density).roundToInt())
                    when {
                        x < layout.left && group != null -> currentActions.onJump(-1)
                        x > layout.right && group != null -> currentActions.onJump(1)
                        else -> layout.indexAt(x)?.let(currentActions.onTap)
                    }
                }
            }
    ) {
        covers.frame
        val layout = layoutFor(cards, pixelWidth)
        pixelRect(layout.left, LIST_TOP, layout.right - layout.left + 4, 18, accent.ink.track)
        if (group != null) {
            letters(layout, lines, accent.ink, group, groups.beside(cards.focusedIndex, -1), groups.beside(cards.focusedIndex, 1))
        }
        layout.shown.forEach { index -> thumb(cards, covers, index, layout, accent) }
        val at = cards.focusedIndex - position.offsetOf(cards.focusedIndex)
        val ship = at.coerceIn(layout.shown.first - 0.4f, layout.shown.last + 0.4f) - layout.shown.first
        pixelSprite(
            PixelSprite.SHIP,
            (layout.listLeft + ship * PITCH).roundToInt() - 1,
            bob(),
            SpriteInk(body = RetroColors.shipHull, accent = skin.patternHigh, second = skin.patternHigh)
        )
    }
}

private fun shownThumbs(cards: RetroCards, group: RetroGroup?) =
    TinyLayout(cards, group, null, Int.MAX_VALUE / 2).shown.mapNotNull { cards.items.getOrNull(it) }

@Composable
internal fun rememberRetroBob(): () -> Int {
    val turn by rememberInfiniteTransition(label = "retro-ship").loopingFloat(
        initialValue = 0f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(BOB_MS, easing = LinearEasing)),
        label = "retro-ship"
    )
    val step by remember { derivedStateOf { turn.toInt() % 2 } }
    return { step }
}

private fun DrawScope.letters(
    layout: TinyLayout,
    lines: PixelLines,
    ink: RetroInk,
    group: RetroGroup,
    previous: RetroGroup?,
    next: RetroGroup?
) {
    val middle = LIST_TOP + 1
    val label = lines.line(group.label, PixelFont.BODY)
    pixelRound(layout.left + 2, middle, layout.labelWidth, 16, 3, RetroColors.signal)
    label.drawTo(this, layout.left + 8, middle, RetroColors.signalInk)
    previous?.let {
        val line = lines.line(it.label, PixelFont.BODY)
        val left = layout.left - 12 - line.width
        line.drawShadowed(this, left, middle, ink.text)
        pixelMark(PixelMark.LEFT, left - 8, middle + 4, ink.signal)
    }
    next?.let {
        val line = lines.line(it.label, PixelFont.BODY)
        line.drawShadowed(this, layout.right + 12, middle, ink.text)
        pixelMark(PixelMark.RIGHT, layout.right + 16 + line.width, middle + 4, ink.signal)
    }
}

private fun DrawScope.thumb(cards: RetroCards, covers: RetroCovers, index: Int, layout: TinyLayout, accent: RetroAccent) {
    val item = cards.items.getOrNull(index) ?: return
    val x = layout.thumbLeft(index)
    val isFocused = index == cards.focusedIndex
    if (isFocused) pixelRect(x - 1, LIST_TOP + 1, THUMB + 2, THUMB + 2, accent.ring[1])
    val cover = covers.cover(item, PixelCoverSize.THUMB)
    if (cover == null) {
        pixelRect(x, LIST_TOP + 2, THUMB, THUMB, accent.ink.card)
    } else {
        pixelCover(cover, x, LIST_TOP + 2, grey = !item.isHere, fill = null)
    }
    if (!isFocused) pixelRect(x, LIST_TOP + 2, THUMB, THUMB, accent.ink.dimmed)
}
