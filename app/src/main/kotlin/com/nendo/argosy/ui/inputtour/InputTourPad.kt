package com.nendo.argosy.ui.inputtour

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.controls.BindingGesture
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ControllerPosition
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.intentButton
import com.nendo.argosy.ui.input.positionUnder
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.screens.setup.components.FULL_CONTROLLER_ART_TOP
import com.nendo.argosy.ui.screens.setup.components.FULL_CONTROLLER_ART_UNITS
import com.nendo.argosy.ui.screens.setup.components.FULL_CONTROLLER_COMPACT_ART_BOTTOM
import com.nendo.argosy.ui.screens.setup.components.FullControllerDiagram
import com.nendo.argosy.ui.screens.setup.components.PadReading
import com.nendo.argosy.ui.screens.setup.components.fullControllerArtCenter
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * A part of the tour's figure, in figure units: the whole figure is [FIGURE_WIDTH] by
 * [FIGURE_HEIGHT] with the pad drawn in its middle.
 */
internal data class FigureWindow(val x: Float, val y: Float, val width: Float, val height: Float)

private const val FIGURE_WIDTH = 1080f
private const val FIGURE_HEIGHT = 500f
private const val ART_SCALE = 8.2f
private const val ART_LEFT = 277.6f
private const val ART_ORIGIN_TOP = 11.3f
private const val TAP_TARGET_UNITS = 6f
private const val LEADER_DOT_UNITS = 3.2f
private const val LEADER_WIDTH_UNITS = 1.6f

/**
 * The whole pad and the callout column beside it, for the Face Buttons card.
 */
internal val FACE_WINDOW = FigureWindow(260f, 0f, 834f, FIGURE_HEIGHT)

/**
 * The whole pad and nothing else: the drawing's own bounds.
 */
internal val PAD_WINDOW = FigureWindow(
    x = ART_LEFT,
    y = ART_ORIGIN_TOP + FULL_CONTROLLER_ART_TOP * ART_SCALE,
    width = FULL_CONTROLLER_ART_UNITS * ART_SCALE,
    height = (FULL_CONTROLLER_COMPACT_ART_BOTTOM - FULL_CONTROLLER_ART_TOP) * ART_SCALE,
)

/**
 * The tour's controller drawing shown through [window], scaled to fit. [taught] tints buttons and
 * takes taps, [lit] fills them, and a tap on a taught button calls [onPress]. [overlay] draws over
 * the pad in figure units scaled by its argument, for the callouts of the Face Buttons card.
 */
@Composable
internal fun TourPadFigure(
    window: FigureWindow,
    taught: Set<InputButton>,
    lit: Set<InputButton>,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.(scale: Float) -> Unit = {},
) {
    val glyphs = LocalButtonGlyphs.current
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth.value / window.width, maxHeight.value / window.height)
        val artWidth = (FULL_CONTROLLER_ART_UNITS * ART_SCALE * scale).dp
        Box(
            modifier = Modifier
                .size((window.width * scale).dp, (window.height * scale).dp)
                .clipToBounds(),
        ) {
            FullControllerDiagram(
                reading = remember(lit) { PadReading(held = lit) },
                glyphs = glyphs,
                swapped = emptySet(),
                artWidth = artWidth,
                compact = true,
                taught = taught,
                modifier = Modifier.offset(
                    x = ((ART_LEFT - window.x) * scale).dp,
                    y = ((artTop() - window.y) * scale).dp,
                ),
            )
            taught.forEach { button ->
                val center = figurePoint(button, artWidth, glyphs.swaps) ?: return@forEach
                val size = (TAP_TARGET_UNITS * ART_SCALE * scale).dp
                Box(
                    modifier = Modifier
                        .offset(
                            x = ((center.x - window.x) * scale).dp - size / 2,
                            y = ((center.y - window.y) * scale).dp - size / 2,
                        )
                        .size(size)
                        .clickableNoFocus { onPress(button) },
                )
            }
            Box(modifier = Modifier.offset((-window.x * scale).dp, (-window.y * scale).dp)) {
                overlay(scale)
            }
        }
    }
}

private fun artTop(): Float = ART_ORIGIN_TOP + FULL_CONTROLLER_ART_TOP * ART_SCALE

private fun figurePoint(button: InputButton, artWidth: Dp, swaps: ButtonGlyphSwaps): Offset? {
    val art = fullControllerArtCenter(button, swaps, artWidth) ?: return null
    return Offset(ART_LEFT + art.x * ART_SCALE, ART_ORIGIN_TOP + art.y * ART_SCALE)
}

private data class Callout(val key: TourKey, val position: ControllerPosition, val point: Offset, val height: Float)

private val MENU_POSITIONS = setOf(ControllerPosition.MENU_LEFT, ControllerPosition.MENU_RIGHT)

private const val CALLOUT_X = 852f
private const val CALLOUT_KNEE = 815f
private const val CALLOUT_WIDTH = 240f
private const val CALLOUT_GAP = 2f
private const val CALLOUT_BASE_HEIGHT = 54f
private const val CALLOUT_ALT_HEIGHT = 32f
private const val CALLOUT_STACK_GAP = 6f
private const val MENU_ROUTE_Y = 40f
private const val FACE_EXIT_UNITS = 24f

/**
 * The first card: the whole pad with a callout and leader line per taught job, placed by where
 * each button physically sits under the player's swaps.
 */
@Composable
internal fun FaceButtonsFigure(
    content: TourCardContent,
    padLit: Set<InputButton>,
    labelPulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glyphs = LocalButtonGlyphs.current
    TourPadFigure(
        window = FACE_WINDOW,
        taught = content.taught,
        lit = padLit,
        onPress = onPress,
        modifier = modifier,
    ) { scale ->
        val artWidth = (FULL_CONTROLLER_ART_UNITS * ART_SCALE * scale).dp
        val callouts = content.keys.mapNotNull { key ->
            val button = key.buttons.first()
            val position = button.positionUnder(glyphs.swaps) ?: return@mapNotNull null
            val point = figurePoint(button, artWidth, glyphs.swaps) ?: return@mapNotNull null
            Callout(key, position, point, CALLOUT_BASE_HEIGHT + key.alternates.size * CALLOUT_ALT_HEIGHT)
        }.sortedWith(compareBy<Callout>({ it.position !in MENU_POSITIONS }, { it.point.y }, { -it.point.x }))
        val slots = stackSlots(callouts)
        val face = ControllerPosition.entries
            .filter { it !in MENU_POSITIONS }
            .associateWith { figurePoint(it.intentButton(glyphs.swaps), artWidth, glyphs.swaps) }
        Leaders(
            callouts.zip(slots).map { (callout, slotY) ->
                Leader(leaderPath(callout, slotY, face), callout.key.buttons.first() in padLit)
            },
            scale,
        )
        callouts.zip(slots).forEach { (callout, slotY) ->
            Box(
                modifier = Modifier
                    .offset(((CALLOUT_X + CALLOUT_GAP) * scale).dp, ((slotY - callout.height / 2f) * scale).dp)
                    .size((CALLOUT_WIDTH * scale).dp, (callout.height * scale).dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                TourKeyLabel(key = callout.key, pulse = labelPulse, onPress = onPress)
            }
        }
    }
}

private fun stackSlots(callouts: List<Callout>): List<Float> {
    if (callouts.isEmpty()) return emptyList()
    val total = callouts.sumOf { it.height.toDouble() }.toFloat() + CALLOUT_STACK_GAP * (callouts.size - 1)
    val center = callouts.map { it.point.y }.average().toFloat()
    val top = (center - total / 2f).coerceIn(0f, (FIGURE_HEIGHT - total).coerceAtLeast(0f))
    val tops = callouts.runningFold(top) { above, callout -> above + callout.height + CALLOUT_STACK_GAP }
    return callouts.mapIndexed { index, callout -> tops[index] + callout.height / 2f }
}

private fun leaderPath(callout: Callout, slotY: Float, face: Map<ControllerPosition, Offset?>): List<Offset> {
    val from = callout.point
    val toLabel = listOf(Offset(CALLOUT_KNEE, slotY), Offset(CALLOUT_X + CALLOUT_GAP, slotY))
    val exitX = (face[ControllerPosition.RIGHT]?.x ?: from.x) + FACE_EXIT_UNITS
    return when (callout.position) {
        ControllerPosition.MENU_LEFT, ControllerPosition.MENU_RIGHT -> {
            val routeY = minOf(MENU_ROUTE_Y, slotY)
            listOf(from, Offset(from.x, routeY), Offset(CALLOUT_KNEE, routeY)) + toLabel
        }
        ControllerPosition.TOP -> listOf(from, Offset(exitX, from.y)) + toLabel
        ControllerPosition.LEFT -> {
            val right = face[ControllerPosition.RIGHT]
            val bottom = face[ControllerPosition.BOTTOM]
            val lane = if (right != null && bottom != null) (right + bottom) / 2f else null
            listOfNotNull(from, lane) + toLabel
        }
        ControllerPosition.RIGHT, ControllerPosition.BOTTOM -> listOf(from) + toLabel
    }
}

private data class Leader(val points: List<Offset>, val lit: Boolean)

@Composable
private fun Leaders(leaders: List<Leader>, scale: Float) {
    val theme = LocalArgosyTheme.current
    val rest = theme.textPrimary.copy(alpha = ComponentDefaults.InputTour.leaderAlpha)
    Canvas(
        modifier = Modifier
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .size((FIGURE_WIDTH * scale).dp, (FIGURE_HEIGHT * scale).dp),
    ) {
        val unit = scale.dp.toPx()
        leaders.forEach { leader ->
            val start = leader.points.firstOrNull() ?: return@forEach
            val color = if (leader.lit) theme.accent else rest
            val path = Path().apply {
                moveTo(start.x * unit, start.y * unit)
                leader.points.drop(1).forEach { lineTo(it.x * unit, it.y * unit) }
            }
            drawPath(path, color, style = Stroke(width = LEADER_WIDTH_UNITS * unit, join = StrokeJoin.Round))
            drawCircle(color, radius = LEADER_DOT_UNITS * unit, center = Offset(start.x * unit, start.y * unit))
        }
    }
}

/**
 * A taught job's label and its other ways in. The label row fills while a press of its button
 * pulses, and an alternate line turns accent while its hold pulses. A held job leads with Hold.
 */
@Composable
internal fun TourKeyLabel(
    key: TourKey,
    pulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val reduced = reducedMotion()
    val pressed = pulse != null && !pulse.hold && pulse.button in key.buttons
    val fill by animateColorAsState(
        targetValue = if (pressed) theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha) else Color.Transparent,
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro),
        label = "tour-key-fill",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(fill)
            .clickableNoFocus { onPress(key.buttons.first()) }
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
    ) {
        val labelStyle = (if (large) type.sectionTitle else type.row).copy(fontWeight = FontWeight.Bold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            if (key.gesture == BindingGesture.HOLD) {
                Text(text = stringResource(R.string.input_tour_hold), style = labelStyle, color = theme.textSecondary, maxLines = 1)
            }
            key.buttons.forEach { KeyGlyph(it) }
            Text(
                text = stringResource(key.label),
                style = labelStyle,
                color = theme.textPrimary,
                maxLines = 1,
            )
        }
        key.alternates.forEach { alternate ->
            val held = alternate.binding.gesture == BindingGesture.HOLD &&
                pulse != null && pulse.hold && pulse.button in alternate.binding.buttons
            AlternateLine(alternate, held)
        }
    }
}

@Composable
private fun KeyGlyph(button: InputButton) {
    InputGlyph(button = button, size = Dimens.iconMd, tint = LocalArgosyTheme.current.textPrimary)
}

@Composable
private fun AlternateLine(alternate: TourAlternate, held: Boolean) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val ink by animateColorAsState(
        targetValue = if (held) theme.accentInk else theme.textSecondary,
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro),
        label = "tour-alternate-ink",
    )
    val caption = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.SemiBold)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
    ) {
        if (alternate.binding.gesture == BindingGesture.HOLD) {
            Text(text = stringResource(R.string.input_tour_hold), style = caption, color = theme.textFaint)
        }
        alternate.binding.buttons.forEachIndexed { index, button ->
            if (index > 0) Text(text = stringResource(R.string.input_tour_combo_join), style = caption, color = theme.textFaint)
            InputGlyph(button = button, size = Dimens.iconSm, tint = ink)
        }
        alternate.label?.let { Text(text = stringResource(it), style = caption, color = ink, maxLines = 1) }
    }
}
