package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.cache.ImageCacheProgress
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.preferences.DownloadDefaults
import com.nendo.argosy.data.preferences.RegionFilterMode
import com.nendo.argosy.data.preferences.SyncFilterPreferences
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ImageCachePreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeShowPlatformFiltersModal
import com.nendo.argosy.ui.screens.settings.routeShowRegionPriority
import com.nendo.argosy.ui.screens.settings.routeShowSyncFiltersModal
import com.nendo.argosy.ui.screens.settings.routeToggleBoxArtCache
import com.nendo.argosy.ui.screens.settings.routeToggleSyncScreenshots
import com.nendo.argosy.ui.screens.settings.routeToggleUploadScreenshots
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val REGION_PRIORITY_PREVIEW_COUNT = 3
private const val PROGRESS_TITLE_MAX_LENGTH = 30

internal val syncSettingsList = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "filters",
            titleRes = null,
            items = listOf(
                SettingsRow.Action(
                    key = "platformFilters",
                    labelRes = R.string.settings_sync_platform_filters_title,
                    icon = Icons.Default.FilterList,
                    perform = ::routeShowPlatformFiltersModal,
                    subtitle = { platformFiltersSubtitle(it) }
                ),
                SettingsRow.Action(
                    key = "metadataFilters",
                    labelRes = R.string.settings_sync_metadata_filters_title,
                    icon = Icons.Default.Tune,
                    perform = ::routeShowSyncFiltersModal,
                    subtitle = { buildFiltersSubtitle(LocalContext.current, it.syncSettings.syncFilters) }
                ),
                SettingsRow.Action(
                    key = "regionPriority",
                    labelRes = R.string.settings_sync_region_priority_title,
                    icon = Icons.Default.SwapVert,
                    perform = ::routeShowRegionPriority,
                    subtitle = {
                        stringResource(
                            R.string.settings_sync_region_priority_subtitle,
                            it.syncSettings.regionPriority.take(REGION_PRIORITY_PREVIEW_COUNT).joinToString(", ")
                        )
                    }
                )
            )
        ),
        SettingsGroup(
            key = "media",
            titleRes = R.string.settings_sync_section_media,
            items = listOf(
                SettingsRow.Toggle(
                    key = "cacheScreenshots",
                    labelRes = R.string.settings_sync_cache_screenshots_title,
                    isOn = { it.server.syncScreenshotsEnabled },
                    change = { vm, _ -> routeToggleSyncScreenshots(vm) },
                    subtitle = { stringResource(R.string.settings_sync_cache_screenshots_subtitle) }
                ),
                SettingsRow.Toggle(
                    key = "cacheBoxArt",
                    labelRes = R.string.settings_sync_cache_box_art_title,
                    isOn = { it.server.boxArtCacheEnabled },
                    change = { vm, _ -> routeToggleBoxArtCache(vm) },
                    subtitle = { stringResource(R.string.settings_sync_cache_box_art_subtitle) }
                ),
                uploadScreenshotsRow(),
                imageCacheLocationRow()
            )
        ),
        SettingsGroup(
            key = "downloads",
            titleRes = R.string.settings_sync_section_download_defaults,
            items = DownloadDefaults.CONFIGURABLE_KEYS.map(::downloadCategoryRow)
        )
    )
)

@StringRes
private fun downloadCategoryLabelRes(key: String): Int =
    if (key == DownloadDefaults.OTHER_KEY) {
        R.string.settings_sync_download_category_other
    } else {
        VariantCategory.fromKey(key).labelRes
    }

internal fun downloadCategoryLabel(context: Context, key: String): String =
    context.getString(downloadCategoryLabelRes(key))

private fun downloadCategoryRow(categoryKey: String): SettingsRow = SettingsRow.Toggle(
    key = "dl_$categoryKey",
    labelRes = downloadCategoryLabelRes(categoryKey),
    isOn = { it.syncSettings.downloadDefaults[categoryKey] ?: DownloadDefaults.FACTORY[categoryKey] ?: false },
    change = { vm, on -> vm.syncDelegate.setDownloadCategoryDefault(vm.viewModelScope, categoryKey, on) },
    subtitle = {
        stringResource(
            R.string.settings_sync_download_category_subtitle,
            stringResource(downloadCategoryLabelRes(categoryKey)).lowercase()
        )
    }
)

private fun uploadScreenshotsRow(): SettingsRow = SettingsRow.Custom(
    key = "uploadScreenshots",
    labelRes = R.string.settings_sync_upload_screenshots_title,
    onConfirm = { vm, state ->
        if (state.server.screenshotUploadSupported) {
            routeToggleUploadScreenshots(vm)
            InputResult.handled(SoundType.TOGGLE)
        } else {
            InputResult.HANDLED
        }
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, _ ->
        val supported = uiState.server.screenshotUploadSupported
        Box(modifier = Modifier.alpha(if (supported) 1f else ComponentDefaults.RowFrame.disabledContentAlpha)) {
            SwitchPreference(
                title = stringResource(R.string.settings_sync_upload_screenshots_title),
                subtitle = if (supported) {
                    null
                } else {
                    stringResource(R.string.settings_sync_upload_screenshots_subtitle_unsupported)
                },
                isEnabled = supported && uiState.server.uploadScreenshotsEnabled,
                isFocused = isFocused,
                onToggle = { if (supported) routeToggleUploadScreenshots(viewModel) }
            )
        }
    }
)

private fun imageCacheLocationRow(): SettingsRow = SettingsRow.Custom(
    key = "imageCacheLocation",
    labelRes = R.string.settings_sync_image_cache_title,
    onConfirm = { vm, state ->
        when {
            state.syncSettings.isImageCacheMigrating -> Unit
            state.syncSettings.imageCacheActionIndex == 0 -> vm.syncDelegate.openImageCachePicker(vm.viewModelScope)
            else -> vm.syncDelegate.resetImageCacheToDefault(vm.viewModelScope)
        }
        InputResult.HANDLED
    },
    onAdjust = { vm, _, direction ->
        vm.syncDelegate.moveImageCacheActionFocus(direction)
        InputResult.HANDLED
    },
    content = { uiState, viewModel, isFocused, _ -> ImageCacheLocationRow(uiState, viewModel, isFocused) }
)

@Composable
private fun ImageCacheLocationRow(uiState: SettingsUiState, viewModel: SettingsViewModel, isFocused: Boolean) {
    val progress by viewModel.imageCacheProgress.collectAsState()
    val cachePath = uiState.syncSettings.imageCachePath
    ImageCachePreference(
        title = stringResource(R.string.settings_sync_image_cache_title),
        displayPath = if (cachePath != null) {
            "${cachePath.substringAfterLast("/")}/argosy_images"
        } else {
            stringResource(R.string.settings_sync_image_cache_path_internal)
        },
        hasCustomPath = cachePath != null,
        isFocused = isFocused,
        actionIndex = uiState.syncSettings.imageCacheActionIndex,
        isMigrating = uiState.syncSettings.isImageCacheMigrating,
        onChange = { viewModel.syncDelegate.openImageCachePicker(viewModel.viewModelScope) },
        onReset = { viewModel.syncDelegate.resetImageCacheToDefault(viewModel.viewModelScope) }
    )
    if (progress.isProcessing) {
        Spacer(modifier = Modifier.height(Dimens.spacingSm + Dimens.spacingMd))
        ImageCacheProgressItem(progress)
    }
}

@Composable
private fun platformFiltersSubtitle(uiState: SettingsUiState): String {
    val total = uiState.syncSettings.totalPlatforms
    return if (total > 0) {
        stringResource(
            R.string.settings_sync_platform_filters_subtitle_count,
            uiState.syncSettings.enabledPlatformCount,
            total
        )
    } else {
        stringResource(R.string.settings_sync_platform_filters_subtitle_empty)
    }
}

private fun buildFiltersSubtitle(context: Context, filters: SyncFilterPreferences): String {
    val parts = mutableListOf<String>()
    if (filters.enabledRegions.isNotEmpty()) {
        val mode = context.getString(
            if (filters.regionMode == RegionFilterMode.EXCLUDE) {
                R.string.settings_sync_metadata_filters_region_mode_exclude
            } else {
                R.string.settings_sync_metadata_filters_region_mode_include
            }
        )
        parts.add(
            context.resources.getQuantityString(
                R.plurals.settings_sync_metadata_filters_regions,
                filters.enabledRegions.size,
                filters.enabledRegions.size,
                mode
            )
        )
    }
    val excludes = listOfNotNull(
        if (filters.excludeBeta) context.getString(R.string.settings_sync_metadata_filters_beta) else null,
        if (filters.excludePrototype) context.getString(R.string.settings_sync_metadata_filters_prototype) else null,
        if (filters.excludeDemo) context.getString(R.string.settings_sync_metadata_filters_demo) else null,
        if (filters.excludeHack) context.getString(R.string.settings_sync_metadata_filters_hack) else null,
        if (filters.excludeUnofficial) {
            context.getString(R.string.settings_sync_metadata_filters_unofficial)
        } else {
            null
        }
    )
    if (excludes.isNotEmpty()) {
        parts.add(
            context.getString(
                R.string.settings_sync_metadata_filters_excluded,
                excludes.joinToString("/")
            )
        )
    }
    return if (parts.isEmpty()) {
        context.getString(R.string.settings_sync_metadata_filters_subtitle_none)
    } else {
        parts.joinToString(", ")
    }
}

@Composable
private fun ImageCacheProgressItem(progress: ImageCacheProgress) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowRestFill(), RoundedCornerShape(Dimens.radiusControl))
            .padding(Dimens.spacingMd)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settings_sync_image_cache_progress_title),
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = theme.textFaint
            )
            Text(
                text = stringResource(
                    R.string.settings_sync_image_cache_progress_percent,
                    progress.progressPercent
                ),
                style = type.body,
                color = theme.textFaint
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingXs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = progress.currentGameTitle.take(PROGRESS_TITLE_MAX_LENGTH) +
                    if (progress.currentGameTitle.length > PROGRESS_TITLE_MAX_LENGTH) "..." else "",
                style = type.caption,
                color = theme.textDisabled
            )
            Text(
                text = progress.currentType,
                style = type.caption,
                color = theme.textDisabled
            )
        }
    }
}
