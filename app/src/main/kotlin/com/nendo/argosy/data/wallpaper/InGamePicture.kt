package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.min

private const val DESIGN_HEIGHT = 1080f
private const val WIDE_RATIO = 16f / 9f
private const val REST_FRACTION = 0.67f
private const val LEAN = 46f
private const val LINE_WIDTH = 7f
private const val LINE_EDGE_WIDTH = 11f
private const val LINE_OVERSHOOT = 8f
private val LINE_EDGE_COLOR = Color.argb(102, 5, 5, 7)

internal class InGameLayout(val width: Int, val height: Int) {
    val unit = min(height.toFloat(), width / WIDE_RATIO) / DESIGN_HEIGHT
    val lean = LEAN * height / DESIGN_HEIGHT
    val lineWidth = LINE_WIDTH * unit
    val lineEdgeWidth = LINE_EDGE_WIDTH * unit
    val rest = width * REST_FRACTION
    val uncoveredWidth = rest + lean + lineEdgeWidth
    val fitsFactWithTrophies = LockScreenClock.isWide(width, height)

    fun lineAt(swept: Float): Float {
        val from = -lean - lineEdgeWidth
        return from + (rest - from) * swept
    }
}

internal class Layer(val bitmap: Bitmap, val crop: Rect, val bounds: RectF, val shades: List<Shade>)

internal class PlacedImage(val bitmap: Bitmap, val bounds: RectF)

internal class PlacedText(val text: String, val x: Float, val baseline: Float, val paint: Paint)

internal class PlacedShape(val path: Path, val paint: Paint)

internal class InGamePicture(
    val layout: InGameLayout,
    private val art: Layer,
    private val shot: Layer?,
    private val lineColor: Int,
    private val images: List<PlacedImage>,
    private val texts: List<PlacedText>,
    private val shapes: List<PlacedShape>
) {
    val hasShot: Boolean get() = shot != null

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val uncovered = Path()

    fun draw(canvas: Canvas, swept: Float) {
        drawLayer(canvas, art)
        if (shot != null && swept > 0f) {
            val at = layout.lineAt(swept)
            uncover(at)
            canvas.save()
            canvas.clipPath(uncovered)
            drawLayer(canvas, shot)
            canvas.restore()
            drawLine(canvas, at, layout.lineEdgeWidth, LINE_EDGE_COLOR)
            drawLine(canvas, at, layout.lineWidth, lineColor)
        }
        images.forEach { canvas.drawBitmap(it.bitmap, null, it.bounds, imagePaint) }
        shapes.forEach { canvas.drawPath(it.path, it.paint) }
        texts.forEach { canvas.drawText(it.text, it.x, it.baseline, it.paint) }
    }

    private fun uncover(at: Float) {
        val left = -layout.lean * 2
        uncovered.rewind()
        uncovered.moveTo(left, 0f)
        uncovered.lineTo(at + layout.lean, 0f)
        uncovered.lineTo(at - layout.lean, layout.height.toFloat())
        uncovered.lineTo(left, layout.height.toFloat())
        uncovered.close()
    }

    private fun drawLine(canvas: Canvas, at: Float, width: Float, color: Int) {
        val reach = layout.lean * (1f + LINE_OVERSHOOT / layout.height)
        linePaint.strokeWidth = width
        linePaint.color = color
        canvas.drawLine(at + reach, -LINE_OVERSHOOT / 2, at - reach, layout.height + LINE_OVERSHOOT / 2, linePaint)
    }

    private fun drawLayer(canvas: Canvas, layer: Layer) {
        canvas.drawBitmap(layer.bitmap, layer.crop, layer.bounds, imagePaint)
        for (shade in layer.shades) {
            shadePaint.shader = shade.toShader()
            canvas.drawRect(0f, 0f, layout.width.toFloat(), layout.height.toFloat(), shadePaint)
        }
        shadePaint.shader = null
    }
}

internal fun Shade.toShader(): Shader {
    val colors = IntArray(Shade.stops.size) { index ->
        Color.argb((Shade.strengthAtRadius(Shade.stops[index]) * alpha * 255f).toInt(), 0, 0, 0)
    }
    return RadialGradient(0f, 0f, 1f, colors, Shade.stops, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(
            Matrix().apply {
                setScale(radiusX, radiusY)
                postTranslate(centerX, centerY)
            }
        )
    }
}
