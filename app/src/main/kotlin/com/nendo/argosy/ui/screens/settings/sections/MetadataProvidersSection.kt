package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.screens.settings.IgdbConnectionStatus
import com.nendo.argosy.ui.screens.settings.IgdbCredentialField
import com.nendo.argosy.ui.screens.settings.MetadataProvidersState
import com.nendo.argosy.ui.screens.settings.RescanNotice
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionHeader
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens

internal sealed class MetadataProvidersItem(val key: String, val section: String) {
    val isFocusable: Boolean get() = this is SearchableSetting

    class Header(key: String, section: String, @StringRes val titleRes: Int) : MetadataProvidersItem(key, section)

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int
    ) : MetadataProvidersItem(key, section), SearchableSetting

    data object IgdbClientId : Row("igdbClientId", "igdb", R.string.settings_metadata_igdb_client_id_title)
    data object IgdbSecret : Row("igdbSecret", "igdb", R.string.settings_metadata_igdb_secret_title)
    data object IgdbStatus : Row("igdbStatus", "igdb", R.string.settings_metadata_igdb_status_title)
    data object RaWebApiKey : Row("metadataRaWebApiKey", "ra", R.string.settings_metadata_ra_key_title)
    data object Hasheous : Row("hasheous", "free", R.string.settings_metadata_hasheous_title)
    data object LibretroThumbnails : Row("libretroThumbnails", "free", R.string.settings_metadata_thumbnails_title)
    data object Refresh : Row("refreshMetadata", "library", R.string.settings_metadata_refresh_title)
    data object ScanForGames : Row("scanForGames", "library", R.string.settings_metadata_scan_title)
    data object MissingRoms : Row("missingRoms", "library", R.string.settings_metadata_missing_title)

    companion object {
        val ALL: List<MetadataProvidersItem>
            get() = listOf(
                Header("igdbHeader", "igdb", R.string.settings_metadata_section_igdb),
                IgdbClientId, IgdbSecret, IgdbStatus,
                Header("raHeader", "ra", R.string.settings_metadata_section_ra),
                RaWebApiKey,
                Header("freeHeader", "free", R.string.settings_metadata_section_free),
                Hasheous, LibretroThumbnails,
                Header("libraryHeader", "library", R.string.settings_metadata_section_library),
                Refresh, ScanForGames, MissingRoms
            )
    }
}

internal data class MetadataProvidersLayoutState(val missingCount: Int = 0) {
    companion object {
        fun from(state: SettingsUiState) = MetadataProvidersLayoutState(state.missingRoms.games.size)
    }
}

internal val metadataProvidersLayout = SettingsLayout<MetadataProvidersItem, MetadataProvidersLayoutState>(
    allItems = MetadataProvidersItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item != MetadataProvidersItem.MissingRoms || state.missingCount > 0 },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            "igdb" -> R.string.settings_metadata_section_igdb
            "ra" -> R.string.settings_metadata_section_ra
            "free" -> R.string.settings_metadata_section_free
            "library" -> R.string.settings_metadata_section_library
            else -> null
        }
    }
)

internal fun metadataProvidersItemAtFocusIndex(index: Int, state: SettingsUiState): MetadataProvidersItem? =
    metadataProvidersLayout.itemAtFocusIndex(index, MetadataProvidersLayoutState.from(state))

internal fun metadataProvidersMaxFocusIndex(state: SettingsUiState): Int =
    metadataProvidersLayout.maxFocusIndex(MetadataProvidersLayoutState.from(state))

internal fun metadataProvidersSections(state: SettingsUiState) =
    metadataProvidersLayout.buildSections(MetadataProvidersLayoutState.from(state))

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
    val missingCount = uiState.missingRoms.games.size
    val context = LocalContext.current
    val layoutState = remember(missingCount) { MetadataProvidersLayoutState(missingCount) }
    val visibleItems = remember(layoutState) { metadataProvidersLayout.visibleItems(layoutState) }
    val sections = remember(context, layoutState) { metadataProvidersLayout.buildSections(layoutState, context) }

    fun isFocused(item: MetadataProvidersItem): Boolean =
        uiState.focusedIndex == metadataProvidersLayout.focusIndexOf(item, layoutState)

    fun focusThen(item: MetadataProvidersItem, action: () -> Unit) {
        viewModel.setFocusIndex(metadataProvidersLayout.focusIndexOf(item, layoutState))
        action()
    }

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { metadataProvidersLayout.focusToListIndex(it, layoutState) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it is MetadataProvidersItem.Header },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            is MetadataProvidersItem.Header -> {
                if (item.key != "igdbHeader") Spacer(modifier = Modifier.height(Dimens.spacingSm))
                SectionHeader(stringResource(item.titleRes))
            }
            is MetadataProvidersItem.IgdbClientId -> ActionPreference(
                icon = Icons.Default.Badge,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_igdb_client_id_subtitle),
                trailingText = providers.igdbClientId.ifBlank { stringResource(R.string.settings_metadata_value_not_set) },
                isFocused = isFocused(item),
                onClick = { focusThen(item) { viewModel.openIgdbEditor(IgdbCredentialField.CLIENT_ID) } }
            )
            is MetadataProvidersItem.IgdbSecret -> ActionPreference(
                icon = Icons.Default.Key,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_igdb_secret_subtitle),
                trailingText = secretValue(providers),
                isFocused = isFocused(item),
                onClick = { focusThen(item) { viewModel.openIgdbEditor(IgdbCredentialField.SECRET) } }
            )
            is MetadataProvidersItem.IgdbStatus -> ActionPreference(
                icon = Icons.Default.Wifi,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_igdb_status_subtitle),
                trailingText = stringResource(providers.igdbStatus.labelRes()),
                isFocused = isFocused(item),
                isEnabled = providers.igdbConfigured && providers.igdbStatus != IgdbConnectionStatus.CHECKING,
                onClick = { focusThen(item) { viewModel.verifyIgdbCredentials() } }
            )
            is MetadataProvidersItem.RaWebApiKey -> ActionPreference(
                icon = Icons.Default.Key,
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_ra_key_subtitle),
                trailingText = raWebApiKeyValue(uiState.retroAchievements),
                isFocused = isFocused(item),
                onClick = { focusThen(item) { viewModel.openRAWebApiKeyEditor() } }
            )
            is MetadataProvidersItem.Hasheous -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_hasheous_subtitle),
                isEnabled = providers.hasheousEnabled,
                isFocused = isFocused(item),
                onToggle = { enabled -> focusThen(item) { viewModel.setHasheousEnabled(enabled) } }
            )
            is MetadataProvidersItem.LibretroThumbnails -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_metadata_thumbnails_subtitle),
                isEnabled = providers.libretroThumbnailsEnabled,
                isFocused = isFocused(item),
                onToggle = { enabled -> focusThen(item) { viewModel.setLibretroThumbnailsEnabled(enabled) } }
            )
            is MetadataProvidersItem.Refresh -> ActionPreference(
                icon = Icons.Default.Refresh,
                title = stringResource(item.labelRes),
                subtitle = if (providers.refreshRunning) {
                    pluralStringResource(
                        R.plurals.settings_metadata_refresh_progress,
                        providers.refreshTotal,
                        providers.refreshEvaluated,
                        providers.refreshTotal
                    )
                } else {
                    stringResource(R.string.settings_metadata_refresh_subtitle)
                },
                isFocused = isFocused(item),
                isEnabled = !providers.jobRunning,
                spinIcon = providers.refreshRunning,
                onClick = { focusThen(item) { viewModel.refreshLocalMetadata() } }
            )
            is MetadataProvidersItem.ScanForGames -> ActionPreference(
                icon = Icons.Default.FolderOpen,
                title = stringResource(item.labelRes),
                subtitle = scanSubtitle(providers),
                isFocused = isFocused(item),
                isEnabled = providers.romFolderSet && !providers.jobRunning,
                spinIcon = providers.rescanRunning,
                onClick = { focusThen(item) { viewModel.openScanChooser() } }
            )
            is MetadataProvidersItem.MissingRoms -> ActionPreference(
                icon = Icons.Default.ErrorOutline,
                title = stringResource(item.labelRes),
                subtitle = pluralStringResource(R.plurals.settings_metadata_missing_subtitle, missingCount, missingCount),
                isFocused = isFocused(item),
                onClick = { focusThen(item) { viewModel.navigateToSection(SettingsSection.MISSING_ROMS) } }
            )
        }
    }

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
