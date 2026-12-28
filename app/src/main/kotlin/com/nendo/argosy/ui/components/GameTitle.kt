package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

data class ParsedTitle(
    val seriesName: String?,
    val gameName: String
)

/**
 * Families that name their entries without a colon.
 *
 * A colon is the usual mark of "series, then entry", and it carries most titles on its own. These
 * do not use one: "Pokémon Alpha Sapphire" is a Pokémon game the same way "Kingdom Hearts: Birth
 * by Sleep" is a Kingdom Hearts one, and without an entry here it draws as a single run of bold
 * text with the part that distinguishes it pushed off the end of the line.
 *
 * Only add a family whose name is followed by a distinct entry name. A family whose entries read
 * as one phrase is better left whole, since splitting it strands a fragment on the second line.
 */
private val FAMILY_PREFIXES = listOf(
    "Pokémon",
    "Pokemon"
)

fun parseGameTitle(title: String): ParsedTitle {
    val colonIndex = title.indexOf(':')
    if (colonIndex > 0 && colonIndex < title.length - 1) {
        return ParsedTitle(
            seriesName = title.substring(0, colonIndex).trim(),
            gameName = title.substring(colonIndex + 1).trim()
        )
    }

    val family = FAMILY_PREFIXES.firstOrNull { prefix ->
        title.length > prefix.length + 1 &&
            title.startsWith(prefix, ignoreCase = true) &&
            title[prefix.length] == ' '
    }
    if (family != null) {
        return ParsedTitle(
            seriesName = title.substring(0, family.length).trim(),
            gameName = title.substring(family.length).trim()
        )
    }

    return ParsedTitle(seriesName = null, gameName = title)
}

private val KEEP_TOGETHER_PHRASES = listOf(
    "Dragon Quest",
    "Final Fantasy",
    "Super Mario",
    "Legend of Zelda",
    "Mega Man",
    "Sonic the Hedgehog",
    "Street Fighter",
    "Mortal Kombat",
    "Resident Evil",
    "Metal Gear",
    "Kingdom Hearts",
    "Castlevania"
)

private fun preprocessTitle(text: String): String {
    var result = text
    for (phrase in KEEP_TOGETHER_PHRASES) {
        result = result.replace(phrase, phrase.replace(" ", "\u00A0"))
    }
    return result
}

internal fun buildEndWeightedLines(text: String): List<String> {
    val processed = preprocessTitle(text)
    val words = processed.split(" ")
    if (words.size <= 1) return listOf(text)

    var bestSplit = 1
    var bestDiff = Int.MAX_VALUE

    for (splitAt in 1 until words.size) {
        val firstLen = words.subList(0, splitAt).sumOf { it.length } + splitAt - 1
        val lastLen = words.subList(splitAt, words.size).sumOf { it.length } + (words.size - splitAt - 1)

        if (lastLen >= firstLen) {
            val diff = lastLen - firstLen
            if (diff < bestDiff) {
                bestDiff = diff
                bestSplit = splitAt
            }
        }
    }

    val firstPart = words.subList(0, bestSplit).joinToString(" ")
    val lastPart = words.subList(bestSplit, words.size).joinToString(" ")

    return listOf(firstPart, lastPart)
}

private enum class TitleSizeMode {
    NORMAL,
    REDUCED,
    WRAPPED
}

@Composable
fun GameTitle(
    title: String,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    seriesScale: Float = 0.75f,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    titleId: String? = null,
    titleIdColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
    adaptiveSize: Boolean = false,
    reducedScale: Float = 0.85f,
    wrapSeriesEntry: Boolean = false,
    wrapMaxLines: Int? = null
) {
    val parsed = remember(title) { parseGameTitle(title) }

    val seriesStyle = titleStyle.copy(
        fontSize = titleStyle.fontSize * seriesScale,
        fontWeight = FontWeight.Normal
    )

    val titleIdStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Light,
        lineHeight = MaterialTheme.typography.labelSmall.fontSize * TITLE_ID_LINE_HEIGHT_RATIO
    )

    if (parsed.seriesName != null) {
        AdaptiveSeriesTitle(
            seriesName = parsed.seriesName,
            gameName = parsed.gameName,
            modifier = modifier,
            titleStyle = titleStyle,
            seriesStyle = seriesStyle,
            titleColor = titleColor,
            maxLines = maxLines,
            overflow = overflow,
            textAlign = textAlign,
            horizontalAlignment = horizontalAlignment,
            titleId = titleId,
            titleIdStyle = titleIdStyle,
            titleIdColor = titleIdColor,
            adaptiveSize = adaptiveSize,
            reducedScale = reducedScale,
            wrapEntry = wrapSeriesEntry
        )
    } else {
        if (adaptiveSize) {
            AdaptiveSizeTitle(
                text = parsed.gameName,
                modifier = modifier,
                titleStyle = titleStyle,
                titleColor = titleColor,
                reducedScale = reducedScale,
                overflow = overflow,
                textAlign = textAlign,
                horizontalAlignment = horizontalAlignment,
                titleId = titleId,
                titleIdStyle = titleIdStyle,
                titleIdColor = titleIdColor,
                wrapMaxLines = wrapMaxLines
            )
        } else if (titleId != null) {
            TitleIdBelow(
                titleId = titleId,
                titleIdStyle = titleIdStyle,
                titleIdColor = titleIdColor,
                modifier = modifier
            ) {
                Text(
                    text = parsed.gameName,
                    style = titleStyle,
                    color = titleColor,
                    maxLines = maxLines,
                    overflow = overflow,
                    textAlign = textAlign
                )
            }
        } else {
            Text(
                text = parsed.gameName,
                style = titleStyle,
                color = titleColor,
                maxLines = maxLines,
                overflow = overflow,
                textAlign = textAlign,
                modifier = modifier
            )
        }
    }
}

/**
 * Puts the title id on its own line under the title, hard right.
 *
 * Beside the title it competed for the same row, and since the id is never abbreviated the title
 * was the side that lost - a package name could truncate a game's name to a few characters. Its
 * line is tightened so dropping below costs a fraction of a line rather than a whole one.
 */
@Composable
private fun TitleIdBelow(
    titleId: String,
    titleIdStyle: TextStyle,
    titleIdColor: Color,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        title()
        Text(
            text = titleId,
            style = titleIdStyle,
            color = titleIdColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

private const val TITLE_ID_LINE_HEIGHT_RATIO = 1.1f

@Composable
private fun AdaptiveSizeTitle(
    text: String,
    modifier: Modifier,
    titleStyle: TextStyle,
    titleColor: Color,
    reducedScale: Float,
    overflow: TextOverflow,
    textAlign: TextAlign?,
    horizontalAlignment: Alignment.Horizontal,
    titleId: String?,
    titleIdStyle: TextStyle,
    titleIdColor: Color,
    wrapMaxLines: Int?
) {
    val textMeasurer = rememberTextMeasurer()
    val reducedStyle = remember(titleStyle, reducedScale) {
        titleStyle.copy(fontSize = titleStyle.fontSize * reducedScale)
    }
    val wrappedLines = remember(text) { buildEndWeightedLines(text) }

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth

        val sizeMode = remember(text, titleStyle, reducedStyle, maxWidthPx) {
            titleSizeMode(textMeasurer, text, titleStyle, reducedStyle, maxWidthPx)
        }

        when (sizeMode) {
            TitleSizeMode.NORMAL -> {
                TitleWithOptionalId(
                    text = text,
                    style = titleStyle,
                    color = titleColor,
                    textAlign = textAlign,
                    titleId = titleId,
                    titleIdStyle = titleIdStyle,
                    titleIdColor = titleIdColor
                )
            }
            TitleSizeMode.REDUCED -> {
                TitleWithOptionalId(
                    text = text,
                    style = reducedStyle,
                    color = titleColor,
                    textAlign = textAlign,
                    titleId = titleId,
                    titleIdStyle = titleIdStyle,
                    titleIdColor = titleIdColor
                )
            }
            TitleSizeMode.WRAPPED -> {
                val linesFit = remember(wrappedLines, reducedStyle, maxWidthPx) {
                    wrappedLines.none { overflowsOneLine(textMeasurer, it, reducedStyle, maxWidthPx) }
                }
                val wrapped: @Composable () -> Unit = if (wrapMaxLines == null || linesFit) {
                    {
                        WrappedTitleLines(
                            wrappedLines, reducedStyle, titleColor, overflow, textAlign, horizontalAlignment
                        )
                    }
                } else {
                    {
                        Text(
                            text = text,
                            style = reducedStyle,
                            color = titleColor,
                            maxLines = wrapMaxLines,
                            overflow = overflow,
                            textAlign = textAlign
                        )
                    }
                }
                if (titleId != null) {
                    TitleIdBelow(
                        titleId = titleId,
                        titleIdStyle = titleIdStyle,
                        titleIdColor = titleIdColor,
                        title = wrapped
                    )
                } else {
                    wrapped()
                }
            }
        }
    }
}

@Composable
private fun WrappedTitleLines(
    lines: List<String>,
    style: TextStyle,
    color: Color,
    overflow: TextOverflow,
    textAlign: TextAlign?,
    horizontalAlignment: Alignment.Horizontal
) {
    Column(horizontalAlignment = horizontalAlignment) {
        lines.forEach { line ->
            Text(
                text = line,
                style = style,
                color = color,
                maxLines = 1,
                overflow = overflow,
                textAlign = textAlign
            )
        }
    }
}

private fun titleSizeMode(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    fullStyle: TextStyle,
    reducedStyle: TextStyle,
    maxWidthPx: Int
): TitleSizeMode = when {
    !overflowsOneLine(textMeasurer, text, fullStyle, maxWidthPx) -> TitleSizeMode.NORMAL
    !overflowsOneLine(textMeasurer, text, reducedStyle, maxWidthPx) -> TitleSizeMode.REDUCED
    else -> TitleSizeMode.WRAPPED
}

private fun overflowsOneLine(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidthPx: Int
): Boolean = textMeasurer.measure(
    text = text,
    style = style,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    constraints = Constraints(maxWidth = maxWidthPx)
).hasVisualOverflow

@Composable
private fun TitleWithOptionalId(
    text: String,
    style: TextStyle,
    color: Color,
    textAlign: TextAlign?,
    titleId: String?,
    titleIdStyle: TextStyle,
    titleIdColor: Color
) {
    if (titleId != null) {
        TitleIdBelow(
            titleId = titleId,
            titleIdStyle = titleIdStyle,
            titleIdColor = titleIdColor
        ) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign
            )
        }
    } else {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    }
}

@Composable
private fun AdaptiveSeriesTitle(
    seriesName: String,
    gameName: String,
    modifier: Modifier,
    titleStyle: TextStyle,
    seriesStyle: TextStyle,
    titleColor: Color,
    maxLines: Int,
    overflow: TextOverflow,
    textAlign: TextAlign?,
    horizontalAlignment: Alignment.Horizontal,
    titleId: String?,
    titleIdStyle: TextStyle,
    titleIdColor: Color,
    adaptiveSize: Boolean,
    reducedScale: Float,
    wrapEntry: Boolean
) {
    val textMeasurer = rememberTextMeasurer()
    val reducedTitleStyle = remember(titleStyle, reducedScale) {
        titleStyle.copy(fontSize = titleStyle.fontSize * reducedScale)
    }
    val reducedSeriesStyle = remember(seriesStyle, reducedScale) {
        seriesStyle.copy(fontSize = seriesStyle.fontSize * reducedScale)
    }

    if (!adaptiveSize) {
        SeriesTitleContent(
            seriesName = seriesName,
            gameName = gameName,
            modifier = modifier,
            titleStyle = titleStyle,
            seriesStyle = seriesStyle,
            titleColor = titleColor,
            maxLines = maxLines,
            overflow = overflow,
            textAlign = textAlign,
            horizontalAlignment = horizontalAlignment,
            titleId = titleId,
            titleIdStyle = titleIdStyle,
            titleIdColor = titleIdColor
        )
    } else {
        BoxWithConstraints(modifier = modifier) {
            val maxWidthPx = constraints.maxWidth

            val sizeMode = remember(gameName, titleStyle, reducedTitleStyle, maxWidthPx) {
                titleSizeMode(textMeasurer, gameName, titleStyle, reducedTitleStyle, maxWidthPx)
            }
            val needsReduction = sizeMode != TitleSizeMode.NORMAL

            val effectiveTitleStyle = if (needsReduction) reducedTitleStyle else titleStyle
            val effectiveSeriesStyle = if (needsReduction) reducedSeriesStyle else seriesStyle

            if (wrapEntry && sizeMode == TitleSizeMode.WRAPPED && titleId == null) {
                val wrappedLines = remember(gameName) { buildEndWeightedLines(gameName) }
                Column(horizontalAlignment = horizontalAlignment) {
                    Text(
                        text = seriesName,
                        style = effectiveSeriesStyle,
                        color = titleColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = overflow,
                        textAlign = textAlign
                    )
                    WrappedTitleLines(
                        wrappedLines, effectiveTitleStyle, titleColor, overflow, textAlign, horizontalAlignment
                    )
                }
                return@BoxWithConstraints
            }

            SeriesTitleContent(
                seriesName = seriesName,
                gameName = gameName,
                modifier = Modifier,
                titleStyle = effectiveTitleStyle,
                seriesStyle = effectiveSeriesStyle,
                titleColor = titleColor,
                maxLines = maxLines,
                overflow = overflow,
                textAlign = textAlign,
                horizontalAlignment = horizontalAlignment,
                titleId = titleId,
                titleIdStyle = titleIdStyle,
                titleIdColor = titleIdColor
            )
        }
    }
}

@Composable
private fun SeriesTitleContent(
    seriesName: String,
    gameName: String,
    modifier: Modifier,
    titleStyle: TextStyle,
    seriesStyle: TextStyle,
    titleColor: Color,
    maxLines: Int,
    overflow: TextOverflow,
    textAlign: TextAlign?,
    horizontalAlignment: Alignment.Horizontal,
    titleId: String?,
    titleIdStyle: TextStyle,
    titleIdColor: Color
) {
    if (titleId != null) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = horizontalAlignment
            ) {
                Text(
                    text = seriesName,
                    style = seriesStyle,
                    color = titleColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = overflow,
                    textAlign = textAlign
                )
                Text(
                    text = gameName,
                    style = titleStyle,
                    color = titleColor,
                    maxLines = maxLines,
                    overflow = overflow,
                    textAlign = textAlign
                )
            }
            Text(
                text = titleId,
                style = titleIdStyle,
                color = titleIdColor
            )
        }
    } else {
        Column(
            modifier = modifier,
            horizontalAlignment = horizontalAlignment
        ) {
            Text(
                text = seriesName,
                style = seriesStyle,
                color = titleColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = overflow,
                textAlign = textAlign
            )
            Text(
                text = gameName,
                style = titleStyle,
                color = titleColor,
                maxLines = maxLines,
                overflow = overflow,
                textAlign = textAlign
            )
        }
    }
}
