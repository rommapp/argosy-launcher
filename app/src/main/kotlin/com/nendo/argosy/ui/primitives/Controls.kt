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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.trackGradientEnd
import androidx.compose.ui.graphics.Brush
import com.nendo.argosy.ui.util.clickableNoFocus

/** V2 boxy toggle: rounded-square track + narrow vertical knob, knob right = on. */
@Composable
fun ArgosyToggle(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    enabled: Boolean = true,
) {
    val theme = LocalArgosyTheme.current
    val s = LocalUiScale.current.scale
    val trackWidth = (ComponentDefaults.Toggle.trackWidth * s).dp
    val trackHeight = (ComponentDefaults.Toggle.trackHeight * s).dp
    val knobWidth = (ComponentDefaults.Toggle.knobWidth * s).dp
    val knobHeight = (ComponentDefaults.Toggle.knobHeight * s).dp
    val inset = (trackHeight - knobHeight) / 2
    val accent = if (focused) lerp(theme.focusAccent, Color.White, 0.25f) else theme.focusAccent
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> theme.surfaceRaised
            checked -> accent
            else -> theme.surfaceElevated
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
    val squash = (kotlin.math.sin(travel * Math.PI).toFloat() * 2 * s).dp
    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(RoundedCornerShape((ComponentDefaults.Toggle.trackRadius * s).dp))
            .background(trackColor)
            .border(
                width = Dimens.borderThin,
                color = if (checked) Color.Transparent else theme.hairlineHigh,
                shape = RoundedCornerShape((ComponentDefaults.Toggle.trackRadius * s).dp),
            )
            .clickableNoFocus(enabled = enabled) { onToggle(!checked) },
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobX - squash / 2, y = inset)
                .size(width = knobWidth + squash, height = knobHeight)
                .clip(RoundedCornerShape((ComponentDefaults.Toggle.knobRadius * s).dp))
                .background(if (checked) Color.White else theme.textDim),
        )
    }
}

enum class TriangleDirection { Left, Right }

/** Filled d-pad-style triangle, the V2 enum cue (never a text chevron). */
@Composable
fun FilledTriangle(
    direction: TriangleDirection,
    tint: Color,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 10.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            when (direction) {
                TriangleDirection.Left -> {
                    moveTo(w, 0f); lineTo(w, h); lineTo(0f, h / 2f)
                }
                TriangleDirection.Right -> {
                    moveTo(0f, 0f); lineTo(0f, h); lineTo(w, h / 2f)
                }
            }
            close()
        }
        drawPath(path, color = tint)
    }
}

/** V2 enum inline: filled triangles flank the value; triangles cycle, the value opens the list. */
@Composable
fun EnumValueControl(
    value: String,
    focused: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    selectedIndex: Int? = null,
    optionCount: Int? = null,
) {
    val theme = LocalArgosyTheme.current
    val triangleTint = if (focused) theme.accentInk else theme.textMute
    val flashTint = lerp(theme.focusAccent, Color.White, 0.5f)
    val s = LocalUiScale.current.scale
    val leftFlash = remember { Animatable(0f) }
    val rightFlash = remember { Animatable(0f) }
    var direction by remember { mutableIntStateOf(0) }
    var lastIndex by remember { mutableIntStateOf(selectedIndex ?: -1) }
    LaunchedEffect(selectedIndex) {
        val current = selectedIndex ?: return@LaunchedEffect
        val previous = lastIndex
        lastIndex = current
        if (previous < 0 || previous == current) return@LaunchedEffect
        val count = optionCount ?: 0
        val rawDelta = current - previous
        direction = when {
            count > 1 && rawDelta == count - 1 -> -1
            count > 1 && rawDelta == -(count - 1) -> 1
            else -> if (rawDelta > 0) 1 else -1
        }
        val flash = if (direction < 0) leftFlash else rightFlash
        flash.snapTo(1f)
        flash.animateTo(0f, tween(Motion.durationContent, easing = Motion.argosyEase))
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        FilledTriangle(
            direction = TriangleDirection.Left,
            tint = lerp(triangleTint, flashTint, leftFlash.value),
            size = (10 * s).dp,
            modifier = Modifier.clickableNoFocus(onClick = onPrev),
        )
        AnimatedContent(
            targetState = value,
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
            label = "enum-value",
        ) { shown ->
            Text(
                text = shown,
                style = MaterialTheme.typography.bodyMedium,
                color = valueColor ?: (if (focused) theme.focusLabel else theme.accentInk),
                modifier = Modifier.clickableNoFocus(onClick = onOpen),
            )
        }
        FilledTriangle(
            direction = TriangleDirection.Right,
            tint = lerp(triangleTint, flashTint, rightFlash.value),
            size = (10 * s).dp,
            modifier = Modifier.clickableNoFocus(onClick = onNext),
        )
    }
}

/** V2 stepper: `- value +`, adjust only (A never adjusts). */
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
    val signTint = if (focused) theme.accentInk else theme.textMute
    val flashTint = lerp(theme.focusAccent, Color.White, 0.5f)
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
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
    ) {
        Text(
            text = "-",
            style = MaterialTheme.typography.titleMedium,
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
                style = MaterialTheme.typography.bodyMedium,
                color = if (focused) theme.focusLabel else theme.textPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Text(
            text = "+",
            style = MaterialTheme.typography.titleMedium,
            color = lerp(signTint, flashTint, plusFlash.value),
            modifier = Modifier.clickableNoFocus(onClick = onIncrement).padding(horizontal = Dimens.spacingXs),
        )
    }
}

const val SEGMENTED_MAX_OPTIONS = 4

@Composable
fun segmentedInlineWidth(count: Int): Dp {
    val s = LocalUiScale.current.scale
    return segmentedTrackWidth(ComponentDefaults.Segmented.minSegmentWidthDp * s, count, s)
}

@Composable
fun segmentedInlineWidth(options: List<String>): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val density = LocalDensity.current
    val s = LocalUiScale.current.scale
    val longest = remember(options, style, density) {
        options.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0
    }
    val minimum = ComponentDefaults.Segmented.minSegmentWidthDp * s
    val segment = with(density) { longest.toDp() + Dimens.spacingMd * 2 }.value.coerceAtLeast(minimum)
    return segmentedTrackWidth(segment, options.size, s)
}

private fun segmentedTrackWidth(segment: Float, count: Int, scale: Float): Dp {
    val gap = ComponentDefaults.Segmented.gapDp * scale
    val padding = ComponentDefaults.Segmented.trackPaddingDp * scale
    return (segment * count + gap * (count - 1).coerceAtLeast(0) + padding * 2).dp
}

/**
 * Pill track of equal segments for an enum of up to four options. [focused] marks the owning row:
 * the selected segment turns solid accent while it holds focus. Selection moves on Left/Right and
 * tap; confirm never touches it. [trackRole] paints the track in the current surface material;
 * null keeps it opaque.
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
    val s = LocalUiScale.current.scale
    val reduced = reducedMotion()
    val pill = RoundedCornerShape(Dimens.radiusPill)
    val gap = (ComponentDefaults.Segmented.gapDp * s).dp
    val selectedFill = if (focused) theme.focusAccent else theme.surfaceBase
    val selectedLabel = if (focused) MaterialTheme.colorScheme.onPrimary else theme.accentInk
    val count = options.size.coerceAtLeast(1)
    BoxWithConstraints(
        modifier = modifier
            .height((ComponentDefaults.Segmented.heightDp * s).dp)
            .clip(pill)
            .then(
                if (trackRole != null) {
                    Modifier.surfaceMaterial(trackRole, pill, theme.surfaceElevated)
                } else {
                    Modifier.background(theme.surfaceElevated)
                }
            )
            .padding((ComponentDefaults.Segmented.trackPaddingDp * s).dp),
    ) {
        val segmentWidth = (maxWidth - gap * (count - 1)) / count
        val indicatorX by animateDpAsState(
            targetValue = (segmentWidth + gap) * selectedIndex.coerceIn(0, count - 1),
            animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
            label = "segmented-indicator",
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
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(pill)
                    .background(indicatorColor),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val labelColor by animateColorAsState(
                    targetValue = if (selected) selectedLabel else theme.textDim,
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
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(pill)
                        .background(segmentFill)
                        .clickableNoFocus(enabled = enabled) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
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

/** V2 track slider: squared track + boxy flush thumb at the fill end (no lollipop). */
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
    val s = LocalUiScale.current.scale
    val trackHeight = ComponentDefaults.TrackSlider.trackHeight * s
    val trackRadius = ComponentDefaults.TrackSlider.trackRadius * s
    val thumbSize = ComponentDefaults.TrackSlider.thumbSize * s
    val fillColor = when {
        locked -> theme.textMute
        focused -> lerp(theme.focusAccent, Color.White, 0.25f)
        else -> theme.focusAccent
    }
    val trackColor = theme.surfaceElevated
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
