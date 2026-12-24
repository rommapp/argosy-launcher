package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.savechannel.SaveVersionRow
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val ROW_VERSION = "version"
private const val ROW_TIMELINE = "timeline"
private const val ROW_NEW_CHANNEL = "new_channel"
private const val ROW_MINE_HEADER = "mine_header"
private const val ROW_MINE_PREFIX = "mine_"
private const val ROW_MINE_EMPTY = "mine_empty"
private const val ROW_BACKUPS_HEADER = "backups_header"
private const val ROW_BACKUP_PREFIX = "backup_"
private const val ROW_COMMUNITY_HEADER = "community_header"
private const val ROW_COMMUNITY_PREFIX = "community_"
private const val SKELETON_COUNT = 3

@Composable
internal fun SnapshotChannelView(
    state: SnapshotViewState,
    coverPath: String?,
    actions: SnapshotViewActions
) {
    when {
        state.isLoading -> SnapshotSkeleton()
        state.loadFailed -> Column {
            state.versionName?.let { name ->
                SaveVersionRow(name, isFocused = state.isStopFocused(SnapshotStop.Version), onClick = actions::openVersions)
            }
            SnapshotMessage(
                stringResource(
                    if (state.hasNoMatchingFile) R.string.save_versions_load_not_matched else R.string.save_channels_load_failed
                )
            )
        }
        else -> SnapshotSections(state, coverPath, actions)
    }
}

@Composable
private fun SnapshotSections(
    state: SnapshotViewState,
    coverPath: String?,
    actions: SnapshotViewActions
) {
    val listState = rememberLazyListState()
    val focusedRow = snapshotFocusedKey(state)?.let { snapshotListKeys(state).indexOf(it) } ?: -1
    val reduced = reducedMotion()
    LaunchedEffect(focusedRow) {
        if (focusedRow >= 0) listState.animateScrollToItemCentered(focusedRow, reduced)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.isBusy) {
            ArgosyProgressBar(progress = null, style = ProgressBarStyle.Working)
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().scrollEdgeFade(listState)) {
            state.versionName?.let { name ->
                item(key = ROW_VERSION) {
                    SaveVersionRow(name, isFocused = state.isStopFocused(SnapshotStop.Version), onClick = actions::openVersions)
                }
            }
            if (state.showsTimeline) {
                item(key = ROW_TIMELINE) {
                    SnapshotOverlayRow(
                        label = stringResource(R.string.save_channels_section_timeline_button),
                        isFocused = state.isStopFocused(SnapshotStop.Timeline),
                        onClick = actions::openTimeline,
                        icon = Icons.Filled.AccountTree
                    )
                }
            }
            if (showsMineHeader(state)) {
                item(key = ROW_MINE_HEADER) {
                    SectionHeader(stringResource(R.string.save_channels_section_mine_title))
                }
            }
            if (state.mine.isEmpty() && !state.canCreateChannel) {
                item(key = ROW_MINE_EMPTY) {
                    SnapshotMessage(stringResource(R.string.save_channels_section_mine_empty))
                }
            }
            channelRows(state.mine, isMine = true, state = state, coverPath = coverPath, actions = actions)
            if (state.canCreateChannel) {
                item(key = ROW_NEW_CHANNEL) {
                    SnapshotNewChannelRow(
                        isFocused = state.isStopFocused(SnapshotStop.NewChannel),
                        onClick = actions::tapNewChannel
                    )
                }
            }
            if (state.backups.isNotEmpty()) {
                item(key = ROW_BACKUPS_HEADER) {
                    SectionHeader(stringResource(R.string.save_channels_section_backups_title))
                }
                itemsIndexed(state.backups, key = { _, backup -> "$ROW_BACKUP_PREFIX${backup.key}" }) { index, backup ->
                    SnapshotBackupRow(
                        backup = backup,
                        coverPath = coverPath,
                        isFocused = state.isStopFocused(SnapshotStop.Backup(index)),
                        onClick = { actions.tapBackup(index) }
                    )
                }
            }
            if (state.community.isNotEmpty()) {
                item(key = ROW_COMMUNITY_HEADER) {
                    SectionHeader(stringResource(R.string.save_channels_section_community_title))
                }
                channelRows(state.community, isMine = false, state = state, coverPath = coverPath, actions = actions)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    GroupHeader(
        title = title,
        modifier = Modifier.padding(top = Dimens.spacingMd, bottom = Dimens.spacingXs),
        ruled = true
    )
}

private fun showsMineHeader(state: SnapshotViewState): Boolean =
    state.versionName != null || state.backups.isNotEmpty() || state.community.isNotEmpty()

private fun channelKey(isMine: Boolean, channelId: String): String =
    (if (isMine) ROW_MINE_PREFIX else ROW_COMMUNITY_PREFIX) + channelId

internal fun snapshotListKeys(state: SnapshotViewState): List<String> = buildList {
    if (state.versionName != null) add(ROW_VERSION)
    if (state.showsTimeline) add(ROW_TIMELINE)
    if (showsMineHeader(state)) add(ROW_MINE_HEADER)
    if (state.mine.isEmpty() && !state.canCreateChannel) add(ROW_MINE_EMPTY)
    state.mine.forEach { add(channelKey(isMine = true, it.channelId)) }
    if (state.canCreateChannel) add(ROW_NEW_CHANNEL)
    if (state.backups.isNotEmpty()) {
        add(ROW_BACKUPS_HEADER)
        state.backups.forEach { add("$ROW_BACKUP_PREFIX${it.key}") }
    }
    if (state.community.isNotEmpty()) {
        add(ROW_COMMUNITY_HEADER)
        state.community.forEach { add(channelKey(isMine = false, it.channelId)) }
    }
}

internal fun snapshotFocusedKey(state: SnapshotViewState): String? =
    when (val stop = state.listStop) {
        SnapshotStop.Version -> ROW_VERSION
        SnapshotStop.Timeline -> ROW_TIMELINE
        SnapshotStop.NewChannel -> ROW_NEW_CHANNEL
        SnapshotStop.MineTiles -> state.focusedTile?.let { channelKey(isMine = true, it.channelId) }
        SnapshotStop.CommunityTiles -> state.focusedTile?.let { channelKey(isMine = false, it.channelId) }
        is SnapshotStop.Backup -> state.backups.getOrNull(stop.index)?.let { "$ROW_BACKUP_PREFIX${it.key}" }
        SnapshotStop.PanelButton -> null
    }

private fun LazyListScope.channelRows(
    tiles: List<SnapshotTileUi>,
    isMine: Boolean,
    state: SnapshotViewState,
    coverPath: String?,
    actions: SnapshotViewActions
) {
    val tileFocus = if (isMine) state.mineIndex else state.communityIndex
    val tileStop = if (isMine) SnapshotStop.MineTiles else SnapshotStop.CommunityTiles
    itemsIndexed(tiles, key = { _, tile -> channelKey(isMine, tile.channelId) }) { index, tile ->
        SnapshotChannelRow(
            tile = tile,
            coverPath = coverPath,
            isFocused = state.isStopFocused(tileStop) && index == tileFocus,
            isInPanel = state.stop == SnapshotStop.PanelButton && state.listStop == tileStop && index == tileFocus,
            onClick = { actions.tapTile(isMine, index) },
            onLongClick = { actions.longPressTile(isMine, index) }
        )
    }
}

@Composable
internal fun SaveRowSkeleton() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacingXs)
            .height(Dimens.menuRowHeight)
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(LocalArgosyTheme.current.surfaceSunken)
    )
}

@Composable
internal fun SnapshotSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        repeat(SKELETON_COUNT) { SaveRowSkeleton() }
    }
}

@Composable
internal fun SnapshotMessage(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.fillMaxWidth().padding(Dimens.spacingMd)
    )
}
