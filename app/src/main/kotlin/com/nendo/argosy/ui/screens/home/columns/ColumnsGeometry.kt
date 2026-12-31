package com.nendo.argosy.ui.screens.home.columns

import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sign

private val Tokens = ComponentDefaults.HomeColumns

/**
 * Horizontal geometry of the Columns strip in canvas units across a surface [width] wide. A column
 * [widthAt] an offset in slots from the focused one starts at [startOf]; the focused window is
 * centred, and [widthProgressAt] runs from 0 at side width to 1 at focused width.
 */
data class ColumnsGeometry(
    val width: Float,
    val columnWidth: Float,
    val focusedWidth: Float,
    val gap: Float
) {
    /**
     * The columns it takes to cover [width] with the focused window centred.
     */
    val slotCount: Int
        get() {
            val side = (width - focusedWidth) / 2f
            val perSide = ceil(side / (columnWidth + gap).coerceAtLeast(1f)).toInt().coerceAtLeast(0)
            return 1 + perSide * 2
        }

    fun widthProgressAt(offset: Float): Float = 1f - min(abs(offset), 1f)

    fun widthAt(offset: Float): Float = columnWidth + (focusedWidth - columnWidth) * widthProgressAt(offset)

    fun startOf(offset: Float): Float = centerOf(offset) - widthAt(offset) / 2f

    /**
     * How far a column [fromFocus] slots from the focused one travels while the focused window
     * opens to the whole surface: the column beside it ends one gap past the edge.
     */
    fun pushTravel(fromFocus: Int): Float = when {
        fromFocus < 0 -> -startOf(0f)
        fromFocus > 0 -> width - (startOf(0f) + focusedWidth)
        else -> 0f
    }

    /**
     * The focused window's width [open] of the way from its slot to the whole surface.
     */
    fun openWidth(open: Float): Float = focusedWidth + (width - focusedWidth) * open.coerceIn(0f, 1f)

    /**
     * The focused window's start [open] of the way from its slot to the surface's edge.
     */
    fun openStart(open: Float): Float = startOf(0f) * (1f - open.coerceIn(0f, 1f))

    private fun centerOf(offset: Float): Float {
        val distance = abs(offset)
        val firstStep = focusedWidth / 2f + gap + columnWidth / 2f
        val travel = if (distance <= 1f) distance * firstStep else firstStep + (distance - 1f) * (columnWidth + gap)
        return width / 2f + sign(offset) * travel
    }
}

/**
 * The strip geometry for a surface [width] canvas units wide. The focused window keeps its drawn
 * width until it would pass its share of the surface. Side columns keep theirs until the focused
 * window falls below the shrink width; then they shrink with it.
 */
fun columnsGeometry(width: Float): ColumnsGeometry {
    val focused = min(Tokens.focusedWidthDp.toFloat(), width * Tokens.focusedMaxWidthRatio).coerceAtLeast(0f)
    val column = Tokens.columnWidthDp * min(1f, focused / Tokens.columnShrinkFromDp)
    return ColumnsGeometry(
        width = width,
        columnWidth = column,
        focusedWidth = focused,
        gap = Tokens.columnGapDp.toFloat()
    )
}

/**
 * Left edge of hero art [imageWidth] by [imageHeight] inside a box [boxWidth] wide whose centre is
 * its column's centre, all in pixels. At [widthProgress] 0 the subject framed for a side column
 * ([narrowBias] in a window [narrowAspect] wide) sits on that centre. At 1 the subject framed for the
 * focused window sits as near it as the art allows while still covering the whole box.
 */
fun heroArtLeft(
    imageWidth: Float,
    imageHeight: Float,
    boxWidth: Float,
    narrowAspect: Float,
    wideAspect: Float,
    narrowBias: Float,
    wideBias: Float,
    widthProgress: Float
): Float {
    val narrowLeft = boxWidth / 2f - subjectCenter(imageWidth, imageHeight, narrowAspect, narrowBias)
    val covering = min(boxWidth - imageWidth, 0f)
    val focusedLeft = (boxWidth / 2f - subjectCenter(imageWidth, imageHeight, wideAspect, wideBias))
        .coerceIn(covering, 0f)
    return narrowLeft + (focusedLeft - narrowLeft) * widthProgress.coerceIn(0f, 1f)
}

/**
 * Left edge of art the player placed at [focusX], which fills the focused window but may leave the
 * rest of the box uncovered.
 */
fun placedArtLeft(imageWidth: Float, imageHeight: Float, boxWidth: Float, wideAspect: Float, focusX: Float): Float =
    boxWidth / 2f - subjectCenter(imageWidth, imageHeight, wideAspect, focusX)

/**
 * [framedLeft], the art's left edge at rest, moved [open] of the way to where art [imageWidth] wide
 * sits centred in a box [boxWidth] wide.
 */
fun heroArtLeftOpening(framedLeft: Float, imageWidth: Float, boxWidth: Float, open: Float): Float {
    val centered = (boxWidth - imageWidth) / 2f
    return framedLeft + (centered - framedLeft) * open.coerceIn(0f, 1f)
}

private fun subjectCenter(imageWidth: Float, imageHeight: Float, aspect: Float, bias: Float): Float {
    val window = (imageHeight * aspect).coerceIn(0f, imageWidth)
    return (imageWidth - window) * (1f + bias) / 2f + window / 2f
}

/**
 * Whether a column of [count] games draws one row mark per game. A single game needs none, and a
 * column past the mark limit draws none.
 */
fun showsRowMarks(count: Int): Boolean = count in 2..Tokens.pipMaxCount
