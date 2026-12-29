package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nendo.argosy.data.repository.ControllerInfo
import com.nendo.argosy.data.repository.MappingPlatforms
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.coreoptions.CoreControlManifestRegistry
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.HotkeysModal
import com.nendo.argosy.ui.screens.settings.components.InputMappingModal
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.touchlayout.TouchLayoutEditorModal

@Composable
fun BuiltinControlsSection(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val controlsState = uiState.builtinControls
    val hotkeysFlow = remember(viewModel) { viewModel.observeHotkeys() }
    val hotkeys by hotkeysFlow.collectAsState(initial = emptyList())
    val platformSlug = uiState.builtinVideo.currentPlatformContext?.platformSlug

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSectionPane(builtinControlsSettings, uiState, viewModel)

        if (controlsState.showInputMappingModal) {
            val controllers by viewModel.connectedControllers.collectAsState()
            val activeController by viewModel.activeController.collectAsState()
            val lockedPlatformIndex = platformSlug?.let { MappingPlatforms.indexForPlatformSlug(it) }
            InputMappingModal(
                controllers = controllers,
                activeController = activeController,
                onHoldActiveController = viewModel::holdActiveController,
                inputDispatcher = LocalInputDispatcher.current,
                lockedPlatformIndexFor = lockedPlatformIndex?.let { index -> { _: ControllerInfo -> index } },
                onGetMapping = { controller, platformId ->
                    viewModel.getControllerMapping(controller, platformId)
                },
                onSaveMapping = { controller, mapping, presetName, isAutoDetected, platformId ->
                    viewModel.saveControllerMapping(controller, mapping, presetName, isAutoDetected, platformId)
                },
                onApplyPreset = { controller, presetName ->
                    viewModel.applyControllerPreset(controller, presetName)
                },
                onDismiss = { viewModel.hideInputMappingModal() }
            )
        }

        if (controlsState.showHotkeysModal) {
            val coreInfo = platformSlug?.let { LibretroCoreRegistry.getDefaultCoreForPlatform(it) }
            HotkeysModal(
                hotkeys = hotkeys,
                onSaveHotkey = { action, keyCodes, scopeType, scopeKey -> viewModel.saveHotkey(action, keyCodes, scopeType, scopeKey) },
                onClearHotkey = { action, scopeType, scopeKey -> viewModel.clearHotkey(action, scopeType, scopeKey) },
                onSetHoldMs = { action, holdMs, scopeType, scopeKey -> viewModel.setHotkeyHoldMs(action, holdMs, scopeType, scopeKey) },
                onDismiss = { viewModel.hideHotkeysModal() },
                coreId = coreInfo?.coreId,
                coreName = coreInfo?.displayName,
                platformSlug = platformSlug,
                coreControls = coreInfo?.let { CoreControlManifestRegistry.getManifest(it.coreId)?.controls } ?: emptyList(),
                onSaveCoreControl = { retropadId, mode, keyCodes ->
                    coreInfo?.let { viewModel.saveCoreControlHotkey(it.coreId, retropadId, mode, keyCodes) }
                },
                onClearCoreBind = { id -> viewModel.deleteCoreBind(id) }
            )
        }

        if (controlsState.showTouchLayoutEditorModal) {
            TouchLayoutEditorModal(
                repository = viewModel.touchLayoutRepository,
                controls = controlsState,
                hwCoreSaveStatesEnabled = uiState.builtinVideo.hwCoreSaveStatesEnabled,
                onDismiss = { viewModel.hideTouchLayoutEditor() }
            )
        }
    }
}
