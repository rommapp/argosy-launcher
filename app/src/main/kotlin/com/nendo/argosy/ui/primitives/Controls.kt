package com.nendo.argosy.ui.primitives

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.trackGradientEnd
import androidx.compose.ui.graphics.Brush
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * A boxy track with a narrow knob that sits right while on. A tap or Confirm flips it; Left and
 * Right never do.
 */
@Composable
fun ArgosyToggle(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
) {
    val theme = LocalArgosyTheme.current
    val trackWidth = ComponentDefaults.Toggle.trackWidth.dp
    val trackHeight = ComponentDefaults.Toggle.trackHeight.dp
    val knobWidth = ComponentDefaults.Toggle.knobWidth.dp
    val knobHeight = ComponentDefaults.Toggle.knobHeight.dp
    val inset = (trackHeight - knobHeight) / 2
    val accent = if (focused) lerp(theme.accent, Color.White, 0.25f) else theme.accent
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> theme.surfaceRaised
            checked -> accent
            else -> theme.surfaceOverlay
        },
        animationSpec = Motion.focusColorSpec,
        label = "toggle-track",
    )
    val knobX by animateDpAsState(
        targetValue = if (checked) trackWidth - knobWidth - inset else inset,
        animationSpec = Motion.focusSpringDp,
        label = "toggle-knob",
    )
    val travel = ((knobX - inset) / (trackWidth - knobWidth - inset * 2)).coerceIn(0f, 1f)
    val squash = (kotlin.math.sin(travel * Math.PI).toFloat() * 2).dp
    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(RoundedCornerShape(ComponentDefaults.Toggle.trackRadius.dp))
            .background(trackColor)
            .border(
                width = Dimens.borderThin,
                color = if (checked) Color.Transparent else theme.hairlineHigh,
                shape = RoundedCornerShape(ComponentDefaults.Toggle.trackRadius.dp),
            )
            .clickableNoFocus(enabled = enabled) { onToggle(!checked) },
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobX - squash / 2, y = inset)
                .size(width = knobWidth + squash, height = knobHeight)
                .clip(RoundedCornerShape(ComponentDefaults.Toggle.knobRadius.dp))
                .background(if (checked) Color.White else theme.textSecondary),
        )
    }
}

/**
 * The stepper: a minus sign, the value and a plus sign. Left, Right and a tap on a sign adjust
 * it; Confirm never does. [numericValue] drives the direction of the value's slide.
 */
@Composable
fun StepperControl(
    display: String,
    focused: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    numericValue: Int? = null,
) {
    val theme = LocalArgosyTheme.current
    val signTint = if (focused) theme.accentInk else theme.textFaint
    val flashTint = lerp(theme.accent, Color.White, 0.5f)
    val minusFlash = remember { Animatable(0f) }
    val plusFlash = remember { Animatable(0f) }
    var direction by remember { mutableIntStateOf(0) }
    var lastValue by remember { mutableIntStateOf(numericValue ?: Int.MIN_VALUE) }
    LaunchedEffect(numericValue) {
        val current = numericValue ?: return@LaunchedEffect
        val previous = lastValue
        lastValue = current
        if (previous == Int.MIN_VALUE || previous == current) return@LaunchedEffect
        direction = if (current > previous) 1 else -1
        val flash = if (direction < 0) minusFlash else plusFlash
        flash.snapTo(1f)
        flash.animateTo(0f, tween(Motion.durationContent, easing = Motion.argosyEase))
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.Stepper.gapDp.dp),
    ) {
        Text(
            text = "-",
            style = LocalArgosyType.current.row,
            color = lerp(signTint, flashTint, minusFlash.value),
            modifier = Modifier.clickableNoFocus(onClick = onDecrement).padding(horizontal = Dimens.spacingXs),
        )
        AnimatedContent(
            targetState = display,
            transitionSpec = {
                if (direction == 0) {
                    fadeIn(tween(Motion.durationMicro, easing = Motion.argosyEase)) togetherWith
                        fadeOut(tween(Motion.durationMicro, easing = Motion.argosyEase))
                } else {
                    (slideInHorizontally(tween(Motion.durationMicro, easing = Motion.argosyEase)) { it / 3 * direction } +
                        fadeIn(tween(Motion.durationMicro, easing = Motion.argosyEase))) togetherWith
                        (slideOutHorizontally(tween(Motion.durationMicro, easing = Motion.argosyEase)) { -it / 3 * direction } +
                            fadeOut(tween(Motion.durationMicro, easing = Motion.argosyEase)))
                }
            },
            label = "stepper-value",
        ) { shown ->
            Text(
                text = shown,
                style = LocalArgosyType.current.body,
                color = theme.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = ComponentDefaults.Stepper.valueMinWidthDp.dp),
            )
        }
        Text(
            text = "+",
            style = LocalArgosyType.current.row,
            color = lerp(signTint, flashTint, plusFlash.value),
            modifier = Modifier.clickableNoFocus(onClick = onIncrement).padding(horizontal = Dimens.spacingXs),
        )
    }
}

/**
 * The width a sliding pill needs to show every one of [options] at equal segment widths.
 */
@Composable
fun segmentedInlineWidth(options: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = LocalArgosyType.current.body
    val density = LocalDensity.current
    val longest = remember(options, style, density) {
        options.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0
    }
    val minimum = ComponentDefaults.Segmented.minSegmentWidthDp.toFloat()
    val segment = with(density) { longest.toDp() + Dimens.spacingMd * 2 }.value.coerceAtLeast(minimum)
    return segmentedTrackWidth(segment, options.size)
}

private fun segmentedTrackWidth(segment: Float, count: Int): Dp {
    val gap = ComponentDefaults.Segmented.gapDp
    val padding = ComponentDefaults.Segmented.trackPaddingDp
    return (segment * count + gap * (count - 1).coerceAtLeast(0) + padding * 2).dp
}

/**
 * The sliding pill: a track of segments, one per option of an enum whose options fit the
 * width budget of [enumForm]. [focused] marks the owning row: the selected segment is dark with
 * an accent label at rest and solid accent while the row holds focus. Selection moves on Left,
 * Right and tap; Confirm never touches it. [trackRole] paints the track in the current surface
 * material; null keeps it opaque.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
    trackRole: SurfaceRole? = null,
) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val pill = RoundedCornerShape(Dimens.radiusPill)
    val gap = ComponentDefaults.Segmented.gapDp.dp
    val selectedFill = if (focused) theme.accent else theme.surfaceBase
    val selectedLabel = if (focused) theme.onAccent else theme.accentInk
    val count = options.size.coerceAtLeast(1)
    BoxWithConstraints(
        modifier = modifier
            .height(ComponentDefaults.Segmented.heightDp.dp)
            .clip(pill)
            .then(
                if (trackRole != null) {
                    Modifier.surfaceMaterial(trackRole, pill, theme.surfaceOverlay)
                } else {
                    Modifier.background(theme.surfaceOverlay)
                }
            )
            .padding(ComponentDefaults.Segmented.trackPaddingDp.dp),
    ) {
        val widths = segmentWidths(options, maxWidth - gap * (count - 1), labelInset = Dimens.spacingXs * 2)
        val selectedSlot = selectedIndex.coerceIn(0, count - 1)
        val offsets = widths.runningFold(0.dp) { left, width -> left + width + gap }
        val indicatorX by animateDpAsState(
            targetValue = offsets.getOrElse(selectedSlot) { 0.dp },
            animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
            label = "segmented-indicator",
        )
        val indicatorWidth by animateDpAsState(
            targetValue = widths.getOrElse(selectedSlot) { 0.dp },
            animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
            label = "segmented-indicator-width",
        )
        val indicatorColor by animateColorAsState(
            targetValue = selectedFill,
            animationSpec = tween(Motion.durationMicro, easing = Motion.argosyEase),
            label = "segmented-fill",
        )
        if (!reduced && selectedIndex in options.indices) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorX)
                    .width(indicatorWidth)
                    .fillMaxHeight()
                    .clip(pill)
                    .background(indicatorColor),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val labelColor by animateColorAsState(
                    targetValue = if (selected) selectedLabel else theme.textSecondary,
                    animationSpec = tween(Motion.durationMicro, easing = Motion.argosyEase),
                    label = "segmented-label",
                )
                val segmentFill by animateColorAsState(
                    targetValue = if (reduced && selected) selectedFill else Color.Transparent,
                    animationSpec = tween(Motion.durationMicro, easing = Motion.argosyEase),
                    label = "segmented-segment-fill",
                )
                Box(
                    modifier = Modifier
                        .width(widths[index])
                        .fillMaxHeight()
                        .clip(pill)
                        .background(segmentFill)
                        .clickableNoFocus(enabled = enabled) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = LocalArgosyType.current.body,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Dimens.spacingXs),
                    )
                }
            }
        }
    }
}

@Composable
private fun segmentWidths(options: List<String>, available: Dp, labelInset: Dp): List<Dp> {
    val measurer = rememberTextMeasurer()
    val style = LocalArgosyType.current.body
    val density = LocalDensity.current
    val natural = remember(options, style, density, labelInset) {
        with(density) { options.map { measurer.measure(it, style).size.width.toDp() + labelInset } }
    }
    return segmentWidthsFor(natural, available)
}

fun segmentWidthsFor(natural: List<Dp>, available: Dp): List<Dp> {
    if (natural.isEmpty()) return emptyList()
    val equal = available / natural.size
    if (natural.all { it <= equal }) return natural.map { equal }
    val total = natural.fold(0.dp) { sum, width -> sum + width }
    if (total >= available) return natural.map { available * (it / total) }
    val spare = (available - total) / natural.size
    return natural.map { it + spare }
}

/**
 * The slider: a squared track with a boxy thumb flush at the fill end. Left, Right, a tap and a
 * drag adjust it. A [locked] slider shows a full faint track and takes no input.
 */
@Composable
fun ArgosyTrackSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    minValue: Float = 0f,
    maxValue: Float = 1f,
    focused: Boolean = false,
    locked: Boolean = false,
) {
    val theme = LocalArgosyTheme.current
    val trackHeight = ComponentDefaults.TrackSlider.trackHeight
    val trackRadius = ComponentDefaults.TrackSlider.trackRadius
    val thumbSize = ComponentDefaults.TrackSlider.thumbSize
    val fillColor = when {
        locked -> theme.textFaint
        focused -> lerp(theme.accent, Color.White, 0.25f)
        else -> theme.accent
    }
    val trackColor = theme.surfaceOverlay
    fun fractionToValue(fraction: Float) = minValue + fraction.coerceIn(0f, 1f) * (maxValue - minValue)
    val input = if (locked) {
        Modifier
    } else {
        Modifier
            .pointerInput(minValue, maxValue) {
                detectTapGestures { offset -> onValueChange(fractionToValue(offset.x / size.width)) }
            }
            .pointerInput(minValue, maxValue) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange(fractionToValue(change.position.x / size.width))
                }
            }
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height((thumbSize * 2).dp)
            .then(input),
    ) {
        val fraction = when {
            locked -> 1f
            maxValue > minValue -> ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)
            else -> 0f
        }
        val trackPx = trackHeight.dp.toPx()
        val thumbPx = thumbSize.dp.toPx()
        val centerY = this.size.height / 2f
        val radius = CornerRadius(trackRadius.dp.toPx(), trackRadius.dp.toPx())
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, centerY - trackPx / 2f),
            size = Size(this.size.width, trackPx),
            cornerRadius = radius,
        )
        val fillWidth = this.size.width * fraction
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    fillColor,
                    trackGradientEnd(fillColor, theme.isDark, ComponentDefaults.TrackSlider.gradientShiftRatio)
                ),
                startX = 0f,
                endX = fillWidth.coerceAtLeast(1f),
            ),
            topLeft = Offset(0f, centerY - trackPx / 2f),
            size = Size(fillWidth, trackPx),
            cornerRadius = radius,
        )
        if (locked) return@Canvas
        drawRoundRect(
            color = theme.textPrimary,
            topLeft = Offset((fillWidth - thumbPx / 2f).coerceIn(0f, this.size.width - thumbPx), centerY - thumbPx / 2f),
            size = Size(thumbPx, thumbPx),
            cornerRadius = CornerRadius(trackRadius.dp.toPx(), trackRadius.dp.toPx()),
        )
    }
}
