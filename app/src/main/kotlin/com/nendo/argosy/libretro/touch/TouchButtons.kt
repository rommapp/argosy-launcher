package com.nendo.argosy.libretro.touch

import android.view.KeyEvent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.sp
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.touchButtonIcon
import com.nendo.argosy.ui.theme.generated.ColorTokens.Domain.TouchControls as TouchColors
import com.nendo.argosy.ui.theme.generated.ComponentDefaults.TouchControls
import kotlin.math.min

internal fun touchCatchers(buttons: List<TouchControl>): List<TouchZone> {
    val (alone, grouped) = buttons.partition { it.moved || it.kind == TouchControlKind.SHOULDER }
    val spans = grouped.groupBy { it.kind }.map { (kind, members) ->
        val areas = members.map(::touchAreaOf)
        val left = areas.minOf { it.offset.x }
        val top = areas.minOf { it.offset.y }
        val right = areas.maxOf { it.offset.x + it.size.width }
        val bottom = areas.maxOf { it.offset.y + it.size.height }
        TouchZone(kind.name, DpOffset(left, top), DpSize(right - left, bottom - top))
    }
    return spans + alone.map(::touchAreaOf)
}

private fun Density.boundsOf(zone: TouchZone): Rect = Rect(
    offset = Offset(zone.offset.x.toPx(), zone.offset.y.toPx()),
    size = Size(zone.size.width.toPx(), zone.size.height.toPx())
)

@Composable
internal fun TouchGameButtons(
    spec: TouchLayoutSpec,
    buttons: List<TouchControl>,
    fireHaptic: () -> Unit,
    onKey: (action: Int, keyCode: Int) -> Unit
) {
    val density = LocalDensity.current
    val pressedKeys = remember { mutableStateMapOf<String, Unit>() }
    val currentHaptic by rememberUpdatedState(fireHaptic)
    val currentOnKey by rememberUpdatedState(onKey)
    val tracker = remember(buttons, density) {
        val keyCodes = buttons.associate { it.key to (it.slot?.androidKeyCode ?: KeyEvent.KEYCODE_UNKNOWN) }
        TouchButtonTracker(
            zones = buttons.asReversed().map { it.key to density.boundsOf(touchAreaOf(it)) },
            onPress = { key ->
                pressedKeys[key] = Unit
                currentHaptic()
                currentOnKey(KeyEvent.ACTION_DOWN, keyCodes.getValue(key))
            },
            onRelease = { key ->
                pressedKeys.remove(key)
                currentOnKey(KeyEvent.ACTION_UP, keyCodes.getValue(key))
            }
        )
    }

    buttons.forEach { button ->
        TouchButtonFace(button, buttonTint(spec, button), pressedKeys.containsKey(button.key))
    }
    remember(buttons) { touchCatchers(buttons) }.forEach { area ->
        Box(
            modifier = Modifier
                .offset(area.offset.x, area.offset.y)
                .size(area.size)
                .pointerInput(tracker, area) {
                    val origin = boundsOf(area).topLeft
                    try {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Main).changes.forEach { change ->
                                    val position = change.position + origin
                                    if (tracker.update(change.id.value, position, change.pressed)) change.consume()
                                }
                            }
                        }
                    } finally {
                        tracker.releaseAll()
                    }
                }
        )
    }
}

@Composable
private fun TouchButtonFace(button: TouchControl, tint: Color?, pressed: Boolean) {
    val label = button.slot?.let { stringResource(it.label) } ?: return
    val measurer = rememberTextMeasurer()
    Box(
        modifier = Modifier
            .offset(button.offset.x, button.offset.y)
            .size(button.size)
            .drawBehind {
                val isPill = drawButtonFace(tint, pressed)
                val text = measurer.fitLabel(label, this, isPill)
                drawText(
                    textLayoutResult = text,
                    topLeft = Offset(
                        (size.width - text.size.width) / 2f,
                        (size.height - text.size.height) / 2f
                    )
                )
            }
    )
}

private fun DrawScope.drawButtonFace(tint: Color?, pressed: Boolean): Boolean {
    val fill = if (pressed) (tint ?: TouchColors.buttonPressed).copy(alpha = 0.95f) else tint ?: TouchColors.buttonFill
    val isPill = size.width > size.height * 1.3f
    if (isPill) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = fill, cornerRadius = corner)
        drawRoundRect(
            color = TouchColors.buttonEdge,
            topLeft = Offset(1.5f, 1.5f),
            size = Size(size.width - 3f, size.height - 3f),
            cornerRadius = corner,
            style = Stroke(width = 3f)
        )
    } else {
        val radius = min(size.width, size.height) / 2f
        drawCircle(color = fill, radius = radius)
        drawCircle(color = TouchColors.buttonEdge, radius = radius - 1.5f, style = Stroke(width = 3f))
    }
    return isPill
}

private fun TextMeasurer.fitLabel(label: String, scope: DrawScope, isPill: Boolean): TextLayoutResult {
    val maxWidth = scope.size.width - 12f
    val maxHeight = scope.size.height - 8f
    var fontSp = scope.size.height / scope.density * if (isPill) 0.55f else 0.42f
    var text = measureLabel(label, fontSp)
    repeat(10) {
        if (fontSp <= 7f || (text.size.width <= maxWidth && text.size.height <= maxHeight)) return text
        fontSp *= 0.85f
        text = measureLabel(label, fontSp)
    }
    return text
}

private fun TextMeasurer.measureLabel(label: String, fontSp: Float): TextLayoutResult = measure(
    text = label,
    style = TextStyle(color = TouchColors.buttonEdge, fontSize = fontSp.sp, fontWeight = FontWeight.Bold)
)

@Composable
internal fun TouchHotkeyButton(
    button: TouchControl,
    fireHaptic: () -> Unit,
    onHotkey: (action: HotkeyAction, pressed: Boolean) -> Unit
) {
    val action = button.hotkey ?: return
    var pressed by remember { mutableStateOf(false) }
    val currentHaptic by rememberUpdatedState(fireHaptic)
    val currentOnHotkey by rememberUpdatedState(onHotkey)
    val area = touchAreaOf(button)
    Box(
        modifier = Modifier
            .offset(area.offset.x, area.offset.y)
            .size(area.size)
            .pointerInput(action) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    currentHaptic()
                    currentOnHotkey(action, true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        pressed = false
                        currentOnHotkey(action, false)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        TouchHotkeyFace(action, button.size, pressed)
    }
}

@Composable
private fun TouchHotkeyFace(action: HotkeyAction, size: DpSize, pressed: Boolean) {
    Box(
        modifier = Modifier
            .size(size)
            .drawBehind { drawButtonFace(tint = null, pressed = pressed) },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = action.touchButtonIcon,
            contentDescription = stringResource(action.labelRes),
            tint = TouchColors.buttonEdge,
            modifier = Modifier.size(size * TouchControls.hotkeyIconRatio)
        )
    }
}
