package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Text
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.settingsRowItems
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.StorageSnapshot
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.CachesClearTarget
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.delegates.SyncSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.util.formatBytes

private const val GROUP_CACHING = "caching"
private const val GROUP_CLEARABLE = "clearable"
private const val GROUP_KEPT = "kept"

internal data class StorageCachesLayoutState(
    val steamVisible: Boolean,
    val pendingUploadsVisible: Boolean
) {
    companion object {
        fun from(state: SettingsUiState) = StorageCachesLayoutState(
            steamVisible = storageSteamVisible(state),
            pendingUploadsVisible = state.syncSettings.pendingUploadsCount > 0
        )
    }
}

internal sealed class StorageCachesItem(
    val key: String,
    val section: String,
    val visibleWhen: (StorageCachesLayoutState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this is SearchableSetting

    data object TotalsHead : StorageCachesItem("cachesTotals", GROUP_CACHING)

    class Header(key: String, section: String, val titleRes: Int) : StorageCachesItem(key, section)

    class SectionSpacer(key: String, section: String) : StorageCachesItem(key, section)

    class InfoRow(
        key: String,
        @StringRes override val labelRes: Int,
        val destination: SettingsSection? = null,
        visibleWhen: (StorageCachesLayoutState) -> Boolean = { true }
    ) : StorageCachesItem(key, GROUP_KEPT, visibleWhen), SearchableSetting

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int,
        visibleWhen: (StorageCachesLayoutState) -> Boolean = { true }
    ) : StorageCachesItem(key, section, visibleWhen), SearchableSetting

    data object StateCacheToggle :
        Row("stateCacheToggle", GROUP_CACHING, R.string.settings_caches_state_toggle_title)
    data object ScreenshotsToggle :
        Row("screenshotsToggle", GROUP_CACHING, R.string.settings_caches_screenshots_title)
    data object BoxArtToggle : Row("boxArtToggle", GROUP_CACHING, R.string.settings_caches_box_art_title)
    data object SaveCacheLimit :
        Row("cachesSaveCacheLimit", GROUP_CACHING, R.string.settings_caches_save_limit_title)

    data object PendingUploads : Row(
        "pendingUploads",
        GROUP_CLEARABLE,
        R.string.settings_caches_pending_uploads_search_label,
        { it.pendingUploadsVisible }
    )
    data object SaveCacheClear :
        Row("saveCacheClear", GROUP_CLEARABLE, R.string.settings_caches_save_cache_title)
    data object StateCacheClear :
        Row("stateCacheClear", GROUP_CLEARABLE, R.string.settings_caches_state_cache_title)
    data object PathCacheClear :
        Row("pathCacheClear", GROUP_CLEARABLE, R.string.settings_caches_path_cache_title)
    data object ImageCacheClear :
        Row("imageCacheClear", GROUP_CLEARABLE, R.string.settings_caches_image_cache_title)
    data object RomExtractionClear :
        Row("romExtractionClear", GROUP_CLEARABLE, R.string.settings_caches_rom_extraction_title)
    data object RomStagingClear :
        Row("romStagingClear", GROUP_CLEARABLE, R.string.settings_caches_rom_staging_title)
    data object SfxCacheClear : Row("sfxCacheClear", GROUP_CLEARABLE, R.string.settings_caches_sfx_title)
    data object EmulatorApksClear :
        Row("emulatorApksClear", GROUP_CLEARABLE, R.string.settings_caches_emulator_apks_title)
    data object MiscDownloadsClear :
        Row("miscDownloadsClear", GROUP_CLEARABLE, R.string.settings_caches_misc_downloads_title)
    data object ShadersCatalogClear :
        Row("shadersCatalogClear", GROUP_CLEARABLE, R.string.settings_caches_shaders_title)
    data object FramesClear : Row("framesClear", GROUP_CLEARABLE, R.string.settings_caches_frames_title)
    data object ValidateImageCache :
        Row("validateImageCache", GROUP_CLEARABLE, R.string.settings_caches_validate_title)

    companion object {
        const val KEY_ARTWORK_CACHE_INFO = "artworkCacheInfo"
        const val KEY_BIOS_INFO = "biosInfo"
        const val KEY_CORES_INFO = "coresInfo"
        const val KEY_SHADERS_CUSTOM_INFO = "shadersCustomInfo"
        const val KEY_FONTS_INFO = "fontsInfo"
        const val KEY_DATABASE_INFO = "databaseInfo"
        const val KEY_STEAM_TOTAL_INFO = "steamTotalInfo"

        val ALL: List<StorageCachesItem>
            get() = listOf(
                TotalsHead,
                Header("cachingHeader", GROUP_CACHING, R.string.settings_caches_section_caching),
                StateCacheToggle, ScreenshotsToggle, BoxArtToggle, SaveCacheLimit,
                SectionSpacer("clearableSpacer", GROUP_CLEARABLE),
                Header("clearableHeader", GROUP_CLEARABLE, R.string.settings_caches_section_can_be_cleared),
                PendingUploads, SaveCacheClear, StateCacheClear, PathCacheClear,
                ImageCacheClear, RomExtractionClear, RomStagingClear, SfxCacheClear,
                EmulatorApksClear, MiscDownloadsClear, ShadersCatalogClear, FramesClear,
                ValidateImageCache,
                SectionSpacer("keptSpacer", GROUP_KEPT),
                Header("keptHeader", GROUP_KEPT, R.string.settings_caches_section_kept),
                InfoRow(KEY_ARTWORK_CACHE_INFO, R.string.settings_caches_info_artwork_title),
                InfoRow(KEY_BIOS_INFO, R.string.settings_caches_info_bios_title, SettingsSection.BIOS),
                InfoRow(
                    KEY_CORES_INFO,
                    R.string.settings_caches_info_cores_title,
                    SettingsSection.BUILTIN_EMULATOR
                ),
                InfoRow(KEY_SHADERS_CUSTOM_INFO, R.string.settings_caches_info_shaders_title),
                InfoRow(KEY_FONTS_INFO, R.string.settings_caches_info_fonts_title, SettingsSection.THEME),
                InfoRow(KEY_DATABASE_INFO, R.string.settings_caches_info_database_title),
                InfoRow(
                    KEY_STEAM_TOTAL_INFO,
                    R.string.settings_caches_info_steam_total_title,
                    visibleWhen = { it.steamVisible }
                )
            )
    }
}

internal val storageCachesLayout = SettingsLayout<StorageCachesItem, StorageCachesLayoutState>(
    allItems = StorageCachesItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            GROUP_CACHING -> R.string.settings_caches_section_caching
            GROUP_CLEARABLE -> R.string.settings_caches_section_can_be_cleared
            GROUP_KEPT -> R.string.settings_caches_section_kept
            else -> null
        }
    }
)

internal data class StorageCachesLayoutInfo(
    val layout: SettingsLayout<StorageCachesItem, StorageCachesLayoutState>,
    val state: StorageCachesLayoutState
)

internal fun createStorageCachesLayoutInfo(state: SettingsUiState): StorageCachesLayoutInfo =
    StorageCachesLayoutInfo(storageCachesLayout, StorageCachesLayoutState.from(state))

internal fun storageCachesItemAtFocusIndex(index: Int, info: StorageCachesLayoutInfo): StorageCachesItem? =
    info.layout.itemAtFocusIndex(index, info.state)

internal fun storageCachesMaxFocusIndex(info: StorageCachesLayoutInfo): Int =
    info.layout.maxFocusIndex(info.state)

internal fun storageCachesSections(info: StorageCachesLayoutInfo) =
    info.layout.buildSections(info.state)

internal enum class StorageCachesColumn { KEPT, CLEARABLE }

internal fun storageCachesColumnOf(item: StorageCachesItem): StorageCachesColumn =
    if (item.section == GROUP_CLEARABLE) StorageCachesColumn.CLEARABLE else StorageCachesColumn.KEPT

internal fun storageCachesColumnItems(
    info: StorageCachesLayoutInfo,
    column: StorageCachesColumn
): List<StorageCachesItem> =
    info.layout.visibleItems(info.state)
        .filter { it !is StorageCachesItem.TotalsHead && storageCachesColumnOf(it) == column }
        .dropWhile { it is StorageCachesItem.SectionSpacer }

internal fun storageCachesColumnFocusIndices(info: StorageCachesLayoutInfo, column: StorageCachesColumn): List<Int> =
    info.layout.focusableItems(info.state)
        .withIndex()
        .filter { storageCachesColumnOf(it.value) == column }
        .map { it.index }

internal fun storageCachesColumnStep(
    info: StorageCachesLayoutInfo,
    focusedIndex: Int,
    step: (position: Int, lastPosition: Int) -> Int
): Int? {
    val item = storageCachesItemAtFocusIndex(focusedIndex, info) ?: return null
    val indices = storageCachesColumnFocusIndices(info, storageCachesColumnOf(item))
    val position = indices.indexOf(focusedIndex)
    if (position < 0) return null
    return indices[step(position, indices.lastIndex).coerceIn(0, indices.lastIndex)]
}

internal fun storageCachesCrossTarget(
    info: StorageCachesLayoutInfo,
    focusedIndex: Int,
    toward: StorageCachesColumn
): Int? {
    val item = storageCachesItemAtFocusIndex(focusedIndex, info) ?: return null
    val from = storageCachesColumnOf(item)
    if (from == toward) return null
    val position = storageCachesColumnFocusIndices(info, from).indexOf(focusedIndex)
    val target = storageCachesColumnFocusIndices(info, toward)
    if (position < 0 || target.isEmpty()) return null
    return target[position.coerceAtMost(target.lastIndex)]
}

internal fun storageCachesColumnAnchor(
    info: StorageCachesLayoutInfo,
    column: StorageCachesColumn,
    focusedIndex: Int
): Int = storageCachesCrossTarget(info, focusedIndex, column)
    ?: focusedIndex.takeIf { storageCachesItemAtFocusIndex(it, info)?.let(::storageCachesColumnOf) == column }
    ?: -1

private fun categoryBytes(snapshot: StorageSnapshot?, category: StorageCategory): Long =
    snapshot?.categories?.get(category)?.bytes ?: 0L

private fun categoryFiles(snapshot: StorageSnapshot?, category: StorageCategory): Int =
    snapshot?.categories?.get(category)?.fileCount ?: 0

@Composable
fun StorageCachesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val snapshot = uiState.attribution.snapshot
    val syncSettings = uiState.syncSettings
    val caches = uiState.storageCaches
    val isOnline = uiState.server.connectionStatus == ConnectionStatus.ONLINE

    val layoutState = remember(uiState.attribution.steamTileLatched, syncSettings.pendingUploadsCount > 0) {
        StorageCachesLayoutState.from(uiState)
    }
    val context = LocalContext.current
    val visibleItems = remember(layoutState) { storageCachesLayout.visibleItems(layoutState) }
    val sections = remember(layoutState, context) {
        storageCachesLayout.buildSections(layoutState, context)
    }

    fun isFocused(item: StorageCachesItem): Boolean =
        uiState.focusedIndex == storageCachesLayout.focusIndexOf(item, layoutState)

    fun isBusy(target: CachesClearTarget): Boolean = target in caches.busyClears

    val twoColumns = LocalUiScale.current.aspectRatioClass.isWide
    LaunchedEffect(twoColumns) { viewModel.storageCachesDelegate.setTwoColumns(twoColumns) }

    val itemContent: @Composable (StorageCachesItem) -> Unit = { item ->
        when (item) {
            StorageCachesItem.TotalsHead -> {
                val files = cachesGroupFileCount(snapshot)
                Text(
                    text = listOf(
                        groupedPluralResource(R.plurals.settings_storage_caches_tile_count, files, files),
                        formatBytes(cachesGroupBytes(snapshot))
                    ).joinToString(STORAGE_FACT_SEPARATOR),
                    style = LocalArgosyType.current.fact,
                    color = LocalArgosyTheme.current.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = Dimens.spacingSm)
                )
            }

            is StorageCachesItem.Header -> GroupHeader(stringResource(item.titleRes), ruled = true)

            is StorageCachesItem.SectionSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))

            is StorageCachesItem.InfoRow -> {
                val destination = item.destination
                CachesInfoRow(
                    item = item,
                    uiState = uiState,
                    isFocused = isFocused(item),
                    onOpen = if (destination != null) {
                        { viewModel.navigateToSection(destination) }
                    } else {
                        null
                    }
                )
            }

            is StorageCachesItem.PendingUploads -> ActionPreference(
                icon = Icons.Default.Sync,
                title = groupedPluralResource(
                    R.plurals.settings_caches_pending_uploads_title,
                    syncSettings.pendingUploadsCount,
                    syncSettings.pendingUploadsCount
                ),
                subtitle = if (isOnline) {
                    stringResource(R.string.settings_caches_pending_uploads_subtitle_online)
                } else {
                    stringResource(R.string.settings_caches_pending_uploads_subtitle_offline)
                },
                isFocused = isFocused(item),
                isEnabled = isOnline && !syncSettings.isSyncing,
                onClick = { viewModel.requestSyncSaves() }
            )

            is StorageCachesItem.SaveCacheClear -> {
                val totalCached = syncSettings.saveCacheCount + syncSettings.stateCacheCount
                val pendingUploads = syncSettings.pendingUploadsCount
                CacheClearRow(
                    title = stringResource(item.labelRes),
                    subtitle = when {
                        syncSettings.isResettingSaveCache ->
                            stringResource(R.string.settings_caches_save_cache_busy)
                        pendingUploads > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_save_cache_pending,
                            pendingUploads,
                            pendingUploads
                        )
                        totalCached > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_save_cache_count,
                            totalCached,
                            totalCached
                        )
                        else -> stringResource(R.string.settings_caches_save_cache_empty)
                    },
                    size = formatBytes(categoryBytes(snapshot, StorageCategory.SAVE_STATE_CACHE)),
                    isFocused = isFocused(item),
                    isEnabled = !syncSettings.isResettingSaveCache && totalCached > 0 && pendingUploads == 0,
                    isDanger = true,
                    onClear = { viewModel.requestResetSaveCache() }
                )
            }

            is StorageCachesItem.StateCacheClear -> {
                val stateCount = syncSettings.stateCacheCount
                val pendingUploads = syncSettings.pendingUploadsCount
                CacheClearRow(
                    title = stringResource(item.labelRes),
                    subtitle = when {
                        syncSettings.isClearingStateCache ->
                            stringResource(R.string.settings_caches_state_cache_busy)
                        pendingUploads > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_state_cache_pending,
                            pendingUploads,
                            pendingUploads
                        )
                        stateCount > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_state_cache_count,
                            stateCount,
                            stateCount
                        )
                        else -> stringResource(R.string.settings_caches_state_cache_empty)
                    },
                    size = null,
                    isFocused = isFocused(item),
                    isEnabled = !syncSettings.isClearingStateCache && stateCount > 0 && pendingUploads == 0,
                    isDanger = true,
                    onClear = { viewModel.requestClearStateCache() }
                )
            }

            is StorageCachesItem.PathCacheClear -> {
                val pathCount = syncSettings.pathCacheCount
                val pendingUploads = syncSettings.pendingUploadsCount
                CacheClearRow(
                    title = stringResource(item.labelRes),
                    subtitle = when {
                        syncSettings.isClearingPathCache ->
                            stringResource(R.string.settings_caches_path_cache_busy)
                        pendingUploads > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_path_cache_pending,
                            pendingUploads,
                            pendingUploads
                        )
                        pathCount > 0 -> groupedPluralResource(
                            R.plurals.settings_caches_path_cache_count,
                            pathCount,
                            pathCount
                        )
                        else -> stringResource(R.string.settings_caches_path_cache_empty)
                    },
                    size = null,
                    isFocused = isFocused(item),
                    isEnabled = !syncSettings.isClearingPathCache && pathCount > 0 && pendingUploads == 0,
                    onClear = { viewModel.requestClearPathCache() }
                )
            }

            is StorageCachesItem.StateCacheToggle -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_caches_state_toggle_subtitle),
                isEnabled = syncSettings.stateCacheEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleStateCache() }
            )

            is StorageCachesItem.SaveCacheLimit -> {
                val limits = SyncSettingsDelegate.SAVE_CACHE_LIMIT_VALUES
                CyclePreference(
                    title = stringResource(item.labelRes),
                    value = groupedPluralResource(
                        R.plurals.settings_caches_save_limit_value,
                        syncSettings.saveCacheLimit,
                        syncSettings.saveCacheLimit
                    ),
                    isFocused = isFocused(item),
                    options = remember(context) {
                        limits.map {
                            context.resources.getQuantityString(
                                R.plurals.settings_caches_save_limit_value,
                                it,
                                it
                            )
                        }
                    },
                    onSelect = { viewModel.setSaveCacheLimit(limits[it]) },
                    pickerRequestToken = if (uiState.enumPickerKey == item.key) uiState.enumPickerToken else 0
                )
            }

            is StorageCachesItem.ImageCacheClear -> {
                val imageFiles = categoryFiles(snapshot, StorageCategory.IMAGE_CACHE)
                CacheClearRow(
                    title = stringResource(item.labelRes),
                    subtitle = if (isBusy(CachesClearTarget.IMAGE_CACHE)) {
                        stringResource(R.string.settings_caches_image_cache_busy)
                    } else {
                        groupedPluralResource(R.plurals.settings_caches_image_cache_subtitle, imageFiles, imageFiles)
                    },
                    size = formatBytes(categoryBytes(snapshot, StorageCategory.IMAGE_CACHE)),
                    isFocused = isFocused(item),
                    isEnabled = !isBusy(CachesClearTarget.IMAGE_CACHE) &&
                        !syncSettings.isImageCacheMigrating && !uiState.storage.isValidatingCache,
                    onClear = { viewModel.requestCachesClear(CachesClearTarget.IMAGE_CACHE) }
                )
            }

            is StorageCachesItem.ValidateImageCache -> ActionPreference(
                icon = Icons.Default.Checklist,
                title = stringResource(item.labelRes),
                subtitle = if (uiState.storage.isValidatingCache) {
                    stringResource(R.string.settings_caches_validate_busy)
                } else {
                    stringResource(R.string.settings_caches_validate_subtitle)
                },
                isFocused = isFocused(item),
                isEnabled = !uiState.storage.isValidatingCache && !isBusy(CachesClearTarget.IMAGE_CACHE),
                onClick = { viewModel.validateImageCache() }
            )

            is StorageCachesItem.ScreenshotsToggle -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_caches_screenshots_subtitle),
                isEnabled = uiState.server.syncScreenshotsEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleSyncScreenshots() }
            )

            is StorageCachesItem.BoxArtToggle -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_caches_box_art_subtitle),
                isEnabled = uiState.server.boxArtCacheEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleBoxArtCache() }
            )

            is StorageCachesItem.RomExtractionClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.ROM_EXTRACTION,
                category = StorageCategory.ROM_EXTRACTION,
                busyRes = R.string.settings_caches_rom_extraction_busy,
                subtitleRes = R.string.settings_caches_rom_extraction_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.ROM_EXTRACTION),
                viewModel = viewModel
            )

            is StorageCachesItem.RomStagingClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.ROM_STAGING,
                category = StorageCategory.ROM_STAGING,
                busyRes = R.string.settings_caches_rom_staging_busy,
                subtitleRes = R.string.settings_caches_rom_staging_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.ROM_STAGING),
                viewModel = viewModel
            )

            is StorageCachesItem.SfxCacheClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.SFX_CACHE,
                category = StorageCategory.SFX_CACHE,
                busyRes = R.string.settings_caches_sfx_busy,
                subtitleRes = R.string.settings_caches_sfx_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.SFX_CACHE),
                viewModel = viewModel
            )

            is StorageCachesItem.EmulatorApksClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.EMULATOR_APKS,
                category = StorageCategory.EMULATOR_APKS,
                busyRes = R.string.settings_caches_emulator_apks_busy,
                subtitleRes = R.string.settings_caches_emulator_apks_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.EMULATOR_APKS),
                viewModel = viewModel
            )

            is StorageCachesItem.MiscDownloadsClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.MISC_DOWNLOADS,
                category = StorageCategory.MISC_DOWNLOADS,
                busyRes = R.string.settings_caches_misc_downloads_busy,
                subtitleRes = R.string.settings_caches_misc_downloads_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.MISC_DOWNLOADS),
                viewModel = viewModel
            )

            is StorageCachesItem.ShadersCatalogClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.SHADERS_CATALOG,
                category = StorageCategory.SHADERS_CATALOG,
                busyRes = R.string.settings_caches_shaders_busy,
                subtitleRes = R.string.settings_caches_shaders_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.SHADERS_CATALOG),
                viewModel = viewModel
            )

            is StorageCachesItem.FramesClear -> TargetClearRow(
                item = item,
                target = CachesClearTarget.FRAMES,
                category = StorageCategory.FRAMES,
                busyRes = R.string.settings_caches_frames_busy,
                subtitleRes = R.string.settings_caches_frames_subtitle,
                snapshot = snapshot,
                isFocused = isFocused(item),
                isBusy = isBusy(CachesClearTarget.FRAMES),
                viewModel = viewModel
            )
        }
    }

    if (!twoColumns) {
        SectionPaneLayout(
            items = visibleItems,
            sections = sections,
            focusedIndex = uiState.focusedIndex,
            focusToListIndex = { storageCachesLayout.focusToListIndex(it, layoutState) },
            itemKey = { it.key },
            isNavItem = { it is StorageCachesItem.SectionSpacer },
            isHeader = { it is StorageCachesItem.Header },
            onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
            modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            itemContent = itemContent
        )
        return
    }

    val info = remember(layoutState) { StorageCachesLayoutInfo(storageCachesLayout, layoutState) }
    Column(
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        itemContent(StorageCachesItem.TotalsHead)
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            StorageCachesColumn.entries.forEach { column ->
                CachesColumn(
                    column = column,
                    info = info,
                    focusedIndex = uiState.focusedIndex,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    itemContent = itemContent
                )
            }
        }
    }
}

@Composable
private fun CachesColumn(
    column: StorageCachesColumn,
    info: StorageCachesLayoutInfo,
    focusedIndex: Int,
    modifier: Modifier = Modifier,
    itemContent: @Composable (StorageCachesItem) -> Unit
) {
    val items = remember(info, column) { storageCachesColumnItems(info, column) }
    val anchor = storageCachesColumnAnchor(info, column, focusedIndex)
    val anchorListIndex = remember(items, anchor, info) {
        items.indexOf(storageCachesItemAtFocusIndex(anchor, info))
    }
    val frame = ComponentDefaults.SettingsFrame
    val bottomInset = LocalNavBarOverlayInset.current
    val listState = rememberLazyListState()
    FocusedScroll(
        listState = listState,
        focusedIndex = anchorListIndex,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )
    LazyColumn(
        state = listState,
        modifier = modifier.scrollEdgeFade(listState, length = frame.fadeBottomDp.dp),
        contentPadding = PaddingValues(bottom = bottomInset + frame.contentBottomDp.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        settingsRowItems(
            items = items,
            key = { it.key },
            focusIndexOf = { if (it.isFocusable) info.layout.focusIndexOf(it, info.state) else -1 }
        ) { item ->
            itemContent(item)
        }
    }
}

@Composable
private fun TargetClearRow(
    item: StorageCachesItem.Row,
    target: CachesClearTarget,
    category: StorageCategory,
    @StringRes busyRes: Int,
    @StringRes subtitleRes: Int,
    snapshot: StorageSnapshot?,
    isFocused: Boolean,
    isBusy: Boolean,
    viewModel: SettingsViewModel
) {
    CacheClearRow(
        title = stringResource(item.labelRes),
        subtitle = stringResource(if (isBusy) busyRes else subtitleRes),
        size = formatBytes(categoryBytes(snapshot, category)),
        isFocused = isFocused,
        isEnabled = !isBusy,
        onClear = { viewModel.requestCachesClear(target) }
    )
}

@Composable
private fun CacheClearRow(
    title: String,
    subtitle: String,
    size: String?,
    isFocused: Boolean,
    isEnabled: Boolean,
    onClear: () -> Unit,
    isDanger: Boolean = false
) {
    ArgosyRow(
        focused = isFocused,
        enabled = isEnabled,
        critical = isDanger,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onClear
    ) {
        RowText(
            label = title,
            supporting = subtitle,
            focused = isFocused,
            critical = isDanger,
            supportingStyle = LocalArgosyType.current.fact,
            modifier = Modifier.weight(1f)
        )
        if (size != null) RowValue(text = size, focused = isFocused)
        StorageTrashChip(
            focused = isFocused,
            danger = isDanger,
            description = stringResource(R.string.settings_caches_clear_button),
            onClick = onClear,
            enabled = isEnabled
        )
    }
}

@Composable
private fun CachesInfoRow(
    item: StorageCachesItem.InfoRow,
    uiState: SettingsUiState,
    isFocused: Boolean,
    onOpen: (() -> Unit)?
) {
    val snapshot = uiState.attribution.snapshot
    val (title, subtitle, value) = when (item.key) {
        StorageCachesItem.KEY_ARTWORK_CACHE_INFO -> Triple(
            stringResource(R.string.settings_caches_info_artwork_title),
            stringResource(R.string.settings_caches_info_artwork_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.REMOTE_IMAGE_CACHE))
        )
        StorageCachesItem.KEY_BIOS_INFO -> Triple(
            stringResource(R.string.settings_caches_info_bios_title),
            stringResource(R.string.settings_caches_info_bios_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.BIOS))
        )
        StorageCachesItem.KEY_CORES_INFO -> Triple(
            stringResource(R.string.settings_caches_info_cores_title),
            stringResource(R.string.settings_caches_info_cores_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.CORES_SYSTEM))
        )
        StorageCachesItem.KEY_SHADERS_CUSTOM_INFO -> Triple(
            stringResource(R.string.settings_caches_info_shaders_title),
            stringResource(R.string.settings_caches_info_shaders_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.SHADERS_CUSTOM))
        )
        StorageCachesItem.KEY_FONTS_INFO -> Triple(
            stringResource(R.string.settings_caches_info_fonts_title),
            stringResource(R.string.settings_caches_info_fonts_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.FONTS))
        )
        StorageCachesItem.KEY_DATABASE_INFO -> {
            val databaseFiles = categoryFiles(snapshot, StorageCategory.DATABASE)
            Triple(
                stringResource(R.string.settings_caches_info_database_title),
                groupedPluralResource(
                    R.plurals.settings_caches_info_database_subtitle,
                    databaseFiles,
                    databaseFiles
                ),
                formatBytes(categoryBytes(snapshot, StorageCategory.DATABASE))
            )
        }
        StorageCachesItem.KEY_STEAM_TOTAL_INFO -> Triple(
            stringResource(R.string.settings_caches_info_steam_total_title),
            stringResource(R.string.settings_caches_info_steam_total_subtitle),
            formatBytes(categoryBytes(snapshot, StorageCategory.STEAM))
        )
        else -> Triple(item.key, "", "")
    }
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onOpen
    ) {
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        RowValue(text = value, focused = isFocused)
        if (onOpen != null) RowChevron(focused = isFocused)
    }
}
