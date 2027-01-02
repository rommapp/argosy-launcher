package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.NavigationPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.AudiobookServerUi
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.AudiobookshelfFormPane
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routePushSection

private const val MAX_SERVERS = 12

internal val audiobookshelfSettings = SettingsSectionList(
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "audiobookshelfServers",
            titleRes = R.string.settings_audiobookshelf_section_servers,
            items = List(MAX_SERVERS, ::serverRow) + addServerRow()
        ),
        SettingsGroup(
            key = "audiobookshelfDownloads",
            titleRes = R.string.settings_audiobookshelf_section_downloads,
            items = listOf(locationRow(), internalStorageRow())
        )
    )
)

private fun serverRow(slot: Int): SettingsRow = SettingsRow.Custom(
    key = "audiobookshelfServer$slot",
    labelRes = R.string.settings_audiobookshelf_server_title,
    onConfirm = { vm, state ->
        state.audiobookshelf.servers.getOrNull(slot)?.let { openAudiobookServer(vm, it.id) }
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    visibleWhen = { slot in it.audiobookshelf.servers.indices },
    content = { state, vm, isFocused, focusIndex ->
        state.audiobookshelf.servers.getOrNull(slot)?.let { server ->
            NavigationPreference(
                icon = Icons.Default.Dns,
                title = server.name,
                subtitle = serverAccount(server),
                isFocused = isFocused,
                onClick = {
                    vm.setFocusIndex(focusIndex)
                    openAudiobookServer(vm, server.id)
                }
            )
        }
    }
)

@Composable
private fun serverAccount(server: AudiobookServerUi): String = when {
    server.isSignedIn -> stringResource(R.string.settings_audiobookshelf_server_signed_in, server.userName.orEmpty())
    server.needsSignIn -> stringResource(R.string.settings_audiobookshelf_server_needs_sign_in)
    else -> stringResource(R.string.settings_audiobookshelf_server_signed_out)
}

private fun addServerRow(): SettingsRow = SettingsRow.StatusAction(
    key = "audiobookshelfAddServer",
    labelRes = R.string.settings_audiobookshelf_add_server,
    status = { ActionStatus(icon = Icons.Default.Add) },
    perform = { vm, _ ->
        vm.audiobookshelfDelegate.openAddressForm()
        vm.setFocusIndex(0)
    },
    visibleWhen = { it.audiobookshelf.servers.size < MAX_SERVERS }
)

internal fun openAudiobookServer(viewModel: SettingsViewModel, serverId: String) {
    viewModel.audiobookshelfDelegate.openServer(viewModel.viewModelScope, serverId)
    routePushSection(viewModel, SettingsSection.AUDIOBOOKSHELF_SERVER)
}

private fun hasDownloadSettings(state: SettingsUiState): Boolean =
    state.audiobookshelf.servers.isNotEmpty() || state.audiobookshelf.downloads.isNotEmpty()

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

internal fun audiobookshelfFormOpen(state: SettingsUiState): Boolean = state.audiobookshelf.form != null

@Composable
fun AudiobookshelfSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val form = uiState.audiobookshelf.form
    if (form == null) {
        SettingsSectionPane(audiobookshelfSettings, uiState, viewModel)
    } else {
        AudiobookshelfFormPane(form, uiState.focusedIndex, viewModel)
    }
}
