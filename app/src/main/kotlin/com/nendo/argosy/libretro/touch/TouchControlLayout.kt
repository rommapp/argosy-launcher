package com.nendo.argosy.libretro.touch

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults.TouchControls
import kotlin.math.absoluteValue
import kotlin.math.hypot

/**
 * The part of the screen touch controls are laid out in, and the player's Button Size setting.
 */
data class TouchStage(val size: DpSize, val sizeScale: Float = 1f)

enum class TouchControlKind { LEFT_STICK, DPAD, RIGHT_STICK, SHOULDER, FACE, SYSTEM, HOTKEY }

/**
 * One touch control as it sits on a [TouchStage]. [moved] is true for a button the player has placed
 * away from its group. A button carries its [slot] and a hotkey button its [hotkey].
 */
data class TouchControl(
    val key: String,
    val kind: TouchControlKind,
    val offset: DpOffset,
    val size: DpSize,
    val disabled: Boolean,
    val moved: Boolean = false,
    val slot: TouchSlot? = null,
    val hotkey: HotkeyAction? = null
) {
    val centerX: Dp get() = offset.x + size.width / 2
    val centerY: Dp get() = offset.y + size.height / 2
}

/**
 * Every control [layout] puts on [stage], disabled ones included, at the size and place the game
 * shows it. A later control draws over an earlier one.
 */
fun layoutTouchControls(spec: TouchLayoutSpec, layout: ResolvedLayout, stage: TouchStage): List<TouchControl> {
    val pads = listOfNotNull(
        padControl(TouchControlKind.LEFT_STICK, layout.get(GroupId.LEFT_ANALOG), stage),
        padControl(TouchControlKind.DPAD, layout.get(GroupId.DPAD), stage),
        padControl(TouchControlKind.RIGHT_STICK, layout.get(GroupId.RIGHT_ANALOG), stage)
    )
    val hotkeys = spec.hotkeys.mapNotNull { action ->
        layout.hotkeys[action]?.let { hotkeyControl(action, it, stage) }
    }
    return pads + shoulderControls(spec, layout, stage) + faceControls(spec, layout, stage) +
        systemControls(spec, layout, stage) + hotkeys
}

/**
 * The place on [stage] where a new button covers the least of the controls [layout] already shows.
 */
fun freeHotkeyPlacement(spec: TouchLayoutSpec, layout: ResolvedLayout, stage: TouchStage): GroupPlacement {
    val taken = layoutTouchControls(spec, layout, stage)
    return FREE_ROWS
        .flatMap { y -> FREE_COLUMNS.map { x -> GroupPlacement(x, y) } }
        .minBy { spot ->
            val button = hotkeyControl(HotkeyAction.IN_GAME_MENU, spot, stage)
            taken.fold(0f) { covered, control -> covered + control.sharedArea(button) }
        }
}

private val FREE_ROWS = listOf(0.12f, 0.24f, 0.76f, 0.88f, 0.36f, 0.64f)
private val FREE_COLUMNS = listOf(0.5f, 0.4f, 0.6f, 0.3f, 0.7f, 0.2f, 0.8f)

internal fun TouchControl.sharedArea(other: TouchControl): Float {
    val width = min(offset.x + size.width, other.offset.x + other.size.width) - max(offset.x, other.offset.x)
    val height = min(offset.y + size.height, other.offset.y + other.size.height) - max(offset.y, other.offset.y)
    return if (width > 0.dp && height > 0.dp) width.value * height.value else 0f
}

private fun TouchStage.offsetFor(placement: GroupPlacement, control: DpSize): DpOffset {
    val edge = TouchControls.edgeInsetDp.dp
    return DpOffset(
        x = (size.width * placement.anchorX - control.width / 2)
            .coerceIn(edge, (size.width - control.width - edge).coerceAtLeast(edge)),
        y = (size.height * placement.anchorY - control.height / 2)
            .coerceIn(edge, (size.height - control.height - edge).coerceAtLeast(edge))
    )
}

private fun padControl(kind: TouchControlKind, placement: GroupPlacement?, stage: TouchStage): TouchControl? {
    if (placement == null) return null
    val base = if (kind == TouchControlKind.DPAD) TouchControls.dpadDp else TouchControls.stickDp
    return singleControl(kind.name, kind, placement, base.dp, stage)
}

private fun hotkeyControl(action: HotkeyAction, placement: GroupPlacement, stage: TouchStage): TouchControl =
    singleControl(action.name, TouchControlKind.HOTKEY, placement, TouchControls.hotkeyButtonDp.dp, stage)
        .copy(hotkey = action)

private fun singleControl(
    key: String,
    kind: TouchControlKind,
    placement: GroupPlacement,
    base: Dp,
    stage: TouchStage
): TouchControl {
    val side = base * placement.scale * stage.sizeScale
    val size = DpSize(side, side)
    return TouchControl(key, kind, stage.offsetFor(placement, size), size, placement.disabled)
}

private class ButtonGroup(
    val kind: TouchControlKind,
    val keyPrefix: String,
    val slots: List<TouchSlot>,
    val button: DpSize,
    val placement: GroupPlacement
) {
    fun controls(layout: ResolvedLayout, stage: TouchStage, resting: List<DpOffset>): List<TouchControl> =
        slots.zip(resting).mapIndexed { index, (slot, restingOffset) ->
            val key = "${keyPrefix}_$index"
            val override = layout.getButton(key)
            val size = button * (override?.scale ?: 1f)
            TouchControl(
                key = key,
                kind = kind,
                offset = override?.let { stage.offsetFor(it, size) } ?: restingOffset,
                size = size,
                disabled = placement.disabled || override?.disabled == true,
                moved = override != null,
                slot = slot
            )
        }
}

private fun faceControls(spec: TouchLayoutSpec, layout: ResolvedLayout, stage: TouchStage): List<TouchControl> {
    val placement = layout.get(GroupId.FACE) ?: return emptyList()
    val cells = faceCells(spec.face, spec.faceSlots.size)
    val columns = cells.maxOfOrNull { it.first } ?: 0
    val rows = cells.maxOfOrNull { it.second } ?: 0
    val baseWidth = TouchControls.faceButtonDp.dp * (columns + 1) + TouchControls.faceGapDp.dp * columns
    val room = stage.size.width - TouchControls.edgeInsetDp.dp * 2
    val scale = (stage.sizeScale * placement.scale).coerceAtMost(room / baseWidth)
    val side = TouchControls.faceButtonDp.dp * scale
    val step = side + TouchControls.faceGapDp.dp * scale
    val group = DpSize(width = step * columns + side, height = step * rows + side)
    val origin = stage.offsetFor(placement, group)
    return ButtonGroup(TouchControlKind.FACE, "face", spec.faceSlots, DpSize(side, side), placement)
        .controls(layout, stage, cells.map { (column, row) -> origin + DpOffset(step * column, step * row) })
}

private fun faceCells(shape: FaceShape, count: Int): List<Pair<Int, Int>> = when (shape) {
    FaceShape.Diamond4 -> listOf(0 to 1, 1 to 0, 1 to 2, 2 to 1).take(count)
    FaceShape.Stack2x3 -> List(count) { it % 3 to it / 3 }
    FaceShape.Row6 -> List(count) { it % 6 to 0 }
    FaceShape.Single,
    FaceShape.HorizontalPair,
    FaceShape.HorizontalTrio,
    FaceShape.Row4,
    FaceShape.NbuttonCluster -> List(count) { it to 0 }
}

private fun shoulderControls(spec: TouchLayoutSpec, layout: ResolvedLayout, stage: TouchStage): List<TouchControl> {
    val placement = layout.get(GroupId.SHOULDERS) ?: return emptyList()
    val scale = stage.sizeScale * placement.scale
    val side = TouchControls.shoulderButtonDp.dp * scale
    val step = side + TouchControls.shoulderGapDp.dp * scale
    val left = TouchControls.shoulderInsetDp.dp
    val right = stage.size.width - left - side
    val top = stage.offsetFor(placement, DpSize(side, side)).y
    val resting = when (spec.shoulders) {
        ShoulderShape.None -> emptyList()
        ShoulderShape.TopPair -> listOf(DpOffset(left, top), DpOffset(right, top))
        ShoulderShape.FourCorners -> listOf(
            DpOffset(left + step, top),
            DpOffset(left, top),
            DpOffset(right - step, top),
            DpOffset(right, top)
        )
        ShoulderShape.TopPairPlusZ -> listOf(
            DpOffset(left, top),
            DpOffset(right, top),
            DpOffset(right, top + step)
        )
    }
    return ButtonGroup(TouchControlKind.SHOULDER, "shoulder", spec.shoulderSlots, DpSize(side, side), placement)
        .controls(layout, stage, resting)
}

private fun systemControls(spec: TouchLayoutSpec, layout: ResolvedLayout, stage: TouchStage): List<TouchControl> {
    val placement = layout.get(GroupId.SYSTEM) ?: return emptyList()
    if (spec.system.isEmpty()) return emptyList()
    val scale = stage.sizeScale * placement.scale
    val button = DpSize(TouchControls.systemButtonWidthDp.dp, TouchControls.systemButtonHeightDp.dp) * scale
    val gap = TouchControls.systemGapDp.dp * scale
    val step = button.width + gap
    val origin = stage.offsetFor(placement, DpSize(step * spec.system.size - gap, button.height))
    return ButtonGroup(TouchControlKind.SYSTEM, "system", spec.system, button, placement)
        .controls(layout, stage, List(spec.system.size) { origin + DpOffset(step * it, 0.dp) })
}

/**
 * The fill of a button that has a color of its own. The third shoulder button of a layout with one is
 * tinted, to tell it from the button above it.
 */
fun buttonTint(spec: TouchLayoutSpec, control: TouchControl): Color? =
    control.slot?.tint ?: ColorTokens.Domain.TouchControls.triggerButton
        .takeIf { spec.shoulders == ShoulderShape.TopPairPlusZ && control.key == Z_BUTTON_KEY }

private const val Z_BUTTON_KEY = "shoulder_2"

private val TouchControl.cornerRadius: Dp
    get() = if (kind == TouchControlKind.DPAD) 0.dp else min(size.width, size.height) / 2

internal fun TouchControl.gapTo(other: TouchControl): Float {
    val radii = cornerRadius + other.cornerRadius
    val acrossX = (centerX - other.centerX).value.absoluteValue - ((size.width + other.size.width) / 2 - radii).value
    val acrossY = (centerY - other.centerY).value.absoluteValue - ((size.height + other.size.height) / 2 - radii).value
    return hypot(acrossX.coerceAtLeast(0f), acrossY.coerceAtLeast(0f)) - radii.value
}

/**
 * The area of each of [controls] that answers to touch, by key. A small control answers up to the
 * least touch size, but never over another control.
 */
fun touchAreasOf(controls: List<TouchControl>): Map<String, TouchZone> = controls.associate { control ->
    val least = TouchControls.minTouchDp.dp
    val growX = ((least - control.size.width) / 2).coerceAtLeast(0.dp)
    val growY = ((least - control.size.height) / 2).coerceAtLeast(0.dp)
    val reach = hypot(growX.value, growY.value)
    val room = controls.filter { it.key != control.key }.minOfOrNull(control::gapTo) ?: reach
    val share = if (reach > 0f) (room / reach).coerceIn(0f, 1f) else 0f
    control.key to TouchZone(
        offset = control.offset - DpOffset(growX * share, growY * share),
        size = DpSize(control.size.width + growX * share * 2, control.size.height + growY * share * 2)
    )
}

/**
 * A part of the stage that answers to touch, rounded at both ends like the button in it.
 */
data class TouchZone(val offset: DpOffset, val size: DpSize) {

    operator fun contains(point: DpOffset): Boolean {
        val radius = min(size.width, size.height) / 2
        val fromCenterX = (point.x - offset.x - size.width / 2).value.absoluteValue
        val fromCenterY = (point.y - offset.y - size.height / 2).value.absoluteValue
        return hypot(
            (fromCenterX - (size.width / 2 - radius).value).coerceAtLeast(0f),
            (fromCenterY - (size.height / 2 - radius).value).coerceAtLeast(0f)
        ) <= radius.value
    }
}
