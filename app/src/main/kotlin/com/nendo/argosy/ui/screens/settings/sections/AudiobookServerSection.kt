package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.common.serverName
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.AudiobookServerExit
import com.nendo.argosy.ui.screens.settings.AudiobookServerPage
import com.nendo.argosy.ui.screens.settings.AudiobookshelfConnection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.AudiobookshelfFormPane
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.webpage.AudiobookshelfLoginActivity

internal val audiobookServerSettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "audiobookServer",
            titleRes = R.string.settings_audiobookshelf_section_server,
            items = listOf(browserRow(), passwordRow(), connectionRow(), secondAddressRow(), signOutRow(), removeRow())
        )
    )
)

private fun isSignedOut(state: SettingsUiState): Boolean = state.audiobookshelf.server?.isSignedIn == false

private fun browserRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookServerBrowser",
    labelRes = R.string.settings_audiobookshelf_browser_title,
    status = {
        ActionStatus(
            icon = Icons.Default.LockOpen,
            isEnabled = it.audiobookshelf.page?.isBrowserSignInRunning != true
        )
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.startBrowserSignIn(vm.viewModelScope) },
    subtitle = {
        it.audiobookshelf.page?.browserLoginLabel
            ?: stringResource(R.string.settings_audiobookshelf_browser_subtitle)
    },
    visibleWhen = { isSignedOut(it) && it.audiobookshelf.page?.allowsBrowser == true }
)

private fun passwordRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookServerPassword",
    labelRes = R.string.settings_audiobookshelf_password_title,
    status = { ActionStatus(icon = Icons.Default.Password) },
    perform = { vm, _ ->
        vm.audiobookshelfDelegate.openPasswordForm()
        vm.setFocusIndex(0)
    },
    visibleWhen = { isSignedOut(it) && it.audiobookshelf.page?.allowsPassword == true }
)

private fun connectionRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookServerConnection",
    labelRes = R.string.settings_audiobookshelf_connection_title,
    status = { state ->
        val isChecking = state.audiobookshelf.page?.connection == AudiobookshelfConnection.CHECKING
        ActionStatus(
            icon = Icons.Default.Sync,
            isEnabled = !isChecking,
            isBusy = isChecking,
            hasFailed = state.audiobookshelf.page?.errorRes != null
        )
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.checkConnection(vm.viewModelScope) },
    subtitle = { state ->
        val page = state.audiobookshelf.page
        val address = page?.reachedAt?.takeIf {
            state.audiobookshelf.server?.secondAddress != null && page.connection == AudiobookshelfConnection.CONNECTED
        }
        val answer = page?.let { connectionSubtitle(it) }.orEmpty()
        if (address == null) {
            answer
        } else {
            stringResource(R.string.settings_audiobookshelf_connection_through, answer, serverName(address))
        }
    }
)

private fun secondAddressRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookServerSecondAddress",
    labelRes = R.string.settings_audiobookshelf_second_title,
    status = { ActionStatus(icon = Icons.Default.AddLink) },
    perform = { vm, state ->
        vm.audiobookshelfDelegate.openSecondAddressForm(state.audiobookshelf.server?.secondAddress)
        vm.setFocusIndex(0)
    },
    subtitle = {
        it.audiobookshelf.server?.secondAddress ?: stringResource(R.string.settings_audiobookshelf_second_none)
    },
    visibleWhen = { it.audiobookshelf.server != null }
)

private fun signOutRow(): SettingsRow = exitRow(
    key = "audiobookServerSignOut",
    exit = AudiobookServerExit.SIGN_OUT,
    icon = Icons.AutoMirrored.Filled.Logout,
    subtitle = { stringResource(R.string.settings_audiobookshelf_signed_in_as, it.audiobookshelf.server?.userName.orEmpty()) },
    visibleWhen = { it.audiobookshelf.server?.isSignedIn == true }
)

private fun removeRow(): SettingsRow = exitRow(
    key = "audiobookServerRemove",
    exit = AudiobookServerExit.REMOVE,
    icon = Icons.Default.Delete,
    subtitle = { it.audiobookshelf.server?.address.orEmpty() },
    visibleWhen = { it.audiobookshelf.server != null }
)

private fun exitRow(
    key: String,
    exit: AudiobookServerExit,
    icon: ImageVector,
    subtitle: @Composable (SettingsUiState) -> String,
    visibleWhen: (SettingsUiState) -> Boolean
): SettingsRow = SettingsRow.StatusAction(
    key = key,
    labelRes = when (exit) {
        AudiobookServerExit.SIGN_OUT -> R.string.settings_audiobookshelf_signout_row
        AudiobookServerExit.REMOVE -> R.string.settings_audiobookshelf_remove_row
    },
    status = {
        ActionStatus(icon = icon, isDangerous = true, confirmResult = InputResult.handled(SoundType.OPEN_MODAL))
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.requestExit(vm.viewModelScope, exit) },
    subtitle = subtitle,
    visibleWhen = visibleWhen
)

@Composable
private fun connectionSubtitle(page: AudiobookServerPage): String {
    if (page.errorRes != null) return stringResource(page.errorRes)
    return when (page.connection) {
        AudiobookshelfConnection.CHECKING -> stringResource(R.string.settings_audiobookshelf_connection_checking)
        AudiobookshelfConnection.CONNECTED -> {
            val version = page.version.orEmpty()
            val count = page.itemCount
            if (count == null) {
                stringResource(R.string.settings_audiobookshelf_connection_connected, version)
            } else {
                pluralStringResource(R.plurals.settings_audiobookshelf_connection_titles, count, version, count)
            }
        }
        AudiobookshelfConnection.FAILED,
        AudiobookshelfConnection.UNKNOWN -> stringResource(R.string.settings_audiobookshelf_connection_unknown)
    }
}

/**
 * The page of one Audiobookshelf server, where the player signs in, signs out and removes it.
 */
@Composable
fun AudiobookServerSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    LaunchedEffect(uiState.audiobookshelf.opensLoginPage) {
        if (!uiState.audiobookshelf.opensLoginPage) return@LaunchedEffect
        viewModel.audiobookshelfDelegate.loginPageOpened()
        AudiobookshelfLoginActivity.start(context)
    }
    val form = uiState.audiobookshelf.form
    if (form == null) {
        SettingsSectionPane(audiobookServerSettings, uiState, viewModel)
    } else {
        AudiobookshelfFormPane(form, uiState.focusedIndex, viewModel)
    }
}
