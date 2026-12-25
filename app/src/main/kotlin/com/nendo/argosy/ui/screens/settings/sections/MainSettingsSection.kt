package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.screens.settings.SettingsRailEntry
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchResultsList
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.util.DeviceFacts
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.util.readDeviceFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MainSettingsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    when (uiState.railEntry) {
        SettingsRailEntry.SEARCH -> SettingsSearchColumn(uiState, viewModel)
        SettingsRailEntry.DEVICE_SETTINGS -> DeviceFactsColumn()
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
private fun DeviceFactsColumn() {
    val context = LocalContext.current.applicationContext
    @Suppress("ProduceStateDoesNotAssignValue")
    val facts by produceState<DeviceFacts?>(null, context) {
        value = withContext(Dispatchers.IO) { readDeviceFacts(context) }
    }
    val shown = facts ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        GameTitle(
            title = remember(shown) {
                listOf(shown.maker, shown.model).filter { it.isNotEmpty() }.joinToString(": ")
            },
            titleStyle = LocalArgosyType.current.screenTitle,
            titleColor = LocalArgosyTheme.current.textPrimary
        )
        DeviceFact(R.string.settings_device_fact_android, shown.androidVersion)
        DeviceFact(R.string.settings_device_fact_security, shown.securityPatch)
        shown.processor?.let { DeviceFact(R.string.settings_device_fact_processor, it) }
        DeviceFact(R.string.settings_device_fact_memory, formatBytes(shown.memoryBytes))
        DeviceFact(
            R.string.settings_device_fact_storage,
            stringResource(
                R.string.settings_device_fact_storage_value,
                formatBytes(shown.storageFreeBytes),
                formatBytes(shown.storageTotalBytes)
            )
        )
    }
}

@Composable
private fun DeviceFact(@StringRes label: Int, value: String) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(label),
            style = type.body,
            color = theme.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = type.fact, color = theme.textPrimary)
    }
}
