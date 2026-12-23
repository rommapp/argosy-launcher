package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.MediaStreamingQuality
import com.nendo.argosy.data.preferences.NotOnDeviceAction
import com.nendo.argosy.ui.screens.settings.ARCHITECTURE_OPTIONS
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.rommConfigIndices
import com.nendo.argosy.ui.screens.settings.sections.BiosItem
import com.nendo.argosy.ui.screens.settings.sections.BuiltinEmulatorItem
import com.nendo.argosy.ui.screens.settings.sections.SyncSettingsItem
import com.nendo.argosy.ui.screens.settings.sections.biosItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.biosSections
import com.nendo.argosy.ui.screens.settings.delegates.EmulatorOptionAdjust
import com.nendo.argosy.ui.screens.settings.sections.EmulatorOptionsRow
import com.nendo.argosy.ui.screens.settings.sections.emulatorOptionsRowAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.emulatorOptionsSections
import com.nendo.argosy.ui.screens.settings.sections.RomMLayoutState
import com.nendo.argosy.ui.screens.settings.sections.JellyfinItem
import com.nendo.argosy.ui.screens.settings.sections.JellyfinLayoutState
import com.nendo.argosy.ui.screens.settings.sections.jellyfinItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.jellyfinSections
import com.nendo.argosy.ui.screens.settings.sections.RomMItem
import com.nendo.argosy.ui.screens.settings.sections.rommItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.rommSections
import com.nendo.argosy.ui.screens.settings.sections.socialSections
import com.nendo.argosy.ui.screens.settings.sections.SteamItem
import com.nendo.argosy.ui.screens.settings.sections.steamItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.steamSections
import com.nendo.argosy.ui.screens.settings.sections.syncSettingsItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersSections

internal class LightSectionsInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    override fun onLeft(): InputResult = handleLeftRight(-1)

    override fun onRight(): InputResult = handleLeftRight(1)

    override fun onContextMenu(): InputResult {
        val state = viewModel.uiState.value
        if (state.currentSection == SettingsSection.SYNC_SETTINGS) {
            viewModel.showSyncFiltersModal()
            return InputResult.HANDLED
        }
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
            SettingsSection.ROMM -> handleRomMLeftRight(direction)
            SettingsSection.SYNC_SETTINGS -> handleSyncSettingsLeftRight(direction)
            SettingsSection.STEAM_SETTINGS -> handleSteamLeftRight(direction)
            SettingsSection.JELLYFIN -> handleJellyfinLeftRight(direction)
            SettingsSection.BUILTIN_EMULATOR -> handleBuiltinEmulatorLeftRight(direction)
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

    private fun handleRomMLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        if (state.server.rommConfiguring && !state.server.rommDevicePairing) {
            val indices = rommConfigIndices(state.server)
            if (state.focusedIndex == indices.authMethodIndex) {
                val methods = com.nendo.argosy.ui.screens.settings.RomMAuthMethod.entries
                val next = methods[(methods.indexOf(state.server.rommAuthMethod) + direction).mod(methods.size)]
                viewModel.setRommAuthMethod(next)
                return InputResult.HANDLED
            }
            return InputResult.UNHANDLED
        }
        if (state.server.rommConfiguring) return InputResult.UNHANDLED
        if (rommItemAtFocusIndex(state.focusedIndex, RomMLayoutState.from(state)) == RomMItem.NotOnDevice) {
            return stepOption(
                NotOnDeviceAction.entries,
                state.server.notOnDeviceAction,
                direction,
                viewModel::setNotOnDeviceAction
            )
        }
        return InputResult.UNHANDLED
    }

    private fun handleSyncSettingsLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        when (syncSettingsItemAtFocusIndex(state.focusedIndex)) {
            is SyncSettingsItem.ImageCacheLocation -> {
                viewModel.moveImageCacheActionFocus(direction)
                return InputResult.HANDLED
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

    private fun handleJellyfinLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        if (state.jellyfin.configuring || state.jellyfin.showLoginForm) return InputResult.UNHANDLED
        val layoutState = JellyfinLayoutState.from(state)
        when (jellyfinItemAtFocusIndex(state.focusedIndex, layoutState)) {
            JellyfinItem.StreamingQuality -> return stepOption(
                MediaStreamingQuality.entries,
                state.jellyfin.streamingQuality,
                direction,
                viewModel::setJellyfinStreamingQuality
            )
            JellyfinItem.AudioLanguage -> viewModel.cycleJellyfinAudioLanguage(direction)
            JellyfinItem.Subtitles -> viewModel.cycleJellyfinSubtitleMode(direction)
            JellyfinItem.SubtitleLanguage -> viewModel.cycleJellyfinSubtitleLanguage(direction)
            JellyfinItem.DownloadQuality -> viewModel.cycleJellyfinDownloadQuality(direction)
            else -> return InputResult.UNHANDLED
        }
        return InputResult.HANDLED
    }

    private fun handleBuiltinEmulatorLeftRight(direction: Int): InputResult {
        val state = viewModel.uiState.value
        if (!state.emulators.builtinLibretroEnabled) return InputResult.UNHANDLED
        return when (state.focusedIndex) {
            BuiltinEmulatorItem.ARCHITECTURE.focusIndex -> stepOption(
                ARCHITECTURE_OPTIONS,
                state.emulators.architectureDisplay,
                direction,
                viewModel::setBuiltinArchitecture
            )
            else -> InputResult.UNHANDLED
        }
    }

    private fun handleCoreManagementLeftRight(direction: Int): InputResult {
        viewModel.moveCoreManagementCoreFocus(direction)
        return InputResult.HANDLED
    }

    private fun handleSectionJump(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val sections = when (state.currentSection) {
            SettingsSection.BIOS -> biosSections(state.bios.platformGroups, state.bios.expandedPlatformIndex)
            SettingsSection.ROMM -> rommSections(RomMLayoutState.from(state))
            SettingsSection.STEAM_SETTINGS -> steamSections(state.steam)
            SettingsSection.JELLYFIN -> if (state.jellyfin.configuring || state.jellyfin.showLoginForm) {
                return InputResult.HANDLED
            } else {
                jellyfinSections(JellyfinLayoutState.from(state))
            }
            SettingsSection.SOCIAL -> socialSections(hasAvatarDoodle = state.social.avatarDoodle != null)
            SettingsSection.METADATA_PROVIDERS -> metadataProvidersSections(state)
            SettingsSection.EMULATOR_OPTIONS -> emulatorOptionsSections(state.emulatorOptions)
            else -> return InputResult.HANDLED
        }
        val jumped = if (direction < 0) viewModel.jumpToPrevSection(sections)
            else viewModel.jumpToNextSection(sections)
        return if (jumped) InputResult.HANDLED else InputResult.HANDLED
    }

}
