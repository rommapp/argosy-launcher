package com.nendo.argosy.ui.retro

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The grid height the screens are drawn for.
 */
const val PIXEL_GRID_HEIGHT = 360

private const val SHORTEST_GRID = 340

/**
 * Device pixels per grid pixel for a surface, always a whole number. A surface a little short of a
 * whole step, such as one above a system bar, keeps the step and loses rows.
 */
fun pixelStep(widthPx: Int, heightPx: Int): Int =
    (minOf(widthPx, heightPx) / SHORTEST_GRID).coerceAtLeast(1)

/**
 * Makes one dp one grid pixel, so whole dp values land on whole device pixels. The content is a
 * whole number of grid pixels wide and tall, centered on the surface.
 */
@Composable
fun PixelGrid(modifier: Modifier = Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val step = pixelStep(constraints.maxWidth, constraints.maxHeight)
        val columns = constraints.maxWidth / step
        val rows = constraints.maxHeight / step
        CompositionLocalProvider(
            LocalDensity provides Density(step.toFloat(), 1f),
            LocalPixelLines provides rememberPixelLines()
        ) {
            BoxWithConstraints(Modifier.size(columns.dp, rows.dp), content = content)
        }
    }
}

/**
 * [length] rounded up to whole grid pixels of [step], ignoring a stray device pixel from text
 * measuring.
 */
fun wholePixels(length: Int, step: Int): Int = if (step < 2) length else (length + step - 2) / step * step

/**
 * Sizes the content to whole grid pixels.
 */
fun Modifier.onPixelGrid(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val step = density.roundToInt()
    layout(wholePixels(placeable.width, step), wholePixels(placeable.height, step)) { placeable.place(0, 0) }
}

/**
 * [base] with the position rounded down to a whole grid pixel of [step].
 */
class PixelAlignment(private val base: Alignment, private val step: Int) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        val exact = base.align(size, space, layoutDirection)
        return IntOffset(exact.x - exact.x.mod(step), exact.y - exact.y.mod(step))
    }
}

@Composable
fun pixelAligned(base: Alignment): Alignment = PixelAlignment(base, LocalDensity.current.density.roundToInt())

private class PixelCentered(private val step: Int) : Alignment.Vertical {
    override fun align(size: Int, space: Int): Int = ((space - size) / 2).let { it - it.mod(step) }
}

@Composable
fun pixelCentered(): Alignment.Vertical = PixelCentered(LocalDensity.current.density.roundToInt())

val DrawScope.pixelWidth: Int get() = (size.width / density).roundToInt()

val DrawScope.pixelHeight: Int get() = (size.height / density).roundToInt()

/**
 * A rectangle in grid pixels.
 */
fun DrawScope.pixelRect(x: Int, y: Int, width: Int, height: Int, color: Color) {
    if (width <= 0 || height <= 0) return
    drawRect(color, Offset(x * density, y * density), Size(width * density, height * density))
}

private val cornerCuts = mapOf(
    0 to intArrayOf(),
    1 to intArrayOf(1),
    2 to intArrayOf(2, 1),
    3 to intArrayOf(3, 1, 1),
    4 to intArrayOf(4, 2, 1, 1),
    6 to intArrayOf(6, 4, 3, 2, 1, 1)
)

/**
 * A rectangle whose corners step in by whole grid pixels. [corner] is 0, 1, 2, 3, 4 or 6.
 */
fun DrawScope.pixelRound(x: Int, y: Int, width: Int, height: Int, corner: Int, color: Color) {
    val cuts = cornerCuts.getValue(corner)
    pixelRect(x, y + cuts.size, width, height - 2 * cuts.size, color)
    cuts.forEachIndexed { row, cut ->
        pixelRect(x + cut, y + row, width - 2 * cut, 1, color)
        pixelRect(x + cut, y + height - 1 - row, width - 2 * cut, 1, color)
    }
}

/**
 * The colors of a raised or sunken box: its [face], the [high] top left edge, the [low] bottom right
 * one, and the [edge] line around it.
 */
data class PixelBevel(val high: Color, val face: Color, val low: Color, val edge: Color, val corner: Int)

fun DrawScope.pixelBevel(x: Int, y: Int, width: Int, height: Int, bevel: PixelBevel) {
    pixelRound(x, y, width, height, bevel.corner, bevel.edge)
    pixelRound(x + 1, y + 1, width - 2, height - 2, bevel.corner, bevel.low)
    pixelRound(x + 1, y + 1, width - 3, height - 3, bevel.corner, bevel.high)
    pixelRound(x + 2, y + 2, width - 4, height - 4, bevel.corner, bevel.face)
}
