package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.components.keyboard.KeyboardFieldType
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.theme.Dimens

internal const val JELLYFIN_CONFIG_URL_INDEX = 0
internal const val JELLYFIN_CONFIG_SECOND_URL_INDEX = 1
internal const val JELLYFIN_CONFIG_SAVE_INDEX = 2
internal const val JELLYFIN_CONFIG_CANCEL_INDEX = 3

@Composable
fun JellyfinConfigForm(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val jellyfin = uiState.jellyfin

    Column(
        modifier = Modifier
            .padding(Dimens.spacingMd)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        AddressField(
            index = JELLYFIN_CONFIG_URL_INDEX,
            label = stringResource(R.string.settings_jellyfin_config_server_address_label),
            value = jellyfin.configUrl,
            onValueChange = viewModel::setJellyfinConfigUrl,
            uiState = uiState,
            viewModel = viewModel
        )

        AddressField(
            index = JELLYFIN_CONFIG_SECOND_URL_INDEX,
            label = stringResource(R.string.settings_jellyfin_config_second_address_label),
            value = jellyfin.configSecondUrl,
            onValueChange = viewModel.jellyfinDelegate::setConfigSecondUrl,
            uiState = uiState,
            viewModel = viewModel
        )

        Text(
            text = stringResource(R.string.settings_jellyfin_config_second_address_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = Dimens.spacingSm)
        )

        if (jellyfin.configError != null) {
            Text(
                text = jellyfin.configError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = Dimens.spacingSm)
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        ActionPreference(
            title = stringResource(
                if (jellyfin.configChecking) {
                    R.string.settings_jellyfin_config_checking_title
                } else {
                    R.string.settings_jellyfin_config_save_title
                }
            ),
            isFocused = uiState.focusedIndex == JELLYFIN_CONFIG_SAVE_INDEX,
            isEnabled = !jellyfin.configChecking,
            onClick = { viewModel.commitJellyfinConfig() }
        )

        ActionPreference(
            title = stringResource(R.string.settings_jellyfin_config_cancel_title),
            isFocused = uiState.focusedIndex == JELLYFIN_CONFIG_CANCEL_INDEX,
            onClick = { viewModel.cancelJellyfinConfig() }
        )
    }
}

@Composable
private fun AddressField(
    index: Int,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var keyboardOpen by remember { mutableStateOf(false) }
    val placeholder = stringResource(R.string.settings_jellyfin_config_server_address_placeholder)

    LaunchedEffect(uiState.jellyfin.configFocusField) {
        if (uiState.jellyfin.configFocusField == index) {
            keyboardOpen = true
            viewModel.clearJellyfinConfigFocusField()
        }
    }

    ControllerKeyboardSession(
        open = keyboardOpen,
        label = label,
        text = value,
        onTextChange = onValueChange,
        onSubmit = {
            keyboardOpen = false
            viewModel.commitJellyfinConfig()
        },
        onClose = { keyboardOpen = false },
        submitLabel = stringResource(R.string.settings_jellyfin_config_keyboard_submit),
        placeholder = placeholder,
        fieldType = KeyboardFieldType.URI
    )

    ControllerKeyboardTapTarget(
        onTap = {
            viewModel.setFocusIndex(index)
            viewModel.setJellyfinConfigFocusField(index)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        ArgosyTextField(
            value = value,
            onValueChange = onValueChange,
            focused = uiState.focusedIndex == index,
            label = label,
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(
                onGo = {
                    keyboard?.hide()
                    viewModel.commitJellyfinConfig()
                }
            ),
            onFocusChanged = { if (it.isFocused) keyboardOpen = false }
        )
    }
}
