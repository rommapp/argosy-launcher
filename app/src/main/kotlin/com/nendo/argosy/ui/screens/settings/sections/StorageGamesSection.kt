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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.actionButtonLabelColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.ui.common.groupedPluralResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.storage.PlatformUsage
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.WalkState
import com.nendo.argosy.ui.common.ChartPalette
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.StepMeterBar
import com.nendo.argosy.ui.components.StorageSizeScale
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.components.storageTrackColor
import com.nendo.argosy.ui.components.storageVolumeColors
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.StorageGamesSortMode
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.util.formatBytes

internal sealed class StorageGamesItem(
    val key: String,
    val section: String,
    open val isFocusable: Boolean = true
) {
    class TotalsHeader(val sortable: Boolean) : StorageGamesItem("totalsHeader", "overview") {
        override val isFocusable = sortable
    }

    data object IntegrityToggle : StorageGamesItem("integrityToggle", "overview")

    data object LocalOnly : StorageGamesItem("localOnly", "overview")

    data object PlatformsSpacer : StorageGamesItem("platformsSpacer", "platforms") {
        override val isFocusable = false
    }

    data object PlatformsHeader : StorageGamesItem("platformsHeader", "platforms") {
        override val isFocusable = false
    }

    data object EmptyState : StorageGamesItem("emptyState", "platforms") {
        override val isFocusable = false
    }

    class PlatformRow(val usage: PlatformUsage) : StorageGamesItem(
        key = "platform_${usage.platformId}",
        section = "platforms"
    )

    data object ScaleLine : StorageGamesItem("scaleLine", "platforms") {
        override val isFocusable = false
    }

    companion object {
        fun buildItems(platforms: List<PlatformUsage>): List<StorageGamesItem> = buildList {
            add(TotalsHeader(sortable = platforms.isNotEmpty()))
            add(IntegrityToggle)
            add(LocalOnly)
            add(PlatformsSpacer)
            add(PlatformsHeader)
            if (platforms.isEmpty()) {
                add(EmptyState)
            } else {
                platforms.forEach { add(PlatformRow(it)) }
                add(ScaleLine)
            }
        }
    }
}

internal fun storageGamesPlatforms(state: SettingsUiState): List<PlatformUsage> {
    val platforms = state.attribution.snapshot?.gamesPerPlatform
        ?.filter { it.bytes > 0L || it.downloadedCount > 0 }
        ?: emptyList()
    return when (state.attribution.gamesSortMode) {
        StorageGamesSortMode.PLATFORM -> platforms.sortedBy { it.sortOrder }
        StorageGamesSortMode.SIZE -> platforms.sortedByDescending { it.bytes }
    }
}

internal fun createStorageGamesLayout(items: List<StorageGamesItem>) =
    SettingsLayout<StorageGamesItem, Unit>(
        allItems = items,
        isFocusable = { it.isFocusable },
        visibleWhen = { _, _ -> true },
        sectionOf = { it.section },
        sectionTitleRes = {
            when (it) {
                "overview" -> R.string.settings_storage_games_section_overview
                "platforms" -> R.string.settings_storage_games_section_platforms
                else -> null
            }
        }
    )

internal data class StorageGamesLayoutInfo(
    val layout: SettingsLayout<StorageGamesItem, Unit>
)

internal fun createStorageGamesLayoutInfo(state: SettingsUiState): StorageGamesLayoutInfo =
    StorageGamesLayoutInfo(createStorageGamesLayout(StorageGamesItem.buildItems(storageGamesPlatforms(state))))

internal fun storageGamesItemAtFocusIndex(index: Int, info: StorageGamesLayoutInfo): StorageGamesItem? =
    info.layout.itemAtFocusIndex(index, Unit)

internal fun storageGamesFocusIndexOfPlatform(platformId: Long?, info: StorageGamesLayoutInfo): Int =
    info.layout.focusableItems(Unit)
        .indexOfFirst { it is StorageGamesItem.PlatformRow && it.usage.platformId == platformId }
        .coerceAtLeast(0)

internal fun storageGamesFocusIndexOfLocalOnly(info: StorageGamesLayoutInfo): Int =
    info.layout.focusIndexOf(StorageGamesItem.LocalOnly, Unit).coerceAtLeast(0)

internal fun storageGamesSections(info: StorageGamesLayoutInfo) = info.layout.buildSections(Unit)

internal fun storageGamesMaxFocusIndex(info: StorageGamesLayoutInfo): Int =
    info.layout.maxFocusIndex(Unit)

@Composable
fun StorageGamesSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val attribution = uiState.attribution
    val snapshot = attribution.snapshot
    val sortMode = attribution.gamesSortMode
    val walkProgress by viewModel.attributionDelegate.walkProgress.collectAsState()
    val gamesWalk = walkProgress[StorageCategory.GAMES]

    val platforms = remember(snapshot, sortMode) { storageGamesPlatforms(uiState) }
    val allItems = remember(platforms) { StorageGamesItem.buildItems(platforms) }
    val layout = remember(allItems) { createStorageGamesLayout(allItems) }
    val context = LocalContext.current
    val visibleItems = remember(layout) { layout.visibleItems(Unit) }
    val sections = remember(layout, context) { layout.buildSections(Unit, context) }

    val walkingBytes = (gamesWalk as? WalkState.Walking)?.bytes ?: 0L
    val totalGamesBytes = remember(snapshot, platforms, walkingBytes) {
        val snapshotBytes = snapshot?.categories?.get(StorageCategory.GAMES)?.bytes
            ?: platforms.sumOf { it.bytes }
        maxOf(snapshotBytes, platforms.sumOf { it.bytes }, walkingBytes)
    }
    val downloadedCount = remember(platforms, uiState.storage.downloadedGamesCount) {
        platforms.takeIf { it.isNotEmpty() }?.sumOf { it.downloadedCount }
            ?: uiState.storage.downloadedGamesCount
    }
    val scale = remember(platforms) { StorageSizeScale.forLargest(platforms.maxOfOrNull { it.bytes } ?: 0L) }

    val theme = LocalArgosyTheme.current
    val neutral = theme.textSecondary
    val volumeColors = remember(attribution.volumes, neutral, theme.isDark) {
        storageVolumeColors(attribution.volumes, neutral, ChartPalette.series(theme.isDark))
    }
    val volumeOrder = remember(attribution.volumes) { attribution.volumes.map { it.key } }

    fun isFocused(item: StorageGamesItem): Boolean =
        uiState.focusedIndex == layout.focusIndexOf(item, Unit)

    fun openFrom(item: StorageGamesItem, enter: () -> Unit) {
        viewModel.setFocusIndex(layout.focusIndexOf(item, Unit))
        enter()
    }

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { it is StorageGamesItem.PlatformsSpacer },
        isHeader = { it is StorageGamesItem.PlatformsHeader },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            is StorageGamesItem.TotalsHeader -> GamesTotalsHeader(
                downloadedCount = downloadedCount,
                totalBytes = totalGamesBytes,
                isWorking = gamesWalk is WalkState.Walking || gamesWalk is WalkState.Pending,
                sortMode = sortMode,
                sortable = item.sortable,
                sortFocused = isFocused(item),
                onToggleSort = { viewModel.toggleGamesSortMode() }
            )

            StorageGamesItem.IntegrityToggle -> SwitchPreference(
                title = stringResource(R.string.settings_storage_games_integrity_title),
                subtitle = stringResource(R.string.settings_storage_games_integrity_subtitle),
                isEnabled = uiState.storage.weeklyIntegrityCheckEnabled,
                isFocused = isFocused(item),
                onToggle = { viewModel.toggleWeeklyIntegrityCheck(it) }
            )

            StorageGamesItem.LocalOnly -> ActionPreference(
                title = stringResource(R.string.settings_storage_games_local_only_title),
                subtitle = groupedPluralResource(
                    R.plurals.settings_storage_games_local_only_subtitle,
                    uiState.storage.localOnlyGamesCount,
                    uiState.storage.localOnlyGamesCount
                ),
                isFocused = isFocused(item),
                onClick = { openFrom(item) { viewModel.openStorageLocalOnlyGames() } }
            )

            StorageGamesItem.PlatformsSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingSm))

            StorageGamesItem.PlatformsHeader -> GroupHeader(
                title = stringResource(R.string.settings_storage_games_section_platforms),
                ruled = true
            )

            StorageGamesItem.EmptyState -> StorageEmptyState(
                title = stringResource(
                    if (snapshot == null || gamesWalk is WalkState.Walking || gamesWalk is WalkState.Pending) {
                        R.string.settings_storage_games_empty_computing_title
                    } else {
                        R.string.settings_storage_games_empty_title
                    }
                ),
                message = stringResource(
                    if (snapshot == null || gamesWalk is WalkState.Walking || gamesWalk is WalkState.Pending) {
                        R.string.settings_storage_games_empty_computing_message
                    } else {
                        R.string.settings_storage_games_empty_message
                    }
                )
            )

            is StorageGamesItem.PlatformRow -> PlatformUsageRow(
                usage = item.usage,
                scale = scale,
                volumeColors = volumeColors,
                volumeOrder = volumeOrder,
                neutralColor = neutral,
                isFocused = isFocused(item),
                onClick = { openFrom(item) { viewModel.openStoragePlatformGames(item.usage.platformId) } }
            )

            StorageGamesItem.ScaleLine -> StorageScaleLine(scale)
        }
    }
}

@Composable
private fun GamesTotalsHeader(
    downloadedCount: Int,
    totalBytes: Long,
    isWorking: Boolean,
    sortMode: StorageGamesSortMode,
    sortable: Boolean,
    sortFocused: Boolean,
    onToggleSort: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = listOf(
                groupedPluralResource(R.plurals.settings_storage_games_totals_count, downloadedCount, downloadedCount),
                formatBytes(totalBytes)
            ).joinToString(STORAGE_FACT_SEPARATOR),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (isWorking) {
            BusyIndicator(modifier = Modifier.size(Dimens.iconSm), tint = theme.textFaint)
        }
        if (sortable) {
            StorageSortButton(
                value = stringResource(
                    when (sortMode) {
                        StorageGamesSortMode.PLATFORM -> R.string.settings_storage_games_sort_platform
                        StorageGamesSortMode.SIZE -> R.string.settings_storage_games_sort_size
                    }
                ),
                focused = sortFocused,
                onClick = onToggleSort
            )
        }
    }
}

internal const val STORAGE_FACT_SEPARATOR = " · "

@Composable
internal fun StorageSortButton(value: String, focused: Boolean, onClick: () -> Unit) {
    val type = LocalArgosyType.current
    val labelColor = actionButtonLabelColor(focused = focused)
    ActionButton(onClick = onClick, focused = focused) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Icon(
                imageVector = Icons.Default.SwapVert,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(Dimens.iconSm)
            )
            Text(
                text = stringResource(R.string.settings_storage_sort_label),
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = labelColor,
                maxLines = 1
            )
            Text(text = value, style = type.fact, color = LocalArgosyTheme.current.textSecondary, maxLines = 1)
            InputGlyph(button = InputButton.X, size = Dimens.iconSm, tint = labelColor)
        }
    }
}

@Composable
internal fun StorageEmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Text(text = title, style = type.row, color = theme.textPrimary)
        Text(text = message, style = type.body, color = theme.textSecondary)
    }
}

@Composable
private fun PlatformUsageRow(
    usage: PlatformUsage,
    scale: StorageSizeScale,
    volumeColors: Map<String, Color>,
    volumeOrder: List<String>,
    neutralColor: Color,
    isFocused: Boolean,
    onClick: () -> Unit
) {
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
        onClick = onClick,
        below = {
            StepMeterBar(
                scale = scale,
                bytes = usage.bytes,
                segments = segments,
                trackColor = trackColor,
                modifier = Modifier.padding(vertical = Dimens.spacingXs)
            )
        }
    ) {
        RowText(
            label = usage.name,
            focused = isFocused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = listOf(
                groupedPluralResource(
                    R.plurals.settings_storage_games_platform_count,
                    usage.downloadedCount,
                    usage.downloadedCount
                ),
                formatBytes(usage.bytes)
            ).joinToString(STORAGE_FACT_SEPARATOR),
            style = LocalArgosyType.current.fact,
            color = if (isFocused) LocalArgosyTheme.current.textPrimary else LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun StorageScaleLine(scale: StorageSizeScale) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val steps = scale.stepEnds
    if (steps.isEmpty()) return
    Layout(
        modifier = Modifier.fillMaxWidth().padding(horizontal = rowPaddingHorizontal),
        content = {
            steps.forEach { end ->
                Text(text = formatBytes(end), style = type.caption, color = theme.textFaint, maxLines = 1)
            }
        }
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { index, placeable ->
                val anchor = constraints.maxWidth * (index + 1) / placeables.size
                val x = if (index == placeables.lastIndex) anchor - placeable.width else anchor - placeable.width / 2
                placeable.placeRelative(x.coerceAtLeast(0), 0)
            }
        }
    }
}
