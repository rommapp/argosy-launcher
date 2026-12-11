package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.screens.settings.PlatformStorageConfig
import com.nendo.argosy.ui.screens.settings.sections.formatStoragePath
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.RowBadge
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun PlatformSettingsModal(
    config: PlatformStorageConfig,
    focusIndex: Int,
    buttonFocusIndex: Int,
    onDismiss: () -> Unit,
    onToggleSync: () -> Unit,
    onChangeRomPath: () -> Unit,
    onResetRomPath: () -> Unit,
    onChangeSavePath: () -> Unit,
    onResetSavePath: () -> Unit,
    onChangeStatePath: () -> Unit,
    onResetStatePath: () -> Unit,
    onResync: () -> Unit,
    onPurge: () -> Unit
) {
    Modal(
        centered = true,
        title = config.platformName,
        baseWidth = Dimens.modalWidthXl,
        onDismiss = onDismiss
    ) {
        ToggleOptionItem(
            label = stringResource(R.string.settings_platform_modal_sync_label),
            checked = config.syncEnabled,
            isFocused = focusIndex == 0,
            onToggle = onToggleSync
        )

        PathConfigItem(
            label = stringResource(R.string.settings_platform_modal_rom_path_label),
            path = config.customRomPath?.let { formatStoragePath(it) },
            isCustom = config.customRomPath != null,
            isFocused = focusIndex == 1,
            buttonFocusIndex = buttonFocusIndex,
            onChange = onChangeRomPath,
            onReset = if (config.customRomPath != null) onResetRomPath else null
        )

        PathConfigItem(
            label = stringResource(R.string.settings_platform_modal_save_path_label),
            path = config.effectiveSavePath?.let { formatStoragePath(it) },
            isCustom = config.isUserSavePathOverride,
            isFocused = focusIndex == 2,
            buttonFocusIndex = buttonFocusIndex,
            onChange = onChangeSavePath,
            onReset = if (config.canResetSavePath) onResetSavePath else null
        )

        var nextIndex = 3
        val statePathIndex = if (config.supportsStatePath) nextIndex++ else -1
        val resyncIndex = nextIndex++
        val purgeIndex = nextIndex

        if (config.supportsStatePath) {
            PathConfigItem(
                label = stringResource(R.string.settings_platform_modal_state_path_label),
                path = config.effectiveStatePath?.let { formatStoragePath(it) },
                isCustom = config.isUserStatePathOverride,
                isFocused = focusIndex == statePathIndex,
                buttonFocusIndex = buttonFocusIndex,
                onChange = onChangeStatePath,
                onReset = if (config.isUserStatePathOverride) onResetStatePath else null
            )
        }

        Box(
            modifier = Modifier
                .padding(vertical = Dimens.spacingSm)
                .fillMaxWidth()
                .height(Dimens.borderThin)
                .background(LocalArgosyTheme.current.hairlineHigh)
        )

        OptionItem(
            label = stringResource(R.string.settings_platform_modal_resync_label),
            isFocused = focusIndex == resyncIndex,
            onClick = onResync
        )

        OptionItem(
            label = stringResource(R.string.settings_platform_modal_purge_label),
            isFocused = focusIndex == purgeIndex,
            isDangerous = true,
            onClick = onPurge
        )
    }
}

@Composable
private fun ToggleOptionItem(
    label: String,
    checked: Boolean,
    isFocused: Boolean,
    onToggle: () -> Unit
) {
    ArgosyRow(focused = isFocused, onClick = onToggle) {
        RowText(label = label, focused = isFocused, modifier = Modifier.weight(1f))
        ArgosyToggle(
            checked = checked,
            onToggle = { onToggle() },
            focused = isFocused
        )
    }
}

@Composable
fun PathConfigItem(
    label: String,
    path: String?,
    isCustom: Boolean,
    isFocused: Boolean,
    buttonFocusIndex: Int,
    onChange: () -> Unit,
    onReset: (() -> Unit)? = null,
    enabled: Boolean = true
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val focused = isFocused && enabled
    val changeFocused = isFocused && buttonFocusIndex == 0
    val resetFocused = isFocused && buttonFocusIndex == 1

    ArgosyRow(
        focused = focused,
        enabled = enabled,
        onClick = if (enabled) onChange else null,
        below = {
            when {
                path != null -> Text(
                    text = path,
                    style = type.caption,
                    color = when {
                        !enabled -> theme.textSecondary
                        isCustom && focused -> theme.focusLabel
                        isCustom -> theme.accentInk
                        else -> theme.textSecondary
                    },
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
                enabled -> Text(
                    text = stringResource(R.string.settings_path_config_auto_label),
                    style = type.caption,
                    color = theme.textSecondary,
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
            }
        }
    ) {
        RowText(
            label = label,
            focused = focused,
            modifier = Modifier.weight(1f),
            labelTrailing = if (!enabled) {
                { RowBadge(text = stringResource(R.string.settings_path_config_coming_soon)) }
            } else {
                null
            }
        )
        if (enabled && isFocused) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onReset != null) {
                    ActionButton(
                        label = stringResource(R.string.settings_path_config_reset_button),
                        icon = Icons.Default.SettingsBackupRestore,
                        focused = resetFocused,
                        onClick = onReset
                    )
                }
                ActionButton(
                    label = stringResource(R.string.settings_path_config_change_button),
                    icon = Icons.Default.FolderOpen,
                    focused = changeFocused,
                    onClick = onChange
                )
            }
        }
    }
}
