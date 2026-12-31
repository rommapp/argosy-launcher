package com.nendo.argosy.debugtools.retro

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.nendo.argosy.R
import kotlin.math.roundToInt

/**
 * A pixel font at the only size it is sharp at. [nativeSize] is the em size that makes one font
 * pixel one grid pixel; [ascent] and [height] are whole grid pixels.
 */
enum class PixelFont(@FontRes val res: Int, val nativeSize: Float, val ascent: Int, val height: Int) {
    BODY(R.font.pixel_body, 56f / 3f, 12, 16),
    TITLE(R.font.pixel_title, 8f, 8, 9),
    HEADLINE(R.font.pixel_title, 16f, 16, 18),
    LABEL(R.font.pixel_label, 8f, 7, 9)
}

/**
 * One line of text with every letter placed on a whole grid pixel.
 */
class PixelLine(val text: String, val font: PixelFont, private val typeface: Typeface) {
    private val starts: IntArray
    val width: Int

    init {
        val measuring = Paint().apply {
            typeface = this@PixelLine.typeface
            textSize = font.nativeSize * MEASURE_SCALE
            isLinearText = true
        }
        var x = 0
        starts = IntArray(text.length) { index ->
            val start = x
            x += (measuring.measureText(text, index, index + 1) / MEASURE_SCALE).roundToInt()
            start
        }
        width = x
    }

    fun DrawScope.draw(left: Int, top: Int, color: Color, smooth: Boolean = false) {
        val step = density
        val paint = Paint().apply {
            typeface = this@PixelLine.typeface
            textSize = font.nativeSize * step
            isAntiAlias = smooth
            isLinearText = true
            isSubpixelText = false
            this.color = color.toArgb()
        }
        drawIntoCanvas { canvas ->
            text.indices.forEach { index ->
                canvas.nativeCanvas.drawText(
                    text,
                    index,
                    index + 1,
                    (left + starts[index]) * step,
                    (top + font.ascent) * step,
                    paint
                )
            }
        }
    }

    private companion object {
        const val MEASURE_SCALE = 16f
    }
}

@Composable
fun rememberPixelLine(text: String, font: PixelFont): PixelLine {
    val context = LocalContext.current
    return remember(text, font) { PixelLine(text, font, typefaceOf(context, font)) }
}

@Composable
fun PixelText(
    text: String,
    font: PixelFont,
    color: Color,
    modifier: Modifier = Modifier,
    shadow: Color? = null,
    smooth: Boolean = false
) {
    val line = rememberPixelLine(text, font)
    Spacer(
        modifier
            .size(line.width.dp, font.height.dp)
            .drawBehind {
                with(line) {
                    if (shadow != null) draw(1, 1, shadow, smooth)
                    draw(0, 0, color, smooth)
                }
            }
    )
}

private val typefaces = HashMap<PixelFont, Typeface>()

private fun typefaceOf(context: Context, font: PixelFont): Typeface =
    typefaces.getOrPut(font) { requireNotNull(ResourcesCompat.getFont(context, font.res)) }
