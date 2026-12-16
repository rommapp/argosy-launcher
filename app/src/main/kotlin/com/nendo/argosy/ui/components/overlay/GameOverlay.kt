package com.nendo.argosy.ui.components.overlay

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.roundToInt

private class PlacedGroups {
    val rects = mutableMapOf<OverlayGroup, GroupRect>()
    var geometry: OverlayGeometry? = null
    var reportedClearance: Map<NoticeCorner, Dp>? = null
    var reportedBounds: Map<OverlayGroup, GroupRect>? = null
}

/**
 * The in-game overlay's groups, each where [layout] places it. Draggable layouts report drops to
 * [onPlacementChange]; [onNoticeClearance] gets the notice offset per corner and [onGroupBounds]
 * each shown group's rect in this overlay's pixels.
 */
@Composable
fun GameOverlay(
    layout: GameOverlayLayout,
    readings: GameOverlayReadings,
    modifier: Modifier = Modifier,
    onPlacementChange: (OverlayGroup, OverlayGroupPlacement) -> Unit = { _, _ -> },
    onNoticeClearance: (Map<NoticeCorner, Dp>) -> Unit = {},
    onGroupBounds: (Map<OverlayGroup, GroupRect>) -> Unit = {}
) {
    if (!layout.enabled) {
        val cleared by rememberUpdatedState(onNoticeClearance)
        LaunchedEffect(Unit) { cleared(emptyMap()) }
        return
    }
    val readouts = statsReadouts(layout, readings)
    val meters = performanceMeters(layout, readings)
    val placed = remember { PlacedGroups() }
    val drags = remember { mutableStateOf(emptyMap<OverlayGroup, Offset>()) }
    var dragging by drags
    val currentLayout by rememberUpdatedState(layout)
    val placementChange by rememberUpdatedState(onPlacementChange)
    val clearanceChange by rememberUpdatedState(onNoticeClearance)
    val boundsChange by rememberUpdatedState(onGroupBounds)
    LaunchedEffect(layout.stats, layout.performance) { dragging = emptyMap() }

    fun dragModifier(group: OverlayGroup): Modifier = if (!layout.draggable) {
        Modifier
    } else {
        Modifier.pointerInput(group) {
            detectDragGestures(
                onDragEnd = {
                    val offset = dragging[group] ?: Offset.Zero
                    val rect = placed.rects[group]
                    val geometry = placed.geometry
                    val next = if (rect != null && geometry != null) {
                        val dropped = rect.movedTo(rect.x + offset.x.roundToInt(), rect.y + offset.y.roundToInt())
                        geometry.placementFor(dropped, ComponentDefaults.GameOverlay.snapDistanceDp.dp.roundToPx())
                    } else {
                        null
                    }
                    if (next == null || next == currentLayout.placement(group)) {
                        dragging = dragging - group
                    } else {
                        placementChange(group, next)
                    }
                },
                onDragCancel = { dragging = dragging - group }
            ) { change, amount ->
                change.consume()
                dragging = dragging + (group to ((dragging[group] ?: Offset.Zero) + amount))
            }
        }
    }

    Layout(
        modifier = modifier,
        content = {
            Box(Modifier.layoutId(OverlayGroup.STATS).then(dragModifier(OverlayGroup.STATS))) {
                StatsGroup(
                    readouts = readouts,
                    style = layout.style,
                    onStartSide = layout.stats.corner.isStart,
                    snapped = !layout.stats.floating,
                    outlined = layout.draggable
                )
            }
            Box(Modifier.layoutId(OverlayGroup.PERFORMANCE).then(dragModifier(OverlayGroup.PERFORMANCE))) {
                PerformanceGroup(
                    meters = meters,
                    style = layout.style,
                    onStartSide = layout.performance.corner.isStart,
                    snapped = !layout.performance.floating,
                    outlined = layout.draggable
                )
            }
        }
    ) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val stats = measurables.first { it.layoutId == OverlayGroup.STATS }.measure(loose)
        val performance = measurables.first { it.layoutId == OverlayGroup.PERFORMANCE }.measure(loose)
        val geometry = OverlayGeometry(
            screenWidth = constraints.maxWidth,
            screenHeight = constraints.maxHeight,
            marginPx = ComponentDefaults.GameOverlay.edgeMarginDp.dp.roundToPx(),
            rtl = layoutDirection == LayoutDirection.Rtl
        )
        val current = currentLayout
        val statsRect = stats.takeIf { it.width > 0 && it.height > 0 }
            ?.let { geometry.place(current.stats, it.width, it.height) }
        val performanceRect = performance.takeIf { it.width > 0 && it.height > 0 }?.let {
            val own = geometry.place(current.performance, it.width, it.height)
            if (statsRect == null) own else geometry.separate(statsRect, own, current.performance.corner, Dimens.spacingXs.roundToPx())
        }
        placed.geometry = geometry
        placed.rects.clear()
        statsRect?.let { placed.rects[OverlayGroup.STATS] = it }
        performanceRect?.let { placed.rects[OverlayGroup.PERFORMANCE] = it }
        val bounds = placed.rects.toMap()
        if (bounds != placed.reportedBounds) {
            placed.reportedBounds = bounds
            boundsChange(bounds)
        }

        val clearance = geometry.noticeClearance(
            listOfNotNull(
                statsRect?.let { current.stats.corner to it },
                performanceRect?.let { current.performance.corner to it }
            ),
            ComponentDefaults.GameOverlay.maxNoticeShiftRatio
        ).mapValues { (_, px) -> px.toDp() }
        if (clearance != placed.reportedClearance) {
            placed.reportedClearance = clearance
            clearanceChange(clearance)
        }

        layout(constraints.maxWidth, constraints.maxHeight) {
            statsRect?.let {
                val drag = dragging[OverlayGroup.STATS] ?: Offset.Zero
                stats.place(it.x + drag.x.roundToInt(), it.y + drag.y.roundToInt())
            }
            performanceRect?.let {
                val drag = dragging[OverlayGroup.PERFORMANCE] ?: Offset.Zero
                performance.place(it.x + drag.x.roundToInt(), it.y + drag.y.roundToInt())
            }
        }
    }
}
