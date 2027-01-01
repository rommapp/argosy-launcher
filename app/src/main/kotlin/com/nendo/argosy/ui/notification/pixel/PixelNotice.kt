package com.nendo.argosy.ui.notification.pixel

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.notification.BarSpan
import com.nendo.argosy.ui.notification.NOTICE_BAND_EXIT_MS
import com.nendo.argosy.ui.notification.NOTICE_GLYPH_MARKER
import com.nendo.argosy.ui.notification.NoBar
import com.nendo.argosy.ui.notification.NoticeBandText
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelStep
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.MotionTokens
import kotlin.math.ceil

private const val NARROWEST_WORDS = 90
private const val WIDEST_WORDS = 216
private const val WORDS_HEIGHT = 28
private const val DROP_WITHOUT_BAR = 4
private const val TITLE_HEIGHT = 16
private const val SUBTITLE_HEIGHT = 11
private const val WORD_GAP = 7
private const val GLYPH_SIZE = 10

private const val BLOCK_PITCH = 5
private const val HALF_BLOCK = 0.5f
private const val SLIDE_STEPS = 6

private val inSteps = Easing { share -> ceil(share * SLIDE_STEPS) / SLIDE_STEPS }

internal enum class PixelNoticePlace { LEFT, RIGHT, TOP }

private fun PixelNoticePlace.outside(size: IntSize): IntOffset = when (this) {
    PixelNoticePlace.LEFT -> IntOffset(-size.width, 0)
    PixelNoticePlace.RIGHT -> IntOffset(size.width, 0)
    PixelNoticePlace.TOP -> IntOffset(0, -size.height)
}

internal fun pixelNoticeEnter(place: PixelNoticePlace, reduced: Boolean): EnterTransition {
    val ms = MotionTokens.Tween.noticeRevealMs
    return if (reduced) fadeIn(tween(ms)) else slideIn(tween(ms, easing = inSteps), place::outside)
}

internal fun pixelNoticeExit(place: PixelNoticePlace, reduced: Boolean): ExitTransition {
    val ms = NOTICE_BAND_EXIT_MS.toInt()
    return if (reduced) fadeOut(tween(ms)) else slideOut(tween(ms, easing = inSteps), place::outside)
}

@Composable
internal fun PixelNotice(
    place: PixelNoticePlace,
    tone: Color,
    bar: () -> BarSpan?,
    modifier: Modifier = Modifier,
    isRaised: Boolean = false,
    art: @Composable (PixelNoticeColors, Int) -> Unit,
    words: @Composable (PixelNoticeColors) -> Unit
) {
    val style = PixelLook.config.notices
    val shape = noticeShape(style, place)
    val colors = rememberNoticeColors(style, tone)
    val screen = LocalContext.current.resources.displayMetrics
    val step = pixelStep(screen.widthPixels, screen.heightPixels)
    CompositionLocalProvider(
        LocalDensity provides Density(step.toFloat(), 1f),
        LocalArgosyTheme provides colors.theme
    ) {
        Box(
            modifier = modifier
                .absolutePadding(
                    left = (if (place == PixelNoticePlace.LEFT) shape.edgeGap else 0).dp,
                    right = (if (place == PixelNoticePlace.RIGHT) shape.edgeGap else 0).dp
                )
                .height(shape.height.dp)
                .drawBehind {
                    noticeGround(style, colors, place)
                    if (shape.hasWideBar) {
                        noticeBlocks(CARD_BAR_INSET, shape.barTop, pixelWidth - CARD_BAR_ROOM, shape.barHeight, bar(), colors)
                    }
                },
            contentAlignment = AbsoluteAlignment.TopLeft
        ) {
            Row(Modifier.absolutePadding(left = shape.start.dp, right = shape.end.dp)) {
                val size = if (isRaised) shape.raisedArt else shape.art
                val drop = if (bar === NoBar) DROP_WITHOUT_BAR else 0
                val artTop = if (isRaised) shape.raisedTop else shape.artTop + if (shape.hasWideBar) drop else 0
                Box(Modifier.padding(top = artTop.dp)) { art(colors, size) }
                Box(
                    modifier = Modifier
                        .padding(start = shape.gap.dp)
                        .height(shape.height.dp)
                        .widthIn(NARROWEST_WORDS.dp, WIDEST_WORDS.dp)
                        .drawBehind {
                            if (!shape.hasWideBar) {
                                noticeBlocks(0, shape.barTop, pixelWidth, shape.barHeight, bar(), colors)
                            }
                        }
                        .padding(top = (shape.wordsTop + drop).dp)
                ) {
                    words(colors)
                }
            }
        }
    }
}

internal fun blocksIn(width: Int): Int = ((width + 1) / BLOCK_PITCH).coerceAtLeast(0)

internal fun BarSpan.fills(block: Int, count: Int): Boolean = (block + HALF_BLOCK) / count in from..to

private fun DrawScope.noticeBlocks(x: Int, y: Int, width: Int, height: Int, span: BarSpan?, colors: PixelNoticeColors) {
    if (span == null) return
    val count = blocksIn(width)
    repeat(count) { block ->
        val color = if (span.fills(block, count)) colors.tone else colors.off
        pixelRect(x + block * BLOCK_PITCH, y, BLOCK_PITCH - 1, height, color)
    }
}

@Composable
internal fun PixelNoticeWords(
    text: NoticeBandText,
    colors: PixelNoticeColors,
    modifier: Modifier = Modifier,
    status: String? = null
) {
    Column(modifier.height(WORDS_HEIGHT.dp), verticalArrangement = Arrangement.Center) {
        Box(Modifier.height(TITLE_HEIGHT.dp).wrapContentHeight(unbounded = true)) {
            PixelText(text.title, PixelFont.BODY, colors.theme.textPrimary, shadow = colors.hasShadow)
        }
        if (text.subtitle != null || status != null) {
            Row(
                modifier = Modifier.height(SUBTITLE_HEIGHT.dp).wrapContentHeight(unbounded = true),
                horizontalArrangement = Arrangement.spacedBy(WORD_GAP.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                status?.let { PixelText(it, PixelFont.LABEL, colors.tone, shadow = colors.hasShadow) }
                text.subtitle?.let { PixelSubtitle(text.copy(subtitle = it), it, colors) }
            }
        }
    }
}

@Composable
private fun PixelSubtitle(text: NoticeBandText, subtitle: String, colors: PixelNoticeColors) {
    val glyph = text.subtitleGlyph
    val parts = if (glyph == null) listOf(subtitle) else subtitle.split(NOTICE_GLYPH_MARKER, limit = 2)
    Row(verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { index, part ->
            if (index > 0 && glyph != null) {
                InputGlyph(button = glyph, modifier = Modifier.size(GLYPH_SIZE.dp), tint = colors.theme.textSecondary)
            }
            if (part.isNotEmpty()) {
                PixelText(
                    text = part,
                    font = PixelFont.LABEL,
                    color = colors.theme.textSecondary,
                    modifier = Modifier.weight(1f, fill = false),
                    shadow = colors.hasShadow
                )
            }
        }
    }
}
