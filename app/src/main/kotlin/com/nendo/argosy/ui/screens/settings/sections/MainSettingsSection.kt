package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.screens.settings.SettingsRailEntry
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchResultsList
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun MainSettingsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    when (uiState.railEntry) {
        SettingsRailEntry.SEARCH -> SettingsSearchColumn(uiState, viewModel)
        SettingsRailEntry.DEVICE_SETTINGS -> DeviceSettingsColumn(uiState, viewModel)
        else -> Unit
    }
}

@Composable
private fun SettingsSearchColumn(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val search = uiState.settingsSearch
    val listState = rememberLazyListState()
    ControllerKeyboardSession(
        open = search.keyboardOpen,
        label = stringResource(R.string.settings_search_keyboard_label),
        text = search.query,
        onTextChange = { viewModel.updateSettingsSearchQuery(it) },
        onSubmit = { viewModel.closeSettingsSearchKeyboard() },
        onClose = { viewModel.closeSettingsSearchKeyboard() },
        submitLabel = stringResource(R.string.settings_search_keyboard_submit)
    )
    SettingsSearchResultsList(
        search = search,
        focusedIndex = uiState.focusedIndex,
        listState = listState,
        onSearchTap = { viewModel.openSettingsSearch() },
        onResultTap = { viewModel.openSettingsSearchResult(it) }
    )
}

@Composable
private fun DeviceSettingsColumn(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd)
    ) {
        NavigationPreference(
            icon = Icons.Default.PhoneAndroid,
            title = stringResource(R.string.settings_main_device_title),
            subtitle = stringResource(R.string.settings_main_device_subtitle),
            isFocused = uiState.focusedIndex == 0,
            onClick = { viewModel.handleConfirm() }
        )
    }
}
