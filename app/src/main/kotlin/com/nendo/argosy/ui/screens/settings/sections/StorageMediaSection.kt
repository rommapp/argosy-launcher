package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.storage.MediaLibraryUsage
import com.nendo.argosy.data.storage.MediaLocationUsage
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.WalkState
import com.nendo.argosy.ui.common.ChartPalette
import com.nendo.argosy.ui.components.SegmentedMeterBar
import com.nendo.argosy.ui.components.storageComputedLabel
import com.nendo.argosy.ui.components.storageTrackColor
import com.nendo.argosy.ui.components.storageVolumeColors
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.util.formatBytes

private const val MEDIA_SECTION = "media"

internal sealed class StorageMediaItem(
    val key: String,
    open val isFocusable: Boolean = true
) {
    data object RecomputeRow : StorageMediaItem("mediaRecompute")

    data object TotalsHeader : StorageMediaItem("mediaTotalsHeader") {
        override val isFocusable = false
    }

    data object ArtworkCache : StorageMediaItem("mediaArtworkCache")

    data object LibrariesHeader : StorageMediaItem("mediaLibrariesHeader") {
        override val isFocusable = false
    }

    data object LibrariesEmpty : StorageMediaItem("mediaLibrariesEmpty") {
        override val isFocusable = false
    }

    data object LocationsHeader : StorageMediaItem("mediaLocationsHeader") {
        override val isFocusable = false
    }

    class LibraryRow(val usage: MediaLibraryUsage) : StorageMediaItem(
        key = "mediaLibrary_${usage.libraryId}_${usage.name}"
    )

    class LocationRow(val usage: MediaLocationUsage) : StorageMediaItem(
        key = "mediaLocation_${usage.path}"
    )

    companion object {
        fun buildItems(
            libraries: List<MediaLibraryUsage>,
            locations: List<MediaLocationUsage>
        ): List<StorageMediaItem> = buildList {
            add(RecomputeRow)
            add(TotalsHeader)
            add(ArtworkCache)
            add(LibrariesHeader)
            if (libraries.isEmpty()) {
                add(LibrariesEmpty)
            } else {
                libraries.forEach { add(LibraryRow(it)) }
            }
            if (locations.isNotEmpty()) {
                add(LocationsHeader)
                locations.forEach { add(LocationRow(it)) }
            }
        }
    }
}

internal fun createStorageMediaLayout(items: List<StorageMediaItem>) =
    SettingsLayout<StorageMediaItem, Unit>(
        allItems = items,
        isFocusable = { it.isFocusable },
        visibleWhen = { _, _ -> true },
        sectionOf = { MEDIA_SECTION },
        sectionTitleRes = { null }
    )

internal data class StorageMediaLayoutInfo(
    val layout: SettingsLayout<StorageMediaItem, Unit>
)

internal fun createStorageMediaLayoutInfo(state: SettingsUiState): StorageMediaLayoutInfo =
    StorageMediaLayoutInfo(
        createStorageMediaLayout(
            StorageMediaItem.buildItems(
                libraries = state.attribution.snapshot?.mediaPerLibrary.orEmpty(),
                locations = state.attribution.snapshot?.mediaLocations.orEmpty()
            )
        )
    )

internal fun storageMediaItemAtFocusIndex(index: Int, info: StorageMediaLayoutInfo): StorageMediaItem? =
    info.layout.itemAtFocusIndex(index, Unit)

internal fun storageMediaMaxFocusIndex(info: StorageMediaLayoutInfo): Int =
    info.layout.maxFocusIndex(Unit)

internal fun storageMediaSections(info: StorageMediaLayoutInfo) = info.layout.buildSections(Unit)

@Composable
fun StorageMediaSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val attribution = uiState.attribution
    val snapshot = attribution.snapshot
    val walkProgress by viewModel.attributionDelegate.walkProgress.collectAsState()
    val mediaWalk = walkProgress[StorageCategory.MEDIA]
    val isWalking = mediaWalk is WalkState.Walking || mediaWalk is WalkState.Pending

    val libraries = snapshot?.mediaPerLibrary.orEmpty()
    val locations = snapshot?.mediaLocations.orEmpty()
    val allItems = remember(libraries, locations) { StorageMediaItem.buildItems(libraries, locations) }
    val layout = remember(allItems) { createStorageMediaLayout(allItems) }
    val visibleItems = remember(layout) { layout.visibleItems(Unit) }
    val sections = remember(layout) { layout.buildSections(Unit) }

    val walkingBytes = (mediaWalk as? WalkState.Walking)?.bytes ?: 0L
    val totalBytes = remember(snapshot, libraries, walkingBytes) {
        val snapshotBytes = snapshot?.categories?.get(StorageCategory.MEDIA)?.bytes ?: 0L
        maxOf(snapshotBytes, libraries.sumOf { it.bytes }, walkingBytes)
    }
    val downloadedCount = remember(libraries) { libraries.sumOf { it.downloadedCount } }
    val offlineBytes = remember(libraries) { libraries.sumOf { it.offlineBytes } }
    val artworkUsage = snapshot?.categories?.get(StorageCategory.REMOTE_IMAGE_CACHE)

    val theme = LocalArgosyTheme.current
    val neutral = theme.textSecondary
    val volumeColors = remember(attribution.volumes, neutral, theme.isDark) {
        storageVolumeColors(attribution.volumes, neutral, ChartPalette.series(theme.isDark))
    }
    val volumeOrder = remember(attribution.volumes) { attribution.volumes.map { it.key } }

    fun isFocused(item: StorageMediaItem): Boolean =
        uiState.focusedIndex == layout.focusIndexOf(item, Unit)

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it is StorageMediaItem.LibrariesHeader },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            StorageMediaItem.RecomputeRow -> RecomputeRow(
                label = storageComputedLabel(snapshot?.computedAt, attribution.isRefreshing),
                isRefreshing = attribution.isRefreshing,
                isFocused = isFocused(item),
                onRefresh = { viewModel.refreshStorageAttribution() },
                onDeepRescan = { viewModel.refreshStorageAttribution(deep = true) },
                total = stringResource(R.string.settings_storage_media_totals_used, formatBytes(totalBytes))
            )

            StorageMediaItem.TotalsHeader -> MediaTotalsHeader(
                downloadedCount = downloadedCount,
                offlineBytes = offlineBytes,
                isWorking = isWalking
            )

            StorageMediaItem.ArtworkCache -> {
                val artworkFileCount = artworkUsage?.fileCount ?: 0
                MediaInfoRow(
                    title = stringResource(R.string.settings_storage_media_artwork_title),
                    subtitle = stringResource(R.string.settings_storage_media_artwork_subtitle),
                    value = formatBytes(artworkUsage?.bytes ?: 0L),
                    fact = groupedPluralResource(
                        R.plurals.settings_storage_media_artwork_files,
                        artworkFileCount,
                        artworkFileCount
                    ),
                    isFocused = isFocused(item)
                )
            }

            StorageMediaItem.LibrariesHeader ->
                GroupHeader(stringResource(R.string.settings_storage_media_section_libraries), ruled = true)

            StorageMediaItem.LibrariesEmpty -> StorageEmptyState(
                title = stringResource(
                    if (snapshot == null || isWalking) {
                        R.string.settings_storage_media_empty_computing_title
                    } else {
                        R.string.settings_storage_media_empty_title
                    }
                ),
                message = stringResource(
                    if (snapshot == null || isWalking) {
                        R.string.settings_storage_media_empty_computing_message
                    } else {
                        R.string.settings_storage_media_empty_message
                    }
                )
            )

            StorageMediaItem.LocationsHeader -> Column {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                GroupHeader(stringResource(R.string.settings_storage_media_section_locations), ruled = true)
            }

            is StorageMediaItem.LibraryRow -> MediaLibraryRow(
                usage = item.usage,
                totalMediaBytes = totalBytes,
                volumeColors = volumeColors,
                volumeOrder = volumeOrder,
                neutralColor = neutral,
                isFocused = isFocused(item)
            )

            is StorageMediaItem.LocationRow -> MediaLocationRow(usage = item.usage, isFocused = isFocused(item))
        }
    }
}

@Composable
private fun MediaTotalsHeader(
    downloadedCount: Int,
    offlineBytes: Long,
    isWorking: Boolean
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = groupedPluralResource(
                    R.plurals.settings_storage_media_totals_count,
                    downloadedCount,
                    downloadedCount
                ),
                style = type.fact,
                color = theme.textSecondary
            )
            if (offlineBytes > 0L) {
                Text(
                    text = stringResource(
                        R.string.settings_storage_media_totals_offline,
                        formatBytes(offlineBytes)
                    ),
                    style = type.fact,
                    color = theme.textFaint
                )
            }
        }
        if (isWorking) {
            BusyIndicator(modifier = Modifier.size(Dimens.iconSm), tint = theme.textFaint)
        }
    }
}

@Composable
private fun MediaLibraryRow(
    usage: MediaLibraryUsage,
    totalMediaBytes: Long,
    volumeColors: Map<String, Color>,
    volumeOrder: List<String>,
    neutralColor: Color,
    isFocused: Boolean
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val trackColor = storageTrackColor()
    val segments = remember(usage, volumeColors, volumeOrder, neutralColor) {
        buildList {
            volumeOrder.forEach { key ->
                val bytes = usage.perVolume[key] ?: 0L
                if (bytes > 0L) add((volumeColors[key] ?: neutralColor) to bytes)
            }
            usage.perVolume.forEach { (key, bytes) ->
                if (key !in volumeOrder && bytes > 0L) add(neutralColor to bytes)
            }
            if (isEmpty() && usage.bytes > 0L) add(neutralColor to usage.bytes)
        }
    }
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        below = {
            Column(
                modifier = Modifier.padding(vertical = Dimens.spacingXs),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                SegmentedMeterBar(
                    totalBytes = totalMediaBytes,
                    segments = segments,
                    trackColor = trackColor
                )
                if (usage.offlineCount > 0) {
                    Text(
                        text = groupedPluralResource(
                            R.plurals.settings_storage_media_library_offline,
                            usage.offlineCount,
                            usage.offlineCount,
                            formatBytes(usage.offlineBytes)
                        ),
                        style = type.fact,
                        color = theme.textFaint
                    )
                }
                if (usage.missingCount > 0) {
                    Text(
                        text = groupedPluralResource(
                            R.plurals.settings_storage_media_library_missing,
                            usage.missingCount,
                            usage.missingCount
                        ),
                        style = type.fact,
                        color = theme.statusCritical
                    )
                }
            }
        }
    ) {
        RowText(
            label = usage.name,
            supporting = groupedPluralResource(
                R.plurals.settings_storage_media_library_count,
                usage.downloadedCount,
                usage.downloadedCount
            ),
            focused = isFocused,
            supportingStyle = type.fact,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        RowValue(text = formatBytes(usage.bytes), focused = isFocused)
    }
}

@Composable
private fun MediaLocationRow(usage: MediaLocationUsage, isFocused: Boolean) {
    val subtitle = when {
        !usage.isAvailable -> stringResource(
            R.string.settings_storage_media_location_offline,
            formatBytes(usage.bytes)
        )
        usage.isCurrentTarget -> groupedPluralResource(
            R.plurals.settings_storage_media_location_current,
            usage.fileCount,
            usage.fileCount
        )
        else -> groupedPluralResource(
            R.plurals.settings_storage_media_location_stale,
            usage.fileCount,
            usage.fileCount
        )
    }
    MediaInfoRow(
        title = formatStoragePath(usage.path),
        subtitle = subtitle,
        value = if (usage.isAvailable) {
            formatBytes(usage.bytes)
        } else {
            stringResource(R.string.settings_storage_media_location_unavailable)
        },
        fact = null,
        isFocused = isFocused
    )
}

@Composable
private fun MediaInfoRow(
    title: String,
    subtitle: String,
    value: String,
    fact: String?,
    isFocused: Boolean
) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight
    ) {
        RowText(label = title, supporting = subtitle, focused = isFocused, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            RowValue(text = value, focused = isFocused)
            if (fact != null) {
                Text(text = fact, style = LocalArgosyType.current.caption, color = theme.textFaint)
            }
        }
    }
}
