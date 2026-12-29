package com.nendo.argosy.libretro.touch

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.swordfish.libretrodroid.GLRetroView

/**
 * Where the presses on the touch controls go. Sticks and the d-pad report to [onMotion], with the
 * motion source of [GLRetroView] they stand for.
 */
class TouchControlActions(
    val onKey: (action: Int, keyCode: Int) -> Unit,
    val onHotkey: (action: HotkeyAction, pressed: Boolean) -> Unit,
    val onMotion: (source: Int, x: Float, y: Float) -> Unit
)

@Composable
fun OnScreenControls(
    spec: TouchLayoutSpec,
    layout: ResolvedLayout,
    sizeScale: Float,
    haptic: Boolean,
    actions: TouchControlActions,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val vibrator = remember { findVibrator(context) }
    val fireHaptic: () -> Unit = remember(haptic) {
        { if (haptic) vibrateClick(vibrator) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stage = TouchStage(DpSize(maxWidth, maxHeight), sizeScale)
        val controls = remember(spec, layout, stage) {
            layoutTouchControls(spec, layout, stage).filterNot { it.disabled }
        }
        val areas = remember(controls) { touchAreasOf(controls) }
        controls.forEach { control ->
            spec.motionSourceOf(control.kind)?.let { source ->
                key(control.key) {
                    val onMotion: (Float, Float) -> Unit = { x, y -> actions.onMotion(source, x, y) }
                    if (control.kind == TouchControlKind.DPAD) {
                        TouchDpad(control, onMotion, fireHaptic)
                    } else {
                        TouchStick(control, onMotion)
                    }
                }
            }
        }
        TouchGameButtons(
            spec = spec,
            buttons = remember(controls) { controls.filter { it.slot != null } },
            areas = areas,
            fireHaptic = fireHaptic,
            onKey = actions.onKey
        )
        controls.filter { it.hotkey != null }.forEach { control ->
            key(control.key) {
                TouchHotkeyButton(control, areas.getValue(control.key), fireHaptic, actions.onHotkey)
            }
        }
    }
}

private fun TouchLayoutSpec.motionSourceOf(kind: TouchControlKind): Int? = when (kind) {
    TouchControlKind.LEFT_STICK -> GLRetroView.MOTION_SOURCE_ANALOG_LEFT
    TouchControlKind.RIGHT_STICK -> GLRetroView.MOTION_SOURCE_ANALOG_RIGHT
    TouchControlKind.DPAD ->
        if (dpad == DpadStyle.AnalogOnly) GLRetroView.MOTION_SOURCE_ANALOG_LEFT else GLRetroView.MOTION_SOURCE_DPAD
    else -> null
}

private fun findVibrator(context: Context): Vibrator? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
}

private fun vibrateClick(vibrator: Vibrator?) {
    val v = vibrator ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        v.vibrate(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        v.vibrate(10)
    }
}
