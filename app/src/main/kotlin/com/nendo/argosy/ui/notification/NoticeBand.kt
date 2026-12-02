package com.nendo.argosy.ui.notification

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NoticeStackLayer
import com.nendo.argosy.core.notification.noticeStackLayers
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Band = ComponentDefaults.NoticeBand

/**
 * What the band draws on its inner side: an image stack, a glyph in a disc, an asset in a disc, or
 * the launcher mark in a disc.
 */
sealed interface NoticeBandArt {
    data class Images(val images: List<NoticeImage>, val total: Int = images.size) : NoticeBandArt
    data class Glyph(val vector: ImageVector) : NoticeBandArt
    data class Asset(val model: String) : NoticeBandArt
    data object Mark : NoticeBandArt
}

/**
 * The thin bar under the band's text. [Hold] stands at [Hold.remainingMs] of [Hold.durationMs]
 * and drains from there while [Hold.running]; it starts again when [Hold.restartKey] changes.
 * [Progress] fills to its fraction.
 */
sealed interface NoticeBandBar {
    data object None : NoticeBandBar
    data class Hold(
        val durationMs: Long,
        val restartKey: Any,
        val remainingMs: Long = durationMs,
        val running: Boolean = true
    ) : NoticeBandBar
    data class Progress(val fraction: Float) : NoticeBandBar
    data object Indeterminate : NoticeBandBar
}

/**
 * [subtitleGlyph] draws in place of [NOTICE_GLYPH_MARKER] inside [subtitle].
 */
data class NoticeBandText(
    val title: String,
    val subtitle: String? = null,
    val subtitleGlyph: InputButton? = null
)

val NOTICE_BAND_EXIT_MS: Long = Band.exitMs.toLong()

/**
 * Places the band's text block [ComponentDefaults.NoticeBand.edgeInsetDp] past the placement's
 * clearance from its corner's top or bottom edge.
 */
fun OverlayPlacement.bandEdgeInsets(): PaddingValues = if (corner.isTop) {
    PaddingValues(
        top = (Band.edgeInsetDp - (Band.imageSizeDp - Band.textHeightDp) - Band.stackHeadroomDp).coerceAtLeast(0).dp +
            clearanceDp.dp
    )
} else {
    PaddingValues(bottom = (Band.edgeInsetDp - Band.scrimVerticalExtentDp).coerceAtLeast(0).dp + clearanceDp.dp)
}

/**
 * The notice band every host draws: a feathered scrim from the [corner]'s side edge, an image
 * stack or glyph disc on the inner side, two lines of text and a [bar] under them. Enters and
 * exits from the side edge when [visible] changes; a change of [text] or [art] while visible
 * crossfades the text and fans the stack again.
 */
@Composable
fun NoticeBand(
    visible: Boolean,
    corner: NoticeCorner,
    text: NoticeBandText,
    art: NoticeBandArt,
    accent: Color,
    modifier: Modifier = Modifier,
    bar: NoticeBandBar = NoticeBandBar.None,
    badge: String? = null
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val reduced = reducedMotion()
    val edgeSign = corner.edgeSign(LocalLayoutDirection.current)
    val density = LocalDensity.current

    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = bandEnter(reduced, edgeSign, density),
        exit = bandExit(reduced, edgeSign, density)
    ) {
        val showing = transition.targetState == EnterExitState.Visible
        val layers = remember(art) { art.stackLayers() }
        val spread = rememberFanSpread(showing, layers.map { it.stackKey() }, reduced)
        val palette = bandPalette()
        val slot: @Composable () -> Unit = {
            NoticeBandSlot(
                art = art,
                layers = layers,
                accent = accent,
                badge = badge,
                palette = palette,
                spread = spread,
                edgeSign = edgeSign,
                reduced = reduced,
                cardAlignment = if (corner.isStart) Alignment.BottomStart else Alignment.BottomEnd
            )
        }
        NoticeBandFrame(corner = corner, edgeSign = edgeSign, palette = palette) {
            val textBlock = Modifier.weight(1f, fill = false)
            if (corner.isStart) {
                Spacer(Modifier.width(Band.trailingPaddingDp.dp))
                NoticeBandTextBlock(text, palette, bar, accent, edgeSign, reduced, textBlock)
                Spacer(Modifier.width(Band.imageGapDp.dp))
                slot()
            } else {
                slot()
                Spacer(Modifier.width(Band.imageGapDp.dp))
                NoticeBandTextBlock(text, palette, bar, accent, edgeSign, reduced, textBlock)
                Spacer(Modifier.width(Band.trailingPaddingDp.dp))
            }
        }
    }
}

private fun NoticeCorner.edgeSign(direction: LayoutDirection): Float =
    if (isStart == (direction == LayoutDirection.Rtl)) 1f else -1f

private fun bandEnter(reduced: Boolean, edgeSign: Float, density: Density): EnterTransition {
    val ms = MotionTokens.Tween.noticeRevealMs
    if (reduced) return fadeIn(tween(ms))
    val offset = (edgeSign * with(density) { Band.enterOffsetDp.dp.toPx() }).roundToInt()
    return fadeIn(tween(ms, easing = Motion.emphasizedDecelerate)) +
        slideInHorizontally(tween(ms, easing = Motion.emphasizedDecelerate)) { offset }
}

private fun bandExit(reduced: Boolean, edgeSign: Float, density: Density): ExitTransition {
    if (reduced) return fadeOut(tween(Band.exitMs))
    val offset = (edgeSign * with(density) { Band.exitOffsetDp.dp.toPx() }).roundToInt()
    return fadeOut(tween(Band.exitMs, easing = Motion.emphasizedAccelerate)) +
        slideOutHorizontally(tween(Band.exitMs, easing = Motion.emphasizedAccelerate)) { offset }
}

private data class BandPalette(val scrim: Color, val solid: Color, val text: Color, val elevated: Color)

@Composable
private fun bandPalette(): BandPalette {
    val theme = LocalArgosyTheme.current
    val base = if (theme.isDark) ColorTokens.Domain.ArtScrim.dark else ColorTokens.Domain.ArtScrim.light
    return BandPalette(
        scrim = base.copy(alpha = Band.scrimAlpha),
        solid = base.copy(alpha = 1f),
        text = MaterialTheme.colorScheme.onSurface,
        elevated = theme.surfaceElevated
    )
}

@Composable
private fun rememberFanSpread(
    showing: Boolean,
    stackKeys: List<Any>,
    reduced: Boolean
): Animatable<Float, AnimationVector1D> {
    val spread = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(showing, stackKeys, reduced) {
        when {
            reduced -> spread.snapTo(1f)
            showing -> {
                spread.animateTo(Band.fanSpreadScale, tween(Band.fanOutMs, easing = Motion.emphasizedDecelerate))
                spread.animateTo(1f, tween(Band.fanSettleMs, easing = Motion.standardEase))
            }
            else -> spread.animateTo(0f, tween(Band.exitMs, easing = Motion.emphasizedAccelerate))
        }
    }
    return spread
}

@Composable
private fun NoticeBandFrame(
    corner: NoticeCorner,
    edgeSign: Float,
    palette: BandPalette,
    content: @Composable RowScope.() -> Unit
) {
    val maxWidth = LocalConfiguration.current.screenWidthDp.dp * Band.maxWidthRatio
    val headroom = Band.stackHeadroomDp.dp
    val verticalExtent = Band.scrimVerticalExtentDp.dp
    val leadingExtent = Band.scrimLeadingExtentDp.dp
    val breakout = (Band.imageSizeDp - Band.textHeightDp).dp
    Box(
        modifier = Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val scrimTop = (headroom + breakout - verticalExtent).toPx().coerceAtLeast(0f)
                val area = Size(size.width, size.height - scrimTop)
                val horizontal = Brush.horizontalGradient(
                    colorStops = if (edgeSign > 0f) {
                        arrayOf(
                            0f to Color.Transparent,
                            (1f - Band.scrimSolidRatio) to palette.scrim,
                            1f to palette.scrim
                        )
                    } else {
                        arrayOf(
                            0f to palette.scrim,
                            Band.scrimSolidRatio to palette.scrim,
                            1f to Color.Transparent
                        )
                    },
                    startX = 0f,
                    endX = size.width
                )
                val vertical = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        Band.scrimFeatherRatio to Color.Black,
                        (1f - Band.scrimFeatherRatio) to Color.Black,
                        1f to Color.Transparent
                    ),
                    startY = scrimTop,
                    endY = size.height
                )
                onDrawBehind {
                    drawRect(brush = horizontal, topLeft = Offset(0f, scrimTop), size = area)
                    drawRect(brush = vertical, topLeft = Offset(0f, scrimTop), size = area, blendMode = BlendMode.DstIn)
                }
            }
            .padding(top = headroom, bottom = verticalExtent)
            .padding(
                start = if (corner.isStart) 0.dp else leadingExtent,
                end = if (corner.isStart) leadingExtent else 0.dp
            )
    ) {
        Row(
            modifier = Modifier.widthIn(max = maxWidth),
            verticalAlignment = Alignment.Bottom,
            content = content
        )
    }
}

private fun NoticeBandArt.stackLayers(): List<NoticeStackLayer> =
    if (this is NoticeBandArt.Images) noticeStackLayers(images, total) else emptyList()

private const val MORE_CARD_KEY = "more"

private fun NoticeStackLayer.stackKey(): Any = when (this) {
    is NoticeStackLayer.Picture -> image
    is NoticeStackLayer.More -> MORE_CARD_KEY
}

@Composable
private fun NoticeBandSlot(
    art: NoticeBandArt,
    layers: List<NoticeStackLayer>,
    accent: Color,
    badge: String?,
    palette: BandPalette,
    spread: Animatable<Float, AnimationVector1D>,
    edgeSign: Float,
    reduced: Boolean,
    cardAlignment: Alignment
) {
    Box {
        if (art is NoticeBandArt.Images) {
            NoticeStack(
                layers = layers,
                round = art.images.firstOrNull().isRound(),
                accent = accent,
                palette = palette,
                spread = spread,
                edgeSign = edgeSign,
                reduced = reduced,
                cardAlignment = cardAlignment
            )
        } else {
            GlyphDisc(art = art, accent = accent, palette = palette)
        }
        badge?.let { label ->
            NotificationBadge(text = label, tint = accent, modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

private data class StackEntry(val layer: NoticeStackLayer, val depth: Int, val leaving: Boolean)

private class StackLedger {
    private var last: List<NoticeStackLayer> = emptyList()

    fun departures(next: List<NoticeStackLayer>): List<StackEntry> {
        val kept = next.map { it.stackKey() }.toSet()
        val gone = last.mapIndexedNotNull { depth, layer ->
            if (layer.stackKey() in kept) null else StackEntry(layer, depth, leaving = true)
        }
        last = next
        return gone
    }
}

@Composable
private fun NoticeStack(
    layers: List<NoticeStackLayer>,
    round: Boolean,
    accent: Color,
    palette: BandPalette,
    spread: Animatable<Float, AnimationVector1D>,
    edgeSign: Float,
    reduced: Boolean,
    cardAlignment: Alignment
) {
    val ledger = remember { StackLedger() }
    val departing = remember(layers) { ledger.departures(layers) }
    var departed by remember(layers) { mutableStateOf(false) }
    LaunchedEffect(layers) {
        delay(NOTICE_BAND_EXIT_MS)
        departed = true
    }
    val settled = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { settled.value = true }
    val cardSize = Band.imageSizeDp.dp
    val slotWidth by animateDpAsState(
        targetValue = cardSize + Band.stackLayerOffsetDp.dp * (layers.size - 1).coerceAtLeast(0),
        animationSpec = if (reduced) snap() else tween(Band.fanSettleMs, easing = Motion.standardEase),
        label = "noticeStackWidth"
    )
    val entries = layers.mapIndexed { depth, layer -> StackEntry(layer, depth, leaving = false) } +
        if (departed) emptyList() else departing

    Box(
        modifier = Modifier.width(slotWidth).height(cardSize),
        contentAlignment = cardAlignment
    ) {
        entries.forEach { entry ->
            key(entry.layer.stackKey()) {
                StackCard(
                    entry = entry,
                    stackRound = round,
                    accent = accent,
                    palette = palette,
                    spread = spread,
                    edgeSign = edgeSign,
                    reduced = reduced,
                    arrives = settled.value
                )
            }
        }
    }
}

@Composable
private fun StackCard(
    entry: StackEntry,
    stackRound: Boolean,
    accent: Color,
    palette: BandPalette,
    spread: Animatable<Float, AnimationVector1D>,
    edgeSign: Float,
    reduced: Boolean,
    arrives: Boolean
) {
    val cardSize = Band.imageSizeDp.dp
    val layer = entry.layer
    val round = if (layer is NoticeStackLayer.Picture) layer.image.isRound() else stackRound
    val depth by animateFloatAsState(
        targetValue = entry.depth.toFloat(),
        animationSpec = if (reduced) snap() else tween(Band.fanSettleMs, easing = Motion.standardEase),
        label = "noticeCardDepth"
    )
    val arrival = remember { Animatable(if (arrives && !entry.leaving) 0f else 1f) }
    LaunchedEffect(Unit) {
        arrival.animateTo(1f, tween(MotionTokens.Tween.noticeRevealMs, easing = Motion.emphasizedDecelerate))
    }
    val presence by animateFloatAsState(
        targetValue = if (entry.leaving) 0f else 1f,
        animationSpec = tween(Band.exitMs),
        label = "noticeCardPresence"
    )
    val density = LocalDensity.current
    val shiftPx = with(density) { Band.stackShiftDp.dp.toPx() }
    val arrivePx = if (reduced) 0f else with(density) { Band.arriveOffsetDp.dp.toPx() }
    val gapPx = with(density) { Band.ringGapDp.dp.toPx() }
    val ringPx = with(density) { Band.ringWidthDp.dp.toPx() }
    val cornerPx = with(density) { (cardSize * Band.coverCornerRatio).toPx() }
    val front = entry.depth == 0 && !entry.leaving && layer is NoticeStackLayer.Picture

    Box(
        modifier = Modifier
            .zIndex(-entry.depth.toFloat())
            .graphicsLayer {
                val fan = depth * spread.value
                transformOrigin = TransformOrigin(0.5f, 1f)
                rotationZ = edgeSign * Band.stackRotationDeg * fan
                translationX = -edgeSign * (shiftPx * fan + arrivePx * (1f - arrival.value))
                val scale = 1f - depth * Band.stackScaleStep
                scaleX = scale
                scaleY = scale
                alpha = arrival.value * presence
            }
            .drawBehind {
                outlineShape(round, cornerPx, gapPx / 2f, gapPx, palette.solid)
                if (front) outlineShape(round, cornerPx, gapPx + ringPx / 2f, ringPx, accent)
            }
            .drawWithContent {
                drawContent()
                fillShape(round, cornerPx, Color.Black.copy(alpha = depth * Band.stackDarkenAlpha))
            }
    ) {
        when (layer) {
            is NoticeStackLayer.Picture -> NoticeImageIcon(image = layer.image, size = cardSize)
            is NoticeStackLayer.More -> MoreCard(count = layer.count, round = round, palette = palette)
        }
    }
}

@Composable
private fun MoreCard(count: Int, round: Boolean, palette: BandPalette) {
    val cardSize = Band.imageSizeDp.dp
    Box(
        modifier = Modifier
            .size(cardSize)
            .clip(noticeCardShape(round, cardSize))
            .background(palette.elevated),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.notif_band_stack_more, count),
            color = palette.text,
            fontSize = (Band.imageSizeDp * Band.moreFontSizeRatio).sp,
            fontWeight = FontWeight(Band.titleFontWeight),
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun DrawScope.outlineShape(round: Boolean, cornerPx: Float, offsetPx: Float, strokePx: Float, color: Color) {
    if (round) {
        drawCircle(color = color, radius = size.minDimension / 2f + offsetPx, style = Stroke(strokePx))
    } else {
        drawRoundRect(
            color = color,
            topLeft = Offset(-offsetPx, -offsetPx),
            size = Size(size.width + offsetPx * 2f, size.height + offsetPx * 2f),
            cornerRadius = CornerRadius(cornerPx + offsetPx),
            style = Stroke(strokePx)
        )
    }
}

private fun DrawScope.fillShape(round: Boolean, cornerPx: Float, color: Color) {
    if (round) drawCircle(color = color) else drawRoundRect(color = color, cornerRadius = CornerRadius(cornerPx))
}

@Composable
private fun GlyphDisc(art: NoticeBandArt, accent: Color, palette: BandPalette) {
    val cardSize = Band.imageSizeDp.dp
    val glyphSize = cardSize * Band.glyphSizeRatio
    val density = LocalDensity.current
    val gapPx = with(density) { Band.ringGapDp.dp.toPx() }
    val ringPx = with(density) { Band.ringWidthDp.dp.toPx() }
    Box(
        modifier = Modifier
            .size(cardSize)
            .drawBehind { outlineShape(true, 0f, gapPx / 2f, gapPx, palette.solid) }
            .clip(CircleShape)
            .background(palette.elevated)
            .drawWithContent {
                drawContent()
                drawCircle(color = accent, radius = size.minDimension / 2f - ringPx / 2f, style = Stroke(ringPx))
            },
        contentAlignment = Alignment.Center
    ) {
        when (art) {
            NoticeBandArt.Mark -> Icon(
                painter = painterResource(R.drawable.ic_helm),
                contentDescription = null,
                tint = palette.text,
                modifier = Modifier.size(glyphSize)
            )
            is NoticeBandArt.Glyph -> Icon(
                imageVector = art.vector,
                contentDescription = null,
                tint = palette.text,
                modifier = Modifier.size(glyphSize)
            )
            is NoticeBandArt.Asset -> AsyncImage(
                model = art.model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(glyphSize)
            )
            is NoticeBandArt.Images -> Unit
        }
    }
}

private data class BarSpan(val from: Float, val to: Float)

private val NoBar: () -> BarSpan? = { null }

@Composable
private fun rememberBarSpan(bar: NoticeBandBar, reduced: Boolean): () -> BarSpan? = when (bar) {
    NoticeBandBar.None -> NoBar
    is NoticeBandBar.Hold -> if (reduced) NoBar else holdSpan(bar)
    is NoticeBandBar.Progress -> progressSpan(bar.fraction, reduced)
    NoticeBandBar.Indeterminate -> indeterminateSpan()
}

@Composable
private fun holdSpan(bar: NoticeBandBar.Hold): () -> BarSpan? {
    val remaining = remember { Animatable(1f) }
    LaunchedEffect(bar) {
        val left = bar.remainingMs.coerceIn(0L, bar.durationMs)
        remaining.snapTo(if (bar.durationMs > 0L) left.toFloat() / bar.durationMs else 0f)
        if (bar.running) remaining.animateTo(0f, tween(left.toInt(), easing = LinearEasing))
    }
    return { BarSpan(0f, remaining.value) }
}

@Composable
private fun progressSpan(fraction: Float, reduced: Boolean): () -> BarSpan? {
    val shown = animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (reduced) snap() else tween(MotionTokens.Tween.noticeProgressMs, easing = Motion.argosyEase),
        label = "noticeBandProgress"
    )
    return { BarSpan(0f, shown.value) }
}

@Composable
private fun indeterminateSpan(): () -> BarSpan? {
    val phase = rememberInfiniteTransition(label = "noticeBandIndeterminate").loopingFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(Band.indeterminateMs, easing = LinearEasing)),
        label = "noticeBandIndeterminatePhase"
    )
    val segment = Band.indeterminateSegmentRatio
    return {
        val head = phase.value * (1f + segment)
        BarSpan((head - segment).coerceAtLeast(0f), head.coerceAtMost(1f))
    }
}

@Composable
private fun NoticeBandTextBlock(
    text: NoticeBandText,
    palette: BandPalette,
    bar: NoticeBandBar,
    accent: Color,
    edgeSign: Float,
    reduced: Boolean,
    modifier: Modifier
) {
    val span = rememberBarSpan(bar, reduced)
    val density = LocalDensity.current
    val barPx = with(density) { Band.barHeightDp.dp.toPx() }
    val barGapPx = with(density) { Band.barGapDp.dp.toPx() }
    Box(
        modifier = modifier
            .height(Band.textHeightDp.dp)
            .drawBehind {
                val shown = span() ?: return@drawBehind
                val y = size.height + barGapPx + barPx / 2f
                drawLine(
                    color = accent.copy(alpha = Band.barTrackAlpha),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = barPx
                )
                if (shown.to <= shown.from) return@drawBehind
                val from = if (edgeSign > 0f) shown.from * size.width else size.width - shown.to * size.width
                val to = if (edgeSign > 0f) shown.to * size.width else size.width - shown.from * size.width
                drawLine(color = accent, start = Offset(from, y), end = Offset(to, y), strokeWidth = barPx)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                val incoming = if (reduced) {
                    tween<Float>(Band.exitMs)
                } else {
                    tween<Float>(Band.textSwapMs, delayMillis = Band.textSwapDelayMs, easing = Motion.standardEase)
                }
                val outgoing = if (reduced) {
                    tween<Float>(Band.exitMs)
                } else {
                    tween<Float>(Band.textSwapMs, easing = Motion.standardEase)
                }
                (fadeIn(incoming) togetherWith fadeOut(outgoing)).using(
                    SizeTransform(clip = false) { _, _ ->
                        if (reduced) snap() else tween(MotionTokens.Tween.noticeRevealMs, easing = Motion.standardEase)
                    }
                )
            },
            contentAlignment = Alignment.CenterStart,
            label = "noticeBandText"
        ) { shown ->
            NoticeBandLines(text = shown, palette = palette)
        }
    }
}

@Composable
private fun NoticeBandLines(text: NoticeBandText, palette: BandPalette) {
    val shadow = Shadow(
        color = palette.solid,
        blurRadius = with(LocalDensity.current) { Band.textShadowBlurDp.dp.toPx() }
    )
    val locale = LocalConfiguration.current.locales[0]
    val titleStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = Band.titleFontSizeSp.sp,
        lineHeight = Band.titleLineHeightSp.sp,
        fontWeight = FontWeight(Band.titleFontWeight),
        letterSpacing = Band.titleLetterSpacingSp.sp,
        shadow = shadow
    )
    val subtitleStyle = MaterialTheme.typography.bodySmall.copy(
        fontSize = Band.subtitleFontSizeSp.sp,
        lineHeight = Band.subtitleLineHeightSp.sp,
        fontWeight = FontWeight(Band.subtitleFontWeight),
        letterSpacing = Band.subtitleLetterSpacingSp.sp,
        shadow = shadow
    )
    Column(verticalArrangement = Arrangement.Center) {
        Text(
            text = text.title.uppercase(locale),
            style = titleStyle,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        text.subtitle?.let { subtitle ->
            NoticeSubtitleText(
                subtitle = subtitle,
                glyph = text.subtitleGlyph,
                color = palette.text.copy(alpha = Band.subtitleAlpha),
                style = subtitleStyle
            )
        }
    }
}

@Composable
private fun NoticeSubtitleText(subtitle: String, glyph: InputButton?, color: Color, style: TextStyle) {
    val markerAt = subtitle.indexOf(NOTICE_GLYPH_MARKER)
    if (glyph == null || markerAt < 0) {
        Text(text = subtitle, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val annotated = buildAnnotatedString {
        append(subtitle.substring(0, markerAt))
        appendInlineContent(NOTICE_GLYPH_MARKER)
        append(subtitle.substring(markerAt + NOTICE_GLYPH_MARKER.length))
    }
    val glyphSize = ComponentDefaults.Notification.bodyGlyphSizeRatio.em
    val inline = mapOf(
        NOTICE_GLYPH_MARKER to InlineTextContent(
            Placeholder(glyphSize, glyphSize, PlaceholderVerticalAlign.Center)
        ) {
            InputGlyph(button = glyph, modifier = Modifier.fillMaxSize(), tint = color)
        }
    )
    Text(
        text = annotated,
        inlineContent = inline,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun NotificationBadge(text: String, tint: Color, modifier: Modifier = Modifier) {
    val scale = LocalUiScale.current.scale
    val pill = RoundedCornerShape(Dimens.radiusPill)
    val fill = tint.copy(alpha = ComponentDefaults.Notification.badgeFillAlpha)
        .compositeOver(MaterialTheme.colorScheme.surfaceVariant)
    Box(
        modifier = modifier
            .height(ComponentDefaults.Notification.badgeHeightDp.dp * scale)
            .widthIn(min = ComponentDefaults.Notification.badgeMinWidthDp.dp * scale)
            .clip(pill)
            .background(fill)
            .border(Dimens.borderThin, tint, pill)
            .padding(horizontal = Dimens.spacingXs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = ComponentDefaults.Notification.badgeFontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            softWrap = false,
            maxLines = 1
        )
    }
}
