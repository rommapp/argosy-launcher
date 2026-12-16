package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.ui.common.OverlayPageActions
import com.nendo.argosy.ui.common.OverlayPageCommand
import com.nendo.argosy.ui.common.OverlayPageFocus
import com.nendo.argosy.ui.common.OverlayPageNavigation
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.input.InputResult
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val SettingsUiState.overlayEditorFocus: OverlayPageFocus
    get() = OverlayPageFocus(row = focusedIndex, chip = overlay.chip)

internal fun SettingsUiState.withOverlayLayout(layout: GameOverlayLayout): SettingsUiState {
    val next = overlay.copy(layout = layout)
    if (currentSection != SettingsSection.GAME_OVERLAY) return copy(overlay = next)
    val focus = OverlayPageNavigation.retarget(overlay.page, next.page, overlayEditorFocus)
    return copy(overlay = next.copy(chip = focus.chip), focusedIndex = focus.row)
}

internal fun SettingsUiState.withOverlayFocus(focus: OverlayPageFocus): SettingsUiState {
    val clamped = OverlayPageNavigation.clamp(overlay.page, focus)
    return copy(focusedIndex = clamped.row, overlay = overlay.copy(chip = clamped.chip))
}

internal fun overlayEditedGroup(page: OverlayPageUi, focus: OverlayPageFocus): OverlayGroup =
    page.focusedGroup(focus) ?: page.groups.first()

internal fun gameOverlayMaxFocusIndex(state: SettingsUiState): Int =
    state.overlay.page.rows.lastIndex.coerceAtLeast(0)

internal fun routeNavigateToGameOverlay(vm: SettingsViewModel, entry: OverlayPageFocus = OverlayPageFocus()) {
    routePushSection(vm, SettingsSection.GAME_OVERLAY)
    vm._uiState.update { it.withOverlayFocus(entry) }
    if (vm._uiState.value.overlay.backdropPath == null) routeLoadOverlayBackdrop(vm)
}

private fun routeLoadOverlayBackdrop(vm: SettingsViewModel) {
    vm.viewModelScope.launch {
        val path = withContext(Dispatchers.IO) { recentScreenshotPath(vm) } ?: return@launch
        vm._uiState.update { it.copy(overlay = it.overlay.copy(backdropPath = path)) }
    }
}

private suspend fun recentScreenshotPath(vm: SettingsViewModel): String? {
    val games = vm.displayDelegate.loadPreviewGames()
    games.firstNotNullOfOrNull { vm.displayDelegate.getFirstCachedScreenshot(it.id) }?.let { return it }
    return games.firstNotNullOfOrNull { game ->
        val urls = vm.displayDelegate.getScreenshotUrls(game.id)
        if (urls.isEmpty()) return@firstNotNullOfOrNull null
        val index = if (urls.size > 1) 1 else 0
        vm.imageCacheManager.cacheSingleScreenshot(game.id, urls[index], index)
    }
}

internal fun routeFocusOverlayEditor(vm: SettingsViewModel, focus: OverlayPageFocus) {
    vm._uiState.update { it.rowsEntered().withOverlayFocus(focus) }
}

internal fun routeRunOverlayCommand(vm: SettingsViewModel, command: OverlayPageCommand?): InputResult =
    when (command) {
        null -> InputResult.handled(SoundType.SILENT)
        is OverlayPageCommand.Edit -> {
            routeEditOverlay(vm, command.transform)
            command.turnedOn?.let { InputResult.toggled(it) } ?: InputResult.HANDLED
        }
        is OverlayPageCommand.OpenPlaces -> InputResult.handled(SoundType.OPEN_MODAL)
        is OverlayPageCommand.SetScope, OverlayPageCommand.Save, OverlayPageCommand.AskClear ->
            InputResult.handled(SoundType.SILENT)
    }

internal fun routeToggleOverlay(vm: SettingsViewModel, state: SettingsUiState): InputResult {
    val on = !state.overlay.layout.enabled
    routeEditOverlay(vm) { it.copy(enabled = on) }
    return InputResult.toggled(on)
}

internal fun routeOverlayEditorConfirm(vm: SettingsViewModel, state: SettingsUiState): InputResult =
    routeRunOverlayCommand(vm, OverlayPageActions.confirm(state.overlay.page, state.overlayEditorFocus))

internal fun routeOverlayMapTap(vm: SettingsViewModel, place: OverlayPlace) {
    val state = vm._uiState.value
    val page = state.overlay.page
    val group = overlayEditedGroup(page, state.overlayEditorFocus)
    routeRunOverlayCommand(vm, OverlayPageActions.pickPlace(group, place))
    val row = page.rows.indexOf(OverlayPageRow.Position(group))
    if (row >= 0) routeFocusOverlayEditor(vm, OverlayPageFocus(row))
}
