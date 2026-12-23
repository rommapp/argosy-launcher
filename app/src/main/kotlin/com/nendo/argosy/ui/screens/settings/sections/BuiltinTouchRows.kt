package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.settings.BuiltinControlsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeSetTouchColouredFaceButtons
import com.nendo.argosy.ui.screens.settings.routeSetTouchEnabled
import com.nendo.argosy.ui.screens.settings.routeSetTouchFadeOnIdle
import com.nendo.argosy.ui.screens.settings.routeSetTouchGenesis6Button
import com.nendo.argosy.ui.screens.settings.routeSetTouchHaptic
import com.nendo.argosy.ui.screens.settings.routeSetTouchLockOrientation
import com.nendo.argosy.ui.screens.settings.routeSetTouchMirror180
import com.nendo.argosy.ui.screens.settings.routeSetTouchOpacityLandscape
import com.nendo.argosy.ui.screens.settings.routeSetTouchOpacityPortrait
import com.nendo.argosy.ui.screens.settings.routeSetTouchSizeScale
import com.nendo.argosy.ui.screens.settings.routeSetTouchSwapHanded
import com.nendo.argosy.ui.screens.settings.routeShowTouchLayoutEditor
import kotlin.math.roundToInt

private const val TOUCH_PERCENT_STEP = 5

internal fun builtinTouchRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "touchEnabled",
        labelRes = R.string.settings_touch_enabled_title,
        isOn = ::isTouchOn,
        change = ::routeSetTouchEnabled
    ),
    touchPercentRow(
        key = "touchOpacityLandscape",
        labelRes = R.string.settings_touch_opacity_landscape_title,
        range = 20..100,
        fraction = { it.touchOpacityLandscape },
        write = ::routeSetTouchOpacityLandscape
    ),
    touchPercentRow(
        key = "touchOpacityPortrait",
        labelRes = R.string.settings_touch_opacity_portrait_title,
        range = 50..100,
        fraction = { it.touchOpacityPortrait },
        write = ::routeSetTouchOpacityPortrait
    ),
    touchPercentRow(
        key = "touchSizeScale",
        labelRes = R.string.settings_touch_size_title,
        range = 70..140,
        fraction = { it.touchSizeScale },
        write = ::routeSetTouchSizeScale
    ),
    SettingsRow.Toggle(
        key = "touchHaptic",
        labelRes = R.string.settings_touch_haptic_title,
        isOn = { it.builtinControls.touchHaptic },
        change = ::routeSetTouchHaptic,
        visibleWhen = ::isTouchOn
    ),
    SettingsRow.Toggle(
        key = "touchFadeOnIdle",
        labelRes = R.string.settings_touch_fade_title,
        isOn = { it.builtinControls.touchFadeOnIdle },
        change = ::routeSetTouchFadeOnIdle,
        subtitle = { stringResource(R.string.settings_touch_fade_subtitle) },
        visibleWhen = ::isTouchOn
    ),
    SettingsRow.Toggle(
        key = "touchSwapHanded",
        labelRes = R.string.settings_touch_swap_handed_title,
        isOn = { it.builtinControls.touchSwapHanded },
        change = ::routeSetTouchSwapHanded,
        visibleWhen = ::isTouchOn
    ),
    SettingsRow.Toggle(
        key = "touchLockOrientation",
        labelRes = R.string.settings_touch_lock_orientation_title,
        isOn = { it.builtinControls.touchLockOrientation },
        change = ::routeSetTouchLockOrientation
    ),
    SettingsRow.Toggle(
        key = "touchMirror180",
        labelRes = R.string.settings_touch_mirror_title,
        isOn = { it.builtinControls.touchMirror180 },
        change = ::routeSetTouchMirror180,
        subtitle = { stringResource(R.string.settings_touch_mirror_subtitle) },
        visibleWhen = ::isTouchOn
    ),
    SettingsRow.Toggle(
        key = "touchColouredFaceButtons",
        labelRes = R.string.settings_touch_coloured_faces_title,
        isOn = { it.builtinControls.touchColouredFaceButtons },
        change = ::routeSetTouchColouredFaceButtons,
        visibleWhen = ::isTouchOn
    ),
    SettingsRow.Toggle(
        key = "touchGenesis6Button",
        labelRes = R.string.settings_touch_genesis6_title,
        isOn = { it.builtinControls.touchGenesis6Button },
        change = ::routeSetTouchGenesis6Button
    ),
    SettingsRow.Link(
        key = "touchCustomizeLayouts",
        labelRes = R.string.settings_touch_customize_title,
        icon = Icons.Default.Gamepad,
        open = ::routeShowTouchLayoutEditor,
        focusesOnTap = false,
        visibleWhen = ::isTouchOn
    )
)

private fun isTouchOn(state: SettingsUiState): Boolean = state.builtinControls.touchEnabled

private fun touchPercentRow(
    key: String,
    @StringRes labelRes: Int,
    range: IntRange,
    fraction: (BuiltinControlsState) -> Float,
    write: (SettingsViewModel, Float) -> Unit
): SettingsRow {
    fun percent(state: SettingsUiState): Int = (fraction(state.builtinControls) * 100).roundToInt()

    return SettingsRow.Slider(
        key = key,
        labelRes = labelRes,
        value = ::percent,
        range = range,
        stepSize = TOUCH_PERCENT_STEP,
        change = { vm, delta -> write(vm, (percent(vm.uiState.value) + delta).coerceIn(range) / 100f) },
        valueLabel = { context, state -> percentLabel(context, percent(state)) },
        boundarySound = true,
        visibleWhen = ::isTouchOn
    )
}
