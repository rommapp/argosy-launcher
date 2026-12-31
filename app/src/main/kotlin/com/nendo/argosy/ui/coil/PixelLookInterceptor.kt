package com.nendo.argosy.ui.coil

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.size.Dimension
import coil.size.Size
import coil.transform.Transformation
import com.nendo.argosy.domain.model.RetroCoverColors
import com.nendo.argosy.ui.retro.PIXEL_GRID_HEIGHT
import com.nendo.argosy.ui.retro.pixelStep
import com.nendo.argosy.ui.theme.PixelLook

private const val SMOOTH = "argosy#smooth"
private const val COARSE = "argosy#coarse"
private const val PIXELS = "argosy#pixels"
private const val COARSE_TIMES = 4

/**
 * Keeps this picture as it is in the 16-bit look, for one that is there to be read or looked at
 * closely, or that shows a person.
 */
fun ImageRequest.Builder.keepSmooth(): ImageRequest.Builder = setParameter(SMOOTH, true, memoryCacheKey = null)

/**
 * Draws this picture in extra big pixels in the 16-bit look, for one that lies behind other things.
 */
fun ImageRequest.Builder.inBigPixels(): ImageRequest.Builder = setParameter(COARSE, true)

/**
 * A request for [data] that [keepSmooth]s.
 */
@Composable
fun rememberSmoothImage(data: Any?): ImageRequest {
    val context = LocalContext.current
    return remember(context, data) { ImageRequest.Builder(context).data(data).keepSmooth().build() }
}

/**
 * Draws the pictures on screen in big pixels while the 16-bit look is on.
 */
class PixelLookInterceptor(private val context: Context) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val leftAlone = !PixelLook.isOn || request.target == null || request.parameters.value<Boolean>(SMOOTH) == true
        if (leftAlone) return chain.proceed(request)
        val screen = context.resources.displayMetrics
        val coarse = request.parameters.value<Boolean>(COARSE) == true
        val step = pixelStep(screen.widthPixels, screen.heightPixels) * if (coarse) COARSE_TIMES else 1
        val pixels = PixelTransformation(step, colorStep(PixelLook.config.coverColors))
        return chain.proceed(
            request.newBuilder()
                .transformations(request.transformations + pixels)
                .memoryCacheKey(request.memoryCacheKey?.drawnAs(pixels, chain.size))
                .allowConversionToBitmap(false)
                .build()
        )
    }
}

private fun MemoryCache.Key.drawnAs(pixels: PixelTransformation, size: Size): MemoryCache.Key =
    copy(extras = extras + (PIXELS to "${pixels.cacheKey}-$size"))

private const val SIXTEEN_SHADES = 17
private const val SIX_SHADES = 51
private const val EVERY_SHADE = 1
private val dither = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

internal fun colorStep(colors: RetroCoverColors): Int = when (colors) {
    RetroCoverColors.SIXTEEN -> SIX_SHADES
    RetroCoverColors.FORTY_EIGHT -> SIXTEEN_SHADES
    RetroCoverColors.ALL -> EVERY_SHADE
}

internal fun fewerColors(pixel: Int, x: Int, y: Int, colorStep: Int): Int {
    val push = dither[(y % 4) * 4 + x % 4] * colorStep / SIXTEEN_SHADES
    fun channel(shift: Int): Int = (((pixel shr shift) and 0xFF) + push) / colorStep * colorStep
    return (pixel and (0xFF shl 24)) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

private class PixelTransformation(private val step: Int, private val colorStep: Int) : Transformation {
    override val cacheKey: String = "pixels-$step-$colorStep"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val drawn = shownSize(input, size)
        val columns = (drawn.first / step).coerceAtLeast(1)
        val rows = (drawn.second / step).coerceAtLeast(1)
        if (step < 2 || rows > PIXEL_GRID_HEIGHT * MOST_SCREENS_TALL) return input
        val small = Bitmap.createScaledBitmap(input, columns, rows, true).copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(columns * rows)
        small.getPixels(pixels, 0, columns, 0, 0, columns, rows)
        for (index in pixels.indices) {
            pixels[index] = fewerColors(pixels[index], index % columns, index / columns, colorStep)
        }
        small.setPixels(pixels, 0, columns, 0, 0, columns, rows)
        return Bitmap.createScaledBitmap(small, drawn.first.coerceAtLeast(1), drawn.second.coerceAtLeast(1), false)
    }

    private fun shownSize(input: Bitmap, size: Size): Pair<Int, Int> {
        val wide = (size.width as? Dimension.Pixels)?.px?.toFloat()
        val tall = (size.height as? Dimension.Pixels)?.px?.toFloat()
        val scale = maxOf(wide?.div(input.width) ?: 0f, tall?.div(input.height) ?: 0f)
        val shown = if (scale > 0f) scale else 1f
        return (input.width * shown).toInt() to (input.height * shown).toInt()
    }

    private companion object {
        const val MOST_SCREENS_TALL = 4
    }
}
