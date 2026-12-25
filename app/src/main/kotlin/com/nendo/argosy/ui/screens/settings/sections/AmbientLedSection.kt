package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.AmbientLedColorMode
import com.nendo.argosy.hardware.LedBrightnessSteps
import com.nendo.argosy.ui.components.HueSliderPreference
import com.nendo.argosy.ui.components.TrackSliderPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsRowText
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.menu.resourceLabel
import com.nendo.argosy.ui.screens.settings.routeRequestScreenCapturePermission
import kotlinx.coroutines.CoroutineScope

private const val DEFAULT_HUE = 200

private val TRANSITION_STEPS_MS = listOf(0, 100, 250, 500, 1000)

internal val ambientLedSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "general",
            titleRes = R.string.settings_led_section_general,
            items = listOf(
                ledSwitch(
                    key = "enable",
                    labelRes = R.string.settings_led_enable_title,
                    isOn = { it.ambientLedEnabled },
                    change = DisplaySettingsDelegate::setAmbientLedEnabled,
                    visibleWhen = { true }
                ),
                brightnessRow(),
                ledSwitch(
                    key = "customColor",
                    labelRes = R.string.settings_led_custom_color_title,
                    isOn = { it.ambientLedCustomColor },
                    change = DisplaySettingsDelegate::setAmbientLedCustomColor
                ),
                customColorHueRow(),
                ledSwitch(
                    key = "achievementFlash",
                    labelRes = R.string.settings_led_achievement_flash_title,
                    isOn = { it.ambientLedAchievementFlash },
                    change = DisplaySettingsDelegate::setAmbientLedAchievementFlash
                )
            )
        ),
        SettingsGroup(
            key = "coverArt",
            titleRes = R.string.settings_led_section_cover_art,
            items = listOf(
                ledSwitch(
                    key = "coverArtColors",
                    labelRes = R.string.settings_led_cover_art_title,
                    isOn = { it.ambientLedCoverArtEnabled },
                    change = DisplaySettingsDelegate::setAmbientLedCoverArtEnabled
                ),
                SettingsRow.ListChoice(
                    key = "transitionSpeed",
                    labelRes = R.string.settings_led_transition_title,
                    options = { TRANSITION_STEPS_MS },
                    optionLabel = ::transitionLabel,
                    current = { it.display.ambientLedTransitionMs },
                    step = { vm, places -> vm.displayDelegate.cycleAmbientLedTransitionMs(vm.viewModelScope, places) },
                    select = { vm, ms -> vm.displayDelegate.setAmbientLedTransitionMs(vm.viewModelScope, ms) },
                    visibleWhen = { it.display.ambientLedEnabled && it.display.ambientLedCoverArtEnabled }
                )
            )
        ),
        SettingsGroup(
            key = "reactive",
            titleRes = R.string.settings_led_section_reactive,
            items = listOf(
                ledSwitch(
                    key = "audioBrightness",
                    labelRes = R.string.settings_led_audio_brightness_title,
                    isOn = { it.ambientLedAudioBrightness },
                    change = DisplaySettingsDelegate::setAmbientLedAudioBrightness,
                    subtitle = { stringResource(R.string.settings_led_audio_brightness_subtitle) }
                ),
                ledSwitch(
                    key = "audioColors",
                    labelRes = R.string.settings_led_audio_colors_title,
                    isOn = { it.ambientLedAudioColors },
                    change = DisplaySettingsDelegate::setAmbientLedAudioColors,
                    subtitle = { stringResource(R.string.settings_led_audio_colors_subtitle) }
                ),
                SettingsRow.Toggle(
                    key = "screenColors",
                    labelRes = R.string.settings_led_screen_colors_title,
                    isOn = { it.display.ambientLedScreenEnabled },
                    change = ::setScreenColors,
                    subtitle = { uiState ->
                        if (uiState.display.hasScreenCapturePermission) {
                            null
                        } else {
                            stringResource(R.string.settings_led_screen_colors_subtitle_locked)
                        }
                    },
                    confirmResult = { InputResult.HANDLED },
                    visibleWhen = { it.display.ambientLedEnabled }
                ),
                SettingsRow.ListChoice(
                    key = "screenColorMode",
                    labelRes = R.string.settings_led_color_mode_title,
                    options = { AmbientLedColorMode.entries },
                    optionLabel = resourceLabel(::ambientLedColorModeLabelRes),
                    current = { it.display.ambientLedColorMode },
                    step = { vm, places -> vm.displayDelegate.cycleAmbientLedColorMode(vm.viewModelScope, places) },
                    visibleWhen = { it.display.ambientLedEnabled && it.display.ambientLedScreenEnabled }
                )
            )
        )
    )
)

@Composable
fun AmbientLedSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(ambientLedSettings, uiState, viewModel)
}

private fun ledSwitch(
    key: String,
    @StringRes labelRes: Int,
    isOn: (DisplayState) -> Boolean,
    change: (DisplaySettingsDelegate, CoroutineScope, Boolean) -> Unit,
    subtitle: SettingsRowText? = null,
    visibleWhen: (DisplayState) -> Boolean = { it.ambientLedEnabled }
) = SettingsRow.Toggle(
    key = key,
    labelRes = labelRes,
    isOn = { isOn(it.display) },
    change = { vm, on -> change(vm.displayDelegate, vm.viewModelScope, on) },
    subtitle = subtitle,
    confirmResult = { InputResult.HANDLED },
    visibleWhen = { visibleWhen(it.display) }
)

private fun brightnessRow() = SettingsRow.Custom(
    key = "brightness",
    labelRes = R.string.settings_led_brightness_title,
    visibleWhen = { it.display.ambientLedEnabled },
    onConfirm = { _, _ -> InputResult.HANDLED },
    onAdjust = { vm, state, direction ->
        val level = state.display.ambientLedBrightness
        if (LedBrightnessSteps.step(level, direction) == level) {
            InputResult.handled(SoundType.BOUNDARY)
        } else {
            vm.displayDelegate.stepAmbientLedBrightness(vm.viewModelScope, direction)
            InputResult.HANDLED
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        TrackSliderPreference(
            title = stringResource(R.string.settings_led_brightness_title),
            value = uiState.display.ambientLedBrightness / 100f,
            steps = 19,
            isFocused = isFocused,
            onValueChange = {
                viewModel.displayDelegate.setAmbientLedBrightness(viewModel.viewModelScope, (it * 100).toInt())
            }
        )
    }
)

private fun customColorHueRow() = SettingsRow.Custom(
    key = "customColorHue",
    labelRes = R.string.settings_led_custom_color_hue_title,
    visibleWhen = { it.display.ambientLedEnabled && it.display.ambientLedCustomColor },
    onConfirm = { _, _ -> InputResult.HANDLED },
    onAdjust = { vm, state, direction ->
        val end = if (direction < 0) DisplaySettingsDelegate.LED_HUE_MIN else DisplaySettingsDelegate.LED_HUE_MAX
        if (state.display.ambientLedCustomColorHue == end) {
            InputResult.handled(SoundType.BOUNDARY)
        } else {
            vm.displayDelegate.adjustAmbientLedCustomColorHue(
                vm.viewModelScope,
                (direction * SettingsInputHandler.HUE_STEP).toInt()
            )
            InputResult.HANDLED
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        HueSliderPreference(
            title = stringResource(R.string.settings_led_custom_color_hue_title),
            currentHue = uiState.display.ambientLedCustomColorHue.toFloat(),
            isFocused = isFocused,
            onHueChange = { hue ->
                viewModel.displayDelegate.setAmbientLedCustomColorHue(
                    viewModel.viewModelScope,
                    hue?.toInt() ?: DEFAULT_HUE
                )
            }
        )
    }
)

private fun setScreenColors(viewModel: SettingsViewModel, on: Boolean) {
    if (on && !viewModel.uiState.value.display.hasScreenCapturePermission) {
        routeRequestScreenCapturePermission(viewModel)
    }
    viewModel.displayDelegate.setAmbientLedScreenEnabled(viewModel.viewModelScope, on)
}

private fun transitionLabel(context: Context, ms: Int): String = when (ms) {
    0 -> context.getString(R.string.settings_led_transition_instant)
    100 -> context.getString(R.string.settings_led_transition_100ms)
    250 -> context.getString(R.string.settings_led_transition_250ms)
    500 -> context.getString(R.string.settings_led_transition_500ms)
    1000 -> context.getString(R.string.settings_led_transition_1s)
    else -> context.getString(R.string.settings_led_transition_milliseconds, ms)
}

@StringRes
private fun ambientLedColorModeLabelRes(mode: AmbientLedColorMode): Int = when (mode) {
    AmbientLedColorMode.DOMINANT_3 -> R.string.settings_led_color_mode_dominant
    AmbientLedColorMode.VIBRANT_MUTED -> R.string.settings_led_color_mode_vibrant_muted
    AmbientLedColorMode.HUE_FAMILIES -> R.string.settings_led_color_mode_hue_families
}
