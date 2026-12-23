package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.NotOnDeviceAction
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.subtitleRes
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.RomMConfigForm
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeSetNotOnDeviceAction
import com.nendo.argosy.ui.screens.settings.routeStartRommConfig
import com.nendo.argosy.ui.screens.settings.routeSyncRomm
import com.nendo.argosy.util.formatClockDateTime

internal val rommSyncSettingsRow: SettingsRow = SettingsRow.Link(
    key = "syncSettings",
    labelRes = R.string.settings_romm_sync_settings_title,
    icon = Icons.Default.Tune,
    open = { it.navigateToSection(SettingsSection.SYNC_SETTINGS) },
    subtitle = { stringResource(R.string.settings_romm_sync_settings_subtitle) },
    visibleWhen = { hasRommConnection(it.server) }
)

internal val rommSyncLibraryRow: SettingsRow = SettingsRow.StatusAction(
    key = "syncLibrary",
    labelRes = R.string.settings_romm_sync_library_title,
    status = {
        ActionStatus(
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
            isEnabled = it.server.connectionStatus == ConnectionStatus.ONLINE
        )
    },
    perform = { vm, _ -> routeSyncRomm(vm) },
    subtitle = { lastSyncText(it) },
    visibleWhen = { hasRommConnection(it.server) }
)

internal val rommSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "server",
            titleRes = R.string.settings_romm_section_server,
            items = serverRows()
        ),
        SettingsGroup(
            key = "library",
            titleRes = R.string.settings_romm_section_library,
            items = listOf(rommSyncSettingsRow, rommSyncLibraryRow)
        )
    )
)

private fun serverRows(): List<SettingsRow> = listOf(
    SettingsRow.Link(
        key = "romManager",
        labelRes = R.string.settings_romm_server_title,
        icon = Icons.Default.Dns,
        open = ::routeStartRommConfig,
        subtitle = { serverSubtitle(it.server) }
    ),
    SettingsRow.Link(
        key = "rommAccounts",
        labelRes = R.string.settings_romm_accounts_title,
        icon = Icons.Default.ManageAccounts,
        open = { it.navigateToSection(SettingsSection.ACCOUNTS) },
        subtitle = { accountsSummary(LocalContext.current, it) }
    ),
    SettingsRow.Choice(
        key = "rommNotOnDevice",
        labelRes = R.string.stream_setting_not_on_device_title,
        options = NotOnDeviceAction.entries,
        optionLabelRes = { it.labelRes },
        current = { it.server.notOnDeviceAction },
        change = ::routeSetNotOnDeviceAction,
        subtitle = { stringResource(it.server.notOnDeviceAction.subtitleRes) },
        visibleWhen = { it.server.streamingAvailable }
    ),
    SettingsRow.StatusAction(
        key = "rommSignOut",
        labelRes = R.string.settings_romm_sign_out_title,
        status = { state ->
            val signingOut = state.server.rommSigningOut
            ActionStatus(
                titleRes = R.string.settings_romm_sign_out_title_busy.takeIf { signingOut },
                icon = Icons.AutoMirrored.Filled.Logout,
                isEnabled = !signingOut,
                isDangerous = true
            )
        },
        perform = { vm, _ -> vm.requestRommSignOut() },
        subtitle = { state ->
            state.server.rommUsername.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.settings_romm_sign_out_signed_in_as, it) }
        },
        visibleWhen = { it.server.rommUrl.isNotBlank() }
    )
)

internal fun hasRommConnection(server: ServerState): Boolean =
    server.connectionStatus == ConnectionStatus.ONLINE || server.connectionStatus == ConnectionStatus.OFFLINE

private fun accountsSummary(context: Context, state: SettingsUiState): String {
    val accounts = state.accounts
    val active = accounts.activeAccount
    return when {
        accounts.accounts.isEmpty() -> context.getString(R.string.settings_romm_accounts_empty)
        accounts.accounts.size == 1 -> active?.username
            ?: context.getString(R.string.settings_romm_accounts_single)
        else -> context.getString(
            R.string.settings_romm_accounts_multiple,
            active?.username ?: context.getString(R.string.settings_romm_accounts_none_active),
            accounts.accounts.size
        )
    }
}

@Composable
private fun serverSubtitle(server: ServerState): String = when (server.connectionStatus) {
    ConnectionStatus.CHECKING -> stringResource(R.string.settings_romm_server_checking)
    ConnectionStatus.ONLINE -> server.rommUrl.ifBlank { stringResource(R.string.settings_romm_server_connected) }
    ConnectionStatus.OFFLINE -> stringResource(R.string.settings_romm_server_offline, server.rommUrl)
    ConnectionStatus.NOT_CONFIGURED -> stringResource(R.string.settings_romm_server_unconfigured)
}

@Composable
private fun lastSyncText(state: SettingsUiState): String {
    val total = state.syncSettings.totalPlatforms
    val platforms = if (total > 0) {
        stringResource(R.string.settings_romm_sync_platforms, state.syncSettings.enabledPlatformCount, total)
    } else {
        ""
    }
    val synced = state.server.lastRommSync?.let { formatClockDateTime(LocalContext.current, it.toEpochMilli()) }
    return when {
        synced == null -> platforms.ifEmpty { stringResource(R.string.settings_romm_sync_never) }
        platforms.isEmpty() -> stringResource(R.string.settings_romm_sync_last, synced)
        else -> stringResource(R.string.settings_romm_sync_platforms_and_last, platforms, synced)
    }
}

@Composable
fun RomMSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    if (uiState.server.rommConfiguring) {
        RomMConfigForm(uiState, viewModel)
    } else {
        SettingsSectionPane(rommSettings, uiState, viewModel)
    }
}
