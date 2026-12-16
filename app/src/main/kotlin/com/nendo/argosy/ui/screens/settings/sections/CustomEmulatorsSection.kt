package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.common.resolve
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.screens.settings.CustomEmulatorFileUi
import com.nendo.argosy.ui.screens.settings.CustomEmulatorsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.theme.Dimens

internal sealed class CustomEmulatorsItem(val key: String) {
    data object Reload : CustomEmulatorsItem("reload")
    data object Empty : CustomEmulatorsItem("empty")
    data class FolderError(val index: Int, val text: DisplayText) : CustomEmulatorsItem("folder-error-$index")
    data class File(val file: CustomEmulatorFileUi) : CustomEmulatorsItem("file-${file.fileName}")
    data class FileError(val fileName: String, val index: Int, val text: DisplayText) :
        CustomEmulatorsItem("file-error-$fileName-$index")
}

internal fun customEmulatorsItems(state: CustomEmulatorsState): List<CustomEmulatorsItem> = buildList {
    add(CustomEmulatorsItem.Reload)
    state.folderErrors.forEachIndexed { index, text -> add(CustomEmulatorsItem.FolderError(index, text)) }
    if (state.files.isEmpty() && state.folderErrors.isEmpty()) add(CustomEmulatorsItem.Empty)
    state.files.forEach { file ->
        add(CustomEmulatorsItem.File(file))
        file.errors.forEachIndexed { index, text ->
            add(CustomEmulatorsItem.FileError(file.fileName, index, text))
        }
    }
}

internal fun customEmulatorsMaxFocusIndex(state: CustomEmulatorsState): Int =
    (customEmulatorsItems(state).size - 1).coerceAtLeast(0)

internal fun customEmulatorsItemAtFocusIndex(index: Int, state: CustomEmulatorsState): CustomEmulatorsItem? =
    customEmulatorsItems(state).getOrNull(index)

@Composable
fun CustomEmulatorsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state = uiState.customEmulators
    val items = remember(state) { customEmulatorsItems(state) }
    val folder = CustomEmulatorRepository.RELATIVE_DIR

    fun isFocused(index: Int): Boolean = uiState.focusedIndex == index

    SectionPaneLayout(
        items = items,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { it },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { false },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        val index = items.indexOf(item)
        when (item) {
            CustomEmulatorsItem.Reload -> ActionPreference(
                title = stringResource(R.string.settings_custom_emulators_reload_title),
                subtitle = stringResource(R.string.settings_custom_emulators_reload_subtitle, folder),
                icon = Icons.Default.Refresh,
                spinIcon = state.reloading,
                isEnabled = !state.reloading,
                isFocused = isFocused(index),
                onClick = { viewModel.reloadCustomEmulators() }
            )

            CustomEmulatorsItem.Empty -> InfoPreference(
                title = stringResource(R.string.settings_custom_emulators_empty_title),
                value = "",
                icon = Icons.Default.FolderOpen,
                isFocused = isFocused(index),
                subtitle = stringResource(R.string.settings_custom_emulators_empty_subtitle, folder)
            )

            is CustomEmulatorsItem.FolderError -> InfoPreference(
                title = item.text.resolve(),
                value = "",
                icon = Icons.Default.ErrorOutline,
                isFocused = isFocused(index)
            )

            is CustomEmulatorsItem.File -> InfoPreference(
                title = item.file.fileName,
                value = fileStatus(item.file),
                icon = Icons.Default.Description,
                isFocused = isFocused(index)
            )

            is CustomEmulatorsItem.FileError -> InfoPreference(
                title = item.text.resolve(),
                value = "",
                icon = Icons.Default.ErrorOutline,
                isFocused = isFocused(index)
            )
        }
    }
}

@Composable
private fun fileStatus(file: CustomEmulatorFileUi): String = when {
    file.loadedCount > 0 && file.errors.isNotEmpty() -> pluralStringResource(
        R.plurals.settings_custom_emulators_file_partial,
        file.errors.size,
        file.loadedCount,
        file.errors.size
    )
    file.loadedCount > 0 -> pluralStringResource(
        R.plurals.settings_custom_emulators_file_loaded,
        file.loadedCount,
        file.loadedCount
    )
    else -> stringResource(R.string.settings_custom_emulators_file_not_loaded)
}
