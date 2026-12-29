package com.nendo.argosy.libretro.touch

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults.TouchControls
import kotlin.math.abs
import kotlin.math.max

internal fun storedScale(layout: ResolvedLayout, control: TouchControl): Float =
    when (control.kind) {
        TouchControlKind.DPAD -> layout.get(GroupId.DPAD)?.scale
        TouchControlKind.LEFT_STICK -> layout.get(GroupId.LEFT_ANALOG)?.scale
        TouchControlKind.RIGHT_STICK -> layout.get(GroupId.RIGHT_ANALOG)?.scale
        TouchControlKind.HOTKEY -> layout.hotkeys[control.hotkey]?.scale
        TouchControlKind.FACE, TouchControlKind.SHOULDER, TouchControlKind.SYSTEM ->
            layout.getButton(control.key)?.scale
    } ?: 1f

internal class TouchEditorGrip(
    stage: TouchStage,
    private val controls: List<TouchControl>,
    private val density: Density,
    private val scaleOf: (TouchControl) -> Float
) {
    private val area = with(density) { Size(stage.size.width.toPx(), stage.size.height.toPx()) }

    fun controlAt(position: Offset): TouchControl? {
        val least = with(density) { TouchControls.minTouchDp.dp.toPx() }
        return controls.lastOrNull { handleOf(it).contains(position) } ?: controls.lastOrNull { control ->
            val handle = handleOf(control)
            Rect(
                center = handle.center,
                radius = max(max(handle.width, handle.height), least) / 2f
            ).contains(position)
        }
    }

    private fun handleOf(control: TouchControl): Rect = with(density) {
        Rect(
            Offset(control.offset.x.toPx(), control.offset.y.toPx()),
            Size(control.size.width.toPx(), control.size.height.toPx())
        )
    }

    fun placementOf(control: TouchControl): GroupPlacement = placementAfter(control, Offset.Zero, 1f)

    /**
     * The placement of [control] dragged by [pan] and pinched by [zoom] since the finger landed. It
     * lines up with the middle of the stage, or of another control, when it is close to one.
     */
    fun placementAfter(control: TouchControl, pan: Offset, zoom: Float): GroupPlacement {
        val from = scaleOf(control)
        val scale = if (zoom == 1f) {
            from
        } else {
            (from * zoom).coerceIn(TouchControls.minPinchScale, TouchControls.maxPinchScale)
        }
        val target = centerOf(control) + pan
        val center = if (pan == Offset.Zero) target else snapped(control, target)
        val half = with(density) {
            Size(control.size.width.toPx(), control.size.height.toPx()) * (scale / from / 2f)
        }
        val edge = with(density) { TouchControls.edgeInsetDp.dp.toPx() }
        return GroupPlacement(
            anchorX = center.x.coerceIn(insideEdges(area.width, half.width + edge)) / area.width,
            anchorY = center.y.coerceIn(insideEdges(area.height, half.height + edge)) / area.height,
            scale = scale,
            disabled = control.disabled
        )
    }

    private fun centerOf(control: TouchControl): Offset =
        with(density) { Offset(control.centerX.toPx(), control.centerY.toPx()) }

    private fun snapped(control: TouchControl, target: Offset): Offset {
        val others = controls.filterNot { it.key == control.key }.map(::centerOf)
        val reach = with(density) { TouchControls.snapDistanceDp.dp.toPx() }
        return Offset(
            x = snapAxis(target.x, others.map { it.x } + area.width / 2f, reach),
            y = snapAxis(target.y, others.map { it.y } + area.height / 2f, reach)
        )
    }

    private fun insideEdges(length: Float, inset: Float): ClosedFloatingPointRange<Float> =
        inset.coerceAtMost(length / 2f)..(length - inset).coerceAtLeast(length / 2f)

    private fun snapAxis(value: Float, guides: List<Float>, reach: Float): Float =
        guides.filter { abs(it - value) < reach }.minByOrNull { abs(it - value) } ?: value
}

internal suspend fun PointerInputScope.detectControlTransforms(
    grip: () -> TouchEditorGrip,
    onPlace: (TouchControl, GroupPlacement) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val held = grip()
        val control = held.controlAt(down.position) ?: return@awaitEachGesture
        var pan = Offset.Zero
        var zoom = 1f
        var started = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } > 1) zoom *= event.calculateZoom() else pan += event.calculatePan()
            if (!started) {
                val pinch = abs(1f - zoom) * event.calculateCentroidSize(useCurrent = false)
                started = pan.getDistance() > viewConfiguration.touchSlop || pinch > viewConfiguration.touchSlop
            }
            if (started) {
                onPlace(control, held.placementAfter(control, pan, zoom))
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}
