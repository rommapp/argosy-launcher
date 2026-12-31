package com.nendo.argosy.ui.retro

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val BODY_LINE = 20
private const val BODY_SPACE_ABOVE = 0.6f
private val bodyLines = LineHeightStyle(LineHeightStyle.Alignment(BODY_SPACE_ABOVE), LineHeightStyle.Trim.None)

/**
 * Text in a pixel font, sized to whole grid pixels. A line with letters the font has no picture for
 * is drawn in the system font at a matching height.
 */
@Composable
fun PixelText(
    text: String,
    font: PixelFont,
    color: Color,
    modifier: Modifier = Modifier,
    shadow: Boolean = false,
    maxLines: Int = 1,
    textAlign: TextAlign? = null
) {
    val pixels = remember(text, font) { font.canDraw(text) }
    val offset = LocalDensity.current.density * if (font == PixelFont.HEADLINE) 2 else 1
    Text(
        text = text,
        color = color,
        style = TextStyle(
            fontFamily = if (pixels) rememberPixelFamily(font.res) else FontFamily.Default,
            fontSize = (if (pixels) font.nativeSize else font.plainSize).sp,
            lineHeight = if (pixels && font == PixelFont.BODY) BODY_LINE.sp else TextUnit.Unspecified,
            lineHeightStyle = bodyLines,
            shadow = if (shadow) Shadow(RetroColors.shadow, Offset(offset, offset), 0f) else null
        ),
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.onPixelGrid()
    )
}

/**
 * One line of text for a canvas, with every letter on a whole grid pixel.
 */
class PixelLine(val text: String, val font: PixelFont, private val typeface: Typeface) {
    private val pixels = font.canDraw(text)
    private val letterByLetter = pixels && !joinsLetters(text)
    private val size = if (pixels) font.nativeSize else font.plainSize
    private val starts = IntArray(text.length)
    val width: Int

    init {
        val measuring = paintAt(size * MEASURE_SCALE)
        if (letterByLetter) {
            var x = 0
            text.indices.forEach { index ->
                starts[index] = x
                x += (measuring.measureText(text, index, index + 1) / MEASURE_SCALE).roundToInt()
            }
            width = x
        } else {
            width = ceil(measuring.measureText(text) / MEASURE_SCALE).toInt()
        }
    }

    private fun paintAt(textSize: Float) = Paint().apply {
        typeface = if (pixels) this@PixelLine.typeface else Typeface.DEFAULT
        this.textSize = textSize
        isLinearText = true
        isAntiAlias = !pixels
    }

    fun drawTo(scope: DrawScope, left: Int, top: Int, color: Color) {
        val step = scope.density
        val paint = paintAt(size * step).apply { this.color = color.toArgb() }
        val baseline = (top + font.baseline) * step
        scope.drawIntoCanvas { canvas ->
            if (letterByLetter) {
                text.indices.forEach { index ->
                    canvas.nativeCanvas.drawText(text, index, index + 1, (left + starts[index]) * step, baseline, paint)
                }
            } else {
                canvas.nativeCanvas.drawText(text, left * step, baseline, paint)
            }
        }
    }

    fun drawShadowed(scope: DrawScope, left: Int, top: Int, color: Color) {
        drawTo(scope, left + 1, top + 1, RetroColors.shadow)
        drawTo(scope, left, top, color)
    }

    private companion object {
        const val MEASURE_SCALE = 16f
    }
}

/**
 * Measures lines of canvas text once each and keeps the latest ones.
 */
class PixelLines(private val context: Context) {
    private val lines = object : LinkedHashMap<Pair<String, PixelFont>, PixelLine>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, PixelFont>, PixelLine>): Boolean =
            size > KEPT
    }

    fun line(text: String, font: PixelFont): PixelLine = lines.getOrPut(text to font) {
        PixelLine(text, font, PixelTypefaces.of(context, font.res))
    }

    /**
     * [text] cut to [width] grid pixels, with an ellipsis when it doesn't fit.
     */
    fun fitting(text: String, font: PixelFont, width: Int): PixelLine {
        val whole = line(text, font)
        if (whole.width <= width) return whole
        val fits = (1..text.length).takeWhile { line(text.take(it).trimEnd() + ELLIPSIS, font).width <= width }
        return line(text.take(fits.lastOrNull() ?: 0).trimEnd() + ELLIPSIS, font)
    }

    private companion object {
        const val KEPT = 200
        const val ELLIPSIS = "..."
    }
}

val LocalPixelLines = staticCompositionLocalOf<PixelLines> { error("No pixel lines provided") }

@Composable
fun rememberPixelLines(): PixelLines {
    val context = LocalContext.current
    return remember(context) { PixelLines(context) }
}
