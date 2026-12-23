package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.emulator.LibretroSettingDef
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.libretro.GlobalLibretroSettingsAccessor
import com.nendo.argosy.ui.screens.settings.libretro.LibretroSettingItem
import com.nendo.argosy.ui.screens.settings.libretro.LibretroSettingsAccessor
import com.nendo.argosy.ui.screens.settings.libretro.PlatformLibretroSettingsAccessor
import com.nendo.argosy.ui.screens.settings.libretro.SAVING_SECTION
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeResetBuiltinSavePath
import com.nendo.argosy.ui.screens.settings.routeResetBuiltinStatePath
import com.nendo.argosy.ui.screens.settings.routeResetPlatformBuiltinSavePath
import com.nendo.argosy.ui.screens.settings.routeResetPlatformBuiltinStatePath
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinAutoRestoreState
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinAutoSaveState
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinHwCoreSaveStates
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinPreferNewerServerSave
import com.nendo.argosy.ui.theme.Dimens

private val savingSettings: List<LibretroSettingDef> =
    LibretroSettingDef.ALL.filter { it.section == SAVING_SECTION }

private enum class BuiltinFolder(
    val key: String,
    @StringRes val labelRes: Int,
    @StringRes val customRes: Int,
    @StringRes val customPlatformRes: Int,
    @StringRes val fromGlobalRes: Int
) {
    SAVE(
        key = "save_path",
        labelRes = R.string.settings_shell_builtinvideo_save_path_title,
        customRes = R.string.settings_shell_builtinvideo_save_trailing_custom,
        customPlatformRes = R.string.settings_shell_builtinvideo_save_trailing_custom_platform,
        fromGlobalRes = R.string.settings_shell_builtinvideo_save_trailing_from_global
    ),
    STATE(
        key = "state_path",
        labelRes = R.string.settings_shell_builtinvideo_state_path_title,
        customRes = R.string.settings_shell_builtinvideo_state_trailing_custom,
        customPlatformRes = R.string.settings_shell_builtinvideo_state_trailing_custom_platform,
        fromGlobalRes = R.string.settings_shell_builtinvideo_state_trailing_from_global
    )
}

internal val builtinSavesSettings = SettingsSectionList(
    groups = listOf(
        SettingsGroup(
            key = "saving",
            titleRes = R.string.settings_libretro_def_section_saving,
            drawsHeading = false,
            items = listOf<SettingsItem>(
                SettingsItem.Display(key = "header_saving", content = { SavingHeading() })
            ) + savingSettings.map(::savingRow)
        ),
        SettingsGroup(
            key = "paths",
            titleRes = null,
            items = BuiltinFolder.entries.map(::folderRow)
        )
    )
)

@Composable
fun BuiltinSavesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(builtinSavesSettings, uiState, viewModel)
}

internal val SettingsUiState.platformContextSettings: PlatformLibretroSettingsEntity?
    get() = builtinVideo.currentPlatformContext?.let { platformLibretro.platformSettings[it.platformId] }

internal fun builtinSavesFolderResettable(state: SettingsUiState): Boolean {
    val focusedKey = builtinSavesSettings.focusedRow(state)?.key
    return BuiltinFolder.entries.any { it.key == focusedKey && isCustom(it, state) }
}

internal fun builtinSavesOverrideResettable(state: SettingsUiState): Boolean {
    val focusedKey = builtinSavesSettings.focusedRow(state)?.key
    return savingSettings.any { it.key == focusedKey && isOverridden(it, state) }
}

private fun isOverridden(setting: LibretroSettingDef, state: SettingsUiState): Boolean =
    !state.builtinVideo.isGlobalContext && platformAccessor(state, onUpdate = { _, _ -> }).hasOverride(setting)

private fun platformAccessor(
    state: SettingsUiState,
    onUpdate: (LibretroSettingDef, String?) -> Unit
) = PlatformLibretroSettingsAccessor(
    platformSettings = state.platformContextSettings,
    globalState = state.builtinVideo,
    onUpdate = onUpdate
)

private fun accessorFor(viewModel: SettingsViewModel, state: SettingsUiState): LibretroSettingsAccessor =
    if (state.builtinVideo.isGlobalContext) {
        GlobalLibretroSettingsAccessor(
            state = state.builtinVideo,
            onCycle = { _, _ -> },
            onToggle = { setting, enabled -> setGlobal(viewModel, setting, enabled) }
        )
    } else {
        platformAccessor(state) { setting, value -> viewModel.updatePlatformLibretroSetting(setting, value) }
    }

private fun setGlobal(viewModel: SettingsViewModel, setting: LibretroSettingDef, enabled: Boolean) {
    when (setting) {
        LibretroSettingDef.AutoSaveState -> routeSetBuiltinAutoSaveState(viewModel, enabled)
        LibretroSettingDef.AutoRestoreState -> routeSetBuiltinAutoRestoreState(viewModel, enabled)
        LibretroSettingDef.PreferNewerServerSave -> routeSetBuiltinPreferNewerServerSave(viewModel, enabled)
        LibretroSettingDef.HwCoreSaveStates -> routeSetBuiltinHwCoreSaveStates(viewModel, enabled)
        else -> Unit
    }
}

private fun savingRow(setting: LibretroSettingDef): SettingsRow = SettingsRow.Custom(
    key = setting.key,
    labelRes = setting.title,
    visibleWhen = {
        PlatformWeightRegistry.isSettingVisible(
            setting,
            it.builtinVideo.currentPlatformContext?.platformSlug,
            it.builtinVideo.canEnableBlackFrameInsertion
        )
    },
    onConfirm = { vm, state ->
        accessorFor(vm, state).toggle(setting)
        InputResult.handled(SoundType.TOGGLE)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onSecondaryAction = { vm, state ->
        if (isOverridden(setting, state)) {
            accessorFor(vm, state).reset(setting)
            InputResult.HANDLED
        } else {
            null
        }
    },
    content = { uiState, viewModel, isFocused, _ ->
        LibretroSettingItem(
            setting = setting,
            accessor = accessorFor(viewModel, uiState),
            isFocused = isFocused,
            isPerPlatform = uiState.builtinVideo.currentPlatformContext != null
        )
    }
)

private fun folderRow(folder: BuiltinFolder): SettingsRow = SettingsRow.Custom(
    key = folder.key,
    labelRes = folder.labelRes,
    visibleWhen = { folderPath(BuiltinFolder.SAVE, it).isNotEmpty() },
    onConfirm = { vm, state ->
        openBrowser(vm, folder, state)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    onSecondaryAction = { vm, state ->
        if (isCustom(folder, state)) resetFolder(vm, folder, state)
        InputResult.HANDLED
    },
    content = { uiState, viewModel, isFocused, _ ->
        ActionPreference(
            title = stringResource(folder.labelRes),
            subtitle = formatStoragePath(folderPath(folder, uiState)),
            trailingText = folderOrigin(folder, uiState),
            isFocused = isFocused,
            onClick = { openBrowser(viewModel, folder, uiState) },
            showResetButton = isCustom(folder, uiState),
            onReset = { resetFolder(viewModel, folder, uiState) }
        )
    }
)

private fun platformPath(folder: BuiltinFolder, state: SettingsUiState): String? =
    state.platformContextSettings?.let {
        when (folder) {
            BuiltinFolder.SAVE -> it.savePath
            BuiltinFolder.STATE -> it.statePath
        }
    }

private fun folderPath(folder: BuiltinFolder, state: SettingsUiState): String =
    platformPath(folder, state) ?: when (folder) {
        BuiltinFolder.SAVE -> state.builtinVideo.savePath
        BuiltinFolder.STATE -> state.builtinVideo.statePath
    }

private fun isCustom(folder: BuiltinFolder, state: SettingsUiState): Boolean = when {
    !state.builtinVideo.isGlobalContext -> platformPath(folder, state) != null
    folder == BuiltinFolder.SAVE -> state.builtinVideo.isCustomSavePath
    else -> state.builtinVideo.isCustomStatePath
}

private fun openBrowser(viewModel: SettingsViewModel, folder: BuiltinFolder, state: SettingsUiState) {
    val platformId = state.builtinVideo.currentPlatformContext?.platformId
    when (folder) {
        BuiltinFolder.SAVE -> if (platformId == null) {
            viewModel.openBuiltinSavePathBrowser()
        } else {
            viewModel.openPlatformBuiltinSavePathBrowser(platformId)
        }
        BuiltinFolder.STATE -> if (platformId == null) {
            viewModel.openBuiltinStatePathBrowser()
        } else {
            viewModel.openPlatformBuiltinStatePathBrowser(platformId)
        }
    }
}

private fun resetFolder(viewModel: SettingsViewModel, folder: BuiltinFolder, state: SettingsUiState) {
    val platformId = state.builtinVideo.currentPlatformContext?.platformId
    when (folder) {
        BuiltinFolder.SAVE -> if (platformId == null) {
            routeResetBuiltinSavePath(viewModel)
        } else {
            routeResetPlatformBuiltinSavePath(viewModel, platformId)
        }
        BuiltinFolder.STATE -> if (platformId == null) {
            routeResetBuiltinStatePath(viewModel)
        } else {
            routeResetPlatformBuiltinStatePath(viewModel, platformId)
        }
    }
}

@Composable
private fun folderOrigin(folder: BuiltinFolder, uiState: SettingsUiState): String? {
    val custom = isCustom(folder, uiState)
    return when {
        uiState.builtinVideo.isGlobalContext -> if (custom) stringResource(folder.customRes) else null
        custom -> stringResource(folder.customPlatformRes)
        else -> stringResource(folder.fromGlobalRes)
    }
}

@Composable
private fun SavingHeading() {
    GroupHeader(
        title = stringResource(R.string.settings_libretro_def_section_saving),
        modifier = Modifier.padding(vertical = Dimens.spacingXs)
    )
}
