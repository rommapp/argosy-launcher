package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nendo.argosy.ui.screens.settings.SYNC_REGION_MODE_PICKER_KEY
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SyncSettingsState
import com.nendo.argosy.ui.screens.settings.components.PlatformFiltersModal
import com.nendo.argosy.ui.screens.settings.components.RegionPriorityPopup
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.components.SyncFiltersModal
import com.nendo.argosy.ui.screens.settings.menu.pickerTokenFor

@Composable
fun SyncSettingsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val sync = uiState.syncSettings
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshUsageStatsPermission()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSectionPane(syncSettingsList, uiState, viewModel)
        if (sync.showPlatformFiltersModal) PlatformFilters(sync, viewModel)
        if (sync.showSyncFiltersModal) {
            SyncFilters(sync, viewModel, uiState.pickerTokenFor(SYNC_REGION_MODE_PICKER_KEY))
        }
        if (sync.showRegionPriority) RegionPriority(sync, viewModel)
    }
}

@Composable
private fun PlatformFilters(sync: SyncSettingsState, viewModel: SettingsViewModel) {
    PlatformFiltersModal(
        platforms = sync.platformFiltersList,
        filterMode = sync.platformFilterMode,
        searchQuery = sync.platformFilterSearchQuery,
        focusIndex = sync.platformFiltersModalFocusIndex,
        isLoading = sync.isLoadingPlatforms,
        headerFocused = sync.platformFiltersHeaderFocused,
        headerIndex = sync.platformFiltersHeaderIndex,
        searchActive = sync.platformFiltersSearchActive,
        sortMenuOpen = sync.platformFiltersSortMenuOpen,
        sortMenuIndex = sync.platformFiltersSortMenuIndex,
        onTogglePlatform = { viewModel.togglePlatformSyncEnabled(it) },
        onSearchQueryChange = { viewModel.setPlatformFilterSearchQuery(it) },
        onSortModeChange = {
            viewModel.setPlatformFilterSortMode(it)
            viewModel.closePlatformSortMenu()
        },
        onFilterModeChange = { viewModel.cyclePlatformFilterMode() },
        onOpenSearch = { viewModel.openPlatformSearch() },
        onCloseSearch = { viewModel.closePlatformSearch() },
        onOpenSortMenu = { viewModel.openPlatformSortMenu() },
        onCloseSortMenu = { viewModel.closePlatformSortMenu() },
        onDismiss = { viewModel.dismissPlatformFiltersModal() }
    )
}

@Composable
private fun SyncFilters(sync: SyncSettingsState, viewModel: SettingsViewModel, regionModePickerToken: Int) {
    SyncFiltersModal(
        syncFilters = sync.syncFilters,
        focusIndex = sync.syncFiltersModalFocusIndex,
        showRegionPicker = sync.showRegionPicker,
        regionPickerFocusIndex = sync.regionPickerFocusIndex,
        onToggleRegion = { viewModel.toggleRegion(it) },
        onToggleRegionMode = { viewModel.toggleRegionMode() },
        onToggleExcludeBeta = { viewModel.setExcludeBeta(it) },
        onToggleExcludePrototype = { viewModel.setExcludePrototype(it) },
        onToggleExcludeDemo = { viewModel.setExcludeDemo(it) },
        onToggleExcludeHack = { viewModel.setExcludeHack(it) },
        onToggleExcludeUnofficial = { viewModel.setExcludeUnofficial(it) },
        onToggleDeleteOrphans = { viewModel.setDeleteOrphans(it) },
        onShowRegionPicker = { viewModel.showRegionPicker() },
        onDismissRegionPicker = { viewModel.dismissRegionPicker() },
        onDismiss = { viewModel.dismissSyncFiltersModal() },
        regionModePickerToken = regionModePickerToken
    )
}

@Composable
private fun RegionPriority(sync: SyncSettingsState, viewModel: SettingsViewModel) {
    RegionPriorityPopup(
        order = sync.regionPriority,
        focusIndex = sync.regionPriorityFocusIndex,
        heldRegion = sync.regionPriorityHeld,
        onFocus = { viewModel.focusRegionPriority(it) },
        onLift = { viewModel.liftRegionPriority() },
        onLiftAt = { viewModel.liftRegionPriorityAt(it) },
        onMoveTo = { region, index -> viewModel.moveRegionPriorityTo(region, index) },
        onDrop = { viewModel.dropRegionPriority() },
        onBack = { viewModel.backRegionPriority() }
    )
}
