package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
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
import com.nendo.argosy.ui.primitives.GroupHeader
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
    data object TotalsHeader : PlayTimeListItem("totalsHeader", null, false)
    data object ListSpacer : PlayTimeListItem("listSpacer", "entries", false)
    class ListHeader(val sortable: Boolean) : PlayTimeListItem("listHeader", "entries", sortable)
    data object EmptyState : PlayTimeListItem("emptyState", null, false)
    class Row(val entry: PlayTimeEntryUi) : PlayTimeListItem("entry_${entry.key}", "entries", true)

    companion object {
        fun buildItems(entries: List<PlayTimeEntryUi>, sortable: Boolean = false): List<PlayTimeListItem> = buildList {
            add(TotalsHeader)
            add(ListSpacer)
            add(ListHeader(sortable && entries.isNotEmpty()))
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
    return info.layout.itemAtFocusIndex(state.focusedIndex, Unit) is PlayTimeListItem.ListHeader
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

    fun isFocused(item: PlayTimeListItem): Boolean =
        uiState.focusedIndex == layout.focusIndexOf(item, Unit)

    SectionPaneLayout(
        items = visibleItems,
        sections = sections,
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { it is PlayTimeListItem.ListSpacer },
        isHeader = { it is PlayTimeListItem.ListHeader && !it.sortable },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            PlayTimeListItem.TotalsHeader -> ListTotalsHeader(kind = kind, count = entries.size, totalMs = totalMs)

            PlayTimeListItem.ListSpacer -> Spacer(modifier = Modifier.height(Dimens.spacingMd))

            is PlayTimeListItem.ListHeader -> ListHeaderRow(
                kind = kind,
                sortable = item.sortable,
                sortFocused = isFocused(item),
                sortMode = playTime.gamesSortMode,
                onToggleSort = { viewModel.togglePlayTimeGamesSortMode() },
                onDeleteRecords = if (focusedGameId != null) {
                    { viewModel.requestPlayTimeGameDelete(focusedGameId) }
                } else {
                    null
                }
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
                    detail = when (kind) {
                        PlayTimeListKind.GAMES -> stringResource(
                            R.string.settings_play_time_list_game_detail,
                            entry.platformName,
                            formatRelativeTime(context, entry.lastPlayed)
                        )
                        else -> {
                            val sessions = pluralStringResource(
                                R.plurals.settings_play_time_list_sessions,
                                entry.sessionCount,
                                entry.sessionCount
                            )
                            if (entry.name in duplicateNames) {
                                stringResource(
                                    R.string.settings_play_time_list_device_detail,
                                    sessions,
                                    formatRelativeTime(context, entry.lastPlayed)
                                )
                            } else {
                                sessions
                            }
                        }
                    },
                    badge = if (entry.isThisDevice) stringResource(R.string.settings_play_time_list_this_device) else null,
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
                        val focusIndex = layout.focusIndexOf(item, Unit)
                        val gameId = if (kind == PlayTimeListKind.GAMES) entry.key.toLongOrNull() else null
                        if (gameId != null && uiState.focusedIndex == focusIndex) {
                            viewModel.requestPlayTimeGameDelete(gameId)
                        } else {
                            viewModel.setFocusIndex(focusIndex)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PlayTimeRowCover(coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val width = ComponentDefaults.PlayTimeChart.listCoverWidth.dp
    val model = coverPath?.let { rememberFileImageModel(it) }
    Box(
        modifier = Modifier
            .size(width = width, height = width * LIST_COVER_ASPECT)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.Center
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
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

private const val LIST_COVER_ASPECT = 1.4f

@Composable
private fun ListTotalsHeader(kind: PlayTimeListKind, count: Int, totalMs: Long) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingSm)) {
        Text(
            text = stringResource(
                R.string.settings_play_time_list_totals_played,
                formatPlayTime(context, (totalMs / MS_PER_MINUTE).toInt())
            ),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1
        )
        Text(
            text = when (kind) {
                PlayTimeListKind.PLATFORMS ->
                    pluralStringResource(R.plurals.settings_play_time_platforms_totals_count, count, count)
                PlayTimeListKind.DEVICES ->
                    pluralStringResource(R.plurals.settings_play_time_devices_totals_count, count, count)
                PlayTimeListKind.GAMES ->
                    pluralStringResource(R.plurals.settings_play_time_games_totals_count, count, count)
            },
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ListHeaderRow(
    kind: PlayTimeListKind,
    sortable: Boolean,
    sortFocused: Boolean,
    sortMode: PlayTimeGamesSortMode,
    onToggleSort: () -> Unit,
    onDeleteRecords: (() -> Unit)?
) {
    GroupHeader(
        title = when (kind) {
            PlayTimeListKind.PLATFORMS -> stringResource(R.string.settings_play_time_platforms_list_header)
            PlayTimeListKind.DEVICES -> stringResource(R.string.settings_play_time_devices_list_header)
            PlayTimeListKind.GAMES -> stringResource(R.string.settings_play_time_games_list_header)
        },
        ruled = true
    ) {
        if (sortable) {
            ActionButton(
                label = stringResource(R.string.settings_play_time_list_delete_records),
                icon = Icons.Default.Delete,
                glyph = InputButton.Y,
                destructive = true,
                enabled = onDeleteRecords != null,
                onClick = { onDeleteRecords?.invoke() }
            )
            ActionButton(
                label = stringResource(
                    R.string.settings_play_time_list_sort_button,
                    stringResource(
                        when (sortMode) {
                            PlayTimeGamesSortMode.HOURS -> R.string.settings_play_time_games_sort_hours
                            PlayTimeGamesSortMode.SESSIONS -> R.string.settings_play_time_games_sort_sessions
                            PlayTimeGamesSortMode.RECENT -> R.string.settings_play_time_games_sort_recent
                        }
                    )
                ),
                icon = Icons.Default.SwapVert,
                glyph = InputButton.X,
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
