package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.resolve
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.primitives.rowValueColor
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SoundValueLabel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

private val soundTypeByRowKey: Map<String, SoundType> =
    SoundType.entries.filterNot { it == SoundType.SILENT }.associateBy { "soundType_${it.name}" }

internal val customizeSoundsSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "soundTypes",
            titleRes = null,
            items = soundTypeByRowKey.map { (key, type) -> soundTypeRow(key, type) }
        )
    )
)

internal fun focusedSoundType(state: SettingsUiState): SoundType? =
    customizeSoundsSettings.focusedRow(state)?.let { soundTypeByRowKey[it.key] }

@Composable
fun CustomizeSoundsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(customizeSoundsSettings, uiState, viewModel)
}

private fun soundTypeRow(key: String, type: SoundType) = SettingsRow.Custom(
    key = key,
    labelRes = type.labelRes,
    visibleWhen = { it.sounds.enabled },
    onConfirm = { vm, _ ->
        vm.soundsDelegate.showSoundPicker(type)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onContextMenu = { vm, _ ->
        vm.soundManager.playSound(type)
        InputResult.handled(SoundType.SILENT)
    },
    onSecondaryAction = { vm, state ->
        if (type in state.sounds.soundConfigs) {
            vm.soundsDelegate.resetSoundToDefault(vm.viewModelScope, type)
            InputResult.HANDLED
        } else {
            null
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        SoundCustomizationItem(
            labelRes = type.labelRes,
            displayValue = uiState.sounds.getSoundValueForType(type),
            isFocused = isFocused,
            onClick = { viewModel.soundsDelegate.showSoundPicker(type) }
        )
    }
)

@Composable
private fun SoundCustomizationItem(
    @StringRes labelRes: Int,
    displayValue: SoundValueLabel,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onClick
    ) {
        RowText(
            label = stringResource(labelRes),
            focused = isFocused
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = displayValue.primary.resolve(),
                style = type.body,
                color = rowValueColor(isFocused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            displayValue.secondary?.let { secondary ->
                Text(
                    text = buildAnnotatedString {
                        displayValue.secondaryPrefix?.let { prefix ->
                            withStyle(SpanStyle(color = theme.accentInk)) { append(prefix) }
                            append(" - ")
                        }
                        append(secondary)
                    },
                    style = type.caption,
                    fontStyle = FontStyle.Italic,
                    color = rowSupportingColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
