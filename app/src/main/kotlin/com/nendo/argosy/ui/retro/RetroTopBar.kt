package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

const val RETRO_TOP_BAR_HEIGHT = 35

private const val ICON_PITCH = 25
private const val BAR_TOP = 5
private const val BAR_PAD = 9
private const val EDGE = 5
private const val JUMP_ROOM = 153
private const val CLOCK_WIDTH = 130
private const val CLOCK_MARGIN = 12
private const val LABEL_LEFT = 24
private const val LABEL_WIDTH = 108
private const val LABEL_TOP = 8
private const val LABEL_HEIGHT = 17
private const val MARK_SIDE = 15
private const val MARK_TOP = 9
private const val TAG_HEIGHT = 18
private const val TAG_PAD = 16

/**
 * One icon of the top bar.
 */
data class RetroBarPage(val icon: PixelSprite, val name: String)

/**
 * What the top bar shows. [focused] is the highlighted slot, with the clock after the last page, and
 * null while the bar has no focus. [jump] is what the shoulder buttons change, with their names.
 */
data class RetroBarState(
    val pages: List<RetroBarPage>,
    val current: Int,
    val focused: Int?,
    val clockName: String,
    val jump: RetroJump?
)

data class RetroJump(val label: String, val previous: String, val next: String)

/**
 * Where a tap on the top bar landed.
 */
sealed interface RetroBarTap {
    data class Page(val index: Int) : RetroBarTap
    data object Clock : RetroBarTap
    data object Previous : RetroBarTap
    data object Next : RetroBarTap
}

internal class RetroBarLayout(val width: Int, count: Int, focused: Int?, current: Int) {
    val shown: IntRange
    val left: Int
    val barWidth: Int
    val clockLeft = width - CLOCK_MARGIN - CLOCK_WIDTH
    val showsJump: Boolean

    init {
        val room = (clockLeft - 2 * EDGE - BAR_PAD) / ICON_PITCH
        val fits = minOf(count, room.coerceAtLeast(1))
        val anchor = (focused ?: current).coerceIn(0, (count - 1).coerceAtLeast(0))
        val first = (anchor - fits / 2).coerceIn(0, count - fits)
        shown = first until first + fits
        barWidth = fits * ICON_PITCH + BAR_PAD
        val centered = (width - barWidth) / 2
        showsJump = centered >= JUMP_ROOM && centered + barWidth <= clockLeft - EDGE
        left = if (showsJump) centered else EDGE
    }

    fun iconLeft(index: Int): Int = left + EDGE + (index - shown.first) * ICON_PITCH

    fun slotCenter(index: Int): Int =
        if (index in shown) iconLeft(index) + ICON_PITCH / 2 - 1 else clockLeft + CLOCK_WIDTH / 2

    fun tapAt(x: Int): RetroBarTap? = when {
        x >= clockLeft -> RetroBarTap.Clock
        x in left until left + barWidth ->
            RetroBarTap.Page((shown.first + (x - left - EDGE) / ICON_PITCH).coerceIn(shown))
        showsJump && x < JUMP_ROOM / 2 -> RetroBarTap.Previous
        showsJump && x < JUMP_ROOM -> RetroBarTap.Next
        else -> null
    }
}

/**
 * The top of the console: what the shoulder buttons change, the app's pages, and the clock.
 */
@Composable
fun RetroTopBar(state: RetroBarState, skin: RetroSkin, onTap: (RetroBarTap) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalRetroAccent.current
    val ring = rememberRetroPulse(accent, active = state.focused != null)
    val currentOnTap by rememberUpdatedState(onTap)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth.value.roundToInt()
        val layout = remember(width, state.pages.size, state.focused, state.current) {
            RetroBarLayout(width, state.pages.size, state.focused, state.current)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(RETRO_TOP_BAR_HEIGHT.dp)
                .graphicsLayer()
                .pointerInput(layout) {
                    detectTapGestures { at -> layout.tapAt((at.x / density).toInt())?.let(currentOnTap) }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                shellTop(skin)
                iconBar(state, layout, skin, accent)
                state.focused?.let { focusedSlot(it, state, layout, ring()) }
                pixelBevel(layout.clockLeft, LABEL_TOP, CLOCK_WIDTH, LABEL_HEIGHT, wellOf(skin))
                state.focused?.takeIf { it in layout.shown }?.let { icon(state.pages[it], layout.iconLeft(it), accent) }
                if (layout.showsJump && state.jump != null) jumpBox(skin)
            }
            RetroClock(Modifier.offset(layout.clockLeft.dp, LABEL_TOP.dp).size(CLOCK_WIDTH.dp, LABEL_HEIGHT.dp))
            state.jump?.takeIf { layout.showsJump }?.let { JumpLabels(it) }
        }
        state.focused?.let { focused ->
            val name = if (focused in state.pages.indices) state.pages[focused].name else state.clockName
            FocusTag(name, layout.slotCenter(focused), width)
        }
    }
}

private fun wellOf(skin: RetroSkin) = PixelBevel(high = skin.ink, face = skin.ink, low = skin.bright, edge = skin.ink, corner = 3)

private fun DrawScope.shellTop(skin: RetroSkin) {
    pixelRect(0, 0, pixelWidth, 34, skin.shell)
    pixelRect(0, 0, pixelWidth, 2, skin.bright)
    for (x in 0 until pixelWidth step 8) {
        pixelRect(x, 0, 5, 3, skin.low)
        pixelRect(x, 3, 5, 1, skin.bright)
    }
    pixelRect(0, 31, pixelWidth, 1, skin.stripe ?: skin.low)
    pixelRect(0, 32, pixelWidth, 2, skin.ink)
    pixelRect(0, 34, pixelWidth, 1, RetroColors.cast)
}

private fun DrawScope.iconBar(state: RetroBarState, layout: RetroBarLayout, skin: RetroSkin, accent: RetroAccent) {
    pixelBevel(
        layout.left, BAR_TOP, layout.barWidth, ICON_PITCH,
        PixelBevel(high = skin.low, face = skin.ink, low = skin.bright, edge = skin.low, corner = 4)
    )
    layout.shown.forEach { index ->
        val x = layout.iconLeft(index)
        if (index == state.current) pixelRound(x, BAR_TOP + 3, 22, 19, 3, accent.fill)
        icon(state.pages[index], x, accent)
    }
}

private fun DrawScope.icon(page: RetroBarPage, x: Int, accent: RetroAccent) =
    pixelSprite(page.icon, x + 5, BAR_TOP + 7, SpriteInk(accent = accent.block))

private fun DrawScope.focusedSlot(focused: Int, state: RetroBarState, layout: RetroBarLayout, ring: Color) {
    if (focused in state.pages.indices) {
        pixelRound(layout.iconLeft(focused) - 1, BAR_TOP + 2, 24, 21, 3, ring)
    } else {
        pixelRound(layout.clockLeft - 2, LABEL_TOP - 2, CLOCK_WIDTH + 4, LABEL_HEIGHT + 4, 3, ring)
    }
}

private fun DrawScope.jumpBox(skin: RetroSkin) {
    val mark = PixelBevel(high = skin.bright, face = skin.low, low = skin.ink, edge = skin.ink, corner = 3)
    pixelBevel(EDGE + 1, MARK_TOP, MARK_SIDE, MARK_SIDE, mark)
    pixelBevel(LABEL_LEFT + LABEL_WIDTH + 3, MARK_TOP, MARK_SIDE, MARK_SIDE, mark)
    pixelBevel(LABEL_LEFT, LABEL_TOP, LABEL_WIDTH, LABEL_HEIGHT, wellOf(skin))
}

@Composable
private fun JumpLabels(jump: RetroJump) {
    val center = pixelAligned(Alignment.Center)
    Box(Modifier.offset((EDGE + 1).dp, MARK_TOP.dp).size(MARK_SIDE.dp), contentAlignment = center) {
        PixelText(jump.previous, PixelFont.LABEL, RetroColors.white, shadow = true)
    }
    Box(Modifier.offset(LABEL_LEFT.dp, LABEL_TOP.dp).size(LABEL_WIDTH.dp, LABEL_HEIGHT.dp), contentAlignment = center) {
        PixelText(jump.label, PixelFont.LABEL, RetroColors.white, shadow = true)
    }
    Box(
        Modifier.offset((LABEL_LEFT + LABEL_WIDTH + 3).dp, MARK_TOP.dp).size(MARK_SIDE.dp),
        contentAlignment = center
    ) {
        PixelText(jump.next, PixelFont.LABEL, RetroColors.white, shadow = true)
    }
}

@Composable
private fun FocusTag(name: String, center: Int, width: Int) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val line = remember(name) { lines.line(name, PixelFont.BODY) }
    val tagWidth = line.width + TAG_PAD
    val left = (center - tagWidth / 2).coerceIn(EDGE, (width - EDGE - tagWidth).coerceAtLeast(EDGE))
    Canvas(Modifier.offset(left.dp, RETRO_TOP_BAR_HEIGHT.dp).size(tagWidth.dp, TAG_HEIGHT.dp)) {
        pixelRound(0, 0, tagWidth, TAG_HEIGHT, 3, RetroColors.ink)
        pixelRound(1, 1, tagWidth - 2, TAG_HEIGHT - 2, 3, accent.button)
        line.drawShadowed(this, TAG_PAD / 2, 1, RetroColors.white)
    }
}
