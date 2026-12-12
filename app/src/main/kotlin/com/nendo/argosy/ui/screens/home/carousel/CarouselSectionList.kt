package com.nendo.argosy.ui.screens.home.carousel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.loopEdgeFade
import kotlin.math.roundToInt

private val Tokens = ComponentDefaults.HomeCarousel

private class UnboundedSectionLine(private var index: Int) {
    private var line: Int = index

    fun moveTo(next: Int, count: Int): Int {
        if (next != index) {
            line += loopDelta(index, next, count)
            index = next
        }
        return line
    }
}

@Composable
internal fun CarouselSectionList(
    labels: List<String>,
    currentIndex: Int,
    focused: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = labels.size
    if (count == 0) return
    val line = remember { UnboundedSectionLine(currentIndex) }
    val target = line.moveTo(currentIndex, count)
    val position = remember { Animatable(target.toFloat()) }
    val reduced = reducedMotion()
    LaunchedEffect(target, reduced) {
        if (reduced) {
            position.snapTo(target.toFloat())
        } else {
            position.animateTo(target.toFloat(), tween(Tokens.sectionSlideMs, easing = Motion.argosyEase))
        }
    }
    val centreLine by remember { derivedStateOf { position.value.roundToInt() } }
    val window = remember(count, centreLine) { sectionWindow(count, centreLine, Tokens.sectionMaxReach) }
    val centreSlot = window.indexOfFirst { it.offset == 0 }
    val gap = Tokens.sectionGapDp.dp
    val faded = if (count > 1) Modifier.loopEdgeFade(Tokens.sectionFadeRatio) else Modifier

    Layout(
        modifier = modifier.then(faded).clipToBounds(),
        content = {
            window.forEach { slot ->
                key(centreLine + slot.offset) {
                    SectionLabel(
                        label = labels[slot.index],
                        current = slot.index == currentIndex,
                        focused = focused && slot.index == currentIndex,
                        onClick = { onSelect(slot.index) }
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val placeables = measurables.map {
            it.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
        }
        val lefts = sectionLefts(
            widths = placeables.map { it.width.toFloat() },
            centre = centreSlot,
            containerWidth = constraints.maxWidth.toFloat(),
            gap = gap.toPx()
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (lefts.isEmpty()) return@layout
            val fraction = position.value - centreLine
            val neighbour = (centreSlot + if (fraction >= 0f) 1 else -1).coerceIn(0, placeables.lastIndex)
            val step = kotlin.math.abs(
                lefts[neighbour] + placeables[neighbour].width / 2f -
                    (lefts[centreSlot] + placeables[centreSlot].width / 2f)
            )
            val shift = -fraction * step
            placeables.forEachIndexed { i, placeable ->
                placeable.placeRelative(
                    x = (lefts[i] + shift).roundToInt(),
                    y = (constraints.maxHeight - placeable.height) / 2
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(
    label: String,
    current: Boolean,
    focused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
    Text(
        text = label,
        style = LocalArgosyType.current.row,
        fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
        color = if (current) theme.textPrimary else theme.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .then(if (current && !focused) Modifier.background(restFill, shape) else Modifier)
            .argosyFocusIndicators(
                focused = focused,
                indicators = FocusIndicators.TabRow,
                onArt = true,
                shape = shape
            )
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Tokens.sectionLabelPadHDp.dp, vertical = Tokens.sectionLabelPadVDp.dp)
    )
}
