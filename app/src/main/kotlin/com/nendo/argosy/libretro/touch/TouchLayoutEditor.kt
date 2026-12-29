package com.nendo.argosy.libretro.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.touchButtonIcon
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens.Domain.TouchControls as TouchColors
import com.nendo.argosy.ui.theme.generated.ComponentDefaults.TouchControls

/**
 * The controls of [draft] on a stage of [stage] size, to drag, pinch and double tap. [mirrored] draws
 * them, and reads them back, on the opposite side from where the layout stores them.
 */
@Composable
fun TouchLayoutEditor(
    draft: TouchLayoutDraft,
    spec: TouchLayoutSpec,
    stage: TouchStage,
    mirrored: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val layout = draft.layout
    val controls = remember(layout, spec, stage, mirrored) {
        layoutTouchControls(spec, layout.applyHandedness(mirrored), stage)
    }
    val grip = remember(layout, stage, controls, density) {
        TouchEditorGrip(stage, controls, density) { storedScale(layout, it, stage.sizeScale) }
    }
    val currentGrip by rememberUpdatedState(grip)
    val place: (TouchControl, GroupPlacement) -> Unit = { control, placement ->
        draft.place(control, if (mirrored) placement.mirrored() else placement)
    }
    val currentPlace by rememberUpdatedState(place)
    SideEffect { draft.stage = stage }

    Box(
        modifier = modifier
            .size(stage.size)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        event.changes.forEach { if (!it.isConsumed) it.consume() }
                    }
                }
            }
            .pointerInput(Unit) {
                detectControlTransforms({ currentGrip }) { control, placement -> currentPlace(control, placement) }
            }
    ) {
        controls.forEach { control ->
            key(control.key) {
                ControlHandle(
                    control = control,
                    selected = control.hotkey != null && control.hotkey == draft.selectedHotkey,
                    onTap = { draft.select(control.hotkey) },
                    onDoubleTap = { place(control, grip.placementOf(control).copy(disabled = !control.disabled)) }
                )
            }
        }
    }
}

@Composable
private fun ControlHandle(
    control: TouchControl,
    selected: Boolean,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val accent = LocalArgosyTheme.current.accent
    Box(
        modifier = Modifier
            .offset(control.offset.x, control.offset.y)
            .size(control.size)
            .background(handleFill(control))
            .drawBehind {
                drawHandleFrame(control.disabled)
                if (selected) {
                    drawRect(color = accent, style = Stroke(width = TouchControls.editorSelectedEdgeDp.dp.toPx()))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnTap() }, onDoubleTap = { currentOnDoubleTap() })
            },
        contentAlignment = Alignment.Center
    ) {
        HandleMark(control)
    }
}

private fun handleFill(control: TouchControl): Color = when {
    control.disabled -> TouchColors.editorDisabledFill
    control.slot != null -> control.slot.tint ?: TouchColors.buttonFill
    control.hotkey != null -> TouchColors.buttonFill
    else -> TouchColors.editorPad
}

private fun handleAlpha(disabled: Boolean): Float = if (disabled) TouchControls.editorDisabledAlpha else 1f

private fun DrawScope.drawHandleFrame(disabled: Boolean) {
    drawRect(color = TouchColors.buttonEdge.copy(alpha = handleAlpha(disabled)), style = Stroke(width = 2f))
    if (!disabled) return
    val near = 4f
    val far = Size(size.width - near, size.height - near)
    drawLine(TouchColors.editorDisabledMark, Offset(near, near), Offset(far.width, far.height), strokeWidth = 3f)
    drawLine(TouchColors.editorDisabledMark, Offset(far.width, near), Offset(near, far.height), strokeWidth = 3f)
}

@Composable
private fun HandleMark(control: TouchControl) {
    val tint = Color.White.copy(alpha = handleAlpha(control.disabled))
    val hotkey = control.hotkey
    if (hotkey != null) {
        Icon(
            imageVector = hotkey.touchButtonIcon,
            contentDescription = stringResource(hotkey.labelRes),
            tint = tint,
            modifier = Modifier.size(control.size * TouchControls.hotkeyIconRatio)
        )
        return
    }
    val label = when (control.kind) {
        TouchControlKind.DPAD -> R.string.ingame_touch_editor_dpad_widget_label
        TouchControlKind.LEFT_STICK -> R.string.ingame_touch_editor_left_stick_widget_label
        TouchControlKind.RIGHT_STICK -> R.string.ingame_touch_editor_right_stick_widget_label
        else -> control.slot?.label ?: return
    }
    Text(
        text = stringResource(label),
        color = tint,
        style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.Bold)
    )
}
