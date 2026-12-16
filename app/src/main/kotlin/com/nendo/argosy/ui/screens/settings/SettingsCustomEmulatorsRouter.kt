package com.nendo.argosy.ui.screens.settings

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.data.emulator.definitions.DefinitionLoadResult
import com.nendo.argosy.ui.common.toDisplayText
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

internal fun DefinitionLoadResult.toCustomEmulatorsState(reloading: Boolean): CustomEmulatorsState =
    CustomEmulatorsState(
        files = files.map { file ->
            CustomEmulatorFileUi(
                fileName = file.fileName,
                loadedCount = file.loadedIds.size,
                errors = file.errors.map { it.toDisplayText() }
            )
        },
        folderErrors = folderErrors.map { it.toDisplayText() },
        warnings = errors
            .filter { it.platformSlugs.isNotEmpty() }
            .map { CustomEmulatorWarningUi(text = it.toDisplayText(), platformSlugs = it.platformSlugs) },
        reloading = reloading
    )

internal fun routeObserveCustomEmulators(vm: SettingsViewModel) {
    vm.customEmulatorRepository.report.onEach { report ->
        vm._uiState.update { state ->
            val updated = state.copy(
                customEmulators = report.toCustomEmulatorsState(state.customEmulators.reloading)
            )
            if (state.currentSection == SettingsSection.CUSTOM_EMULATORS) {
                updated.copy(focusedIndex = updated.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)
}

internal fun routeReloadCustomEmulators(vm: SettingsViewModel) {
    if (vm._uiState.value.customEmulators.reloading) return
    vm._uiState.update { it.copy(customEmulators = it.customEmulators.copy(reloading = true)) }
    routeLoadSettings(vm).invokeOnCompletion {
        vm._uiState.update { it.copy(customEmulators = it.customEmulators.copy(reloading = false)) }
    }
}
