package com.nendo.argosy.data.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.media.FaceDetector
import com.nendo.argosy.util.Logger
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "HeroPixels"
private const val FACE_LONG_SIDE = 640
private const val MAX_FACES = 5
private const val MIN_FACE_CONFIDENCE = 0.4f

object BitmapHeroPixelSource : HeroPixelSource {

    override fun aspect(file: File): Float? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return bounds.outWidth.toFloat() / bounds.outHeight
    }

    override fun pixels(file: File, longSide: Int): HeroPixels? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val sourceLongSide = max(bounds.outWidth, bounds.outHeight)
        if (sourceLongSide <= 0) return null
        val target = max(longSide, FACE_LONG_SIDE)
        var sampleSize = 1
        while (sourceLongSide / (sampleSize * 2) >= target) sampleSize *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        return try {
            heroPixelsOf(bitmap, longSide)
        } finally {
            bitmap.recycle()
        }
    }
}

/**
 * [bitmap] scaled so its long side is at most [longSide], as ARGB pixels for [HeroFocusAnalyzer],
 * with the human faces found in it in the same coordinates. Leaves [bitmap] itself untouched; the
 * caller still owns and recycles it.
 */
fun heroPixelsOf(bitmap: Bitmap, longSide: Int): HeroPixels? {
    if (bitmap.width <= 0 || bitmap.height <= 0 || bitmap.config == Bitmap.Config.HARDWARE) return null
    val scale = (longSide.toFloat() / max(bitmap.width, bitmap.height)).coerceAtMost(1f)
    val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
    val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val scaled = if (width == bitmap.width && height == bitmap.height) {
        bitmap
    } else {
        Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
    return try {
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        HeroPixels(pixels, width, height, humanFaces(bitmap, width.toFloat() / bitmap.width))
    } finally {
        if (scaled !== bitmap) scaled.recycle()
    }
}

private fun humanFaces(bitmap: Bitmap, toAnalysis: Float): List<HeroFaceHint> {
    val scale = (FACE_LONG_SIDE.toFloat() / max(bitmap.width, bitmap.height)).coerceAtMost(1f)
    val width = ((bitmap.width * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
    val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    val detectable = Bitmap.createScaledBitmap(bitmap, width, height, true).let { scaled ->
        scaled.copy(Bitmap.Config.RGB_565, false).also { if (it !== scaled && scaled !== bitmap) scaled.recycle() }
    } ?: return emptyList()
    return try {
        val found = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
        val count = FaceDetector(width, height, MAX_FACES).findFaces(detectable, found)
        val back = toAnalysis * bitmap.width / width
        val midpoint = PointF()
        found.take(count).filterNotNull()
            .filter { it.confidence() >= MIN_FACE_CONFIDENCE }
            .map { face ->
                face.getMidPoint(midpoint)
                HeroFaceHint(x = midpoint.x * back, span = face.eyesDistance() * back)
            }
    } catch (e: RuntimeException) {
        Logger.warn(TAG, "face detection failed, framing without faces | ${e.javaClass.simpleName}: ${e.message}")
        emptyList()
    } finally {
        detectable.recycle()
    }
}
