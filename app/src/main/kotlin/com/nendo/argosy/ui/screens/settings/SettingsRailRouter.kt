package com.nendo.argosy.ui.screens.settings

import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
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

internal fun routeRailSettle(vm: SettingsViewModel) {
    val state = vm._uiState.value
    if (state.railAhead) routeRailSelect(vm, state.railEntry)
}

private fun routeRailAdvance(vm: SettingsViewModel, target: SettingsRailEntry, nowMs: Long) {
    val before = vm._uiState.value
    val running = InputDispatcher.currentIsRepeat ||
        nowMs - before.railMovedAtMs < ComponentDefaults.SettingsFrame.railSettleMs
    vm._uiState.update { it.copy(railMovedAtMs = nowMs) }
    if (before.railFocused && running) {
        vm._uiState.update { it.copy(railEntry = target) }
    } else {
        routeRailSelect(vm, target)
    }
}

internal fun routeRailMove(
    vm: SettingsViewModel,
    delta: Int,
    nowMs: Long = SystemClock.uptimeMillis()
): InputResult {
    val state = vm._uiState.value
    val wrap = state.controls.menuWrapMode != MenuWrapMode.OFF &&
        !(state.controls.menuWrapMode == MenuWrapMode.HARD_STOP && InputDispatcher.currentIsRepeat)
    val target = state.railNeighbour(delta, wrap) ?: return InputResult.handled(SoundType.BOUNDARY)
    routeRailAdvance(vm, target, nowMs)
    return InputResult.HANDLED
}

internal fun routeRailStep(
    vm: SettingsViewModel,
    delta: Int,
    nowMs: Long = SystemClock.uptimeMillis()
): InputResult {
    val target = vm._uiState.value.railNeighbour(delta) ?: return InputResult.handled(SoundType.BOUNDARY)
    routeRailAdvance(vm, target, nowMs)
    return InputResult.HANDLED
}

internal fun routeRailEnterRows(vm: SettingsViewModel): InputResult {
    routeRailSettle(vm)
    vm._uiState.update { it.rowsEntered() }
    return if (vm._uiState.value.railFocused) InputResult.handled(SoundType.BOUNDARY) else InputResult.HANDLED
}

private fun routeOpenAndroidSettings(vm: SettingsViewModel) {
    vm.viewModelScope.launch { vm._openDeviceSettingsEvent.emit(Unit) }
}

internal fun routeRailConfirm(vm: SettingsViewModel): InputResult {
    when (vm._uiState.value.railEntry) {
        SettingsRailEntry.SEARCH -> {
            routeRailEnterRows(vm)
            routeOpenSettingsSearch(vm)
        }
        SettingsRailEntry.DEVICE_SETTINGS -> routeOpenAndroidSettings(vm)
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
    if (entry.opensOutside) routeOpenAndroidSettings(vm)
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
