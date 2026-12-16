package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowActionButton
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun SteamLauncherPreference(
    displayName: String,
    subtitle: String? = null,
    isSyncing: Boolean,
    isFocused: Boolean,
    isEnabled: Boolean,
    onAdd: () -> Unit
) {
    ArgosyRow(
        focused = isFocused,
        enabled = isEnabled,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight
    ) {
        RowIcon(
            icon = if (isSyncing) Icons.Default.Sync else Icons.Default.Cloud,
            focused = isFocused
        )
        RowText(
            label = displayName,
            supporting = subtitle,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        RowActionButton(
            label = stringResource(R.string.settings_steam_launcher_pref_add_button),
            icon = Icons.Default.Add,
            focused = isFocused,
            onClick = onAdd,
            enabled = isEnabled
        )
    }
}
