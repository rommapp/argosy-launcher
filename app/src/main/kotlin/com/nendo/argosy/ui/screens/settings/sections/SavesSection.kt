package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.delegates.SyncSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val savesSettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "policy",
            titleRes = R.string.settings_saves_section_sync,
            items = listOf(
                SettingsItem.Display(
                    key = "saveSyncLocked",
                    visibleWhen = { !it.isServerPaired },
                    content = { SaveSyncLockedRow() }
                ),
                SettingsRow.Toggle(
                    key = "saveSync",
                    labelRes = R.string.settings_saves_save_sync_title,
                    isOn = { it.syncSettings.saveSyncEnabled },
                    change = { vm, _ -> vm.toggleSaveSync() },
                    visibleWhen = { it.isServerPaired }
                ),
                SettingsRow.Toggle(
                    key = "secureSaves",
                    labelRes = R.string.settings_saves_secure_saves_title,
                    isOn = { it.syncSettings.secureSaves },
                    change = { vm, _ -> vm.toggleSecureSaves() },
                    subtitle = {
                        stringResource(
                            if (it.syncSettings.secureSaves) {
                                R.string.settings_saves_secure_saves_subtitle_on
                            } else {
                                R.string.settings_saves_secure_saves_subtitle_off
                            }
                        )
                    }
                ),
                SettingsRow.ListChoice(
                    key = "saveCacheLimit",
                    labelRes = R.string.settings_saves_cache_limit_title,
                    options = { SyncSettingsDelegate.SAVE_CACHE_LIMIT_VALUES },
                    optionLabel = ::saveCacheLimitLabel,
                    current = { it.syncSettings.saveCacheLimit },
                    step = { vm, places -> vm.cycleSaveCacheLimit(places) },
                    select = { vm, limit -> vm.setSaveCacheLimit(limit) }
                )
            )
        ),
        SettingsGroup(
            key = "manage",
            titleRes = R.string.settings_saves_section_manage,
            items = listOf(
                SettingsRow.Link(
                    key = "manageSaveSync",
                    labelRes = R.string.settings_saves_manage_sync_title,
                    icon = Icons.Default.CloudSync,
                    open = { it.navigateToSaveSyncScreen() },
                    subtitle = { manageSyncSubtitle(it.syncSettings.pendingUploadsCount) },
                    focusesOnTap = false,
                    visibleWhen = { it.isServerPaired }
                ),
                SettingsRow.Link(
                    key = "saveCaches",
                    labelRes = R.string.settings_saves_caches_title,
                    icon = Icons.Default.Cached,
                    open = { it.navigateToStorageCaches() },
                    subtitle = { stringResource(R.string.settings_saves_caches_subtitle) }
                )
            )
        )
    )
)

@Composable
fun SavesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    SettingsSectionPane(savesSettings, uiState, viewModel)
}

private val SettingsUiState.isServerPaired: Boolean
    get() = server.connectionStatus == ConnectionStatus.ONLINE ||
        server.connectionStatus == ConnectionStatus.OFFLINE

@Composable
private fun SaveSyncLockedRow() {
    InfoPreference(
        title = stringResource(R.string.settings_saves_save_sync_title),
        value = stringResource(R.string.settings_saves_save_sync_locked_value),
        subtitle = stringResource(R.string.settings_saves_save_sync_locked_subtitle),
        isFocused = false
    )
}

@Composable
private fun manageSyncSubtitle(pending: Int): String = if (pending > 0) {
    pluralStringResource(R.plurals.settings_saves_manage_sync_pending, pending, pending)
} else {
    stringResource(R.string.settings_saves_manage_sync_subtitle)
}

private fun saveCacheLimitLabel(context: Context, limit: Int): String =
    context.resources.getQuantityString(R.plurals.settings_saves_cache_limit_value, limit, limit)
