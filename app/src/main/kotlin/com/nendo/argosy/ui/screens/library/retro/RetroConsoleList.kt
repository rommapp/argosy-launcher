package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.retroScrollbar
import com.nendo.argosy.ui.screens.home.retro.rememberRetroBob
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val NAME_LEFT = 22
private const val HAND_LEFT = 2
private const val ARROW_LEFT = 12
private const val END_PAD = 6
private const val COUNT_GAP = 6
private const val HELD_LEFT = 6
private const val HELD_MARKS_LEFT = 11
private const val SCROLL_ROOM = 4

data class RetroConsole(val name: String, val count: String)

/**
 * The list of consoles. [marked] is the one the page is about, under the hand while the list
 * [hasFocus] and beside a small arrow while it doesn't. [isHeld] while it is being moved.
 */
data class RetroConsoles(
    val rows: List<RetroConsole>,
    val marked: Int,
    val hasFocus: Boolean,
    val isHeld: Boolean
)

/**
 * The consoles and media libraries, one to a row with how much each holds.
 */
@Composable
fun RetroConsoleList(
    consoles: RetroConsoles,
    shown: Int,
    onTap: (Int) -> Unit,
    onHold: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberRetroScroll(CONSOLE_ROW, RetroFollow(consoles.marked.coerceAtLeast(0), shown, consoles.rows.size))
    val accent = LocalRetroAccent.current
    val theme = LocalArgosyTheme.current
    val lines = LocalPixelLines.current
    val bob = rememberRetroBob()
    val count by rememberUpdatedState(consoles.rows.size)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnHold by rememberUpdatedState(onHold)
    fun indexAt(y: Float, density: Float): Int? =
        (((y / density).toInt() + scroll.pixels) / CONSOLE_ROW).takeIf { it in 0 until count }
    Canvas(
        modifier
            .clipToBounds()
            .pointerInput(scroll) {
                detectTapGestures(
                    onTap = { at -> indexAt(at.y, density)?.let { currentOnTap(it) } },
                    onLongPress = { at -> indexAt(at.y, density)?.let { currentOnHold(it) } }
                )
            }
            .dragsRows(scroll)
    ) {
        val overflows = consoles.rows.size > shown
        val painter = ConsolePainter(lines, theme, accent, if (overflows) SCROLL_ROOM else 0)
        consoles.rows.forEachIndexed { index, console ->
            val y = index * CONSOLE_ROW - scroll.pixels
            if (y <= -CONSOLE_ROW || y >= pixelHeight) return@forEachIndexed
            val isMarked = index == consoles.marked
            with(painter) {
                if (isMarked && consoles.isHeld) held(y)
                row(console, y, isMarked, isHeld = isMarked && consoles.isHeld)
                if (isMarked && !consoles.isHeld) pointer(y, consoles.hasFocus, bob())
            }
        }
        retroScrollbar(pixelWidth - SCROLL_ROOM, 0, pixelHeight, scroll.firstRow, shown, consoles.rows.size, theme.textSecondary)
    }
}

private class ConsolePainter(
    private val lines: PixelLines,
    private val theme: ArgosyThemeTokens,
    private val accent: RetroAccent,
    private val endRoom: Int
) {
    fun DrawScope.row(console: RetroConsole, y: Int, isMarked: Boolean, isHeld: Boolean) {
        val signal = if (isHeld) RetroColors.signal else accent.ink.signal
        val text = if (isHeld) RetroColors.white else accent.ink.text
        val right = pixelWidth - END_PAD - endRoom
        val count = lines.line(console.count, PixelFont.LABEL)
        count.drawShadowed(this, right - count.width, y + 3, if (isMarked) signal else theme.textFaint)
        val name = lines.fitting(console.name, PixelFont.BODY, right - count.width - COUNT_GAP - NAME_LEFT)
        name.drawShadowed(this, NAME_LEFT, y, if (isMarked) text else theme.textSecondary)
    }

    fun DrawScope.held(y: Int) {
        pixelRound(HELD_LEFT, y, pixelWidth - HELD_LEFT - endRoom, CONSOLE_ROW - 1, 3, accent.ring[1])
        pixelRound(HELD_LEFT + 1, y + 1, pixelWidth - HELD_LEFT - endRoom - 2, CONSOLE_ROW - 3, 3, accent.button)
        pixelMark(PixelMark.UP, HELD_MARKS_LEFT, y + 3, RetroColors.signal)
        pixelMark(PixelMark.DOWN, HELD_MARKS_LEFT, y + 10, RetroColors.signal)
    }

    fun DrawScope.pointer(y: Int, hasFocus: Boolean, bob: Int) {
        if (hasFocus) {
            pixelSprite(PixelSprite.HAND, HAND_LEFT + bob, y + 3, SpriteInk(accent = accent.block))
        } else {
            pixelMark(PixelMark.RIGHT, ARROW_LEFT, y + 4, accent.ink.signal)
        }
    }
}
