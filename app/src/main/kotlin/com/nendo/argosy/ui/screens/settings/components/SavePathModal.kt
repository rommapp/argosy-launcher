package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.ui.common.messageRes
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowBadge
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.screens.settings.SavePathModalInfo
import com.nendo.argosy.ui.screens.settings.sections.formatStoragePath
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun SavePathModal(
    info: SavePathModalInfo,
    focusIndex: Int,
    buttonFocusIndex: Int,
    onDismiss: () -> Unit,
    onChangeSavePath: () -> Unit,
    onResetSavePath: () -> Unit,
    onToggleBesideRom: () -> Unit = {}
) {
    Modal(
        centered = true,
        title = stringResource(R.string.settings_save_path_modal_title, info.platformName, info.emulatorName),
        subtitle = stringResource(R.string.settings_save_path_modal_intro),
        baseWidth = Dimens.modalWidthXl,
        onDismiss = onDismiss
    ) {
        SavePathOptionItem(
            label = stringResource(R.string.settings_save_path_modal_save_path_label),
            path = info.savePath?.let { formatStoragePath(it) },
            isCustom = info.isUserOverride,
            badge = when {
                info.isUserOverride -> stringResource(R.string.settings_save_path_option_custom_badge)
                info.isEvaluatedDefault -> stringResource(R.string.settings_save_path_option_detected_badge)
                else -> null
            },
            isFocused = focusIndex == 0,
            buttonFocusIndex = buttonFocusIndex,
            onClick = onChangeSavePath,
            onReset = if (info.canReset) onResetSavePath else null,
            note = when {
                info.savePath != null && !info.pathPresent ->
                    stringResource(R.string.settings_save_path_modal_note_missing)
                info.shapeWarning != null -> stringResource(info.shapeWarning.messageRes)
                info.isFallbackDefault && !info.isPreferredReadable ->
                    stringResource(R.string.settings_save_path_modal_note_fallback, info.emulatorName)
                info.isFallbackDefault ->
                    stringResource(R.string.settings_save_path_modal_note_found_elsewhere, info.emulatorName)
                info.chosenPath != null ->
                    stringResource(R.string.settings_save_path_modal_note_moved, info.platformName)
                info.unresolvedShape != null ->
                    stringResource(R.string.settings_save_path_modal_note_shape, info.unresolvedShape)
                else -> null
            },
            noteIsWarning = (info.savePath != null && !info.pathPresent) || info.shapeWarning != null
        )

        if (info.besideRomSupported) {
            val besideRomSubtitle = if (info.emulatorId == EmulatorRegistry.BUILTIN_ID) {
                stringResource(R.string.settings_save_path_modal_beside_rom_subtitle_builtin)
            } else {
                stringResource(R.string.settings_save_path_modal_beside_rom_subtitle_external)
            }
            SwitchPreference(
                title = stringResource(R.string.settings_save_path_modal_beside_rom_title),
                subtitle = besideRomSubtitle,
                isEnabled = info.savesBesideRom,
                isFocused = focusIndex == 1,
                onToggle = { onToggleBesideRom() }
            )
        }

        SavePathOptionItem(
            label = stringResource(R.string.settings_save_path_modal_state_path_label),
            path = null,
            isCustom = false,
            isFocused = false,
            buttonFocusIndex = 0,
            onClick = { },
            enabled = false
        )
    }
}

@Composable
private fun SavePathOptionItem(
    label: String,
    path: String?,
    isCustom: Boolean,
    isFocused: Boolean,
    buttonFocusIndex: Int,
    onClick: () -> Unit,
    onReset: (() -> Unit)? = null,
    enabled: Boolean = true,
    note: String? = null,
    noteIsWarning: Boolean = false,
    badge: String? = if (isCustom) stringResource(R.string.settings_save_path_option_custom_badge) else null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val focused = isFocused && enabled
    val changeFocused = focused && buttonFocusIndex == 0
    val resetFocused = focused && buttonFocusIndex == 1
    val trailingTag = when {
        !enabled -> stringResource(R.string.settings_save_path_option_coming_soon)
        else -> badge
    }

    ArgosyRow(
        focused = focused,
        enabled = enabled,
        onClick = if (enabled) onClick else null,
        below = {
            when {
                path != null -> Text(
                    text = path,
                    style = type.caption,
                    color = when {
                        isCustom && focused -> theme.focusLabel
                        isCustom -> theme.accentInk
                        else -> theme.textSecondary
                    },
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
                enabled -> Text(
                    text = stringResource(R.string.settings_save_path_option_not_configured),
                    style = type.caption,
                    color = theme.textFaint,
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
            }
            if (note != null) {
                Text(
                    text = note,
                    style = type.caption,
                    color = if (noteIsWarning) theme.statusCritical else theme.textSecondary,
                    modifier = Modifier.padding(top = Dimens.spacingXs)
                )
            }
        }
    ) {
        RowText(
            label = label,
            focused = focused,
            modifier = Modifier.weight(1f),
            labelTrailing = if (trailingTag != null) {
                { RowBadge(text = trailingTag) }
            } else {
                null
            }
        )
        if (enabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onReset != null) {
                    ActionButton(
                        label = stringResource(R.string.settings_save_path_option_reset_button),
                        onClick = onReset,
                        icon = Icons.Default.SettingsBackupRestore,
                        focused = resetFocused
                    )
                }
                ActionButton(
                    label = stringResource(R.string.settings_save_path_option_change_button),
                    onClick = onClick,
                    icon = Icons.Default.FolderOpen,
                    focused = changeFocused,
                    primary = true
                )
            }
        }
    }
}
