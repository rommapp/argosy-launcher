package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.IgdbConnectionStatus
import com.nendo.argosy.ui.screens.settings.IgdbCredentialField
import com.nendo.argosy.ui.screens.settings.MetadataProvidersState
import com.nendo.argosy.ui.screens.settings.RescanNotice
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.menu.ActionStatus
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal val metadataProvidersSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    focusesOnTouch = true,
    groups = listOf(
        SettingsGroup(
            key = "igdb",
            titleRes = R.string.settings_metadata_section_igdb,
            items = igdbRows()
        ),
        SettingsGroup(
            key = "ra",
            titleRes = R.string.settings_metadata_section_ra,
            items = listOf(
                SettingsRow.Action(
                    key = "metadataRaWebApiKey",
                    labelRes = R.string.settings_metadata_ra_key_title,
                    icon = Icons.Default.Key,
                    perform = { it.raDelegate.openWebApiKeyEditor() },
                    subtitle = { stringResource(R.string.settings_metadata_ra_key_subtitle) },
                    trailingText = { raWebApiKeyValue(it.retroAchievements) },
                    focusesOnTap = true,
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
                )
            )
        ),
        SettingsGroup(
            key = "free",
            titleRes = R.string.settings_metadata_section_free,
            items = freeSourceRows()
        ),
        SettingsGroup(
            key = "library",
            titleRes = R.string.settings_metadata_section_library,
            items = libraryRows()
        )
    )
)

private fun igdbRows(): List<SettingsRow> = listOf(
    SettingsRow.Action(
        key = "igdbClientId",
        labelRes = R.string.settings_metadata_igdb_client_id_title,
        icon = Icons.Default.Badge,
        perform = { it.metadataProvidersDelegate.openEditor(IgdbCredentialField.CLIENT_ID) },
        subtitle = { stringResource(R.string.settings_metadata_igdb_client_id_subtitle) },
        trailingText = {
            it.metadataProviders.igdbClientId.ifBlank { stringResource(R.string.settings_metadata_value_not_set) }
        },
        focusesOnTap = true,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    ),
    SettingsRow.Action(
        key = "igdbSecret",
        labelRes = R.string.settings_metadata_igdb_secret_title,
        icon = Icons.Default.Key,
        perform = { it.metadataProvidersDelegate.openEditor(IgdbCredentialField.SECRET) },
        subtitle = { stringResource(R.string.settings_metadata_igdb_secret_subtitle) },
        trailingText = { secretValue(it.metadataProviders) },
        focusesOnTap = true,
        confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
    ),
    SettingsRow.StatusAction(
        key = "igdbStatus",
        labelRes = R.string.settings_metadata_igdb_status_title,
        status = { state ->
            val providers = state.metadataProviders
            ActionStatus(
                icon = Icons.Default.Wifi,
                isEnabled = providers.igdbConfigured && providers.igdbStatus != IgdbConnectionStatus.CHECKING
            )
        },
        perform = { vm, _ -> vm.metadataProvidersDelegate.verifyStored(vm.viewModelScope) },
        subtitle = { stringResource(R.string.settings_metadata_igdb_status_subtitle) },
        trailingText = { stringResource(it.metadataProviders.igdbStatus.labelRes()) }
    )
)

private fun freeSourceRows(): List<SettingsRow> = listOf(
    SettingsRow.Toggle(
        key = "hasheous",
        labelRes = R.string.settings_metadata_hasheous_title,
        isOn = { it.metadataProviders.hasheousEnabled },
        change = { vm, on -> vm.metadataProvidersDelegate.setHasheousEnabled(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_metadata_hasheous_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    ),
    SettingsRow.Toggle(
        key = "libretroThumbnails",
        labelRes = R.string.settings_metadata_thumbnails_title,
        isOn = { it.metadataProviders.libretroThumbnailsEnabled },
        change = { vm, on -> vm.metadataProvidersDelegate.setLibretroThumbnailsEnabled(vm.viewModelScope, on) },
        subtitle = { stringResource(R.string.settings_metadata_thumbnails_subtitle) },
        confirmResult = { InputResult.toggled(it) }
    )
)

private fun libraryRows(): List<SettingsRow> = listOf(
    SettingsRow.StatusAction(
        key = "refreshMetadata",
        labelRes = R.string.settings_metadata_refresh_title,
        status = { state ->
            ActionStatus(
                icon = Icons.Default.Refresh,
                isEnabled = !state.metadataProviders.jobRunning,
                isBusy = state.metadataProviders.refreshRunning
            )
        },
        perform = { vm, _ -> vm.metadataProvidersDelegate.refresh() },
        subtitle = { refreshSubtitle(it.metadataProviders) }
    ),
    SettingsRow.StatusAction(
        key = "scanForGames",
        labelRes = R.string.settings_metadata_scan_title,
        status = { state ->
            val providers = state.metadataProviders
            ActionStatus(
                icon = Icons.Default.FolderOpen,
                isEnabled = providers.romFolderSet && !providers.jobRunning,
                isBusy = providers.rescanRunning,
                confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
            )
        },
        perform = { vm, _ -> vm.metadataProvidersDelegate.openScanChooser() },
        subtitle = { scanSubtitle(it.metadataProviders) }
    ),
    SettingsRow.Action(
        key = "missingRoms",
        labelRes = R.string.settings_metadata_missing_title,
        icon = Icons.Default.ErrorOutline,
        perform = { it.navigateToSection(SettingsSection.MISSING_ROMS) },
        subtitle = {
            val missing = it.missingRoms.games.size
            pluralStringResource(R.plurals.settings_metadata_missing_subtitle, missing, missing)
        },
        focusesOnTap = true,
        visibleWhen = { it.missingRoms.games.isNotEmpty() }
    )
)

@StringRes
internal fun IgdbConnectionStatus.labelRes(): Int = when (this) {
    IgdbConnectionStatus.NOT_SET_UP -> R.string.settings_metadata_igdb_status_not_set_up
    IgdbConnectionStatus.CHECKING -> R.string.settings_metadata_igdb_status_checking
    IgdbConnectionStatus.CONNECTED -> R.string.settings_metadata_igdb_status_connected
    IgdbConnectionStatus.INVALID -> R.string.settings_metadata_igdb_status_invalid
    IgdbConnectionStatus.UNREACHABLE -> R.string.settings_metadata_igdb_status_unreachable
}

@Composable
fun MetadataProvidersSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val providers = uiState.metadataProviders
    SettingsSectionPane(metadataProvidersSettings, uiState, viewModel)
    ScanForGamesModal(
        visible = providers.showScanChooser,
        focusIndex = providers.scanChooserFocus,
        onMove = { viewModel.moveScanChooser(it) },
        onConfirm = { viewModel.confirmScanChooser() },
        onChoose = { viewModel.chooseScanMode(it) },
        onDismiss = { viewModel.closeScanChooser() }
    )
}

@Composable
private fun refreshSubtitle(providers: MetadataProvidersState): String = if (providers.refreshRunning) {
    pluralStringResource(
        R.plurals.settings_metadata_refresh_progress,
        providers.refreshTotal,
        providers.refreshEvaluated,
        providers.refreshTotal
    )
} else {
    stringResource(R.string.settings_metadata_refresh_subtitle)
}

@Composable
private fun scanSubtitle(providers: MetadataProvidersState): String = when {
    !providers.romFolderSet -> stringResource(R.string.settings_metadata_scan_no_folder)
    providers.rescanRunning && providers.refreshTotal > 0 -> pluralStringResource(
        R.plurals.settings_metadata_scan_progress,
        providers.refreshTotal,
        providers.refreshEvaluated,
        providers.refreshTotal
    )
    providers.rescanRunning -> stringResource(R.string.settings_metadata_scan_looking)
    providers.rescanNotice == RescanNotice.NO_FOLDER -> stringResource(R.string.settings_metadata_scan_no_folder)
    providers.rescanNotice == RescanNotice.FOLDER_UNREACHABLE -> stringResource(R.string.settings_metadata_scan_unreachable)
    providers.rescanNotice == RescanNotice.ALL_MISSING -> stringResource(R.string.settings_metadata_scan_all_missing)
    else -> stringResource(R.string.settings_metadata_scan_subtitle)
}

@Composable
private fun secretValue(providers: MetadataProvidersState): String {
    val suffix = providers.igdbSecretSuffix
    return when {
        !providers.hasIgdbSecret -> stringResource(R.string.settings_metadata_value_not_set)
        suffix != null -> stringResource(R.string.settings_metadata_value_saved, suffix)
        else -> stringResource(R.string.settings_metadata_value_saved_short)
    }
}
