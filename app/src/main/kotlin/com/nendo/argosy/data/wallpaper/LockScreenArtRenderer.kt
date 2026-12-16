package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.ceil

internal const val COVER_ASPECT = 2f / 3f
private const val LANDSCAPE_ROWS = 3
private const val PORTRAIT_ROWS = 5
private const val TILE_GAP_FRACTION = 0.02f
private const val MOSAIC_DIM_ALPHA = 90
private const val STRIP_EXTRA_TILES = 3
private const val SECONDS_PER_TILE = 14f
private val ROW_SPEEDS = listOf(1f, 0.8f, 1.15f, 0.9f, 1.05f)

internal data class MosaicGrid(val rows: Int, val columns: Int, val tileWidth: Int, val tileHeight: Int, val gap: Int) {
    val step = tileWidth + gap
    val tilesPerRow = columns + STRIP_EXTRA_TILES
}

internal class MosaicRow(val strip: Bitmap, val top: Float, val pixelsPerSecond: Float)

internal class MosaicPicture(
    private val grid: MosaicGrid,
    private val rows: List<MosaicRow>,
    override val moves: Boolean
) : LibraryPicture {
    private val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun draw(canvas: Canvas, seconds: Float) {
        val period = (grid.tilesPerRow * grid.step).toFloat()
        for (row in rows) {
            var x = if (moves) -((seconds * row.pixelsPerSecond) % period) else 0f
            while (x < canvas.width) {
                canvas.drawBitmap(row.strip, x, row.top, stripPaint)
                x += period
            }
        }
        canvas.drawColor(Color.argb(MOSAIC_DIM_ALPHA, 0, 0, 0))
    }
}

internal object LockScreenArtRenderer {

    fun grid(width: Int, height: Int): MosaicGrid {
        val rows = if (width >= height) LANDSCAPE_ROWS else PORTRAIT_ROWS
        val gap = (height * TILE_GAP_FRACTION).toInt()
        val tileHeight = (height - gap * (rows + 1)) / rows
        val tileWidth = (tileHeight * COVER_ASPECT).toInt()
        val columns = ceil((width + gap).toFloat() / (tileWidth + gap)).toInt() + 1
        return MosaicGrid(rows, columns, tileWidth, tileHeight, gap)
    }

    fun plan(width: Int, height: Int, moves: Boolean): LibraryPlan {
        val grid = grid(width, height)
        return LibraryPlan(List(grid.rows * grid.tilesPerRow) { grid.tileHeight }) { covers ->
            MosaicPicture(grid, strips(grid, covers), moves)
        }
    }

    private fun strips(grid: MosaicGrid, covers: List<Bitmap>): List<MosaicRow> {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        return (0 until grid.rows).map { row ->
            val strip = Bitmap.createBitmap(grid.tilesPerRow * grid.step, grid.tileHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(strip)
            for (column in 0 until grid.tilesPerRow) {
                val cover = covers[(row * grid.tilesPerRow + column) % covers.size]
                val left = column * grid.step.toFloat()
                canvas.drawBitmap(
                    cover,
                    centerCrop(cover, COVER_ASPECT),
                    RectF(left, 0f, left + grid.tileWidth, grid.tileHeight.toFloat()),
                    paint
                )
            }
            MosaicRow(
                strip = strip,
                top = grid.gap + row * (grid.tileHeight + grid.gap).toFloat(),
                pixelsPerSecond = grid.step / SECONDS_PER_TILE * ROW_SPEEDS[row % ROW_SPEEDS.size]
            )
        }
    }

    fun centerCrop(source: Bitmap, targetAspect: Float): Rect {
        val sourceAspect = source.width.toFloat() / source.height
        return if (sourceAspect > targetAspect) {
            val cropWidth = (source.height * targetAspect).toInt()
            val left = (source.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, source.height)
        } else {
            val cropHeight = (source.width / targetAspect).toInt()
            val top = (source.height - cropHeight) / 2
            Rect(0, top, source.width, top + cropHeight)
        }
    }
}
