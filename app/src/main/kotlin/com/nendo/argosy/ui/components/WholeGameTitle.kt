package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.ui.theme.generated.TypographyTokens

private const val SERIES_ALPHA = 0.8f

/**
 * A game's title on as many lines as it needs within [maxHeight], in the first of [styles] that
 * shows all of it. The series sits on its own lines above the entry, as in [GameTitle]. A title too
 * long for even the last style ends in an ellipsis.
 */
@Composable
fun WholeGameTitle(
    title: String,
    styles: List<TextStyle>,
    color: Color,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    seriesScale: Float = 0.75f
) {
    val parsed = remember(title) { parseGameTitle(title) }
    val measurer = rememberTextMeasurer()
    val maxHeightPx = with(LocalDensity.current) { maxHeight.roundToPx() }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val fit = remember(parsed, styles, width, maxHeightPx, seriesScale, measurer) {
            measurer.fitWholeTitle(parsed, styles, seriesScale, width, maxHeightPx)
        }
        Column {
            parsed.seriesName?.let {
                Text(text = it, style = fit.series, color = color.copy(alpha = SERIES_ALPHA))
            }
            Text(
                text = fit.entry,
                style = fit.style,
                color = color,
                maxLines = fit.maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private class WholeTitleFit(val style: TextStyle, val series: TextStyle, val entry: String, val maxLines: Int)

private fun TextStyle.asSeries(scale: Float): TextStyle {
    if (com.nendo.argosy.ui.theme.PixelLook.isOn) return this
    val floor = TypographyTokens.caption
    return copy(
        fontSize = maxOf(fontSize.value * scale, floor.fontSize.value).sp,
        lineHeight = maxOf(lineHeight.value * scale, floor.lineHeight.value).sp,
        fontWeight = FontWeight.Normal
    )
}

private fun TextMeasurer.fitWholeTitle(
    title: ParsedTitle,
    styles: List<TextStyle>,
    seriesScale: Float,
    width: Int,
    maxHeight: Int
): WholeTitleFit {
    styles.forEach { style ->
        val series = style.asSeries(seriesScale)
        val entry = balanced(title.gameName, style, width)
        val seriesHeight = title.seriesName?.let { heightOf(it, series, width) } ?: 0
        val fits = keepsWords(title.gameName, style, width) &&
            title.seriesName.orEmpty().let { keepsWords(it, series, width) } &&
            seriesHeight + heightOf(entry, style, width) <= maxHeight
        if (fits) return WholeTitleFit(style, series, entry, Int.MAX_VALUE)
    }
    val style = styles.last()
    val series = style.asSeries(seriesScale)
    val room = maxHeight - (title.seriesName?.let { heightOf(it, series, width) } ?: 0)
    val lines = (room / heightOf(" ", style, width).coerceAtLeast(1)).coerceAtLeast(1)
    return WholeTitleFit(style, series, title.gameName, lines)
}

private fun TextMeasurer.heightOf(text: String, style: TextStyle, width: Int): Int =
    measure(text, style, constraints = Constraints(maxWidth = width)).size.height

private fun TextMeasurer.widthOf(text: String, style: TextStyle): Int =
    measure(text, style, softWrap = false, maxLines = 1).size.width

private fun TextMeasurer.keepsWords(text: String, style: TextStyle, width: Int): Boolean =
    text.split(' ').all { widthOf(it, style) <= width }

private fun TextMeasurer.balanced(text: String, style: TextStyle, width: Int): String {
    val layout = measure(text, style, constraints = Constraints(maxWidth = width))
    if (layout.lineCount != 2) return text
    val lines = buildEndWeightedLines(text)
    return if (lines.all { widthOf(it, style) <= width }) lines.joinToString("\n") else text
}
