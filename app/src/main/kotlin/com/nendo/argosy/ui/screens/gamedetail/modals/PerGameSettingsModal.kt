package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.GpuDriverToken
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.ui.common.GpuDriverBlock
import com.nendo.argosy.ui.common.GpuDriverPickerEntry
import com.nendo.argosy.ui.common.GraphicsBackendOptionUi
import com.nendo.argosy.ui.common.VulkanDriverOption
import com.nendo.argosy.ui.common.label
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsRow
import com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsState
import com.nendo.argosy.ui.screens.settings.components.PathConfigItem
import com.nendo.argosy.ui.screens.settings.sections.formatStoragePath
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun PerGameSettingsModal(
    gameTitle: String,
    state: PerGameSettingsState,
    valueEditing: Boolean,
    onEmulatorClick: () -> Unit,
    onCoreClick: () -> Unit,
    onChangeSavePath: () -> Unit,
    onResetSavePath: () -> Unit,
    onMemcardClick: () -> Unit,
    onCycleDisplayTarget: (Int) -> Unit,
    onCycleExtension: (Int) -> Unit,
    onCycleBackend: (Int) -> Unit,
    onOpenGpuDriverPicker: () -> Unit,
    onSelectGpuDriverEntry: (Int) -> Unit,
    onDismissGpuDriverPicker: () -> Unit,
    onOpenProfilePicker: () -> Unit,
    onSelectProfile: (Int) -> Unit,
    onDismissProfilePicker: () -> Unit,
    onPlatformSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val rows = state.rows
    val focusedRow = state.focusedRow

    fun isFocused(row: PerGameSettingsRow) = focusedRow == row

    fun isEditing(row: PerGameSettingsRow) = valueEditing && focusedRow == row

    val changeResetHint = stringResource(R.string.gamedetail_per_game_footer_change_reset)
    val selectHint = stringResource(R.string.gamedetail_per_game_footer_select)
    val changeSavePathHint = stringResource(R.string.gamedetail_per_game_footer_change_save_path)
    val openSaveLocationHint =
        stringResource(R.string.gamedetail_per_game_footer_open_save_location)
    val changeMemcardHint = stringResource(R.string.gamedetail_per_game_footer_change_memcard)
    val openHint = stringResource(R.string.gamedetail_per_game_footer_open)
    val backHint = stringResource(R.string.gamedetail_per_game_footer_back)
    val optionsHint = stringResource(R.string.gamedetail_per_game_footer_gpu_driver_options)

    Modal(
        title = stringResource(R.string.gamedetail_per_game_title),
        subtitle = gameTitle,
        baseWidth = Dimens.modalWidthXl,
        onDismiss = onDismiss,
        footerHints = buildList {
            val gpuDriverAdjustable = focusedRow == PerGameSettingsRow.GPU_DRIVER && state.gpuDriverBlock == null
            if (focusedRow == PerGameSettingsRow.SAVE_PATH && state.isSavePathOverride) {
                add(InputButton.DPAD_HORIZONTAL to changeResetHint)
            }
            val aHint = when (focusedRow) {
                PerGameSettingsRow.EMULATOR, PerGameSettingsRow.CORE, PerGameSettingsRow.PERFORMANCE_PROFILE -> selectHint
                PerGameSettingsRow.SAVE_PATH -> changeSavePathHint
                PerGameSettingsRow.SAVE_BASE_PATH -> openSaveLocationHint
                PerGameSettingsRow.MEMCARD -> changeMemcardHint
                PerGameSettingsRow.DISPLAY_TARGET, PerGameSettingsRow.EXTENSION, PerGameSettingsRow.BACKEND -> null
                PerGameSettingsRow.GPU_DRIVER -> optionsHint.takeIf { gpuDriverAdjustable }
                PerGameSettingsRow.PLATFORM_SETTINGS, null -> openHint
            }
            if (aHint != null) add(InputButton.A to aHint)
            add(InputButton.B to backHint)
        }
    ) {
        rows.forEach { row ->
            when (row) {
                PerGameSettingsRow.EMULATOR -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_emulator_label),
                    value = state.emulatorName
                        ?: stringResource(R.string.gamedetail_per_game_emulator_none),
                    isOverride = state.isEmulatorOverride,
                    isFocused = isFocused(row),
                    onClick = onEmulatorClick
                )

                PerGameSettingsRow.CORE -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_core_label),
                    value = state.coreName
                        ?: stringResource(R.string.gamedetail_per_game_core_default),
                    isOverride = state.isCoreOverride,
                    isFocused = isFocused(row),
                    onClick = onCoreClick
                )

                PerGameSettingsRow.SAVE_PATH -> PathConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_save_path_label),
                    path = state.savePath?.let { formatStoragePath(it) },
                    isCustom = state.isSavePathOverride,
                    isFocused = isFocused(row),
                    buttonFocusIndex = state.pathButtonIndex,
                    onChange = onChangeSavePath,
                    onReset = if (state.isSavePathOverride) onResetSavePath else null
                )

                PerGameSettingsRow.SAVE_BASE_PATH -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_save_location_label),
                    value = state.saveBasePath?.let { formatStoragePath(it) }
                        ?: stringResource(R.string.gamedetail_per_game_save_location_unset),
                    isOverride = !state.saveBasePathIsInherited && state.saveBasePath != null,
                    isFocused = isFocused(row),
                    onClick = onPlatformSettings
                )

                PerGameSettingsRow.MEMCARD -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_memcard_label),
                    value = state.selectedMemcardPath
                        ?.let { path ->
                            state.memcardCards.find { it.path == path }?.name
                                ?: java.io.File(path).name
                        }
                        ?: stringResource(
                            R.string.gamedetail_per_game_memcard_default,
                            state.inheritedMemcardName
                                ?: stringResource(
                                    R.string.gamedetail_per_game_memcard_default_auto
                                )
                        ),
                    isOverride = state.selectedMemcardPath != null,
                    isFocused = isFocused(row),
                    onClick = onMemcardClick
                )

                PerGameSettingsRow.DISPLAY_TARGET -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_display_target_label),
                    value = state.displayTarget?.let { stringResource(it.labelRes) }
                        ?: stringResource(
                            R.string.gamedetail_per_game_display_target_inherit,
                            stringResource(state.inheritedDisplayTarget.labelRes)
                        ),
                    isOverride = state.displayTarget != null,
                    isFocused = isFocused(row),
                    onClick = { onCycleDisplayTarget(1) },
                    editing = isEditing(row)
                )

                PerGameSettingsRow.EXTENSION -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_extension_label),
                    value = state.preferredExtension?.let { ext ->
                        state.extensionOptions.find { it.extension == ext }?.label ?: ext
                    } ?: stringResource(
                        R.string.gamedetail_per_game_extension_inherit,
                        state.inheritedExtension?.let { inherited ->
                            state.extensionOptions.find { it.extension == inherited }?.label
                                ?: inherited
                        } ?: stringResource(
                            R.string.gamedetail_per_game_extension_inherit_auto
                        )
                    ),
                    isOverride = state.preferredExtension != null,
                    isFocused = isFocused(row),
                    onClick = { onCycleExtension(1) },
                    editing = isEditing(row)
                )

                PerGameSettingsRow.BACKEND -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_backend_label),
                    value = state.gameBackend?.let { backendLabel(it, state.backendOptions) }
                        ?: stringResource(
                            R.string.gamedetail_per_game_backend_inherit,
                            state.inheritedBackend?.let { backendLabel(it, state.backendOptions) }.orEmpty()
                        ),
                    isOverride = state.gameBackend != null,
                    isFocused = isFocused(row),
                    onClick = { onCycleBackend(1) },
                    editing = isEditing(row)
                )

                PerGameSettingsRow.GPU_DRIVER -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_gpu_driver_label),
                    value = state.installingGpuDriver
                        ?.let { stringResource(R.string.gamedetail_per_game_gpu_driver_installing, it) }
                        ?: state.gpuDriverBlock?.let { gpuDriverBlockReason(it, state.graphicsCoreName) }
                        ?: gpuDriverValueLabel(state.gpuDriver, state),
                    isOverride = state.gpuDriver != null,
                    isFocused = isFocused(row),
                    onClick = onOpenGpuDriverPicker
                )

                PerGameSettingsRow.PERFORMANCE_PROFILE -> ValueConfigItem(
                    label = stringResource(R.string.gamedetail_per_game_profile_label),
                    value = profileValueLabel(state.gameProfileId, state),
                    isOverride = state.gameProfileId != null,
                    isFocused = isFocused(row),
                    onClick = onOpenProfilePicker
                )

                PerGameSettingsRow.PLATFORM_SETTINGS -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = Dimens.spacingSm),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    OptionItem(
                        label = stringResource(R.string.gamedetail_per_game_platform_settings),
                        isFocused = isFocused(row),
                        onClick = onPlatformSettings
                    )
                }
            }
        }
    }

    val pickerEntries = state.gpuDriverPicker
    val pickerLabels = pickerEntries.map { entry ->
        when (entry) {
            is GpuDriverPickerEntry.Value -> gpuDriverValueLabel(entry.token, state)
            is GpuDriverPickerEntry.Install ->
                stringResource(R.string.gamedetail_per_game_gpu_driver_install, entry.fileName)
        }
    }
    EnumPickerModal(
        title = stringResource(R.string.gamedetail_per_game_gpu_driver_label),
        options = pickerLabels,
        selectedIndex = pickerEntries.indexOf(GpuDriverPickerEntry.Value(state.gpuDriver)),
        onSelect = onSelectGpuDriverEntry,
        onDismiss = onDismissGpuDriverPicker,
        visible = state.showGpuDriverPicker
    )

    val profilePicker = state.profilePicker
    EnumPickerModal(
        title = stringResource(R.string.gamedetail_per_game_profile_label),
        options = profilePicker.map { id ->
            if (id == null) stringResource(R.string.gamedetail_per_game_profile_picker_inherit)
            else profileName(id, state)
        },
        selectedIndex = profilePicker.indexOf(state.gameProfileId).coerceAtLeast(0),
        onSelect = onSelectProfile,
        onDismiss = onDismissProfilePicker,
        visible = state.showProfilePicker
    )
}

@Composable
private fun profileName(id: String, state: PerGameSettingsState): String =
    if (id == PerformanceProfile.STOCK_ID) {
        stringResource(R.string.gamedetail_per_game_profile_stock)
    } else {
        state.profileChoices.firstOrNull { it.id == id }?.name ?: stringResource(
            if (PerformanceProfile.isOwnId(id)) {
                R.string.ui_quick_settings_profile_custom
            } else {
                R.string.gamedetail_per_game_profile_unavailable
            }
        )
    }

@Composable
private fun profileValueLabel(id: String?, state: PerGameSettingsState): String {
    if (id != null) return profileName(id, state)
    val inherited = state.inheritedProfile
    val name = when {
        inherited.isCustom -> stringResource(R.string.ui_quick_settings_profile_custom)
        else -> inherited.profileName ?: stringResource(R.string.gamedetail_per_game_profile_stock)
    }
    val scope = inherited.scopeName.orEmpty()
    val source = when (inherited.tier) {
        ProfileTier.CORE -> stringResource(R.string.gamedetail_per_game_profile_from_core, name, scope)
        ProfileTier.EMULATOR -> stringResource(R.string.gamedetail_per_game_profile_from_emulator, name, scope)
        ProfileTier.PLATFORM -> stringResource(R.string.gamedetail_per_game_profile_from_platform, name, scope)
        ProfileTier.DEFAULT -> stringResource(R.string.gamedetail_per_game_profile_from_default, name)
        ProfileTier.GAME, null -> stringResource(R.string.gamedetail_per_game_profile_no_change)
    }
    return stringResource(R.string.gamedetail_per_game_profile_inherit, source)
}

@Composable
private fun backendLabel(token: String, options: List<GraphicsBackendOptionUi>): String =
    options.firstOrNull { it.token == token }?.label() ?: token

@Composable
private fun gpuDriverValueLabel(token: String?, state: PerGameSettingsState): String =
    token?.let { gpuDriverLabel(it, state.gpuDrivers) }
        ?: stringResource(
            R.string.gamedetail_per_game_gpu_driver_inherit,
            gpuDriverLabel(state.inheritedGpuDriver, state.gpuDrivers)
        )

@Composable
private fun gpuDriverLabel(token: String, drivers: List<VulkanDriverOption>): String {
    val customId = GpuDriverToken.customIdOf(token)
        ?: return stringResource(R.string.gamedetail_per_game_gpu_driver_system)
    return drivers.firstOrNull { it.id == customId }?.name
        ?: stringResource(R.string.gamedetail_per_game_gpu_driver_missing)
}

@Composable
private fun gpuDriverBlockReason(block: GpuDriverBlock, coreName: String?): String = when (block) {
    GpuDriverBlock.CORE_UNSUPPORTED -> stringResource(
        R.string.gamedetail_per_game_gpu_driver_reason_core,
        coreName ?: stringResource(R.string.gamedetail_per_game_gpu_driver_reason_core_unknown)
    )
    GpuDriverBlock.CORE_SYSTEM_DRIVER_ONLY -> stringResource(
        R.string.gamedetail_per_game_gpu_driver_reason_core_system_only,
        coreName ?: stringResource(R.string.gamedetail_per_game_gpu_driver_reason_core_unknown)
    )
    GpuDriverBlock.BACKEND_NOT_VULKAN -> stringResource(R.string.gamedetail_per_game_gpu_driver_reason_backend)
    GpuDriverBlock.NO_CUSTOM_DRIVERS -> stringResource(R.string.gamedetail_per_game_gpu_driver_reason_device)
}

@Composable
private fun ValueConfigItem(
    label: String,
    value: String,
    isOverride: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit,
    editing: Boolean = false
) {
    val contentColor = if (editing) {
        LocalArgosyTheme.current.onAccent
    } else if (isFocused) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (editing) {
        LocalArgosyTheme.current.onAccent
    } else if (isFocused) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val backgroundColor = if (editing) {
        LocalArgosyTheme.current.accent
    } else if (isFocused) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val valueColor = when {
        editing -> LocalArgosyTheme.current.onAccent
        isOverride && isFocused -> MaterialTheme.colorScheme.onPrimaryContainer
        isOverride -> LocalArgosyTheme.current.accentInk
        else -> secondaryColor
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(backgroundColor, RoundedCornerShape(Dimens.radiusControl))
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.radiusContainer, vertical = Dimens.spacingSm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )
            if (!isOverride) {
                Text(
                    text = stringResource(R.string.gamedetail_per_game_inherited_tag),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor
                )
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor,
            modifier = Modifier.padding(top = Dimens.spacingXs)
        )
    }
}
