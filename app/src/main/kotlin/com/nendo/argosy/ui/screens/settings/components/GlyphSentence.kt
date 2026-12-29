package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

internal sealed interface SentenceGlyph {
    data class Button(val button: InputButton) : SentenceGlyph
    data class Printed(val label: String) : SentenceGlyph
}

private val GLYPH_MARKERS = (0xE000..0xE003).map { Char(it).toString() }
private val SHOULDER_GLYPH_WIDTH = 1.8.em
private val FACE_GLYPH_WIDTH = 1.1.em
private val GLYPH_HEIGHT = 1.1.em
private const val PRINTED_LABEL_SCALE = 0.62f

@Composable
internal fun GlyphSentence(
    textRes: Int,
    glyphs: List<SentenceGlyph>,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val color = LocalArgosyTheme.current.textPrimary
    val markers = GLYPH_MARKERS.take(glyphs.size)
    val template = stringResource(textRes, *markers.toTypedArray())
    val text = buildAnnotatedString {
        template.forEach { char ->
            val marker = char.toString()
            if (marker in markers) appendInlineContent(marker) else append(char)
        }
    }
    val inline = glyphs.mapIndexed { index, glyph ->
        markers[index] to InlineTextContent(Placeholder(glyph.width, GLYPH_HEIGHT, PlaceholderVerticalAlign.Center)) {
            when (glyph) {
                is SentenceGlyph.Button -> InputGlyph(button = glyph.button, modifier = Modifier.fillMaxSize(), tint = color)
                is SentenceGlyph.Printed -> PrintedButton(glyph.label, style)
            }
        }
    }.toMap()
    Text(
        text = text,
        inlineContent = inline,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier.padding(horizontal = Dimens.spacingLg)
    )
}

private val SentenceGlyph.width
    get() = if (this is SentenceGlyph.Printed || this == SentenceGlyph.Button(InputButton.LB) || this == SentenceGlyph.Button(InputButton.RB)) {
        SHOULDER_GLYPH_WIDTH
    } else {
        FACE_GLYPH_WIDTH
    }

@Composable
private fun PrintedButton(label: String, sentence: TextStyle) {
    val theme = LocalArgosyTheme.current
    val size = sentence.fontSize * PRINTED_LABEL_SCALE
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.textPrimary, RoundedCornerShape(Dimens.radiusSmall)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = sentence.copy(fontSize = size, lineHeight = size, fontWeight = FontWeight.Bold),
            color = theme.surfaceBase,
            maxLines = 1
        )
    }
}
