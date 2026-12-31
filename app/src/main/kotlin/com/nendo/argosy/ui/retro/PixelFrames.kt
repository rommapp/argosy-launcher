package com.nendo.argosy.ui.retro

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.steppedPill

private const val PANE_PAD = 12
private const val WINDOW_CORNER = 4
private const val WINDOW_FRAME = 4
private const val CHIP_CORNER = 2
private const val SHORT_CHIP = 8
private const val SMALL_RING = 2
private const val HOOP_STEPS = 2

/**
 * Draws [block] in pixels of [step] device pixels, so the pixel shapes work on a canvas with its own
 * units.
 */
fun DrawScope.inPixels(step: Int, block: DrawScope.() -> Unit) {
    val outer = drawContext.density
    drawContext.density = Density(step.toFloat(), 1f)
    block()
    drawContext.density = outer
}

/**
 * A window over the whole area: a dark line, a white one, and a face that darkens downward in bands.
 */
fun DrawScope.pixelWindow(colors: PixelWindowColors) {
    val wide = pixelWidth
    val tall = pixelHeight
    pixelRound(0, 0, wide, tall, WINDOW_CORNER, RetroColors.ink)
    pixelRound(1, 1, wide - 2, tall - 2, WINDOW_CORNER, RetroColors.white)
    pixelRound(3, 3, wide - 6, tall - 6, CHIP_CORNER, colors.frame)
    pixelRound(WINDOW_FRAME, WINDOW_FRAME, wide - 2 * WINDOW_FRAME, tall - 2 * WINDOW_FRAME, CHIP_CORNER, colors.bands[colors.bands.size / 2])
    pixelBands(WINDOW_FRAME + 1, WINDOW_FRAME + 1, wide - 2 * WINDOW_FRAME - 2, tall - 2 * WINDOW_FRAME - 2, colors.bands)
}

private fun DrawScope.pixelBands(x: Int, y: Int, width: Int, height: Int, bands: List<Color>) {
    bands.forEachIndexed { band, color ->
        val top = height * band / bands.size
        pixelRect(x, y + top, width, height * (band + 1) / bands.size - top, color)
    }
}

@Composable
fun Modifier.pixelWindowGround(): Modifier {
    val colors = rememberPixelWindowColors()
    return drawBehind { inPixels(frameStep(density)) { pixelWindow(colors) } }
}

/**
 * Frames this part of a screen as a window while the 16-bit look is on. It changes nothing in the
 * normal look.
 */
@Composable
fun Modifier.pixelPane(): Modifier =
    if (PixelLook.isOn) pixelWindowGround().padding(PANE_PAD.dp) else this

/**
 * Keeps content clear of a window's frame while the 16-bit look is on.
 */
@Composable
fun Modifier.insidePixelFrame(): Modifier {
    if (!PixelLook.isOn) return this
    val density = LocalDensity.current
    return padding(with(density) { (WINDOW_FRAME * frameStep(this.density)).toDp() })
}

private const val TV_SIDE = 6
private const val TV_FOOT = 16
private const val TV_CORNER = 6

/**
 * A small television around a picture, with its light on while [lit].
 */
@Composable
fun Modifier.pixelTelevision(skin: RetroSkin, lit: Boolean): Modifier {
    val unit = with(LocalDensity.current) { frameStep(this.density).toDp() }
    return drawBehind {
        inPixels(frameStep(density)) {
            val wide = pixelWidth
            val tall = pixelHeight
            pixelRound(0, 0, wide, tall, TV_CORNER, skin.ink)
            pixelRound(1, 1, wide - 2, tall - 2, TV_CORNER, skin.bright)
            pixelRound(2, 2, wide - 4, tall - 4, TV_CORNER, skin.shell)
            val foot = tall - TV_FOOT
            pixelRound(TV_SIDE - 2, TV_SIDE - 2, wide - 2 * TV_SIDE + 4, foot - TV_SIDE + 4, CHIP_CORNER, skin.ink)
            pixelRect(wide - 32, foot + 6, 5, 5, if (lit) RetroColors.good else RetroColors.low)
            pixelRect(wide - 22, foot + 7, 14, 3, skin.low)
        }
    }.padding(start = unit * TV_SIDE, top = unit * TV_SIDE, end = unit * TV_SIDE, bottom = unit * TV_FOOT)
}

/**
 * The same face with no frame, for a panel that fills its side of the screen.
 */
@Composable
fun Modifier.pixelPanelGround(): Modifier {
    val colors = rememberPixelWindowColors()
    return drawBehind { inPixels(frameStep(density)) { pixelBands(0, 0, pixelWidth, pixelHeight, colors.bands) } }
}

/**
 * A flat box of [fill] with stepped corners, for a chip, a tile or a bar lying on the backdrop.
 */
fun Modifier.pixelChipGround(fill: Color, edge: Color): Modifier = drawBehind { pixelPlate(fill, edge) }

fun DrawScope.pixelPlate(fill: Color, edge: Color) = inPixels(frameStep(density)) { pixelCursor(fill, edge) }

/**
 * A box of [face] with stepped corners inside an [edge] line, over the whole area.
 */
fun DrawScope.pixelCursor(face: Color, edge: Color) {
    val corner = if (pixelHeight > SHORT_CHIP) CHIP_CORNER else 0
    pixelRound(0, 0, pixelWidth, pixelHeight, corner, edge)
    pixelRound(1, 1, pixelWidth - 2, pixelHeight - 2, corner, face)
}

/**
 * The outline around a focused tile, drawn [outset] pixels past its edge.
 */
fun DrawScope.pixelRing(color: Color, outset: Int, thickness: Int = SMALL_RING) {
    val wide = pixelWidth + 2 * outset
    val tall = pixelHeight + 2 * outset
    pixelRect(-outset + 1, -outset, wide - 2, thickness, color)
    pixelRect(-outset + 1, tall - outset - thickness, wide - 2, thickness, color)
    pixelRect(-outset, -outset + 1, thickness, tall - 2, color)
    pixelRect(wide - outset - thickness, -outset + 1, thickness, tall - 2, color)
}

/**
 * How a control shows focus the 16-bit way. One that [fills] gets the bar, any other the outline.
 * [alert] is for a control that destroys something, and [round] for a circle or a pill. An outline
 * with [room] stands that far outside the control.
 */
class PixelFocusLook(
    val fills: Boolean,
    val alert: Boolean = false,
    val round: Boolean = false,
    val ringColor: Color? = null,
    val room: Dp? = null
)

fun Modifier.pixelFocus(focused: Boolean, look: PixelFocusLook): Modifier {
    if (!focused) return this
    return composed {
        val shades = rememberRetroAccent()
        val theme = LocalArgosyTheme.current
        val ring = look.ringColor ?: if (look.room == null) shades.ring[1] else theme.textPrimary
        if (look.fills) {
            val face = if (look.alert) alertFace(theme.isDark) else shades.bar
            val edge = if (look.alert) theme.statusCritical else shades.ring[1]
            drawBehind {
                if (look.round) pixelDisc(face, edge) else inPixels(frameStep(density)) { pixelCursor(face, edge) }
            }
        } else {
            drawWithContent {
                drawContent()
                if (look.round) {
                    pixelHoop(ring, look.room?.toPx() ?: frameStep(density).toFloat())
                } else {
                    inPixels(frameStep(density)) { pixelRing(ring, outset = 1) }
                }
            }
        }
    }
}

private fun DrawScope.pixelDisc(face: Color, edge: Color) {
    drawPath(steppedPill(size, textStep(density).toFloat()), face)
    pixelHoop(edge, outset = 0f)
}

private fun DrawScope.pixelHoop(color: Color, outset: Float) {
    val step = textStep(density).toFloat()
    val thickness = step * HOOP_STEPS
    val outer = Size(size.width + 2 * outset, size.height + 2 * outset)
    val inner = Size(outer.width - 2 * thickness, outer.height - 2 * thickness)
    if (inner.minDimension <= 0f) return
    val hoop = Path().apply {
        fillType = PathFillType.EvenOdd
        addPath(steppedPill(outer, step), Offset(-outset, -outset))
        addPath(steppedPill(inner, step), Offset(thickness - outset, thickness - outset))
    }
    drawPath(hoop, color)
}

/**
 * The still pattern of [skin] behind a screen.
 */
@Composable
fun Modifier.pixelBackdrop(skin: RetroSkin): Modifier {
    val tile = rememberPatternTile(skin)
    return drawWithCache {
        val brush = ShaderBrush(ImageShader(tile.scaledTo(frameStep(density)), TileMode.Repeated, TileMode.Repeated))
        onDrawBehind { drawRect(brush) }
    }
}
