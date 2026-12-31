package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.retroScrollbar
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val TICKS_LEFT = 6
private const val TAG_HEIGHT = 18
private const val TAG_PAD = 6
private const val TAG_GAP = 4

/**
 * The groups the games can be jumped through. [focusedIndex] is null while they have no focus.
 */
data class RetroJumps(val labels: List<String>, val current: String, val focusedIndex: Int?)

/**
 * Where the covers are scrolled to: [shown] of their [count] rows.
 */
@Composable
fun RetroGridScrollbar(scroll: RetroScroll, shown: Int, count: Int, modifier: Modifier = Modifier) {
    val color = LocalArgosyTheme.current.textSecondary
    Canvas(modifier) { retroScrollbar(0, 0, pixelHeight, scroll.firstRow, shown, count, color) }
}

/**
 * A tick for every jump label, left of the covers. The focused label is spelled out over them.
 */
@Composable
fun RetroJumpRail(jumps: RetroJumps, onJump: (String) -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val labels = remember(jumps.labels) { jumps.labels.takeIf { it.size >= GAMES_VIEW_MIN_JUMP_LABELS }.orEmpty() }
    val currentOnJump by rememberUpdatedState(onJump)
    fun labelAt(y: Float, height: Int, density: Float): String? =
        RetroTicks(labels.size, (height / density).toInt()).indexAt((y / density).toInt())?.let(labels::getOrNull)
    Canvas(
        modifier
            .pointerInput(labels) {
                detectTapGestures { at -> labelAt(at.y, size.height, density)?.let { currentOnJump(it) } }
            }
            .pointerInput(labels) {
                var last: String? = null
                detectVerticalDragGestures(onDragStart = { last = null }) { change, _ ->
                    change.consume()
                    val label = labelAt(change.position.y, size.height, density)
                    if (label != null && label != last) currentOnJump(label)
                    last = label
                }
            }
    ) {
        val ticks = RetroTicks(labels.size, pixelHeight)
        labels.forEachIndexed { index, label ->
            val color = if (label == jumps.current) RetroColors.signal else accent.button
            pixelRect(TICKS_LEFT, ticks.topOf(index), ticks.side, ticks.side, color)
        }
        jumps.focusedIndex?.let { focused ->
            labels.getOrNull(focused)?.let { label ->
                val left = TICKS_LEFT + ticks.side + TAG_GAP
                tag(lines.line(label, PixelFont.BODY), left, ticks.topOf(focused) + ticks.side / 2)
            }
        }
    }
}

private fun DrawScope.tag(label: PixelLine, left: Int, middle: Int) {
    val width = label.width + 2 * TAG_PAD
    val top = (middle - TAG_HEIGHT / 2).coerceIn(0, pixelHeight - TAG_HEIGHT)
    pixelRound(left - 1, top - 1, width + 2, TAG_HEIGHT + 2, 3, RetroColors.ink)
    pixelRound(left, top, width, TAG_HEIGHT, 3, RetroColors.signal)
    label.drawTo(this, left + TAG_PAD, top + 1, RetroColors.signalInk)
}
