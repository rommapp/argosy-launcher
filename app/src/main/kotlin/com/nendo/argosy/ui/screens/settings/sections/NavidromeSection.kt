package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.NavidromeConnectionStatus
import com.nendo.argosy.ui.screens.settings.NavidromeState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.NavidromeConfigForm
import com.nendo.argosy.ui.screens.settings.components.NavidromeSignInForm
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val navidromeSettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "navidromeServer",
            titleRes = R.string.settings_navidrome_section_server,
            items = listOf(
                SettingsRow.Link(
                    key = "navidromeServer",
                    labelRes = R.string.settings_navidrome_server_title,
                    icon = Icons.Default.Dns,
                    open = { it.startNavidromeConfig() },
                    subtitle = {
                        it.navidrome.serverUrl.ifBlank {
                            stringResource(R.string.settings_navidrome_server_unconfigured)
                        }
                    }
                ),
                accountRow(),
                connectionRow()
            )
        )
    )
)

private fun accountRow(): SettingsRow = SettingsRow.StatusAction(
    key = "navidromeAccount",
    labelRes = R.string.settings_navidrome_account_label,
    status = { state ->
        if (state.navidrome.isSignedIn) {
            ActionStatus(
                titleRes = R.string.settings_navidrome_account_sign_out,
                icon = Icons.AutoMirrored.Filled.Logout,
                isDangerous = true,
                confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
            )
        } else {
            ActionStatus(
                titleRes = R.string.settings_navidrome_account_sign_in,
                icon = Icons.Default.LockOpen
            )
        }
    },
    perform = { vm, state ->
        if (state.navidrome.isSignedIn) vm.navidromeDelegate.requestSignOut() else vm.showNavidromeLoginForm()
    },
    subtitle = {
        if (it.navidrome.isSignedIn) {
            stringResource(R.string.settings_navidrome_account_signed_in_as, it.navidrome.userName)
        } else {
            stringResource(R.string.settings_navidrome_account_password)
        }
    },
    visibleWhen = { it.navidrome.hasServer }
)

private fun connectionRow(): SettingsRow = SettingsRow.StatusAction(
    key = "navidromeConnection",
    labelRes = R.string.settings_navidrome_connection_title,
    status = { state ->
        val connection = state.navidrome.connectionStatus
        ActionStatus(
            icon = Icons.Default.Sync,
            isEnabled = connection != NavidromeConnectionStatus.CHECKING,
            isBusy = connection == NavidromeConnectionStatus.CHECKING,
            hasFailed = connection == NavidromeConnectionStatus.FAILED
        )
    },
    perform = { vm, _ -> vm.navidromeDelegate.checkConnection(vm.viewModelScope) },
    subtitle = { connectionSubtitle(it.navidrome) },
    visibleWhen = { it.navidrome.isSignedIn }
)

internal fun navidromeFormOpen(state: SettingsUiState): Boolean =
    state.navidrome.configuring || state.navidrome.showLoginForm

@Composable
private fun connectionSubtitle(navidrome: NavidromeState): String = when (navidrome.connectionStatus) {
    NavidromeConnectionStatus.CHECKING -> stringResource(R.string.settings_navidrome_connection_checking)
    NavidromeConnectionStatus.CONNECTED -> navidrome.serverVersion?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.settings_navidrome_connection_connected_version, it) }
        ?: stringResource(R.string.settings_navidrome_connection_connected)
    NavidromeConnectionStatus.FAILED -> navidrome.connectionError
        ?: stringResource(R.string.settings_navidrome_signin_error_unreachable)
    NavidromeConnectionStatus.UNKNOWN -> stringResource(R.string.settings_navidrome_connection_unknown)
}

@Composable
fun NavidromeSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    when {
        uiState.navidrome.configuring -> NavidromeConfigForm(uiState, viewModel)
        uiState.navidrome.showLoginForm -> NavidromeSignInForm(uiState, viewModel)
        else -> SettingsSectionPane(navidromeSettings, uiState, viewModel)
    }
}
