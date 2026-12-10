package com.nendo.argosy.ui.screens.settings

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputResult
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun routeRailSelect(vm: SettingsViewModel, entry: SettingsRailEntry) {
    val before = vm._uiState.value
    if (before.railEntry == entry && before.isRailRoot && before.currentSection == entry.section) return
    (before.backStack.map { it.section } + before.currentSection)
        .asReversed()
        .forEach { routeApplySectionExit(vm, it) }
    if (before.settingsSearch.isActive) routeClearSettingsSearch(vm)
    vm._uiState.update { it.railSelected(entry) }
    routeApplySectionEntry(vm, entry.section)
}

internal fun routeRailMove(vm: SettingsViewModel, delta: Int): InputResult {
    val state = vm._uiState.value
    val wrap = state.controls.menuWrapMode != MenuWrapMode.OFF &&
        !(state.controls.menuWrapMode == MenuWrapMode.HARD_STOP && InputDispatcher.currentIsRepeat)
    val target = state.railNeighbour(delta, wrap) ?: return InputResult.handled(SoundType.BOUNDARY)
    routeRailSelect(vm, target)
    return InputResult.HANDLED
}

internal fun routeRailStep(vm: SettingsViewModel, delta: Int): InputResult {
    val target = vm._uiState.value.railNeighbour(delta) ?: return InputResult.handled(SoundType.BOUNDARY)
    routeRailSelect(vm, target)
    return InputResult.HANDLED
}

internal fun routeRailEnterRows(vm: SettingsViewModel): InputResult {
    vm._uiState.update { it.rowsEntered() }
    return InputResult.HANDLED
}

internal fun routeRailConfirm(vm: SettingsViewModel): InputResult {
    when (vm._uiState.value.railEntry) {
        SettingsRailEntry.SEARCH -> {
            routeRailEnterRows(vm)
            routeOpenSettingsSearch(vm)
        }
        SettingsRailEntry.DEVICE_SETTINGS -> vm.viewModelScope.launch { vm._openDeviceSettingsEvent.emit(Unit) }
        else -> routeRailEnterRows(vm)
    }
    return InputResult.HANDLED
}

internal fun routeRailFocus(vm: SettingsViewModel): Boolean {
    val before = vm._uiState.value
    vm._uiState.update { it.railReturned() }
    return vm._uiState.value.railFocused && !before.railFocused
}

internal fun routeRailTap(vm: SettingsViewModel, entry: SettingsRailEntry) {
    val state = vm._uiState.value
    val editingUnsaved = state.currentSection == SettingsSection.PERFORMANCE_PROFILE_EDITOR &&
        state.performanceProfiles.editor?.dirty == true
    if (editingUnsaved) {
        routeNavigateBack(vm)
        return
    }
    routeRailSelect(vm, entry)
    vm._uiState.update { it.rowsEntered() }
    if (entry == SettingsRailEntry.SEARCH) routeOpenSettingsSearch(vm)
}

internal fun routeSettleRowLeft(vm: SettingsViewModel, result: InputResult): InputResult {
    val moved = rowPressMoved(result.handled, result.soundOverride == SoundType.BOUNDARY)
    return when (rowLeftOutcome(moved, InputDispatcher.currentIsRepeat, vm._uiState.value.isRailRoot)) {
        RowLeftOutcome.STAY -> if (result.handled) result else InputResult.handled(SoundType.SILENT)
        RowLeftOutcome.BACK -> {
            routeNavigateBack(vm)
            InputResult.HANDLED
        }
        RowLeftOutcome.RAIL -> {
            routeRailFocus(vm)
            InputResult.HANDLED
        }
    }
}
