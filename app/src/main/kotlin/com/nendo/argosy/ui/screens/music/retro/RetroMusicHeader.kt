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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicGrouping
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
import com.nendo.argosy.ui.screens.music.MusicHeaderButton
import com.nendo.argosy.ui.screens.music.MusicUiState
import com.nendo.argosy.ui.screens.music.MusicZone
import com.nendo.argosy.ui.screens.music.labelRes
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

@Composable
internal fun RetroMusicHeader(
    state: MusicUiState,
    onGrouping: (MusicGrouping) -> Unit,
    onButton: (MusicHeaderButton) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val names = MusicGrouping.entries.map { stringResource(it.labelRes) }
    val focusedButton = state.headerButton.takeIf { state.zone == MusicZone.HEADER }
    val tag = focusedButton?.let { stringResource(it.nameRes) }
    val pulse = rememberRetroPulse(accent, active = state.zone != MusicZone.COLUMNS)
    BoxWithConstraints(modifier.fillMaxWidth().height(HEADER_HEIGHT.dp)) {
        val width = maxWidth.value.roundToInt()
        val layout = remember(width, names, lines) {
            RetroHeaderLayout(width, names.map { lines.line(it, PixelFont.BODY).width + TAB_PAD }, MusicHeaderButton.entries.size)
        }
        val labels = remember(layout, names) {
            names.mapIndexed { index, name -> lines.fitting(name, PixelFont.BODY, layout.tabWidths[index] - TAB_INSET) }
        }
        Canvas(
            Modifier.fillMaxSize().retroTaps { x, _ ->
                layout.tabAt(x)?.let { onGrouping(MusicGrouping.entries[it]) }
                layout.buttonAt(x)?.let { onButton(MusicHeaderButton.entries[it]) }
            }
        ) {
            pixelRound(layout.left, TOP, layout.tabWidths.sum(), CHIP_HEIGHT, 3, accent.chipInk)
            labels.forEachIndexed { index, line ->
                val ring = if (index == state.grouping.ordinal && state.zone == MusicZone.TABS) pulse() else null
                tab(layout, index, line, index == state.grouping.ordinal, ring, accent)
            }
            MusicHeaderButton.entries.forEachIndexed { index, button ->
                val on = button == focusedButton
                val x = layout.buttonLefts[index]
                pixelRound(x, TOP, ICON_WIDTH, CHIP_HEIGHT, 3, if (on) pulse() else accent.chipInk)
                val mark = button.mark
                val top = TOP + (CHIP_HEIGHT - mark.rows.size) / 2
                pixelMark(mark, x + (ICON_WIDTH - mark.width) / 2, top, if (on) accent.onRing else RetroColors.white, shadow = !on)
            }
            if (tag != null) {
                buttonName(lines.line(tag, PixelFont.BODY), layout.buttonLefts[state.headerButton.ordinal] + ICON_WIDTH, accent)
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

private val MusicHeaderButton.mark: PixelMark
    get() = when (this) {
        MusicHeaderButton.SEARCH -> PixelMark.LENS
        MusicHeaderButton.LISTENING -> PixelMark.LEVELS
    }

private val MusicHeaderButton.nameRes: Int
    get() = when (this) {
        MusicHeaderButton.SEARCH -> R.string.music_library_search_button
        MusicHeaderButton.LISTENING -> R.string.music_stats_entry_header
    }
