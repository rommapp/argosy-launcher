package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.steam.SteamConnectionState
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.StorageSnapshot
import com.nendo.argosy.data.storage.WalkState
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.CategoryTile
import com.nendo.argosy.ui.components.CyclePreference
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.ListSection
import com.nendo.argosy.ui.components.SliderPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.common.ChartPalette
import com.nendo.argosy.ui.components.StorageChartSlot
import com.nendo.argosy.ui.components.VolumeMeterCategory
import com.nendo.argosy.ui.dualscreen.BreakdownRow
import com.nendo.argosy.ui.dualscreen.PresentOnCompanion
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.components.VolumeMeterHero
import com.nendo.argosy.ui.components.storageChartColor
import com.nendo.argosy.ui.components.storageComputedLabel
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.actionButtonLabelColor
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.routeNavigateToMusic
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatBytes

internal data class StorageLayoutState(
    val steamVisible: Boolean,
    val mediaVisible: Boolean,
    val audiobooksVisible: Boolean,
    val remoteInstallsLocked: Boolean
) {
    companion object {
        fun from(state: SettingsUiState) = StorageLayoutState(
            steamVisible = storageSteamVisible(state),
            mediaVisible = storageMediaVisible(state),
            audiobooksVisible = storageAudiobooksVisible(state),
            remoteInstallsLocked = storageRemoteInstallsLocked(state)
        )
    }
}

internal fun storageRemoteInstallsLocked(state: SettingsUiState): Boolean =
    state.server.connectionStatus == ConnectionStatus.ONLINE && !state.server.deviceInstallSupported

internal fun storageSteamVisible(state: SettingsUiState): Boolean =
    state.attribution.steamTileLatched

internal fun storageSteamVisibleLive(state: SettingsUiState): Boolean =
    state.steam.connectionState == SteamConnectionState.LOGGED_IN ||
        (state.attribution.snapshot?.categories?.get(StorageCategory.STEAM)?.bytes ?: 0L) > 0L

internal fun storageMediaVisible(state: SettingsUiState): Boolean =
    state.attribution.mediaTileLatched

internal fun storageMediaVisibleLive(state: SettingsUiState): Boolean =
    state.jellyfin.isSignedIn ||
        (state.attribution.snapshot?.categories?.get(StorageCategory.MEDIA)?.bytes ?: 0L) > 0L ||
        state.attribution.snapshot?.mediaPerLibrary?.isNotEmpty() == true

internal sealed class StorageItem(
    val key: String,
    val section: String,
    val visibleWhen: (StorageLayoutState) -> Boolean = { true }
) {
    val isFocusable: Boolean get() = this is SearchableSetting

    class Header(key: String, section: String, val titleRes: Int) : StorageItem(key, section)
    class SectionSpacer(key: String, section: String) : StorageItem(key, section)

    sealed class Row(
        key: String,
        section: String,
        @StringRes override val labelRes: Int,
        visibleWhen: (StorageLayoutState) -> Boolean = { true }
    ) : StorageItem(key, section, visibleWhen), SearchableSetting

    data object VolumeHero : StorageItem("volumeHero", "overview")
    data object RecomputeRow : Row("recomputeRow", "overview", R.string.settings_storage_recompute_title)
    data object GamesTile : Row("gamesTile", "overview", R.string.settings_storage_games_tile_title)
    data object MusicTile : Row("musicTile", "overview", R.string.settings_storage_music_tile_title)
    data object MediaTile :
        Row("mediaTile", "overview", R.string.settings_storage_media_tile_title, { it.mediaVisible })
    data object AudiobooksTile :
        Row("audiobooksTile", "overview", R.string.settings_storage_audiobooks_tile_title, { it.audiobooksVisible })
    data object CachesTile : Row("cachesTile", "overview", R.string.settings_storage_caches_tile_title)
    data object SteamTile :
        Row("steamTile", "overview", R.string.settings_storage_steam_tile_title, { it.steamVisible })

    data object GlobalRomPath : Row("globalRomPath", "locations", R.string.settings_storage_rom_path_title)
    data object ImageCache : Row("imageCache", "locations", R.string.settings_storage_image_cache_title)
    data object MusicLocation : Row("musicLocation", "locations", R.string.settings_storage_music_location_title)
    data object BiosFolder : Row("biosFolder", "locations", R.string.settings_storage_bios_folder_title)
    data object BuiltinSavePath :
        Row("builtinSavePath", "locations", R.string.settings_storage_builtin_save_path_title)
    data object BuiltinStatePath :
        Row("builtinStatePath", "locations", R.string.settings_storage_builtin_state_path_title)

    data object MaxDownloads : Row("maxDownloads", "downloads", R.string.settings_storage_max_downloads_title)
    data object RemoteInstalls : Row(
        "remoteInstalls",
        "downloads",
        R.string.settings_storage_remote_installs_title,
        { !it.remoteInstallsLocked }
    )
    data object RemoteInstallsLocked : Row(
        "remoteInstallsLocked",
        "downloads",
        R.string.settings_storage_remote_installs_title,
        { it.remoteInstallsLocked }
    )
    data object AutoStartDownloads :
        Row("autoStartDownloads", "downloads", R.string.settings_storage_auto_start_title)
    data object Threshold : Row("threshold", "downloads", R.string.settings_storage_threshold_title)
    data object InternalStaging :
        Row("internalStaging", "downloads", R.string.settings_storage_internal_staging_title)
    data object FolderNameFromRom :
        Row("folderNameFromRom", "downloads", R.string.settings_storage_folder_name_from_rom_title)
    data object PlatformFoldersFromServer :
        Row("platformFoldersFromServer", "downloads", R.string.settings_storage_platform_folders_from_server_title)

    data object ResetLibrary : Row("resetLibrary", "danger", R.string.settings_storage_reset_library_title)
    data object HardReset : Row("hardReset", "danger", R.string.settings_storage_hard_reset_title)

    companion object {
        private val LocationsSpacer = SectionSpacer("locationsSpacer", "locations")
        private val LocationsHeader =
            Header("locationsHeader", "locations", R.string.settings_storage_section_locations)
        private val DownloadsSpacer = SectionSpacer("downloadsSpacer", "downloads")
        private val DownloadsHeader =
            Header("downloadsHeader", "downloads", R.string.settings_storage_section_downloads)
        private val DangerSpacer = SectionSpacer("dangerSpacer", "danger")
        private val DangerHeader = Header("dangerHeader", "danger", R.string.settings_storage_section_danger)

        val ALL: List<StorageItem>
            get() = listOf(
                RecomputeRow, VolumeHero, GamesTile, MusicTile, MediaTile, AudiobooksTile, CachesTile, SteamTile,
                LocationsSpacer, LocationsHeader,
                GlobalRomPath, ImageCache, MusicLocation, BiosFolder, BuiltinSavePath, BuiltinStatePath,
                DownloadsSpacer, DownloadsHeader, MaxDownloads, RemoteInstalls, RemoteInstallsLocked,
                AutoStartDownloads,
                Threshold, InternalStaging,
                FolderNameFromRom, PlatformFoldersFromServer,
                DangerSpacer, DangerHeader, ResetLibrary, HardReset
            )
    }
}

internal val storageLayout = SettingsLayout<StorageItem, StorageLayoutState>(
    allItems = StorageItem.ALL,
    isFocusable = { it.isFocusable },
    visibleWhen = { item, state -> item.visibleWhen(state) },
    sectionOf = { it.section },
    sectionTitleRes = {
        when (it) {
            "overview" -> R.string.settings_storage_section_overview
            "locations" -> R.string.settings_storage_section_locations
            "downloads" -> R.string.settings_storage_section_downloads
            "danger" -> R.string.settings_storage_section_danger
            else -> null
        }
    }
)

internal data class StorageLayoutInfo(
    val layout: SettingsLayout<StorageItem, StorageLayoutState>,
    val state: StorageLayoutState
)

internal fun createStorageLayoutInfo(state: SettingsUiState): StorageLayoutInfo =
    StorageLayoutInfo(storageLayout, StorageLayoutState.from(state))

internal fun storageItemAtFocusIndex(index: Int, info: StorageLayoutInfo): StorageItem? =
    info.layout.itemAtFocusIndex(index, info.state)

internal fun StorageItem.isResettableFolder(state: SettingsUiState): Boolean = when (this) {
    StorageItem.ImageCache ->
        state.syncSettings.imageCachePath != null && !state.syncSettings.isImageCacheMigrating
    StorageItem.MusicLocation -> state.ambientAudio.isCustomMusicLocation
    StorageItem.BiosFolder -> state.bios.customBiosPath != null && !state.bios.isBiosMigrating
    StorageItem.BuiltinSavePath -> state.builtinVideo.isCustomSavePath
    StorageItem.BuiltinStatePath -> state.builtinVideo.isCustomStatePath
    else -> false
}

internal fun resetStorageFolder(item: StorageItem, viewModel: SettingsViewModel) {
    when (item) {
        StorageItem.ImageCache -> viewModel.resetImageCacheToDefault()
        StorageItem.MusicLocation -> viewModel.resetMusicLocation()
        StorageItem.BiosFolder -> viewModel.resetBiosToDefault()
        StorageItem.BuiltinSavePath -> viewModel.resetBuiltinSavePath()
        StorageItem.BuiltinStatePath -> viewModel.resetBuiltinStatePath()
        else -> Unit
    }
}

internal fun storageFocusIndexOf(item: StorageItem, info: StorageLayoutInfo): Int =
    info.layout.focusIndexOf(item, info.state)

internal fun storageSections(info: StorageLayoutInfo): List<ListSection> =
    info.layout.buildSections(info.state)

@Composable
private fun StoragePresentation(categories: List<VolumeMeterCategory>, availableSpace: Long) {
    val active = DualScreenManagerHolder.instance
        ?.isCompanionActive?.collectAsState()?.value == true
    if (!active) return
    val rows = categories.filter { it.bytes > 0L }.sortedByDescending { it.bytes }
    if (rows.isEmpty()) return
    val largest = rows.first().bytes.toFloat()
    PresentOnCompanion(
        SlotOwner("settings.storage"),
        PresentationSlot.Breakdown(
            title = stringResource(R.string.settings_shell_header_storage),
            subtitle = stringResource(
                R.string.settings_storage_rom_path_free,
                formatBytes(availableSpace)
            ),
            rows = rows.map {
                BreakdownRow(
                    label = it.label,
                    value = formatBytes(it.bytes),
                    fraction = it.bytes / largest,
                    color = it.color
                )
            }
        )
    )
}

private val CACHES_CATEGORIES: Set<StorageCategory> = StorageCategory.entries.toSet() -
    setOf(
        StorageCategory.GAMES,
        StorageCategory.MUSIC,
        StorageCategory.MEDIA,
        StorageCategory.AUDIOBOOKS,
        StorageCategory.STEAM,
        StorageCategory.ANDROID_APPS
    )

internal fun cachesGroupBytes(snapshot: StorageSnapshot?): Long = groupBytes(snapshot, CACHES_CATEGORIES)

internal fun cachesGroupFileCount(snapshot: StorageSnapshot?): Int = groupFileCount(snapshot, CACHES_CATEGORIES)

private fun groupBytes(snapshot: StorageSnapshot?, group: Set<StorageCategory>): Long =
    group.sumOf { snapshot?.categories?.get(it)?.bytes ?: 0L }

private fun groupFileCount(snapshot: StorageSnapshot?, group: Set<StorageCategory>): Int =
    group.sumOf { snapshot?.categories?.get(it)?.fileCount ?: 0 }

private fun groupPerVolume(snapshot: StorageSnapshot?, group: Set<StorageCategory>): Map<String, Long> {
    val merged = HashMap<String, Long>()
    group.forEach { category ->
        snapshot?.categories?.get(category)?.perVolume?.forEach { (key, bytes) ->
            merged.merge(key, bytes, Long::plus)
        }
    }
    return merged
}

@Composable
internal fun RecomputeRow(
    label: String,
    isRefreshing: Boolean,
    isFocused: Boolean,
    onRefresh: () -> Unit,
    onDeepRescan: () -> Unit,
    total: String? = null,
    glyph: InputButton? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickableNoFocus(
                onClick = { if (!isRefreshing) onRefresh() },
                onLongClick = { if (!isRefreshing) onDeepRescan() }
            )
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (total != null) {
                Text(text = total, style = type.sectionTitle, color = theme.textPrimary, maxLines = 1)
            }
        }
        val labelColor = actionButtonLabelColor(focused = isFocused, enabled = !isRefreshing)
        ActionButton(onClick = onRefresh, focused = isFocused, enabled = !isRefreshing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                if (isRefreshing) {
                    BusyIndicator(modifier = Modifier.size(Dimens.iconSm), tint = theme.textFaint)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier.size(Dimens.iconSm)
                    )
                }
                Text(
                    text = stringResource(R.string.settings_storage_recompute_title),
                    style = type.body.copy(fontWeight = FontWeight.Bold),
                    color = labelColor,
                    maxLines = 1
                )
                Text(text = label, style = type.fact, color = theme.textSecondary, maxLines = 1)
                if (glyph != null) InputGlyph(button = glyph, size = Dimens.iconSm, tint = labelColor)
            }
        }
    }
}

private fun displayBytes(snapshot: StorageSnapshot?, walk: WalkState?, group: Set<StorageCategory>): Long {
    val walking = (walk as? WalkState.Walking)?.bytes ?: 0L
    if (snapshot != null && group.any { snapshot.categories.containsKey(it) }) {
        return maxOf(groupBytes(snapshot, group), walking)
    }
    return walking
}

private fun WalkState?.isActiveWalk(): Boolean =
    this is WalkState.Walking || this is WalkState.Pending

@Composable
fun StorageSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val storage = uiState.storage
    val syncSettings = uiState.syncSettings
    val attribution = uiState.attribution
    val snapshot = attribution.snapshot
    val walkProgress by viewModel.attributionDelegate.walkProgress.collectAsState()

    val context = LocalContext.current
    val steamVisible = storageSteamVisible(uiState)
    val mediaVisible = storageMediaVisible(uiState)
    val remoteInstallsLocked = storageRemoteInstallsLocked(uiState)
    val audiobooksVisible = storageAudiobooksVisible(uiState)
    val layoutState = remember(steamVisible, mediaVisible, audiobooksVisible, remoteInstallsLocked) {
        StorageLayoutState(steamVisible, mediaVisible, audiobooksVisible, remoteInstallsLocked)
    }
    val visibleItems = remember(layoutState) { storageLayout.visibleItems(layoutState) }
    val sections = remember(layoutState, context) { storageLayout.buildSections(layoutState, context) }

    val gamesBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.GAMES], setOf(StorageCategory.GAMES))
    }
    val musicBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.MUSIC], setOf(StorageCategory.MUSIC))
    }
    val mediaBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.MEDIA], setOf(StorageCategory.MEDIA))
    }
    val audiobooksBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.AUDIOBOOKS], setOf(StorageCategory.AUDIOBOOKS))
    }
    val audiobooksCount = uiState.audiobookshelf.downloads.count { it.isOnDevice }
    val mediaCount = remember(snapshot) {
        snapshot?.mediaPerLibrary?.sumOf { it.downloadedCount } ?: 0
    }
    val steamBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.STEAM], setOf(StorageCategory.STEAM))
    }
    val appsBytes = remember(snapshot, walkProgress) {
        displayBytes(snapshot, walkProgress[StorageCategory.ANDROID_APPS], setOf(StorageCategory.ANDROID_APPS))
    }
    val cachesBytes = remember(snapshot) { groupBytes(snapshot, CACHES_CATEGORIES) }
    val cachesFileCount = remember(snapshot) { groupFileCount(snapshot, CACHES_CATEGORIES) }
    val gamesCount = remember(snapshot, storage.downloadedGamesCount) {
        snapshot?.gamesPerPlatform?.takeIf { it.isNotEmpty() }?.sumOf { it.downloadedCount }
            ?: storage.downloadedGamesCount
    }
    val isDark = LocalArgosyTheme.current.isDark
    val categoryColors = remember(isDark) {
        val series = ChartPalette.series(isDark)
        StorageChartSlot.entries.associateWith { storageChartColor(series, it) }
    }
    val appsVisible = appsBytes > 0L
    val heroCategories = remember(
        snapshot,
        walkProgress,
        steamVisible,
        mediaVisible,
        audiobooksVisible,
        appsVisible,
        categoryColors,
        context
    ) {
        buildList {
            add(VolumeMeterCategory(
                label = context.getString(R.string.settings_storage_meter_games),
                color = categoryColors.getValue(StorageChartSlot.GAMES),
                bytes = gamesBytes,
                perVolume = groupPerVolume(snapshot, setOf(StorageCategory.GAMES))
            ))
            if (mediaVisible) {
                add(VolumeMeterCategory(
                    label = context.getString(R.string.settings_storage_meter_media),
                    color = categoryColors.getValue(StorageChartSlot.MEDIA),
                    bytes = mediaBytes,
                    perVolume = groupPerVolume(snapshot, setOf(StorageCategory.MEDIA))
                ))
            }
            if (audiobooksVisible) {
                add(VolumeMeterCategory(
                    label = context.getString(R.string.settings_storage_meter_audiobooks),
                    color = categoryColors.getValue(StorageChartSlot.AUDIOBOOKS),
                    bytes = audiobooksBytes,
                    perVolume = groupPerVolume(snapshot, setOf(StorageCategory.AUDIOBOOKS))
                ))
            }
            if (steamVisible) {
                add(VolumeMeterCategory(
                    label = context.getString(R.string.settings_storage_meter_steam),
                    color = categoryColors.getValue(StorageChartSlot.STEAM),
                    bytes = steamBytes,
                    perVolume = groupPerVolume(snapshot, setOf(StorageCategory.STEAM))
                ))
            }
            if (appsVisible) {
                add(VolumeMeterCategory(
                    label = context.getString(R.string.settings_storage_meter_apps),
                    color = categoryColors.getValue(StorageChartSlot.APPS),
                    bytes = appsBytes,
                    perVolume = groupPerVolume(snapshot, setOf(StorageCategory.ANDROID_APPS))
                ))
            }
            add(VolumeMeterCategory(
                label = context.getString(R.string.settings_storage_meter_caches),
                color = categoryColors.getValue(StorageChartSlot.CACHES),
                bytes = cachesBytes,
                perVolume = groupPerVolume(snapshot, CACHES_CATEGORIES)
            ))
            add(VolumeMeterCategory(
                label = context.getString(R.string.settings_storage_meter_music),
                color = categoryColors.getValue(StorageChartSlot.MUSIC),
                bytes = musicBytes,
                perVolume = groupPerVolume(snapshot, setOf(StorageCategory.MUSIC))
            ))
        }
    }

    StoragePresentation(heroCategories, storage.availableSpace)

    fun isFocused(item: StorageItem): Boolean =
        uiState.focusedIndex == storageLayout.focusIndexOf(item, layoutState)

    fun openFrom(item: StorageItem, enter: () -> Unit) {
        viewModel.setFocusIndex(storageLayout.focusIndexOf(item, layoutState))
        enter()
    }

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { storageLayout.focusToListIndex(it, layoutState) },
        itemKey = { it.key },
        isNavItem = { it is StorageItem.SectionSpacer },
        isHeader = { it is StorageItem.Header },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            is StorageItem.Header -> GroupHeader(stringResource(item.titleRes), ruled = true)

            is StorageItem.SectionSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))

            StorageItem.VolumeHero -> VolumeMeterHero(
                volumes = attribution.volumes,
                categories = heroCategories,
                modifier = Modifier.padding(horizontal = Dimens.spacingSm).padding(bottom = Dimens.spacingSm)
            )

            is StorageItem.RecomputeRow -> RecomputeRow(
                label = storageComputedLabel(snapshot?.computedAt, attribution.isRefreshing),
                isRefreshing = attribution.isRefreshing,
                isFocused = isFocused(item),
                onRefresh = { viewModel.refreshStorageAttribution() },
                onDeepRescan = { viewModel.refreshStorageAttribution(deep = true) },
                glyph = InputButton.X
            )

            is StorageItem.GamesTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.Default.SportsEsports,
                swatch = categoryColors.getValue(StorageChartSlot.GAMES),
                primaryStat = formatBytes(gamesBytes),
                secondaryStat = groupedPluralResource(
                    R.plurals.settings_storage_games_tile_count,
                    gamesCount,
                    gamesCount
                ),
                isFocused = isFocused(item),
                isWorking = walkProgress[StorageCategory.GAMES].isActiveWalk(),
                onClick = { openFrom(item) { viewModel.navigateToStorageGames() } }
            )

            is StorageItem.MediaTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.Outlined.Movie,
                swatch = categoryColors.getValue(StorageChartSlot.MEDIA),
                primaryStat = formatBytes(mediaBytes),
                secondaryStat = groupedPluralResource(
                    R.plurals.settings_storage_media_tile_count,
                    mediaCount,
                    mediaCount
                ),
                isFocused = isFocused(item),
                isWorking = walkProgress[StorageCategory.MEDIA].isActiveWalk(),
                onClick = { openFrom(item) { viewModel.navigateToStorageMedia() } }
            )

            is StorageItem.AudiobooksTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                swatch = categoryColors.getValue(StorageChartSlot.AUDIOBOOKS),
                primaryStat = formatBytes(audiobooksBytes),
                secondaryStat = groupedPluralResource(
                    R.plurals.settings_storage_audiobooks_tile_count,
                    audiobooksCount,
                    audiobooksCount
                ),
                isFocused = isFocused(item),
                isWorking = walkProgress[StorageCategory.AUDIOBOOKS].isActiveWalk(),
                onClick = { openFrom(item) { viewModel.navigateToStorageAudiobooks() } }
            )

            is StorageItem.MusicTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.Outlined.MusicNote,
                swatch = categoryColors.getValue(StorageChartSlot.MUSIC),
                primaryStat = formatBytes(musicBytes),
                secondaryStat = stringResource(R.string.settings_storage_music_tile_action),
                isFocused = isFocused(item),
                isWorking = walkProgress[StorageCategory.MUSIC].isActiveWalk(),
                onClick = { openFrom(item) { routeNavigateToMusic(viewModel) } }
            )

            is StorageItem.CachesTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.Default.Cached,
                swatch = categoryColors.getValue(StorageChartSlot.CACHES),
                primaryStat = formatBytes(cachesBytes),
                secondaryStat = groupedPluralResource(
                    R.plurals.settings_storage_caches_tile_count,
                    cachesFileCount,
                    cachesFileCount
                ),
                isFocused = isFocused(item),
                isWorking = CACHES_CATEGORIES.any { walkProgress[it].isActiveWalk() },
                onClick = { openFrom(item) { viewModel.navigateToStorageCaches() } }
            )

            is StorageItem.SteamTile -> CategoryTile(
                title = stringResource(item.labelRes),
                icon = Icons.Default.CloudQueue,
                swatch = categoryColors.getValue(StorageChartSlot.STEAM),
                primaryStat = formatBytes(steamBytes),
                secondaryStat = stringResource(R.string.settings_storage_steam_tile_subtitle),
                isFocused = isFocused(item),
                isWorking = walkProgress[StorageCategory.STEAM].isActiveWalk(),
                onClick = { openFrom(item) { viewModel.navigateToSection(SettingsSection.STEAM_SETTINGS) } }
            )

            is StorageItem.GlobalRomPath -> ActionPreference(
                icon = Icons.Default.Folder,
                title = stringResource(item.labelRes),
                subtitle = formatStoragePath(storage.romStoragePath),
                isFocused = isFocused(item),
                trailingText = stringResource(
                    R.string.settings_storage_rom_path_free,
                    formatBytes(storage.availableSpace)
                ),
                onClick = { viewModel.openFolderPicker() }
            )

            is StorageItem.ImageCache -> {
                val cachePath = syncSettings.imageCachePath
                val displayPath = if (cachePath != null) {
                    "${cachePath.substringAfterLast("/")}/argosy_images"
                } else {
                    stringResource(R.string.settings_storage_image_cache_internal)
                }
                ActionPreference(
                    icon = Icons.Default.Image,
                    title = stringResource(item.labelRes),
                    subtitle = if (syncSettings.isImageCacheMigrating) {
                        stringResource(R.string.settings_storage_image_cache_migrating)
                    } else {
                        displayPath
                    },
                    isFocused = isFocused(item),
                    isEnabled = !syncSettings.isImageCacheMigrating,
                    onClick = { viewModel.openImageCachePicker() },
                    showResetButton = item.isResettableFolder(uiState),
                    onReset = { resetStorageFolder(item, viewModel) }
                )
            }

            is StorageItem.MusicLocation -> ActionPreference(
                icon = Icons.Outlined.LibraryMusic,
                title = stringResource(item.labelRes),
                subtitle = uiState.ambientAudio.musicDirPath?.let { formatStoragePath(it) }
                    ?: stringResource(R.string.settings_storage_music_location_default),
                isFocused = isFocused(item),
                onClick = { viewModel.openMusicLocationPicker() },
                showResetButton = item.isResettableFolder(uiState),
                onReset = { resetStorageFolder(item, viewModel) }
            )

            is StorageItem.BiosFolder -> ActionPreference(
                icon = Icons.Default.Memory,
                title = stringResource(item.labelRes),
                subtitle = if (uiState.bios.isBiosMigrating) {
                    stringResource(R.string.settings_storage_bios_folder_migrating)
                } else {
                    uiState.bios.customBiosPath?.let { formatStoragePath(it) }
                        ?: stringResource(R.string.settings_storage_bios_folder_internal)
                },
                isFocused = isFocused(item),
                isEnabled = !uiState.bios.isBiosMigrating,
                onClick = { viewModel.openBiosFolderPicker() },
                showResetButton = item.isResettableFolder(uiState),
                onReset = { resetStorageFolder(item, viewModel) }
            )

            is StorageItem.BuiltinSavePath -> ActionPreference(
                icon = Icons.Default.Save,
                title = stringResource(item.labelRes),
                subtitle = if (uiState.builtinVideo.isCustomSavePath) {
                    formatStoragePath(uiState.builtinVideo.savePath)
                } else {
                    stringResource(R.string.settings_storage_builtin_save_path_internal)
                },
                isFocused = isFocused(item),
                onClick = { viewModel.openBuiltinSavePathBrowser() },
                showResetButton = item.isResettableFolder(uiState),
                onReset = { resetStorageFolder(item, viewModel) }
            )

            is StorageItem.BuiltinStatePath -> ActionPreference(
                icon = Icons.Default.History,
                title = stringResource(item.labelRes),
                subtitle = if (uiState.builtinVideo.isCustomStatePath) {
                    formatStoragePath(uiState.builtinVideo.statePath)
                } else {
                    stringResource(R.string.settings_storage_builtin_state_path_internal)
                },
                isFocused = isFocused(item),
                onClick = { viewModel.openBuiltinStatePathBrowser() },
                showResetButton = item.isResettableFolder(uiState),
                onReset = { resetStorageFolder(item, viewModel) }
            )

            is StorageItem.MaxDownloads -> SliderPreference(
                title = stringResource(item.labelRes),
                value = storage.maxConcurrentDownloads,
                minValue = 1,
                maxValue = 5,
                isFocused = isFocused(item),
                onAdjust = { viewModel.adjustMaxConcurrentDownloads(it) }
            )

            is StorageItem.RemoteInstallsLocked -> InfoPreference(
                title = stringResource(item.labelRes),
                value = stringResource(R.string.settings_storage_remote_installs_locked_value),
                subtitle = stringResource(
                    R.string.settings_storage_remote_installs_locked_subtitle,
                    RomMCapabilities.DEVICE_INSTALL_MIN_VERSION
                ),
                isFocused = isFocused(item)
            )

            is StorageItem.RemoteInstalls -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_storage_remote_installs_subtitle),
                isEnabled = storage.allowRemoteInstalls,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleAllowRemoteInstalls() }
            )

            is StorageItem.AutoStartDownloads -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_storage_auto_start_subtitle),
                isEnabled = storage.autoStartDownloads,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleAutoStartDownloads() }
            )

            is StorageItem.Threshold -> {
                val thresholds = remember { listOf(50, 100, 250, 500) }
                val currentIndex = thresholds.indexOf(storage.instantDownloadThresholdMb).coerceAtLeast(0)
                CyclePreference(
                    title = stringResource(item.labelRes),
                    value = stringResource(
                        R.string.settings_storage_threshold_value,
                        storage.instantDownloadThresholdMb
                    ),
                    isFocused = isFocused(item),
                    onClick = { viewModel.cycleInstantDownloadThreshold(1) },
                    subtitle = stringResource(R.string.settings_storage_threshold_subtitle),
                    options = remember(context) {
                        thresholds.map { context.getString(R.string.settings_storage_threshold_value, it) }
                    },
                    onSelect = { viewModel.cycleInstantDownloadThreshold(it - currentIndex) },
                    pickerRequestToken = if (uiState.enumPickerKey == item.key) uiState.enumPickerToken else 0
                )
            }

            is StorageItem.InternalStaging -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_storage_internal_staging_subtitle),
                isEnabled = storage.stageDownloadsInternally,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleStageDownloadsInternally() }
            )

            is StorageItem.FolderNameFromRom -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_storage_folder_name_from_rom_subtitle),
                isEnabled = storage.folderNameFromRom,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleFolderNameFromRom() }
            )

            is StorageItem.PlatformFoldersFromServer -> SwitchPreference(
                title = stringResource(item.labelRes),
                subtitle = stringResource(R.string.settings_storage_platform_folders_from_server_subtitle),
                isEnabled = storage.platformFoldersFromServer,
                isFocused = isFocused(item),
                onToggle = { viewModel.togglePlatformFoldersFromServer() }
            )

            is StorageItem.ResetLibrary -> {
                val isPurging = storage.isPurgingAll
                ActionPreference(
                    icon = Icons.Default.DeleteSweep,
                    title = stringResource(item.labelRes),
                    subtitle = if (isPurging) {
                        stringResource(R.string.settings_storage_reset_library_busy)
                    } else {
                        stringResource(R.string.settings_storage_reset_library_subtitle)
                    },
                    isFocused = isFocused(item),
                    isDangerous = true,
                    isEnabled = !isPurging && !storage.isHardResetting,
                    onClick = { viewModel.requestPurgeAll() }
                )
            }

            is StorageItem.HardReset -> ActionPreference(
                icon = Icons.Default.DeleteForever,
                title = stringResource(item.labelRes),
                subtitle = if (storage.isHardResetting) {
                    stringResource(R.string.settings_storage_hard_reset_busy)
                } else {
                    stringResource(R.string.settings_storage_hard_reset_subtitle)
                },
                isFocused = isFocused(item),
                isDangerous = true,
                isEnabled = !storage.isHardResetting && !storage.isPurgingAll,
                onClick = { viewModel.requestHardReset() }
            )
        }
    }
}

internal fun formatStoragePath(rawPath: String): String {
    val primaryRoot = com.nendo.argosy.data.storage.StoragePathUtils.primaryExternalRoot
    return when {
        rawPath.startsWith(primaryRoot) ->
            rawPath.replaceFirst(primaryRoot, "Internal")
        rawPath.startsWith("/storage/") -> {
            val parts = rawPath.removePrefix("/storage/").split("/", limit = 2)
            if (parts.size == 2) {
                "/storage/${parts[0]}/${parts[1]}"
            } else null
        }
        else -> null
    } ?: rawPath
}
