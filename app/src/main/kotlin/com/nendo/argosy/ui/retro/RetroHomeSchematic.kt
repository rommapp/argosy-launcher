package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor

private const val COLUMNS = 160
private const val CARD_PITCH = 31
private const val CARD_COUNT = 5

/**
 * The 16-bit Home in miniature, for the layout preview.
 */
@Composable
fun RetroHomeSchematic(animate: Boolean, modifier: Modifier = Modifier) {
    val isDark = LocalArgosyTheme.current.isDark
    val shell = PixelLook.config.shell
    val skins = remember(shell, isDark) { listOf("snes", "n64", "gba", "gc", "gbc").map { pageSkin(it, shell, isDark) } }
    val accent = rememberRetroAccent()
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(animate) {
        while (animate) {
            delay(ComponentDefaults.HomeLayoutPreview.stepDwellMs.toLong())
            turn = (turn + 1).mod(skins.size)
        }
    }
    val skin = skins[turn]
    Canvas(modifier.fillMaxSize()) {
        val unit = floor(size.width / COLUMNS).coerceAtLeast(1f)
        val across = ceil(size.width / unit).toInt()
        val rows = ceil(size.height / unit).toInt()
        drawContext.density = Density(unit, 1f)
        pixelRect(0, 0, across, rows, skin.ground)
        for (y in 0 until rows step 16) for (x in 0 until across step 16) {
            pixelRound(x + 4, y + 4, 8, 8, 2, if ((x + y) % 32 == 0) skin.pattern else skin.patternHigh)
            pixelRect(x + 6, y + 6, 4, 4, skin.ground)
        }
        repeat(CARD_COUNT) { index -> miniCard(index, across / 2, rows / 2 + 6, skin, accent) }
        pixelRound(across / 2 - 60, 12, 120, 9, 2, RetroColors.paper)
        pixelRect(across / 2 - 28, 15, 56, 3, RetroColors.paperInk)
        bars(across, rows, skin, accent)
    }
}

private fun DrawScope.miniCard(index: Int, center: Int, middle: Int, skin: RetroSkin, accent: RetroAccent) {
    val offset = index - CARD_COUNT / 2
    val focused = offset == 0
    val width = if (focused) 38 else 28
    val height = if (focused) 42 else 32
    val shoulder = if (focused) 0 else if (offset < 0) -5 else 5
    val x = center + offset * CARD_PITCH + shoulder - width / 2
    val y = middle - height / 2
    pixelRound(x, y, width, height, 2, if (focused) accent.ring[1] else skin.low)
    pixelRound(x + 1, y + 1, width - 2, height - 2, 2, if (focused) accent.fill else accent.ink.card)
    pixelRect(x + 5, y + 4, width - 10, height - 12, cover(index, skin))
}

private fun cover(index: Int, skin: RetroSkin): Color = if (index % 2 == 0) skin.shell else skin.patternHigh

private fun DrawScope.bars(across: Int, rows: Int, skin: RetroSkin, accent: RetroAccent) {
    pixelRect(0, 0, across, 9, skin.shell)
    pixelRect(0, 0, across, 1, skin.bright)
    pixelRound(across / 2 - 38, 2, 76, 5, 2, skin.ink)
    repeat(9) { pixelRect(across / 2 - 33 + it * 8, 3, 3, 3, if (it == 0) accent.block else RetroColors.hint) }
    pixelRect(0, rows - 9, across, 10, skin.shell)
    pixelRect(0, rows - 9, across, 1, skin.bright)
    listOf(12, across - 48).forEach { pixelRound(it, rows - 6, 36, 4, 2, accent.button) }
}
