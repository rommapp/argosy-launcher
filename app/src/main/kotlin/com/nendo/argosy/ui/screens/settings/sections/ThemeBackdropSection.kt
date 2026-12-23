package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.BackdropEdgeStyle
import com.nendo.argosy.data.preferences.BackdropMotion
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BackdropVertexIcon
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.DIRECTION_STEP_FINE_DEGREES
import com.nendo.argosy.ui.components.DirectionRingModal
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.pickerTokenFor
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.backdrop.drawsLattice
import kotlin.math.roundToInt

private const val DRIFT_ANGLE_KEY = "backdropDriftAngle"

internal val themeBackdropSettings = SettingsSectionList(
    spacedGroups = true,
    groups = listOf(
        SettingsGroup(
            key = "pattern",
            titleRes = R.string.settings_backdrop_section_pattern,
            items = listOf(
                SettingsRow.Toggle(
                    key = "backdropEnabled",
                    labelRes = R.string.settings_backdrop_enabled_title,
                    isOn = { it.backdrop.enabled },
                    change = { vm, on -> vm.displayDelegate.setBackdropEnabled(vm.viewModelScope, on) },
                    subtitle = { stringResource(R.string.settings_backdrop_enabled_subtitle) }
                ),
                SettingsRow.ListChoice(
                    key = "backdropPreset",
                    labelRes = R.string.settings_backdrop_preset_title,
                    options = { BackdropPreset.entries },
                    optionLabel = resourceLabel(::backdropPresetLabelRes),
                    current = { it.backdrop.preset },
                    step = { vm, places -> vm.displayDelegate.cycleBackdropPreset(vm.viewModelScope, places) },
                    select = { vm, preset -> vm.displayDelegate.setBackdropPreset(vm.viewModelScope, preset) },
                    visibleWhen = { it.backdrop.enabled }
                ),
                SettingsRow.Slider(
                    key = "backdropDensity",
                    labelRes = R.string.settings_backdrop_density_title,
                    value = { it.backdrop.cellSize },
                    range = DisplaySettingsDelegate.CELL_SIZE_MIN..DisplaySettingsDelegate.CELL_SIZE_MAX,
                    stepSize = DisplaySettingsDelegate.CELL_SIZE_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustBackdropCellSize(vm.viewModelScope, delta) },
                    suffix = "dp",
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Slider(
                    key = "backdropScatter",
                    labelRes = R.string.settings_backdrop_scatter_title,
                    value = { it.backdrop.scatter },
                    range = 0..200,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustBackdropScatter(vm.viewModelScope, delta) },
                    suffix = "%",
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Slider(
                    key = "backdropScaleJitter",
                    labelRes = R.string.settings_backdrop_scale_jitter_title,
                    value = { it.backdrop.scaleJitter },
                    range = 0..200,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustBackdropScaleJitter(vm.viewModelScope, delta) },
                    suffix = "%",
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Slider(
                    key = "backdropStrength",
                    labelRes = R.string.settings_backdrop_strength_title,
                    value = { it.backdrop.strength },
                    range = 10..100,
                    stepSize = SettingsInputHandler.SLIDER_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustBackdropStrength(vm.viewModelScope, delta) },
                    suffix = "%",
                    visibleWhen = { it.backdrop.enabled }
                ),
                SettingsRow.Action(
                    key = "backdropReshuffle",
                    labelRes = R.string.settings_backdrop_reshuffle_title,
                    icon = Icons.Outlined.Shuffle,
                    perform = { vm -> vm.displayDelegate.reshuffleBackdropSeed(vm.viewModelScope) },
                    visibleWhen = { it.backdrop.shapesLattice }
                )
            )
        ),
        SettingsGroup(
            key = "layers",
            titleRes = R.string.settings_backdrop_section_layers,
            items = listOf(
                SettingsRow.ListChoice(
                    key = "backdropEdgeLines",
                    labelRes = R.string.settings_backdrop_edge_title,
                    options = { BackdropEdgeStyle.entries },
                    optionLabel = resourceLabel(::backdropEdgeStyleLabelRes),
                    current = { it.backdrop.edgeStyle },
                    step = { vm, places -> vm.displayDelegate.cycleBackdropEdgeStyle(vm.viewModelScope, places) },
                    select = { vm, style -> vm.displayDelegate.setBackdropEdgeStyle(vm.viewModelScope, style) },
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Choice(
                    key = "backdropCornerIcons",
                    labelRes = R.string.settings_backdrop_corner_title,
                    options = BackdropVertexIcon.entries,
                    optionLabelRes = ::backdropVertexIconLabelRes,
                    current = { it.backdrop.vertexIcons },
                    change = { vm, icons -> vm.displayDelegate.setBackdropVertexIcons(vm.viewModelScope, icons) },
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Choice(
                    key = "backdropMotion",
                    labelRes = R.string.settings_backdrop_motion_title,
                    options = BackdropMotion.entries,
                    optionLabelRes = ::backdropMotionLabelRes,
                    current = { it.backdrop.motion },
                    change = { vm, motion -> vm.displayDelegate.setBackdropMotion(vm.viewModelScope, motion) },
                    visibleWhen = { it.backdrop.shapesLattice }
                ),
                SettingsRow.Slider(
                    key = "backdropMotionSpeed",
                    labelRes = R.string.settings_backdrop_speed_title,
                    value = { it.backdrop.motionSpeed },
                    range = DisplaySettingsDelegate.MOTION_SPEED_MIN..DisplaySettingsDelegate.MOTION_SPEED_MAX,
                    stepSize = DisplaySettingsDelegate.MOTION_SPEED_STEP,
                    change = { vm, delta -> vm.displayDelegate.adjustBackdropMotionSpeed(vm.viewModelScope, delta) },
                    suffix = "%",
                    visibleWhen = { it.backdrop.shapesLattice && it.backdrop.motion != BackdropMotion.OFF }
                ),
                driftAngleRow()
            )
        )
    )
)

@Composable
fun ThemeBackdropSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(themeBackdropSettings, uiState, viewModel)
}

private val SettingsUiState.backdrop: BackdropConfig get() = display.surfaceBackdrop

private val BackdropConfig.shapesLattice: Boolean get() = enabled && preset.drawsLattice

private fun driftAngleRow() = SettingsRow.Custom(
    key = DRIFT_ANGLE_KEY,
    labelRes = R.string.settings_backdrop_direction_title,
    visibleWhen = { it.backdrop.shapesLattice && it.backdrop.motion == BackdropMotion.DRIFT },
    onConfirm = { vm, _ ->
        vm.requestEnumPicker(DRIFT_ANGLE_KEY)
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { vm, _, direction ->
        vm.displayDelegate.adjustBackdropDriftAngle(vm.viewModelScope, direction * DIRECTION_STEP_FINE_DEGREES)
        InputResult.HANDLED
    },
    content = { uiState, viewModel, isFocused, _ ->
        DriftAnglePreference(
            title = stringResource(R.string.settings_backdrop_direction_title),
            angle = uiState.backdrop.driftAngle,
            isFocused = isFocused,
            pickerRequestToken = uiState.pickerTokenFor(DRIFT_ANGLE_KEY),
            onCommit = { viewModel.displayDelegate.setBackdropDriftAngle(viewModel.viewModelScope, it) }
        )
    }
)

@Composable
private fun DriftAnglePreference(
    title: String,
    angle: Float,
    isFocused: Boolean,
    pickerRequestToken: Int,
    onCommit: (Float) -> Unit
) {
    var ringVisible by remember { mutableStateOf(false) }
    var consumedPickerToken by remember { mutableIntStateOf(pickerRequestToken) }
    LaunchedEffect(pickerRequestToken) {
        if (pickerRequestToken > consumedPickerToken) {
            consumedPickerToken = pickerRequestToken
            ringVisible = true
        } else if (pickerRequestToken < consumedPickerToken) {
            consumedPickerToken = pickerRequestToken
        }
    }
    ActionPreference(
        title = title,
        subtitle = stringResource(
            R.string.settings_backdrop_direction_value,
            angle.roundToInt().mod(360)
        ),
        icon = Icons.Outlined.Explore,
        isFocused = isFocused,
        onClick = { ringVisible = true }
    )
    DirectionRingModal(
        angle = angle,
        visible = ringVisible,
        onCommit = {
            ringVisible = false
            onCommit(it)
        },
        onDismiss = { ringVisible = false }
    )
}

@StringRes
internal fun backdropPresetLabelRes(preset: BackdropPreset): Int = when (preset) {
    BackdropPreset.DOTS -> R.string.settings_backdrop_preset_dots
    BackdropPreset.SCANLINES -> R.string.settings_backdrop_preset_scanlines
    BackdropPreset.HEX -> R.string.settings_backdrop_preset_hex
    BackdropPreset.ICON_GRID -> R.string.settings_backdrop_preset_icon_grid
    BackdropPreset.PLATFORMS -> R.string.settings_backdrop_preset_platforms
    BackdropPreset.COVER_GLOW -> R.string.settings_backdrop_preset_cover_glow
}

@StringRes
private fun backdropEdgeStyleLabelRes(style: BackdropEdgeStyle): Int = when (style) {
    BackdropEdgeStyle.NONE -> R.string.settings_backdrop_edge_none
    BackdropEdgeStyle.SOLID -> R.string.settings_backdrop_edge_solid
    BackdropEdgeStyle.DASHED -> R.string.settings_backdrop_edge_dashed
    BackdropEdgeStyle.FADED -> R.string.settings_backdrop_edge_faded
    BackdropEdgeStyle.CONNECTIONS -> R.string.settings_backdrop_edge_connections
}

@StringRes
private fun backdropVertexIconLabelRes(icon: BackdropVertexIcon): Int = when (icon) {
    BackdropVertexIcon.NONE -> R.string.settings_backdrop_corner_none
    BackdropVertexIcon.DOTS -> R.string.settings_backdrop_corner_dots
    BackdropVertexIcon.PLUS -> R.string.settings_backdrop_corner_plus
    BackdropVertexIcon.DIAMOND -> R.string.settings_backdrop_corner_diamond
}

@StringRes
private fun backdropMotionLabelRes(motion: BackdropMotion): Int = when (motion) {
    BackdropMotion.OFF -> R.string.settings_backdrop_motion_off
    BackdropMotion.DRIFT -> R.string.settings_backdrop_motion_drift
    BackdropMotion.SWAY -> R.string.settings_backdrop_motion_sway
}
