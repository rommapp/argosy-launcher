package com.nendo.argosy.ui.coil

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil.intercept.Interceptor
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.size.Dimension
import coil.size.Size
import coil.transform.Transformation
import com.nendo.argosy.ui.retro.PIXEL_GRID_HEIGHT
import com.nendo.argosy.ui.retro.pixelStep
import com.nendo.argosy.ui.retro.scaledTo
import com.nendo.argosy.ui.theme.PixelLook

private const val SMOOTH = "argosy#smooth"

/**
 * Keeps this picture as it is in the 16-bit look, for one that is there to be read or looked at
 * closely, or that shows a person.
 */
fun ImageRequest.Builder.keepSmooth(): ImageRequest.Builder = setParameter(SMOOTH, true, memoryCacheKey = null)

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
        val step = pixelStep(screen.widthPixels, screen.heightPixels)
        return chain.proceed(
            request.newBuilder()
                .transformations(request.transformations + PixelTransformation(step))
                .allowConversionToBitmap(false)
                .build()
        )
    }
}

private class PixelTransformation(private val step: Int) : Transformation {
    override val cacheKey: String = "pixels-$step"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val drawn = shownSize(input, size)
        val columns = (drawn.first / step).coerceAtLeast(1)
        val rows = (drawn.second / step).coerceAtLeast(1)
        if (step < 2 || rows > PIXEL_GRID_HEIGHT * MOST_SCREENS_TALL) return input
        val small = Bitmap.createScaledBitmap(input, columns, rows, true)
        return small.asImageBitmap().scaledTo(step).asAndroidBitmap()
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
