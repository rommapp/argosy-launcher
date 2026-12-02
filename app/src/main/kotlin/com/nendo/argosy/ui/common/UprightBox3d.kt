package com.nendo.argosy.ui.common

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A Coil model for a 3D box image at [path]. With the 3D Box Angle setting on Upright, a box drawn
 * from below, with its spine under the front, is redrawn upright with the spine on its left, the
 * way portrait boxes are drawn.
 */
@Composable
fun rememberBox3dImageModel(path: String?): Any? {
    val context = LocalContext.current
    val upright = LocalBoxArtStyle.current.box3dUpright
    return remember(context, path, upright) {
        val model = fileImageModel(path)
        if (!upright || model == null) {
            model
        } else {
            ImageRequest.Builder(context).data(model).transformations(UprightBox3dTransformation).build()
        }
    }
}

internal fun box3dAspectRatio(path: String): Float? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = (bounds.outWidth / UprightBox3d.PROBE_WIDTH).coerceAtLeast(1)
    }
    val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
    val upright = bitmap.hasAlpha() && edgeProfile(bitmap).let { UprightBox3d.detect(it.first, it.second) } != null
    bitmap.recycle()
    return if (upright) UprightBox3d.layout.aspect else bounds.outWidth.toFloat() / bounds.outHeight
}

private object UprightBox3dTransformation : Transformation {

    override val cacheKey: String = "upright-box3d"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (!input.hasAlpha()) return input
        val (left, right) = edgeProfile(input)
        val faces = UprightBox3d.detect(left, right) ?: return input
        return renderUpright(input, faces)
    }
}

private fun edgeProfile(bitmap: Bitmap): Pair<IntArray, IntArray> {
    val width = bitmap.width
    val row = IntArray(width)
    val left = IntArray(bitmap.height) { -1 }
    val right = IntArray(bitmap.height) { -1 }
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(row, 0, width, 0, y, width, 1)
        val first = row.indexOfFirst { it ushr 24 >= UprightBox3d.ALPHA_THRESHOLD }
        if (first < 0) continue
        left[y] = first
        right[y] = row.indexOfLast { it ushr 24 >= UprightBox3d.ALPHA_THRESHOLD }
    }
    return left to right
}

private fun renderUpright(source: Bitmap, faces: UprightBox3d.Faces): Bitmap {
    val layout = UprightBox3d.layout
    val width = faces.foldWidth.roundToInt().coerceAtLeast(1)
    val height = (width / layout.aspect).roundToInt().coerceAtLeast(1)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawFace(canvas, source, faces.spine, layout.side.scaledBy(width.toFloat()))
    drawFace(canvas, source, faces.front, layout.front.scaledBy(width.toFloat()))
    return out
}

private fun drawFace(canvas: Canvas, source: Bitmap, src: FloatArray, dst: FloatArray) {
    val matrix = Matrix()
    if (!matrix.setPolyToPoly(src, 0, dst, 0, 4)) return
    val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    val path = Path().apply {
        moveTo(dst[0], dst[1])
        lineTo(dst[2], dst[3])
        lineTo(dst[4], dst[5])
        lineTo(dst[6], dst[7])
        close()
    }
    canvas.drawPath(path, paint)
}

private fun FloatArray.scaledBy(factor: Float): FloatArray = FloatArray(size) { this[it] * factor }

internal object UprightBox3d {

    const val ALPHA_THRESHOLD = 128
    const val PROBE_WIDTH = 300
    private const val MIN_ROWS = 24
    private const val MIN_FIT_ROWS = 6
    private const val MIN_FOLD_DEPTH = 0.55f
    private const val MAX_FOLD_DEPTH = 0.92f
    private const val MAX_TAPER = 0.95f
    private const val MAX_EDGE_ERROR = 0.02f
    private const val MAX_CENTER_DRIFT = 0.03f
    private const val EDGE_MARGIN = 0.08f
    private const val YAW_DEGREES = 28.0
    private const val FAR_EDGE_RATIO = 0.78f
    private const val FRONT_HEIGHT_RATIO = 0.725f
    private const val DEPTH_RATIO = 0.19f

    class Faces(val front: FloatArray, val spine: FloatArray) {
        val foldWidth: Float get() = front[4] - front[6]
    }

    class Layout(val front: FloatArray, val side: FloatArray, val aspect: Float)

    private class Edge(val intercept: Float, val slope: Float, val error: Float) {
        fun at(y: Float): Float = intercept + slope * y
    }

    val layout: Layout = layout()

    fun detect(left: IntArray, right: IntArray): Faces? {
        val rows = left.indices.filter { left[it] >= 0 && right[it] >= left[it] }
        if (rows.size < MIN_ROWS) return null
        val top = rows.first()
        val bottom = rows.last()
        val split = rows.maxBy { right[it] - left[it] }
        val outerRight = IntArray(right.size) { if (right[it] < 0) -1 else right[it] + 1 }
        val upperLeft = fitEdge(left, top, split) ?: return null
        val upperRight = fitEdge(outerRight, top, split) ?: return null
        val lowerLeft = fitEdge(left, split, bottom) ?: return null
        val lowerRight = fitEdge(outerRight, split, bottom) ?: return null
        if (upperLeft.slope >= 0f || upperRight.slope <= 0f || lowerLeft.slope <= 0f || lowerRight.slope >= 0f) return null
        val foldLeft = (lowerLeft.intercept - upperLeft.intercept) / (upperLeft.slope - lowerLeft.slope)
        val foldRight = (lowerRight.intercept - upperRight.intercept) / (upperRight.slope - lowerRight.slope)
        val fold = (foldLeft + foldRight) / 2f
        val topY = top.toFloat()
        val bottomY = (bottom + 1).toFloat()
        val depth = (fold - topY) / (bottomY - topY)
        if (depth !in MIN_FOLD_DEPTH..MAX_FOLD_DEPTH) return null
        val foldWidth = upperRight.at(fold) - upperLeft.at(fold)
        val topWidth = upperRight.at(topY) - upperLeft.at(topY)
        val bottomWidth = lowerRight.at(bottomY) - lowerLeft.at(bottomY)
        if (foldWidth <= 0f || topWidth / foldWidth > MAX_TAPER || bottomWidth / foldWidth > MAX_TAPER) return null
        val edges = listOf(upperLeft, upperRight, lowerLeft, lowerRight)
        if (edges.any { it.error > MAX_EDGE_ERROR * foldWidth }) return null
        val foldCenter = (upperRight.at(fold) + upperLeft.at(fold)) / 2f
        val topCenter = (upperRight.at(topY) + upperLeft.at(topY)) / 2f
        val bottomCenter = (lowerRight.at(bottomY) + lowerLeft.at(bottomY)) / 2f
        val drift = maxOf(abs(topCenter - foldCenter), abs(bottomCenter - foldCenter))
        if (drift > MAX_CENTER_DRIFT * foldWidth) return null
        return Faces(
            front = floatArrayOf(
                upperLeft.at(topY), topY, upperRight.at(topY), topY,
                upperRight.at(fold), fold, upperLeft.at(fold), fold
            ),
            spine = floatArrayOf(
                lowerLeft.at(fold), fold, lowerRight.at(fold), fold,
                lowerRight.at(bottomY), bottomY, lowerLeft.at(bottomY), bottomY
            )
        )
    }

    private fun fitEdge(edge: IntArray, from: Int, to: Int): Edge? {
        val margin = ((to - from) * EDGE_MARGIN).roundToInt()
        val ys = (from + margin..to - margin).filter { edge[it] >= 0 }
        if (ys.size < MIN_FIT_ROWS) return null
        val meanY = ys.average().toFloat()
        val meanX = ys.map { edge[it] }.average().toFloat()
        val spread = ys.sumOf { ((it - meanY) * (it - meanY)).toDouble() }.toFloat()
        if (spread <= 0f) return null
        val slope = ys.sumOf { ((it - meanY) * (edge[it] - meanX)).toDouble() }.toFloat() / spread
        val intercept = meanX - slope * meanY
        val error = ys.maxOf { abs(edge[it] - (intercept + slope * it)) }
        return Edge(intercept, slope, error)
    }

    private fun layout(): Layout {
        val yaw = Math.toRadians(YAW_DEGREES)
        val sin = sin(yaw).toFloat()
        val cos = cos(yaw).toFloat()
        val w = 0.5f
        val h = FRONT_HEIGHT_RATIO / 2f
        val d = DEPTH_RATIO / 2f
        val near = w * sin + d * cos
        val far = -w * sin + d * cos
        val camera = (near - FAR_EDGE_RATIO * far) / (1f - FAR_EDGE_RATIO)
        fun project(x: Float, y: Float, z: Float): FloatArray {
            val scale = camera / (camera - (-x * sin + z * cos))
            return floatArrayOf((x * cos + z * sin) * scale, y * scale)
        }
        val front = listOf(project(-w, -h, d), project(w, -h, d), project(w, h, d), project(-w, h, d))
        val side = listOf(project(-w, -h, d), project(-w, h, d), project(-w, h, -d), project(-w, -h, -d))
        val points = front + side
        val minX = points.minOf { it[0] }
        val minY = points.minOf { it[1] }
        val spanX = points.maxOf { it[0] } - minX
        val spanY = points.maxOf { it[1] } - minY
        fun normalized(quad: List<FloatArray>) =
            quad.flatMap { listOf((it[0] - minX) / spanX, (it[1] - minY) / spanX) }.toFloatArray()
        return Layout(normalized(front), normalized(side), spanX / spanY)
    }
}
