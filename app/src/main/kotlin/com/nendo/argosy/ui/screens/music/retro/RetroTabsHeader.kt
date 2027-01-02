package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.rememberRetroPulse
import kotlin.math.roundToInt

private const val HEADER_HEIGHT = 24
private const val TOP = 5
private const val CHIP_HEIGHT = 18
private const val TAB_PAD = 12
private const val TAB_INSET = 4
private const val ICON_WIDTH = 24
private const val ICON_GAP = 2
private const val TABS_GAP = 6
private const val TAG_PAD = 16

internal class RetroHeaderLayout(width: Int, natural: List<Int>, buttons: Int) {
    private val right = width - RetroShelfLayout.marginOf(width)
    val buttonLefts = List(buttons) { right - (buttons - it) * (ICON_WIDTH + ICON_GAP) + ICON_GAP }
    val left = RetroShelfLayout.marginOf(width)
    val tabWidths = sharedWidths(natural, (buttonLefts.firstOrNull() ?: right) - TABS_GAP - left)
    val tabLefts = tabWidths.runningFold(left, Int::plus)

    fun tabAt(x: Int): Int? = tabWidths.indices.firstOrNull { x in tabLefts[it] until tabLefts[it + 1] }

    fun buttonAt(x: Int): Int? = buttonLefts.indices.firstOrNull { x in buttonLefts[it] until buttonLefts[it] + ICON_WIDTH }
}

internal data class RetroTabButton(val mark: PixelMark, val name: String)

internal data class RetroTabs(
    val names: List<String>,
    val current: Int,
    val tabsFocused: Boolean,
    val buttons: List<RetroTabButton>,
    val focusedButton: Int?
)

@Composable
internal fun RetroTabsHeader(
    tabs: RetroTabs,
    onTab: (Int) -> Unit,
    onButton: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val pulse = rememberRetroPulse(accent, active = tabs.tabsFocused || tabs.focusedButton != null)
    BoxWithConstraints(modifier.fillMaxWidth().height(HEADER_HEIGHT.dp)) {
        val width = maxWidth.value.roundToInt()
        val layout = remember(width, tabs.names, tabs.buttons.size, lines) {
            RetroHeaderLayout(width, tabs.names.map { lines.line(it, PixelFont.BODY).width + TAB_PAD }, tabs.buttons.size)
        }
        val labels = remember(layout, tabs.names) {
            tabs.names.mapIndexed { index, name -> lines.fitting(name, PixelFont.BODY, layout.tabWidths[index] - TAB_INSET) }
        }
        Canvas(
            Modifier.fillMaxSize().retroTaps { x, _ ->
                layout.tabAt(x)?.let(onTab)
                layout.buttonAt(x)?.let(onButton)
            }
        ) {
            pixelRound(layout.left, TOP, layout.tabWidths.sum(), CHIP_HEIGHT, 3, accent.chipInk)
            labels.forEachIndexed { index, line ->
                val isCurrent = index == tabs.current
                tab(layout, index, line, isCurrent, if (isCurrent && tabs.tabsFocused) pulse() else null, accent)
            }
            tabs.buttons.forEachIndexed { index, button ->
                val on = index == tabs.focusedButton
                val x = layout.buttonLefts[index]
                pixelRound(x, TOP, ICON_WIDTH, CHIP_HEIGHT, 3, if (on) pulse() else accent.chipInk)
                val top = TOP + (CHIP_HEIGHT - button.mark.rows.size) / 2
                val left = x + (ICON_WIDTH - button.mark.width) / 2
                pixelMark(button.mark, left, top, if (on) accent.onRing else RetroColors.white, shadow = !on)
            }
            tabs.focusedButton?.let { index ->
                buttonName(lines.line(tabs.buttons[index].name, PixelFont.BODY), layout.buttonLefts[index] + ICON_WIDTH, accent)
            }
        }
    }
}

private fun DrawScope.tab(
    layout: RetroHeaderLayout,
    index: Int,
    line: PixelLine,
    isCurrent: Boolean,
    ring: Color?,
    accent: RetroAccent
) {
    val x = layout.tabLefts[index]
    val width = layout.tabWidths[index]
    if (isCurrent) pixelRound(x, TOP, width, CHIP_HEIGHT, 3, ring ?: accent.button)
    val left = x + (width - line.width) / 2
    when {
        ring != null -> line.drawTo(this, left, TOP + 1, accent.onRing)
        isCurrent -> line.drawShadowed(this, left, TOP + 1, RetroColors.white)
        else -> line.drawShadowed(this, left, TOP + 1, accent.chipText)
    }
}

private fun DrawScope.buttonName(line: PixelLine, right: Int, accent: RetroAccent) {
    val width = line.width + TAG_PAD
    val y = TOP + CHIP_HEIGHT + 2
    pixelRound(right - width, y, width, CHIP_HEIGHT, 3, RetroColors.ink)
    pixelRound(right - width + 1, y + 1, width - 2, CHIP_HEIGHT - 2, 3, accent.button)
    line.drawShadowed(this, right - width + TAG_PAD / 2, y + 1, RetroColors.white)
}
