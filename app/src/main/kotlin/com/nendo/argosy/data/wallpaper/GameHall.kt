package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val WALLS = 2
private const val EYE_LEVEL = 0.52f
private const val ROW_RISE_LANDSCAPE = 1.18f
private const val ROW_RISE_PORTRAIT = 0.59f
private const val COVER_DEPTH = 0.727f
private const val FAR_END_LANDSCAPE = 0.095f
private const val FAR_END_PORTRAIT = 0.18f
private const val COLUMN_GAP = 0.045f
private const val ROW_GAP = 0.033f
private const val SPARE_COLUMNS = 2
private const val MAX_COVER_HEIGHT = 0.36f
private const val SECONDS_PER_COVER = 14f
private const val CLOCK_SHADE = 0.8f
private const val CLOCK_SHADE_REACH = 1.8f
private val FADE_AT = floatArrayOf(1f, 1.32f, 1.68f, 2.32f)
private val FADE_ALPHA = floatArrayOf(1f, 0.75f, 0.35f, 0f)

internal class HallRow(
    val wall: Int,
    val isAbove: Boolean,
    val ring: Int,
    val nearDepth: Float,
    val firstCover: Int,
    val coverCount: Int,
    val coverHeight: Int
) {
    fun coverIndex(column: Int): Int = firstCover + column.mod(coverCount)
}

internal class HallLayout(val width: Int, val height: Int) {
    private val isLandscape = width >= height
    val centerX = width / 2f
    val centerY = height * EYE_LEVEL
    private val tallestHalf = max(centerY, height - centerY)
    val rowRise = (if (isLandscape) ROW_RISE_LANDSCAPE else ROW_RISE_PORTRAIT) * height / width
    val reach = COVER_DEPTH * width / rowRise
    val farEnd = width * if (isLandscape) FAR_END_LANDSCAPE else FAR_END_PORTRAIT
    val farDepth = reach / farEnd
    val rows = layRows()
    val coverHeights = rows.flatMap { row -> List(row.coverCount) { row.coverHeight } }

    fun scrollAt(seconds: Float): Float = seconds / SECONDS_PER_COVER

    fun columnsOf(row: HallRow, scroll: Float): IntRange =
        floor(row.nearDepth + scroll).toInt()..floor(farDepth + scroll).toInt()

    fun plan(): LibraryPlan = LibraryPlan(coverHeights) { covers -> HallPicture(this, covers) }

    private fun layRows(): List<HallRow> {
        val rings = ceil(tallestHalf / (rowRise * farEnd)).toInt()
        val rows = mutableListOf<HallRow>()
        var firstCover = 0
        for (ring in 0 until rings) {
            val nearDepth = max(reach / centerX, ring * rowRise * reach / tallestHalf)
            val coverCount = ceil(farDepth - nearDepth).toInt() + SPARE_COLUMNS
            val coverHeight = min(height * MAX_COVER_HEIGHT, tallestHalf / max(ring, 1)).toInt()
            for (wall in 0 until WALLS) {
                for (isAbove in listOf(true, false)) {
                    rows += HallRow(wall, isAbove, ring, nearDepth, firstCover, coverCount, coverHeight)
                    firstCover += coverCount
                }
            }
        }
        return rows
    }
}

private class HallCover(val bitmap: Bitmap, val crop: Rect)

internal class HallPicture(private val layout: HallLayout, covers: List<Bitmap>) : LibraryPicture {
    override val moves = true
    private val covers = covers.map { cover ->
        cover.setHasMipMap(true)
        HallCover(cover, LockScreenArtRenderer.centerCrop(cover, COVER_ASPECT))
    }
    private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fadePaint = Paint(Paint.DITHER_FLAG).apply { shader = fadeToFarEnd() }
    private val clockPaint = clockShade()?.let { shade ->
        Paint(Paint.DITHER_FLAG).apply { shader = shade.toShader() }
    }
    private val walls = layout.rows.groupBy { it.wall }
    private val wallMatrices = listOf(wallMatrix(side = -1f), wallMatrix(side = 1f))
    private val tile = RectF()

    override fun draw(canvas: Canvas, seconds: Float) {
        val scroll = layout.scrollAt(seconds)
        for ((wall, rows) in walls) {
            canvas.save()
            canvas.concat(wallMatrices[wall])
            rows.forEach { drawRow(canvas, it, scroll) }
            canvas.restore()
        }
        canvas.drawRect(0f, 0f, layout.width.toFloat(), layout.height.toFloat(), fadePaint)
        clockPaint?.let { canvas.drawRect(0f, 0f, layout.width.toFloat(), layout.height.toFloat(), it) }
    }

    private fun drawRow(canvas: Canvas, row: HallRow, scroll: Float) {
        val top = (if (row.isAbove) -(row.ring + 1) else row.ring) + ROW_GAP / 2
        val bottom = top + 1f - ROW_GAP
        for (column in layout.columnsOf(row, scroll)) {
            val cover = covers[row.coverIndex(column) % covers.size]
            val near = column - scroll
            val far = near + 1f - COLUMN_GAP
            if (row.wall == 0) tile.set(near, top, far, bottom) else tile.set(-far, top, -near, bottom)
            canvas.drawBitmap(cover.bitmap, cover.crop, tile, coverPaint)
        }
    }

    private fun wallMatrix(side: Float): Matrix = Matrix().apply {
        setValues(
            floatArrayOf(
                -side * layout.centerX, 0f, side * layout.reach,
                -side * layout.centerY, layout.rowRise * layout.reach, 0f,
                -side, 0f, 0f
            )
        )
    }

    private fun fadeToFarEnd(): Shader {
        val farEnd = layout.farEnd / layout.width
        val left = FADE_AT.indices.reversed().map { 0.5f - FADE_AT[it] * farEnd to FADE_ALPHA[it] }
        val right = FADE_AT.indices.map { 0.5f + FADE_AT[it] * farEnd to FADE_ALPHA[it] }
        val stops = left + right
        return LinearGradient(
            0f, 0f, layout.width.toFloat(), 0f,
            IntArray(stops.size) { Color.argb((stops[it].second * 255f).toInt(), 0, 0, 0) },
            FloatArray(stops.size) { stops[it].first },
            Shader.TileMode.CLAMP
        )
    }

    private fun clockShade(): Shade? {
        if (LockScreenClock.isWide(layout.width, layout.height)) return null
        val top = layout.height * LockScreenClock.TOP
        val bottom = layout.height * LockScreenClock.ONE_LINE_BOTTOM
        return Shade(
            centerX = layout.centerX,
            centerY = (top + bottom) / 2,
            radiusX = LockScreenClock.halfWidth(layout.width, layout.height) * CLOCK_SHADE_REACH,
            radiusY = (bottom - top) / 2 * CLOCK_SHADE_REACH,
            alpha = CLOCK_SHADE
        )
    }
}
