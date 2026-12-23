package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.BiosItem
import com.nendo.argosy.ui.screens.settings.sections.biosItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.biosSections
import com.nendo.argosy.ui.screens.settings.delegates.EmulatorOptionAdjust
import com.nendo.argosy.ui.screens.settings.sections.EmulatorOptionsRow
import com.nendo.argosy.ui.screens.settings.sections.emulatorOptionsRowAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.emulatorOptionsSections
import com.nendo.argosy.ui.screens.settings.sections.SteamItem
import com.nendo.argosy.ui.screens.settings.sections.steamItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.steamSections

internal class LightSectionsInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    override fun onLeft(): InputResult = handleLeftRight(-1)

    override fun onRight(): InputResult = handleLeftRight(1)

    override fun onContextMenu(): InputResult {
        val state = viewModel.uiState.value
        if (state.currentSection == SettingsSection.STEAM_SETTINGS) {
            val item = steamItemAtFocusIndex(state.focusedIndex, state.steam)
            if (item == SteamItem.SyncLibrary) {
                viewModel.forceSyncSteamLibrary()
                return InputResult.HANDLED
            }
        }
        return InputResult.UNHANDLED
    }

    override fun onPrevSection(): InputResult = handleSectionJump(-1)

    override fun onNextSection(): InputResult = handleSectionJump(1)

    private fun handleLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        return when (state.currentSection) {
            SettingsSection.ACCOUNTS -> handleAccountsLeftRight(direction)
            SettingsSection.BIOS -> handleBiosLeftRight(direction)
            SettingsSection.STEAM_SETTINGS -> handleSteamLeftRight(direction)
            SettingsSection.CORE_MANAGEMENT -> handleCoreManagementLeftRight(direction)
            SettingsSection.EMULATOR_OPTIONS -> handleEmulatorOptionsLeftRight(direction)
            else -> InputResult.UNHANDLED
        }
    }

    private fun handleEmulatorOptionsLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val row = emulatorOptionsRowAtFocusIndex(state.focusedIndex, state.emulatorOptions)
            as? EmulatorOptionsRow.Option ?: return InputResult.UNHANDLED
        return when (viewModel.adjustEmulatorOption(row.option.id, direction)) {
            EmulatorOptionAdjust.CHANGED -> InputResult.HANDLED
            EmulatorOptionAdjust.AT_BOUND -> InputResult.handled(SoundType.BOUNDARY)
            EmulatorOptionAdjust.IGNORED -> InputResult.UNHANDLED
        }
    }

    private fun handleAccountsLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        if (state.accounts.pairing.active || state.accounts.switchInProgress) {
            return InputResult.HANDLED
        }
        return if (viewModel.moveAccountRowAction(direction)) {
            InputResult.HANDLED
        } else {
            InputResult.UNHANDLED
        }
    }

    private fun handleBiosLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val bios = state.bios
        when (biosItemAtFocusIndex(state.focusedIndex, bios.platformGroups, bios.expandedPlatformIndex)) {
            BiosItem.Summary -> {
                viewModel.moveBiosActionFocus(direction)
                return InputResult.HANDLED
            }
            BiosItem.BiosPath -> {
                if (viewModel.moveBiosPathActionFocus(direction)) {
                    return InputResult.HANDLED
                }
            }
            is BiosItem.Platform -> {
                if (viewModel.moveBiosPlatformSubFocus(direction)) {
                    return InputResult.HANDLED
                }
            }
            else -> {}
        }
        return InputResult.UNHANDLED
    }

    private fun handleSteamLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        if (steamItemAtFocusIndex(state.focusedIndex, state.steam) == SteamItem.GameNativeLibrary &&
            viewModel.moveGameNativeActionFocus(direction)
        ) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    private fun handleCoreManagementLeftRight(direction: Int): InputResult {
        viewModel.moveCoreManagementCoreFocus(direction)
        return InputResult.HANDLED
    }

    private fun handleSectionJump(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val sections = when (state.currentSection) {
            SettingsSection.BIOS -> biosSections(state.bios.platformGroups, state.bios.expandedPlatformIndex)
            SettingsSection.STEAM_SETTINGS -> steamSections(state.steam)
            SettingsSection.EMULATOR_OPTIONS -> emulatorOptionsSections(state.emulatorOptions)
            else -> return InputResult.HANDLED
        }
        val jumped = if (direction < 0) viewModel.jumpToPrevSection(sections)
            else viewModel.jumpToNextSection(sections)
        return if (jumped) InputResult.HANDLED else InputResult.HANDLED
    }

}
