package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.AudiobookshelfConnection
import com.nendo.argosy.ui.screens.settings.AudiobookshelfState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.AudiobookshelfFormPane
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.webpage.AudiobookshelfLoginActivity

internal val audiobookshelfSettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "audiobookshelfServer",
            titleRes = R.string.settings_audiobookshelf_section_server,
            items = listOf(
                SettingsRow.Link(
                    key = "audiobookshelfServer",
                    labelRes = R.string.settings_audiobookshelf_server_title,
                    icon = Icons.Default.Dns,
                    open = {
                        it.audiobookshelfDelegate.openAddressForm()
                        it.setFocusIndex(0)
                    },
                    subtitle = {
                        it.audiobookshelf.serverUrl.ifBlank {
                            stringResource(R.string.settings_audiobookshelf_server_unconfigured)
                        }
                    }
                ),
                browserRow(),
                passwordRow(),
                connectionRow(),
                signOutRow()
            )
        ),
        SettingsGroup(
            key = "audiobookshelfDownloads",
            titleRes = R.string.settings_audiobookshelf_section_downloads,
            items = listOf(locationRow(), internalStorageRow())
        )
    )
)

private fun hasDownloadSettings(state: SettingsUiState): Boolean =
    state.audiobookshelf.hasServer || state.audiobookshelf.downloads.isNotEmpty()

private fun locationRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfLocation",
    labelRes = R.string.settings_audiobookshelf_location_title,
    status = {
        val isMoving = it.audiobookshelf.isMovingBooks
        ActionStatus(icon = Icons.Default.Folder, isEnabled = !isMoving, isBusy = isMoving)
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.openLocationPicker() },
    subtitle = { state ->
        when {
            state.audiobookshelf.isMovingBooks -> stringResource(R.string.settings_audiobookshelf_location_moving)
            else -> state.audiobookshelf.location?.let(::formatStoragePath)
                ?: stringResource(R.string.settings_audiobookshelf_location_internal)
        }
    },
    visibleWhen = ::hasDownloadSettings
)

private fun internalStorageRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfInternalStorage",
    labelRes = R.string.settings_audiobookshelf_location_reset,
    status = { ActionStatus(icon = Icons.Default.PhoneAndroid, isEnabled = !it.audiobookshelf.isMovingBooks) },
    perform = { vm, _ -> vm.audiobookshelfDelegate.chooseLocation(vm.viewModelScope, null) },
    visibleWhen = { hasDownloadSettings(it) && it.audiobookshelf.location != null }
)

private fun browserRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfBrowser",
    labelRes = R.string.settings_audiobookshelf_browser_title,
    status = { state ->
        ActionStatus(
            icon = Icons.Default.LockOpen,
            isEnabled = !state.audiobookshelf.isBrowserSignInRunning
        )
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.startBrowserSignIn(vm.viewModelScope) },
    subtitle = {
        it.audiobookshelf.browserLoginLabel ?: stringResource(R.string.settings_audiobookshelf_browser_subtitle)
    },
    visibleWhen = { it.audiobookshelf.hasServer && !it.audiobookshelf.isSignedIn && it.audiobookshelf.allowsBrowser }
)

private fun passwordRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfPassword",
    labelRes = R.string.settings_audiobookshelf_password_title,
    status = { ActionStatus(icon = Icons.Default.Password) },
    perform = { vm, _ ->
        vm.audiobookshelfDelegate.openPasswordForm()
        vm.setFocusIndex(0)
    },
    visibleWhen = { it.audiobookshelf.hasServer && !it.audiobookshelf.isSignedIn && it.audiobookshelf.allowsPassword }
)

private fun signOutRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfSignOut",
    labelRes = R.string.settings_audiobookshelf_signout_row,
    status = {
        ActionStatus(
            icon = Icons.AutoMirrored.Filled.Logout,
            isDangerous = true,
            confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
        )
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.requestSignOut() },
    subtitle = { stringResource(R.string.settings_audiobookshelf_signed_in_as, it.audiobookshelf.userName) },
    visibleWhen = { it.audiobookshelf.isSignedIn }
)

private fun connectionRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfConnection",
    labelRes = R.string.settings_audiobookshelf_connection_title,
    status = { state ->
        val connection = state.audiobookshelf.connection
        ActionStatus(
            icon = Icons.Default.Sync,
            isEnabled = connection != AudiobookshelfConnection.CHECKING,
            isBusy = connection == AudiobookshelfConnection.CHECKING,
            hasFailed = state.audiobookshelf.errorRes != null
        )
    },
    perform = { vm, _ -> vm.audiobookshelfDelegate.checkConnection(vm.viewModelScope) },
    subtitle = { connectionSubtitle(it.audiobookshelf) },
    visibleWhen = { it.audiobookshelf.hasServer }
)

@Composable
private fun connectionSubtitle(state: AudiobookshelfState): String {
    if (state.errorRes != null) return stringResource(state.errorRes)
    return when (state.connection) {
        AudiobookshelfConnection.CHECKING -> stringResource(R.string.settings_audiobookshelf_connection_checking)
        AudiobookshelfConnection.CONNECTED -> {
            val version = state.serverVersion.orEmpty()
            val count = state.itemCount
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

internal fun audiobookshelfFormOpen(state: SettingsUiState): Boolean = state.audiobookshelf.form != null

@Composable
fun AudiobookshelfSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val context = LocalContext.current
    LaunchedEffect(uiState.audiobookshelf.opensLoginPage) {
        if (!uiState.audiobookshelf.opensLoginPage) return@LaunchedEffect
        viewModel.audiobookshelfDelegate.loginPageOpened()
        AudiobookshelfLoginActivity.start(context)
    }
    val form = uiState.audiobookshelf.form
    if (form == null) {
        SettingsSectionPane(audiobookshelfSettings, uiState, viewModel)
    } else {
        AudiobookshelfFormPane(form, uiState.focusedIndex, viewModel)
    }
}
