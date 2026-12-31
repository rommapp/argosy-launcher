package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.roundToInt

const val RETRO_BOTTOM_BAR_HEIGHT = 38

private const val WORDMARK = "ARGOSY"
private const val WORDMARK_TOP = 6
private const val PILL_WIDTH = 150
private const val PILL_HEIGHT = 17
private const val PILL_TOP = 9
private const val PILL_PAD = 8
private const val PILL_GAP = 6
private const val FULL_WIDTH = 640
private const val FULL_MARGIN = 40
private const val EDGE = 6
private const val GRILLE_ROOM = 600

/**
 * The bottom of the console, with up to two buttons that say what a press does.
 */
@Composable
fun RetroBottomBar(
    hints: List<Pair<InputButton, String>>,
    skin: RetroSkin,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    BoxWithConstraints(modifier.fillMaxWidth().height(RETRO_BOTTOM_BAR_HEIGHT.dp).graphicsLayer()) {
        val width = maxWidth.value.roundToInt()
        val margin = (FULL_MARGIN - (FULL_WIDTH - width) / 2).coerceAtLeast(EDGE)
        val lefts = listOf(margin, width - margin - PILL_WIDTH)
        Canvas(Modifier.fillMaxSize()) {
            shellBottom(skin)
            val name = lines.line(WORDMARK, PixelFont.HEADLINE)
            val left = (width - name.width) / 2
            if (left >= lefts.first() + PILL_WIDTH + PILL_GAP) {
                name.drawTo(this, left + 2, WORDMARK_TOP + 2, skin.low)
                name.drawTo(this, left, WORDMARK_TOP, if (skin.stripe != null) RetroColors.paperLow else skin.ink)
            }
            if (width >= GRILLE_ROOM) {
                grille(width / 2 - 112, skin)
                grille(width / 2 + 85, skin)
            }
            lefts.forEach { pill(it, skin, accent) }
        }
        hints.take(lefts.size).forEachIndexed { index, (button, label) ->
            PillLabel(
                button = button,
                label = label,
                modifier = Modifier
                    .offset(lefts[index].dp, PILL_TOP.dp)
                    .size(PILL_WIDTH.dp, PILL_HEIGHT.dp)
                    .clickableNoFocus { onPress(button) }
            )
        }
    }
}

@Composable
private fun PillLabel(button: InputButton, label: String, modifier: Modifier) {
    Box(modifier.padding(horizontal = PILL_PAD.dp), contentAlignment = pixelAligned(Alignment.Center)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(PILL_GAP.dp),
            verticalAlignment = pixelCentered()
        ) {
            PixelButtonIcon(button, RetroColors.white)
            PixelText(label, PixelFont.LABEL, RetroColors.white, shadow = true)
        }
    }
}

private fun DrawScope.shellBottom(skin: RetroSkin) {
    pixelRect(0, 0, pixelWidth, RETRO_BOTTOM_BAR_HEIGHT, skin.shell)
    pixelRect(0, 0, pixelWidth, 2, skin.bright)
    pixelRect(0, 2, pixelWidth, 1, skin.stripe ?: skin.low)
    pixelRect(0, RETRO_BOTTOM_BAR_HEIGHT - 5, pixelWidth, 5, skin.low)
    pixelRect(0, RETRO_BOTTOM_BAR_HEIGHT - 2, pixelWidth, 2, skin.ink)
}

private fun DrawScope.grille(left: Int, skin: RetroSkin) {
    repeat(6) { index ->
        pixelRect(left + index * 5, PILL_TOP, 2, PILL_HEIGHT, skin.low)
        pixelRect(left + index * 5 + 2, PILL_TOP, 1, PILL_HEIGHT, skin.bright)
    }
}

private fun DrawScope.pill(left: Int, skin: RetroSkin, accent: RetroAccent) {
    pixelBevel(
        left, PILL_TOP, PILL_WIDTH, PILL_HEIGHT,
        PixelBevel(high = accent.fill, face = accent.button, low = skin.ink, edge = skin.ink, corner = 4)
    )
    pixelRect(left + PILL_PAD, PILL_TOP + 2, PILL_WIDTH - 2 * PILL_PAD, 1, RetroColors.white)
}
