package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

private const val NARROW_SCALE = 0.875f
private const val ROW_HEIGHT = 64f
private const val ROW_GAP_WIDE = 16f
private const val ROW_GAP_NARROW = 12f
private const val TIME_GAP_WIDE = 26f
private const val TIME_GAP_NARROW = 22f
private const val COUNT_SIZE = 60f
private const val COUNT_CAP_HEIGHT = 0.7f
private const val COUNT_SPLIT = 4f
private const val COUNT_WEIGHT = 800
private const val TOTAL_WEIGHT = 500
private const val BADGE_GAP = 8f
private const val BADGE_RADIUS = 6f
private const val BADGE_CLEARANCE = 22f
private const val CUP_SIZE = 56f
private const val CUP_STROKE = 5.5f
private const val CUP_CLEARANCE = 18f
private const val FRESH_CLEARANCE = 24f
private const val BAR_HEIGHT = 8f
private const val BAR_MIN_WIDTH = 300f
private const val BAR_EDGE = 2f
private const val BAR_MIN_FILL = 6f
private const val BAR_MIN_FRESH = 8f
private const val BAR_FRESH_REACH = 4f
private val BAR_EDGE_COLOR = Color.argb(102, 5, 5, 7)
private val BAR_TRACK_COLOR = Color.argb(87, 255, 255, 255)

internal class TrophyRow(
    val earned: String,
    val total: String,
    val fresh: String?,
    val part: Float,
    val freshPart: Float,
    val badges: List<Bitmap>
) {
    val isComplete = part >= 1f
}

internal data class TrophyBar(val filled: Float, val fresh: Float) {
    companion object {
        fun of(width: Float, unit: Float, part: Float, freshPart: Float): TrophyBar {
            val fresh = if (freshPart > 0f) max(BAR_MIN_FRESH * unit, width * freshPart) else 0f
            val filled = if (part > 0f) max(BAR_MIN_FILL * unit, width * part) else 0f
            return TrophyBar(filled = max(filled, fresh), fresh = fresh)
        }
    }
}

internal class TrophyArea(val right: Float, val bottom: Float, val minWidth: Float, val maxWidth: Float)

internal fun inkOverhang(text: String, paint: Paint): Float {
    val ink = Rect()
    paint.getTextBounds(text, 0, text.length, ink)
    return paint.measureText(text) - ink.right
}

internal class TrophyPlacer(
    private val layout: InGameLayout,
    private val lineColor: Int,
    private val ink: (size: Float, weight: Int) -> Paint
) {
    private val unit = layout.unit
    private val size = unit * if (layout.fitsFactWithTrophies) 1f else NARROW_SCALE
    private val rowHeight = ROW_HEIGHT * size

    fun place(row: TrophyRow, area: TrophyArea): Block {
        val wide = layout.fitsFactWithTrophies
        val barBottom = area.bottom - (if (wide) TIME_GAP_WIDE else TIME_GAP_NARROW) * unit
        val barTop = barBottom - BAR_HEIGHT * unit
        val rowTop = barTop - (if (wide) ROW_GAP_WIDE else ROW_GAP_NARROW) * unit - rowHeight
        val middle = rowTop + rowHeight / 2

        val texts = mutableListOf<PlacedText>()
        val shapes = mutableListOf<PlacedShape>()
        var edge = placeCount(row, area.right, middle, texts)
        edge = if (row.badges.isNotEmpty()) {
            placeBadges(row.badges, edge, rowTop, shapes)
        } else {
            placeCup(row, edge, middle, texts, shapes)
        }
        val width = min(area.maxWidth, maxOf(area.minWidth, area.right - edge, BAR_MIN_WIDTH * unit))
        placeBar(row, RectF(area.right - width, barTop, area.right, barBottom), shapes)
        val bounds = RectF(min(edge, area.right - width), rowTop, area.right, barBottom)
        return Block(bounds, emptyList(), texts, shapes)
    }

    private fun placeCount(row: TrophyRow, right: Float, middle: Float, texts: MutableList<PlacedText>): Float {
        val totalPaint = ink(COUNT_SIZE * size, if (row.isComplete) COUNT_WEIGHT else TOTAL_WEIGHT)
        val earnedPaint = ink(COUNT_SIZE * size, COUNT_WEIGHT)
        val baseline = middle + totalPaint.textSize * COUNT_CAP_HEIGHT / 2
        val totalRight = right + inkOverhang(row.total, totalPaint)
        val earnedRight = totalRight - totalPaint.measureText(row.total) - COUNT_SPLIT * size
        texts += PlacedText(row.total, totalRight, baseline, totalPaint)
        texts += PlacedText(row.earned, earnedRight, baseline, earnedPaint)
        return earnedRight - earnedPaint.measureText(row.earned)
    }

    private fun placeBadges(badges: List<Bitmap>, from: Float, top: Float, shapes: MutableList<PlacedShape>): Float {
        var right = from - BADGE_CLEARANCE * size
        var left = right
        for (badge in badges.reversed()) {
            left = right - rowHeight
            val bounds = RectF(left, top, right, top + rowHeight)
            val path = Path().apply {
                addRoundRect(bounds, BADGE_RADIUS * size, BADGE_RADIUS * size, Path.Direction.CW)
            }
            shapes += PlacedShape(path, badgePaint(badge, bounds))
            right = left - BADGE_GAP * size
        }
        return left
    }

    private fun badgePaint(badge: Bitmap, bounds: RectF): Paint {
        val fit = Matrix().apply {
            setRectToRect(
                RectF(0f, 0f, badge.width.toFloat(), badge.height.toFloat()), bounds, Matrix.ScaleToFit.FILL
            )
        }
        return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(badge, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(fit) }
        }
    }

    private fun placeCup(
        row: TrophyRow,
        from: Float,
        middle: Float,
        texts: MutableList<PlacedText>,
        shapes: MutableList<PlacedShape>
    ): Float {
        val left = from - (CUP_CLEARANCE + CUP_SIZE) * size
        val toScreen = Matrix().apply {
            setScale(size, size)
            postTranslate(left, middle - CUP_SIZE * size / 2)
        }
        val bowl = cupBowl().apply { transform(toScreen) }
        if (row.isComplete) shapes += PlacedShape(bowl, fill(lineColor))
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE
            style = Paint.Style.STROKE
            strokeWidth = CUP_STROKE * size
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        shapes += PlacedShape(bowl, stroke)
        shapes += PlacedShape(cupHandlesAndFoot().apply { transform(toScreen) }, stroke)
        val fresh = row.fresh ?: return left
        val paint = ink(COUNT_SIZE * size, COUNT_WEIGHT)
        val right = left - FRESH_CLEARANCE * size
        texts += PlacedText(fresh, right, middle + paint.textSize * COUNT_CAP_HEIGHT / 2, paint)
        return right - paint.measureText(fresh)
    }

    private fun placeBar(row: TrophyRow, track: RectF, shapes: MutableList<PlacedShape>) {
        val bar = TrophyBar.of(track.width(), unit, row.part, row.freshPart)
        val edge = BAR_EDGE * unit
        shapes += PlacedShape(
            rectangle(track.left - edge, track.top - edge, track.right + edge, track.bottom + edge), fill(BAR_EDGE_COLOR)
        )
        shapes += PlacedShape(rectangle(track.left, track.top, track.right, track.bottom), fill(BAR_TRACK_COLOR))
        val end = track.left + bar.filled
        if (bar.filled > 0f) shapes += PlacedShape(rectangle(track.left, track.top, end, track.bottom), fill(WHITE))
        if (bar.fresh > 0f) {
            val reach = BAR_FRESH_REACH * unit
            shapes += PlacedShape(
                rectangle(end - bar.fresh, track.top - reach, end, track.bottom + reach), fill(lineColor)
            )
        }
    }

    private fun rectangle(left: Float, top: Float, right: Float, bottom: Float): Path =
        Path().apply { addRect(left, top, right, bottom, Path.Direction.CW) }

    private fun fill(shade: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = shade }

    private fun cupBowl(): Path = Path().apply {
        moveTo(13f, 5f)
        lineTo(43f, 5f)
        lineTo(43f, 20f)
        cubicTo(43f, 30f, 37f, 37f, 28f, 37f)
        cubicTo(19f, 37f, 13f, 30f, 13f, 20f)
        close()
    }

    private fun cupHandlesAndFoot(): Path = Path().apply {
        moveTo(13f, 10f)
        lineTo(4.5f, 10f)
        lineTo(4.5f, 13f)
        cubicTo(4.5f, 20f, 8f, 24f, 14f, 25.5f)
        moveTo(43f, 10f)
        lineTo(51.5f, 10f)
        lineTo(51.5f, 13f)
        cubicTo(51.5f, 20f, 48f, 24f, 42f, 25.5f)
        moveTo(28f, 37f)
        lineTo(28f, 49f)
        moveTo(17f, 50.5f)
        lineTo(39f, 50.5f)
    }
}
