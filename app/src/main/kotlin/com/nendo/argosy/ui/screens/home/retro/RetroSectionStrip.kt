package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.retro.retroSkinFor
import kotlin.math.roundToInt

const val RETRO_STRIP_HEIGHT = 22

private const val CHIP_TOP = 2
private const val CHIP_HEIGHT = 18
private const val CHIP_GAP = 8
private const val TEXT_LEFT = 22
private const val TEXT_RIGHT = 12
private const val SLIDE = 130
private const val DARK_BELOW = 0.22f

/**
 * A section of Home by [name]. [platformSlug] is null for one that isn't a platform.
 */
data class RetroSection(val name: String, val platformSlug: String?)

private class Chip(val index: Int, val left: Int, val width: Int)

/**
 * The sections side by side with the current one in the middle, going round at both ends.
 */
@Composable
fun RetroSectionStrip(
    sections: List<RetroSection>,
    current: Int,
    focused: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (sections.isEmpty()) return
    val accent = LocalRetroAccent.current
    val pixelLines = LocalPixelLines.current
    val lines = remember(sections, pixelLines) { sections.map { pixelLines.line(it.name, PixelFont.BODY) } }
    val position = rememberRetroRowPosition(current, sections.size, loops = true, key = sections.size)
    val pulse = rememberRetroPulse(accent, active = focused)
    val currentOnSelect by rememberUpdatedState(onSelect)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(RETRO_STRIP_HEIGHT.dp)
            .pointerInput(lines, current) {
                detectTapGestures { at ->
                    val x = (at.x / density).roundToInt()
                    chipsAround(lines, current, (size.width / density).roundToInt(), 0)
                        .firstOrNull { x in it.left until it.left + it.width }
                        ?.let { currentOnSelect(it.index) }
                }
            }
    ) {
        pixelRect(0, 1, pixelWidth, RETRO_STRIP_HEIGHT - 2, accent.ink.strip)
        val slide = (position.offsetOf(current) * SLIDE).roundToInt()
        chipsAround(lines, current, pixelWidth, slide).forEach { chip ->
            val isCurrent = chip.index == current
            if (isCurrent && focused) pixelRound(chip.left - 2, 0, chip.width + 4, RETRO_STRIP_HEIGHT, 4, pulse())
            chip(chip, sections[chip.index], lines[chip.index], isCurrent, accent)
        }
    }
}

private fun chipsAround(lines: List<PixelLine>, current: Int, width: Int, slide: Int): List<Chip> {
    fun widthOf(index: Int) = lines[index].width + TEXT_LEFT + TEXT_RIGHT
    val chips = mutableListOf(Chip(current, (width - widthOf(current)) / 2 + slide, widthOf(current)))
    var left = chips.first().left
    var right = left + chips.first().width + CHIP_GAP
    for (step in 1..lines.size / 2) {
        val after = (current + step).mod(lines.size)
        val before = (current - step).mod(lines.size)
        if (right < width) chips += Chip(after, right, widthOf(after))
        right += widthOf(after) + CHIP_GAP
        if (before == after) break
        left -= widthOf(before) + CHIP_GAP
        if (left + widthOf(before) > 0) chips += Chip(before, left, widthOf(before))
    }
    return chips
}

private fun DrawScope.chip(chip: Chip, section: RetroSection, line: PixelLine, isCurrent: Boolean, accent: RetroAccent) {
    val skin = section.platformSlug?.let(::retroSkinFor)
    val face = skin?.shell ?: accent.chip
    val dark = skin?.ink ?: accent.chipInk
    val x = chip.left
    pixelRound(x, CHIP_TOP, chip.width, CHIP_HEIGHT, 3, dark)
    if (isCurrent) {
        pixelRound(x + 1, CHIP_TOP + 1, chip.width - 2, CHIP_HEIGHT - 2, 3, face)
        pixelRect(x + 4, CHIP_TOP + 1, chip.width - 8, 1, skin?.bright ?: RetroColors.white)
    }
    val mark = if (isCurrent) dark else face
    if (skin == null) {
        pixelMark(PixelMark.STAR, x + 8, CHIP_TOP + 6, mark, shadow = false)
    } else {
        pixelRound(x + 6, CHIP_TOP + 5, 11, 8, 2, mark)
        pixelRect(x + 8, CHIP_TOP + 7, 7, 4, if (isCurrent) skin.bright else dark)
    }
    line.drawTo(this, x + TEXT_LEFT, CHIP_TOP + 1, chipText(isCurrent, face, accent))
}

private fun chipText(isCurrent: Boolean, face: Color, accent: RetroAccent): Color = when {
    !isCurrent -> accent.chipText
    face.luminance() < DARK_BELOW -> RetroColors.white
    else -> RetroColors.paperInk
}
