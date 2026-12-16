package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.components.PlayBarRow
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.screens.settings.PlayTimeEntryUi
import com.nendo.argosy.ui.screens.settings.PlayTimeGamesSortMode
import com.nendo.argosy.ui.screens.settings.PlayTimeListKind
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTime

private const val MS_PER_MINUTE = 60_000L

internal sealed class PlayTimeListItem(
    val key: String,
    val section: String?,
    val isFocusable: Boolean
) {
    class Head(val sortable: Boolean) : PlayTimeListItem("head", null, sortable)
    data object EmptyState : PlayTimeListItem("emptyState", null, false)
    class Row(val entry: PlayTimeEntryUi) : PlayTimeListItem("entry_${entry.key}", "entries", true)

    companion object {
        fun buildItems(entries: List<PlayTimeEntryUi>, sortable: Boolean = false): List<PlayTimeListItem> = buildList {
            add(Head(sortable && entries.isNotEmpty()))
            if (entries.isEmpty()) {
                add(EmptyState)
            } else {
                entries.forEach { add(Row(it)) }
            }
        }
    }
}

internal fun playTimeListKindOf(section: SettingsSection): PlayTimeListKind? = when (section) {
    SettingsSection.PLAY_TIME_PLATFORMS -> PlayTimeListKind.PLATFORMS
    SettingsSection.PLAY_TIME_DEVICES -> PlayTimeListKind.DEVICES
    SettingsSection.PLAY_TIME_GAMES -> PlayTimeListKind.GAMES
    else -> null
}

internal fun playTimeListEntries(state: SettingsUiState, kind: PlayTimeListKind): List<PlayTimeEntryUi> =
    when (kind) {
        PlayTimeListKind.PLATFORMS -> state.playTime.platforms
        PlayTimeListKind.DEVICES -> state.playTime.devices
        PlayTimeListKind.GAMES -> when (state.playTime.gamesSortMode) {
            PlayTimeGamesSortMode.HOURS -> state.playTime.games
            PlayTimeGamesSortMode.SESSIONS -> state.playTime.games.sortedByDescending { it.sessionCount }
            PlayTimeGamesSortMode.RECENT -> state.playTime.games.sortedByDescending { it.lastPlayed }
        }
    }

internal fun createPlayTimeListLayout(items: List<PlayTimeListItem>) =
    SettingsLayout<PlayTimeListItem, Unit>(
        allItems = items,
        isFocusable = { it.isFocusable },
        visibleWhen = { _, _ -> true },
        sectionOf = { it.section }
    )

internal data class PlayTimeListLayoutInfo(
    val layout: SettingsLayout<PlayTimeListItem, Unit>
)

internal fun createPlayTimeListLayoutInfo(state: SettingsUiState, kind: PlayTimeListKind): PlayTimeListLayoutInfo =
    PlayTimeListLayoutInfo(
        createPlayTimeListLayout(
            PlayTimeListItem.buildItems(playTimeListEntries(state, kind), sortable = kind == PlayTimeListKind.GAMES)
        )
    )

internal fun playTimeListSortFocused(state: SettingsUiState): Boolean {
    val kind = playTimeListKindOf(state.currentSection) ?: return false
    val info = createPlayTimeListLayoutInfo(state, kind)
    return info.layout.itemAtFocusIndex(state.focusedIndex, Unit) is PlayTimeListItem.Head
}

internal fun playTimeDuplicateNames(entries: List<PlayTimeEntryUi>): Set<String> =
    entries.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys

internal fun playTimeListMaxFocusIndex(info: PlayTimeListLayoutInfo): Int =
    info.layout.maxFocusIndex(Unit)

internal fun playTimeListSections(info: PlayTimeListLayoutInfo) = info.layout.buildSections(Unit)

internal fun playTimeListFocusedGameId(state: SettingsUiState): Long? {
    if (playTimeListKindOf(state.currentSection) != PlayTimeListKind.GAMES) return null
    val info = createPlayTimeListLayoutInfo(state, PlayTimeListKind.GAMES)
    val row = info.layout.itemAtFocusIndex(state.focusedIndex, Unit) as? PlayTimeListItem.Row ?: return null
    return row.entry.key.toLongOrNull()
}

internal fun playTimeDeleteRecordsFocused(state: SettingsUiState): Boolean =
    state.playTime.deleteRecordsFocusIndex == state.focusedIndex && playTimeListFocusedGameId(state) != null

@Composable
fun PlayTimeListSection(uiState: SettingsUiState, viewModel: SettingsViewModel, kind: PlayTimeListKind) {
    val playTime = uiState.playTime
    val context = LocalContext.current
    val entries = remember(playTime.platforms, playTime.devices, playTime.games, playTime.gamesSortMode, kind) {
        playTimeListEntries(uiState, kind)
    }
    val allItems = remember(entries, kind) {
        PlayTimeListItem.buildItems(entries, sortable = kind == PlayTimeListKind.GAMES)
    }
    val layout = remember(allItems) { createPlayTimeListLayout(allItems) }
    val visibleItems = remember(layout) { layout.visibleItems(Unit) }
    val sections = remember(layout, context) { layout.buildSections(Unit, context) }
    val totalMs = remember(entries) { entries.sumOf { it.activeMs } }
    val maxMs = remember(entries) { entries.maxOfOrNull { it.activeMs } ?: 0L }
    val duplicateNames = remember(entries, kind) {
        if (kind == PlayTimeListKind.DEVICES) playTimeDuplicateNames(entries) else emptySet()
    }
    val focusedGameId = playTimeListFocusedGameId(uiState)
    val deleteFocused = playTimeDeleteRecordsFocused(uiState)

    fun isFocused(item: PlayTimeListItem): Boolean =
        !deleteFocused && uiState.focusedIndex == layout.focusIndexOf(item, Unit)

    Column(modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd)) {
        SectionPaneLayout(
            items = visibleItems,
            sections = sections,
            focusedIndex = uiState.focusedIndex,
            focusToListIndex = { layout.focusToListIndex(it, Unit) },
            itemKey = { it.key },
            isNavItem = { false },
            isHeader = { it is PlayTimeListItem.Head && !it.sortable },
            onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) { item ->
            when (item) {
                is PlayTimeListItem.Head -> ListHeadRow(
                    kind = kind,
                    count = entries.size,
                    totalMs = totalMs,
                    sortable = item.sortable,
                    sortFocused = isFocused(item),
                    sortMode = playTime.gamesSortMode,
                    onToggleSort = { viewModel.togglePlayTimeGamesSortMode() }
                )

                PlayTimeListItem.EmptyState -> ListEmptyState(kind)

                is PlayTimeListItem.Row -> {
                    val entry = item.entry
                    PlayBarRow(
                        name = entry.nameRes?.let { stringResource(it) }
                            ?: entry.name.ifBlank { stringResource(R.string.settings_play_time_list_unknown_game) },
                        valueLabel = formatPlayTime(context, (entry.activeMs / MS_PER_MINUTE).toInt()),
                        value = entry.activeMs,
                        maxValue = maxMs,
                        detail = listRowDetail(kind, entry, entry.name in duplicateNames),
                        isFocused = isFocused(item),
                        leading = when (kind) {
                            PlayTimeListKind.GAMES -> {
                                { PlayTimeRowCover(coverPath = entry.coverPath) }
                            }
                            PlayTimeListKind.PLATFORMS -> {
                                { PlayTimeRowGlyph(platformSlug = entry.platformSlug) }
                            }
                            PlayTimeListKind.DEVICES -> null
                        },
                        onClick = {
                            viewModel.playTimeDelegate.setDeleteRecordsFocus(null)
                            viewModel.setFocusIndex(layout.focusIndexOf(item, Unit))
                        }
                    )
                }
            }
        }
        if (kind == PlayTimeListKind.GAMES && entries.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ComponentDefaults.PlayTimeChart.listFootHeight.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionButton(
                    label = stringResource(R.string.settings_play_time_list_delete_records),
                    icon = Icons.Default.Delete,
                    glyph = InputButton.Y,
                    destructive = true,
                    focused = deleteFocused,
                    enabled = focusedGameId != null,
                    onClick = { focusedGameId?.let(viewModel::requestPlayTimeGameDelete) }
                )
            }
        }
    }
}

@Composable
private fun listRowDetail(kind: PlayTimeListKind, entry: PlayTimeEntryUi, sharesName: Boolean): String {
    val context = LocalContext.current
    if (kind == PlayTimeListKind.GAMES) {
        return stringResource(
            R.string.settings_play_time_list_game_detail,
            entry.platformName,
            formatRelativeTime(context, entry.lastPlayed)
        )
    }
    val sessions = pluralStringResource(
        R.plurals.settings_play_time_list_sessions,
        entry.sessionCount,
        entry.sessionCount
    )
    val facts = if (sharesName) {
        stringResource(
            R.string.settings_play_time_list_device_detail,
            sessions,
            formatRelativeTime(context, entry.lastPlayed)
        )
    } else {
        sessions
    }
    return if (entry.isThisDevice) {
        stringResource(R.string.settings_play_time_list_detail_this_device, facts)
    } else {
        facts
    }
}

@Composable
private fun PlayTimeRowCover(coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val chart = ComponentDefaults.PlayTimeChart
    val model = coverPath?.let { rememberFileImageModel(it) }
    Box(
        modifier = Modifier
            .size(width = chart.listCoverWidth.dp, height = chart.listCoverHeight.dp)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken),
        contentAlignment = Alignment.Center
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PlayTimeRowGlyph(platformSlug: String) {
    val context = LocalContext.current
    val size = ComponentDefaults.PlayTimeChart.listCoverWidth.dp
    val glyph = remember(platformSlug) { PlatformIconAssets.resolveAssetUri(context, platformSlug) }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        if (glyph != null) {
            AsyncImage(
                model = glyph,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ListHeadRow(
    kind: PlayTimeListKind,
    count: Int,
    totalMs: Long,
    sortable: Boolean,
    sortFocused: Boolean,
    sortMode: PlayTimeGamesSortMode,
    onToggleSort: () -> Unit
) {
    val context = LocalContext.current
    val counted = when (kind) {
        PlayTimeListKind.PLATFORMS ->
            pluralStringResource(R.plurals.settings_play_time_platforms_totals_count, count, count)
        PlayTimeListKind.DEVICES ->
            pluralStringResource(R.plurals.settings_play_time_devices_totals_count, count, count)
        PlayTimeListKind.GAMES ->
            pluralStringResource(R.plurals.settings_play_time_games_totals_count, count, count)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuRowHeight)
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = stringResource(
                R.string.settings_play_time_list_head_fact,
                counted,
                formatPlayTime(context, (totalMs / MS_PER_MINUTE).toInt())
            ),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (sortable) {
            StorageSortButton(
                value = stringResource(
                    when (sortMode) {
                        PlayTimeGamesSortMode.HOURS -> R.string.settings_play_time_games_sort_hours
                        PlayTimeGamesSortMode.SESSIONS -> R.string.settings_play_time_games_sort_sessions
                        PlayTimeGamesSortMode.RECENT -> R.string.settings_play_time_games_sort_recent
                    }
                ),
                focused = sortFocused,
                onClick = onToggleSort
            )
        }
    }
}

@Composable
private fun ListEmptyState(kind: PlayTimeListKind) {
    Text(
        text = when (kind) {
            PlayTimeListKind.PLATFORMS -> stringResource(R.string.settings_play_time_platforms_list_empty)
            PlayTimeListKind.DEVICES -> stringResource(R.string.settings_play_time_devices_list_empty)
            PlayTimeListKind.GAMES -> stringResource(R.string.settings_play_time_games_list_empty)
        },
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingLg)
    )
}
