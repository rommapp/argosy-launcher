package com.nendo.argosy.ui.screens.pattern

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val SIDE = PatternDrawing.SIDE
private const val GUIDE_EVERY = 8
private const val OUTLINE_SHARE = 5

internal val PatternInk.color: Color
    get() = when (this) {
        PatternInk.BACK -> Color.Black
        PatternInk.HALF -> Color.Gray
        PatternInk.SHAPE -> Color.White
    }

/**
 * What a finger does on the canvas, in the drawing's own pixels.
 */
class PatternTouch(val onDown: (x: Int, y: Int) -> Unit, val onDrag: (x: Int, y: Int) -> Unit, val onUp: () -> Unit)

@Composable
internal fun PatternCanvas(sketch: PatternSketch, showsCursor: Boolean, touch: PatternTouch, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val current by rememberUpdatedState(touch)
    Canvas(
        modifier.pointerInput(Unit) {
            fun spot(at: Offset): Pair<Int, Int> =
                (at.x / size.width * SIDE).toInt().coerceIn(0, SIDE - 1) to (at.y / size.height * SIDE).toInt().coerceIn(0, SIDE - 1)
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                spot(down.position).let { (x, y) -> current.onDown(x, y) }
                drag(down.id) { change ->
                    change.consume()
                    spot(change.position).let { (x, y) -> current.onDrag(x, y) }
                }
                current.onUp()
            }
        }
    ) {
        drawRect(PatternInk.BACK.color)
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            val ink = sketch.drawing[x, y]
            if (ink != PatternInk.BACK) cell(x, y, ink.color)
        }
        guides(theme.hairlineHigh)
        val isStamping = sketch.tool == PatternTool.STAMP
        if (showsCursor || sketch.lineStart != null || isStamping) outline(sketch.preview.toSet(), theme.accent)
        if (showsCursor && !isStamping) cursor(sketch.cursorX, sketch.cursorY, theme.accent)
    }
}

private fun DrawScope.outline(spots: Set<Pair<Int, Int>>, color: Color) {
    val width = (edge(1) / OUTLINE_SHARE).coerceAtLeast(2f)
    fun side(from: Offset, to: Offset) = drawLine(color, from, to, width, StrokeCap.Square)
    spots.forEach { (x, y) ->
        val start = Offset(edge(x), edge(y))
        val end = Offset(edge(x + 1), edge(y + 1))
        if (x to y - 1 !in spots) side(start, Offset(end.x, start.y))
        if (x to y + 1 !in spots) side(Offset(start.x, end.y), end)
        if (x - 1 to y !in spots) side(start, Offset(start.x, end.y))
        if (x + 1 to y !in spots) side(Offset(end.x, start.y), end)
    }
}

private fun DrawScope.edge(index: Int): Float = index * size.width / SIDE

private fun DrawScope.cell(x: Int, y: Int, color: Color) =
    drawRect(color, Offset(edge(x), edge(y)), Size(edge(x + 1) - edge(x), edge(y + 1) - edge(y)))

private fun DrawScope.guides(color: Color) {
    for (index in GUIDE_EVERY until SIDE step GUIDE_EVERY) {
        drawLine(color, Offset(edge(index), 0f), Offset(edge(index), size.height))
        drawLine(color, Offset(0f, edge(index)), Offset(size.width, edge(index)))
    }
}

private fun DrawScope.cursor(x: Int, y: Int, color: Color) {
    val width = (edge(1) / GUIDE_EVERY).coerceAtLeast(2f)
    drawRect(
        color = color,
        topLeft = Offset(edge(x), edge(y)),
        size = Size(edge(1), edge(1)),
        style = Stroke(width * 2)
    )
}
