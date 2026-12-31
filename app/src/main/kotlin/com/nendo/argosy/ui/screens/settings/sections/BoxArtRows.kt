package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.cache.GradientExtractionConfig
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.GlassBorderTint
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition
import com.nendo.argosy.ui.common.label
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.pickerTokenFor
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeCycleGradientHueDistance
import com.nendo.argosy.ui.screens.settings.routeCycleGradientMinSaturation
import com.nendo.argosy.ui.screens.settings.routeCycleGradientMinValue
import com.nendo.argosy.ui.screens.settings.routeCycleGradientRadius
import com.nendo.argosy.ui.screens.settings.routeCycleGradientSampleGrid
import com.nendo.argosy.ui.screens.settings.routeCycleGradientSaturationBump
import com.nendo.argosy.ui.screens.settings.routeCycleGradientValueClamp
import com.nendo.argosy.ui.screens.settings.routeSetGradientPreset
import com.nendo.argosy.ui.screens.settings.routeToggleGradientAdvancedMode
import java.util.Locale

private const val ICON_POSITION_KEY = "iconPos"

internal val boxArtSettings = SettingsSectionList(
    stackedChoices = true,
    normalLookOnly = setOf(
        "cornerRadius", "borderStyle", "glassTint", "gradientPreset", "gradientAdvanced",
        "sampleGrid", "sampleRadius", "minSaturation", "minBrightness", "hueDistance", "saturationBoost", "brightnessClamp",
        "outerEffect", "outerThickness", "glowIntensity", "glowColor", "innerEffect", "innerThickness"
    ),
    groups = listOf(
        SettingsGroup("styling", R.string.settings_box_art_section_styling, stylingRows()),
        SettingsGroup("gradient", R.string.settings_box_art_section_gradient, tuningRows()),
        SettingsGroup("icon", R.string.settings_box_art_section_icon, iconRows()),
        SettingsGroup("outer", R.string.settings_box_art_section_outer, outerRows()),
        SettingsGroup("inner", R.string.settings_box_art_section_inner, innerRows())
    )
)

internal fun stepBoxArtShape(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
    stepOption(BoxArtShape.entries, state.display.boxArtShape, direction) {
        viewModel.displayDelegate.setBoxArtShape(viewModel.viewModelScope, it)
    }

private fun usesGradient(state: SettingsUiState): Boolean =
    state.display.boxArtBorderStyle == BoxArtBorderStyle.GRADIENT

private fun tunesGradient(state: SettingsUiState): Boolean =
    usesGradient(state) && state.display.gradientAdvancedMode

private fun showsIndicator(state: SettingsUiState): Boolean =
    state.display.platformIndicatorStyle != PlatformIndicatorStyle.OFF

private fun glows(state: SettingsUiState): Boolean = state.display.boxArtOuterEffect == BoxArtOuterEffect.GLOW

private fun stylingRows(): List<SettingsRow> = listOf(
    shapeRow(),
    SettingsRow.ListChoice<BoxArtCornerRadius>(
        key = "cornerRadius",
        labelRes = R.string.settings_box_art_corner_radius_title,
        options = { BoxArtCornerRadius.entries },
        optionLabel = resourceLabel { it.optionRes },
        current = { it.display.boxArtCornerRadius },
        step = { vm, places -> vm.displayDelegate.cycleBoxArtCornerRadius(vm.viewModelScope, places) }
    ),
    SettingsRow.Choice(
        key = "borderThickness",
        labelRes = R.string.settings_box_art_border_thickness_title,
        options = BoxArtBorderThickness.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.boxArtBorderThickness },
        change = { vm, thickness -> vm.displayDelegate.setBoxArtBorderThickness(vm.viewModelScope, thickness) }
    ),
    SettingsRow.Choice(
        key = "borderStyle",
        labelRes = R.string.settings_box_art_border_style_title,
        options = BoxArtBorderStyle.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.boxArtBorderStyle },
        change = { vm, style -> vm.displayDelegate.setBoxArtBorderStyle(vm.viewModelScope, style) }
    ),
    SettingsRow.ListChoice<GlassBorderTint>(
        key = "glassTint",
        labelRes = R.string.settings_box_art_glass_tint_title,
        options = { GlassBorderTint.entries },
        optionLabel = resourceLabel { it.optionRes },
        current = { it.display.glassBorderTint },
        step = { vm, places -> vm.displayDelegate.cycleGlassBorderTint(vm.viewModelScope, places) },
        visibleWhen = { it.display.boxArtBorderStyle == BoxArtBorderStyle.GLASS }
    ),
    SettingsRow.Choice(
        key = "gradientPreset",
        labelRes = R.string.settings_box_art_gradient_preset_title,
        options = listOf(GradientPreset.VIBRANT, GradientPreset.BALANCED, GradientPreset.SUBTLE),
        optionLabelRes = { it.labelRes },
        current = { it.display.gradientPreset },
        change = ::routeSetGradientPreset,
        visibleWhen = ::usesGradient
    ),
    SettingsRow.Toggle(
        key = "gradientAdvanced",
        labelRes = R.string.settings_box_art_gradient_advanced_title,
        isOn = { it.display.gradientAdvancedMode },
        change = { vm, _ -> routeToggleGradientAdvancedMode(vm) },
        visibleWhen = ::usesGradient
    )
)

private fun tuningRows(): List<SettingsRow> = listOf(
    tuningRow(
        key = "sampleGrid",
        labelRes = R.string.settings_box_art_sample_grid_title,
        options = listOf("8x12", "10x15", "12x18", "16x24"),
        current = { "${it.samplesX}x${it.samplesY}" },
        step = ::routeCycleGradientSampleGrid
    ),
    tuningRow(
        key = "sampleRadius",
        labelRes = R.string.settings_box_art_sample_radius_title,
        options = listOf("1", "2", "3", "4"),
        current = { it.radius.toString() },
        step = ::routeCycleGradientRadius
    ),
    tuningRow(
        key = "minSaturation",
        labelRes = R.string.settings_box_art_min_saturation_title,
        options = listOf("20%", "25%", "30%", "35%", "40%", "45%", "50%"),
        current = { String.format(Locale.ROOT, "%.0f%%", it.minSaturation * 100) },
        step = ::routeCycleGradientMinSaturation
    ),
    tuningRow(
        key = "minBrightness",
        labelRes = R.string.settings_box_art_min_brightness_title,
        options = listOf("10%", "15%", "20%", "25%"),
        current = { String.format(Locale.ROOT, "%.0f%%", it.minValue * 100) },
        step = ::routeCycleGradientMinValue
    ),
    tuningRow(
        key = "hueDistance",
        labelRes = R.string.settings_box_art_hue_distance_title,
        options = listOf("20deg", "30deg", "40deg", "50deg", "60deg"),
        current = { "${it.minHueDistance}deg" },
        step = ::routeCycleGradientHueDistance
    ),
    tuningRow(
        key = "saturationBoost",
        labelRes = R.string.settings_box_art_saturation_boost_title,
        options = listOf("+30%", "+35%", "+40%", "+45%", "+50%", "+55%"),
        current = { String.format(Locale.ROOT, "+%.0f%%", it.saturationBump * 100) },
        step = ::routeCycleGradientSaturationBump
    ),
    tuningRow(
        key = "brightnessClamp",
        labelRes = R.string.settings_box_art_brightness_clamp_title,
        options = listOf(">=70%", ">=75%", ">=80%", ">=85%", ">=90%"),
        current = { String.format(Locale.ROOT, ">=%.0f%%", it.valueClamp * 100) },
        step = ::routeCycleGradientValueClamp
    )
)

private fun iconRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "indicatorStyle",
        labelRes = R.string.settings_box_art_indicator_style_title,
        options = PlatformIndicatorStyle.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.platformIndicatorStyle },
        change = { vm, style -> vm.displayDelegate.setPlatformIndicatorStyle(vm.viewModelScope, style) }
    ),
    SettingsRow.Choice(
        key = "indicatorContent",
        labelRes = R.string.settings_box_art_indicator_content_title,
        options = PlatformIndicatorContent.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.platformIndicatorContent },
        change = { vm, content -> vm.displayDelegate.setPlatformIndicatorContent(vm.viewModelScope, content) },
        visibleWhen = ::showsIndicator
    ),
    iconPositionRow(),
    SettingsRow.Choice(
        key = "iconPad",
        labelRes = R.string.settings_box_art_icon_padding_title,
        options = SystemIconPadding.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.systemIconPadding },
        change = { vm, padding -> vm.displayDelegate.setSystemIconPadding(vm.viewModelScope, padding) },
        visibleWhen = ::showsIndicator
    )
)

private fun outerRows(): List<SettingsRow> = listOf(
    SettingsRow.Choice(
        key = "outerEffect",
        labelRes = R.string.settings_box_art_outer_effect_title,
        options = BoxArtOuterEffect.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.boxArtOuterEffect },
        change = { vm, effect -> vm.displayDelegate.setBoxArtOuterEffect(vm.viewModelScope, effect) }
    ),
    SettingsRow.Choice(
        key = "outerThickness",
        labelRes = R.string.settings_box_art_outer_thickness_title,
        options = BoxArtOuterEffectThickness.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.boxArtOuterEffectThickness },
        change = { vm, thickness -> vm.displayDelegate.setBoxArtOuterEffectThickness(vm.viewModelScope, thickness) },
        visibleWhen = { it.display.boxArtOuterEffect != BoxArtOuterEffect.OFF }
    ),
    SettingsRow.ListChoice<BoxArtGlowStrength>(
        key = "glowIntensity",
        labelRes = R.string.settings_box_art_glow_strength_title,
        options = { BoxArtGlowStrength.entries },
        optionLabel = resourceLabel { it.optionRes },
        current = { it.display.boxArtGlowStrength },
        step = { vm, places -> vm.displayDelegate.cycleBoxArtGlowStrength(vm.viewModelScope, places) },
        visibleWhen = ::glows
    ),
    SettingsRow.Choice(
        key = "glowColor",
        labelRes = R.string.settings_box_art_glow_color_title,
        options = GlowColorMode.entries,
        optionLabelRes = { it.labelRes },
        current = { it.display.glowColorMode },
        change = { vm, mode -> vm.setGlowColorMode(mode) },
        visibleWhen = ::glows
    )
)

private fun innerRows(): List<SettingsRow> = listOf(
    SettingsRow.ListChoice<BoxArtInnerEffect>(
        key = "innerEffect",
        labelRes = R.string.settings_box_art_inner_effect_title,
        options = { BoxArtInnerEffect.entries },
        optionLabel = resourceLabel { it.optionRes },
        current = { it.display.boxArtInnerEffect },
        step = { vm, places -> vm.displayDelegate.cycleBoxArtInnerEffect(vm.viewModelScope, places) }
    ),
    SettingsRow.Choice(
        key = "innerThickness",
        labelRes = R.string.settings_box_art_inner_thickness_title,
        options = BoxArtInnerEffectThickness.entries,
        optionLabelRes = { it.optionRes },
        current = { it.display.boxArtInnerEffectThickness },
        change = { vm, thickness -> vm.displayDelegate.setBoxArtInnerEffectThickness(vm.viewModelScope, thickness) },
        visibleWhen = { it.display.boxArtInnerEffect != BoxArtInnerEffect.OFF }
    )
)

private fun shapeRow(): SettingsRow = SettingsRow.Custom(
    key = "shape",
    labelRes = R.string.settings_box_art_shape_title,
    onConfirm = { _, _ -> InputResult.handled(SoundType.SILENT) },
    onAdjust = ::stepBoxArtShape,
    content = { uiState, viewModel, isFocused, _ ->
        val context = LocalContext.current
        SegmentedPreference(
            title = stringResource(R.string.settings_box_art_shape_title),
            options = remember(context) { BoxArtShape.entries.map { it.label(context) } },
            selectedIndex = BoxArtShape.entries.indexOf(uiState.display.boxArtShape),
            isFocused = isFocused,
            onSelect = {
                viewModel.displayDelegate.setBoxArtShape(viewModel.viewModelScope, BoxArtShape.entries[it])
            },
            alwaysStacked = true
        )
    }
)

private fun iconPositionRow(): SettingsRow = SettingsRow.Custom(
    key = ICON_POSITION_KEY,
    labelRes = R.string.settings_box_art_icon_position_title,
    visibleWhen = ::showsIndicator,
    onConfirm = { vm, _ ->
        vm.requestEnumPicker(ICON_POSITION_KEY)
        InputResult.handled(SoundType.OPEN_MODAL)
    },
    onAdjust = { vm, _, direction ->
        vm.displayDelegate.cycleSystemIconPosition(vm.viewModelScope, direction)
        InputResult.HANDLED
    },
    content = { uiState, viewModel, isFocused, _ ->
        val context = LocalContext.current
        val position = uiState.display.systemIconPosition
        val corners = SystemIconPosition.CORNERS
        CyclePreference(
            title = stringResource(iconPositionTitleRes(uiState.display.platformIndicatorStyle)),
            value = stringResource(position.optionRes),
            isFocused = isFocused,
            options = remember(context) { corners.map { context.getString(it.optionRes) } },
            onSelect = { index ->
                val places = index - corners.indexOf(position).coerceAtLeast(0)
                viewModel.displayDelegate.cycleSystemIconPosition(viewModel.viewModelScope, places)
            },
            pickerRequestToken = uiState.pickerTokenFor(ICON_POSITION_KEY)
        )
    }
)

@StringRes
private fun iconPositionTitleRes(style: PlatformIndicatorStyle): Int = when (style) {
    PlatformIndicatorStyle.SPINE -> R.string.settings_box_art_icon_position_title_spine
    PlatformIndicatorStyle.TAB -> R.string.settings_box_art_icon_position_title_tab
    PlatformIndicatorStyle.OFF -> R.string.settings_box_art_icon_position_title
}

private fun tuningRow(
    key: String,
    @StringRes labelRes: Int,
    options: List<String>,
    current: (GradientExtractionConfig) -> String,
    step: (SettingsViewModel, Int) -> Unit
): SettingsRow = SettingsRow.ListChoice<String>(
    key = key,
    labelRes = labelRes,
    options = { options },
    optionLabel = { _, option -> option },
    current = { current(it.gradientConfig) },
    step = step,
    visibleWhen = ::tunesGradient
)
