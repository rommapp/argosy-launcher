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
import androidx.compose.runtime.remember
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
private const val SLIM_PILL_WIDTH = 72
private const val ROOMY_PILL_WIDTH = 110
private const val SLIM_PILL_PAD = 4
private const val PILL_HEIGHT = 17
private const val PILL_TOP = 9
private const val PILL_PAD = 8
private const val PILL_GAP = 6
private const val FULL_WIDTH = 640
private const val FULL_MARGIN = 40
private const val EDGE = 6
private const val GRILLE_ROOM = 600

/**
 * The app dock in the bottom bar, in grid pixels: one [SLOT] for each app and for the button at each
 * end.
 */
object RetroDockSize {
    const val SLOT = 22
    const val GAP = 1
    const val PADDING = 3
    const val MOST_APPS = 8
    private const val LEAST_APPS = 3
    private const val BESIDE_APPS = 5

    /**
     * The width of a dock with [apps] in it. It stops growing at [MOST_APPS], and the rest scroll.
     */
    fun width(apps: Int): Int {
        val shown = apps.coerceIn(LEAST_APPS, MOST_APPS)
        return 2 * (PADDING + SLOT + BESIDE_APPS) + shown * (SLOT + GAP) - GAP
    }
}

/**
 * Where the parts of a bottom bar [width] grid pixels wide go. With an app dock between its buttons,
 * [dockApps] is how many apps that holds, and the buttons are narrower where the dock needs it.
 */
data class RetroBottomLayout(val width: Int, val dockApps: Int? = null) {
    private val margin = (FULL_MARGIN - (FULL_WIDTH - width) / 2).coerceAtLeast(EDGE)
    private val between = width - 2 * (margin + PILL_GAP)
    val pillWidth: Int = if (dockApps == null) {
        PILL_WIDTH
    } else {
        ((between - RetroDockSize.width(dockApps)) / 2).coerceIn(SLIM_PILL_WIDTH, PILL_WIDTH)
    }
    val pillPadding: Int = if (pillWidth < ROOMY_PILL_WIDTH) SLIM_PILL_PAD else PILL_PAD
    val pillLefts: List<Int> = listOf(margin, width - margin - pillWidth)
    val room: Int = between - 2 * pillWidth
    val dockWidth: Int = minOf(room, RetroDockSize.width(dockApps ?: 0))
}

/**
 * The bottom of the console, with up to two buttons that say what a press does. Between them is its
 * name, or empty room for an app dock with [dockApps] in it.
 */
@Composable
fun RetroBottomBar(
    hints: List<Pair<InputButton, String>>,
    skin: RetroSkin,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
    dockApps: Int? = null
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    ReportRetroBars()
    BoxWithConstraints(modifier.fillMaxWidth().height(RETRO_BOTTOM_BAR_HEIGHT.dp).graphicsLayer()) {
        val width = maxWidth.value.roundToInt()
        val layout = remember(width, dockApps) { RetroBottomLayout(width, dockApps) }
        val lefts = layout.pillLefts
        Canvas(Modifier.fillMaxSize()) {
            shellBottom(skin)
            val name = lines.line(WORDMARK, PixelFont.HEADLINE)
            if (dockApps == null && name.width <= layout.room) {
                val left = (width - name.width) / 2
                name.drawTo(this, left + 2, WORDMARK_TOP + 2, skin.low)
                name.drawTo(this, left, WORDMARK_TOP, if (skin.stripe != null) RetroColors.paperLow else skin.ink)
            }
            if (dockApps == null && width >= GRILLE_ROOM) {
                grille(width / 2 - 112, skin)
                grille(width / 2 + 85, skin)
            }
            lefts.forEach { pill(it, layout.pillWidth, skin, accent) }
        }
        hints.take(lefts.size).forEachIndexed { index, (button, label) ->
            PillLabel(
                button = button,
                label = label,
                modifier = Modifier
                    .offset(lefts[index].dp, PILL_TOP.dp)
                    .size(layout.pillWidth.dp, PILL_HEIGHT.dp)
                    .clickableNoFocus { onPress(button) }
                    .padding(horizontal = layout.pillPadding.dp)
            )
        }
    }
}

@Composable
private fun PillLabel(button: InputButton, label: String, modifier: Modifier) {
    Box(modifier, contentAlignment = pixelAligned(Alignment.Center)) {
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

private fun DrawScope.pill(left: Int, width: Int, skin: RetroSkin, accent: RetroAccent) {
    pixelBevel(
        left, PILL_TOP, width, PILL_HEIGHT,
        PixelBevel(high = accent.fill, face = accent.button, low = skin.ink, edge = skin.ink, corner = 4)
    )
    pixelRect(left + PILL_PAD, PILL_TOP + 2, width - 2 * PILL_PAD, 1, RetroColors.white)
}
