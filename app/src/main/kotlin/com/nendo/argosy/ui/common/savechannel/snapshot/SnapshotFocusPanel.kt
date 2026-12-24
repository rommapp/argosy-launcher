package com.nendo.argosy.ui.common.savechannel.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.savechannel.SaveHistoryBend
import com.nendo.argosy.ui.common.savechannel.SaveHistoryNode
import com.nendo.argosy.ui.common.savechannel.SaveHistoryNodeLines
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val STATE_THUMBS = 4

internal sealed interface SnapshotPanelSubject {
    data class Save(val panel: SnapshotPanelUi) : SnapshotPanelSubject
    data class Channel(val tile: SnapshotTileUi) : SnapshotPanelSubject
    data class Backup(val backup: SnapshotBackupUi) : SnapshotPanelSubject
}

internal fun snapshotPanelSubject(state: SnapshotViewState): SnapshotPanelSubject? = when (val stop = state.listStop) {
    SnapshotStop.MineTiles, SnapshotStop.CommunityTiles -> state.focusedTile?.let { tile ->
        state.panel?.takeIf { it.channelId == tile.channelId }?.let(SnapshotPanelSubject::Save)
            ?: SnapshotPanelSubject.Channel(tile)
    }
    is SnapshotStop.Backup -> state.backups.getOrNull(stop.index)?.let(SnapshotPanelSubject::Backup)
    SnapshotStop.Version, SnapshotStop.Timeline, SnapshotStop.NewChannel, SnapshotStop.PanelButton -> null
}

@Composable
internal fun SnapshotFocusPanel(
    state: SnapshotViewState,
    coverPath: String?,
    actions: SnapshotViewActions,
    modifier: Modifier = Modifier
) {
    val subject = snapshotPanelSubject(state)
    if (subject == null) {
        Spacer(modifier = modifier)
        return
    }
    val theme = LocalArgosyTheme.current
    Column(
        modifier = modifier
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha),
                RoundedCornerShape(Dimens.radiusContainer)
            )
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            SnapshotThumb(
                url = subject.thumbnailUrl,
                fallbackPath = coverPath,
                modifier = Modifier.weight(1f, fill = false).align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(Dimens.radiusControl)
            )
            PanelHeading(subject)
            if (subject is SnapshotPanelSubject.Save) {
                PanelTrack(subject.panel)
                PanelStates(subject.panel.states)
            }
        }
        if (subject is SnapshotPanelSubject.Save) PanelButton(state, subject.panel, actions)
    }
}

@Composable
private fun PanelHeading(subject: SnapshotPanelSubject) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(
            text = panelTitle(subject),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = panelLine(subject),
            style = type.body,
            color = theme.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subject is SnapshotPanelSubject.Save) SnapshotCardBadges(subject.panel.card, theme.statusWarning, showCurrent = false)
    }
}

@Composable
private fun PanelTrack(panel: SnapshotPanelUi) {
    if (panel.card.isOlderClient) return
    val latest = panel.latest
    val origin = panel.origin
    Column {
        if (latest != null) {
            val time = snapshotSavedTime(latest.savedAt).orEmpty()
            TrackRow(
                text = stringResource(
                    if (latest.isActive) R.string.save_versions_panel_latest_active else R.string.save_versions_panel_latest,
                    time
                ),
                isDim = true
            ) { SaveHistoryNode(SaveHistoryNodeLines(above = false, below = true), hollow = true) }
        }
        TrackRow(
            text = if (panel.behindLatest == 0) {
                stringResource(R.string.save_versions_panel_this_is_latest)
            } else {
                pluralStringResource(R.plurals.save_versions_panel_this_behind, panel.behindLatest, panel.behindLatest)
            },
            isDim = false
        ) {
            SaveHistoryNode(
                SaveHistoryNodeLines(above = latest != null, below = origin != null),
                current = true
            )
        }
        when (origin) {
            is SnapshotOriginUi.Continues -> TrackRow(
                text = stringResource(R.string.save_versions_panel_continues_from, snapshotSavedTime(origin.card.savedAt).orEmpty()),
                isDim = true
            ) { SaveHistoryNode(SaveHistoryNodeLines(above = true, below = false), hollow = true) }
            is SnapshotOriginUi.Forked -> TrackRow(
                text = stringResource(
                    R.string.save_versions_panel_forked_from,
                    origin.channelLabel,
                    snapshotSavedTime(origin.card.savedAt).orEmpty()
                ),
                isDim = true
            ) { SaveHistoryBend() }
            null -> Unit
        }
    }
}

@Composable
private fun TrackRow(text: String, isDim: Boolean, node: @Composable () -> Unit) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier.clipToBounds(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        node()
        Text(
            text = text,
            style = LocalArgosyType.current.fact,
            color = if (isDim) theme.textSecondary else theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PanelStates(states: List<SnapshotStateUi>) {
    if (states.isEmpty()) return
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        Text(
            text = pluralStringResource(R.plurals.save_versions_panel_states, states.size, states.size),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            states.take(STATE_THUMBS).forEach { state ->
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                    SnapshotThumb(url = state.thumbnailUrl, fallbackPath = null, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = snapshotSlotLabel(state.slot),
                        style = type.caption,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            repeat(STATE_THUMBS - states.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PanelButton(state: SnapshotViewState, panel: SnapshotPanelUi, actions: SnapshotViewActions) {
    val card = panel.card
    val isOwn = state.tile(panel.channelId)?.isOwn == true
    if (card.isOlderClient && !isOwn) return
    val label = when {
        card.isOlderClient -> R.string.save_versions_panel_make_snapshot
        card.isActive -> R.string.save_versions_panel_active_save
        else -> R.string.save_versions_panel_apply_save
    }
    ActionButton(
        label = stringResource(label),
        onClick = actions::tapPanelButton,
        modifier = Modifier.fillMaxWidth(),
        focused = state.isStopFocused(SnapshotStop.PanelButton),
        primary = !card.isActive,
        enabled = !state.isBusy,
        icon = if (card.isOlderClient) Icons.Default.Layers else Icons.Default.Check
    )
}

private val SnapshotPanelSubject.thumbnailUrl: String?
    get() = when (this) {
        is SnapshotPanelSubject.Save -> panel.card.thumbnailUrl
        is SnapshotPanelSubject.Channel -> tile.thumbnailUrl
        is SnapshotPanelSubject.Backup -> backup.thumbnailUrl
    }

@Composable
private fun panelTitle(subject: SnapshotPanelSubject): String = when (subject) {
    is SnapshotPanelSubject.Save -> snapshotSavedTime(subject.panel.card.savedAt) ?: subject.panel.card.fileName.orEmpty()
    is SnapshotPanelSubject.Channel -> subject.tile.label
    is SnapshotPanelSubject.Backup -> subject.backup.fileName
}

@Composable
private fun panelLine(subject: SnapshotPanelSubject): String = when (subject) {
    is SnapshotPanelSubject.Save -> joinedFact(subject.panel.card.source(), subject.panel.core)
    is SnapshotPanelSubject.Channel -> snapshotSavedTime(subject.tile.savedAt)?.let { joinedFact(it, subject.tile.device?.label()) }
        ?: stringResource(R.string.save_channels_tile_subtitle_empty)
    is SnapshotPanelSubject.Backup -> snapshotBackupLine(subject.backup)
}

@Composable
internal fun snapshotBackupLine(backup: SnapshotBackupUi): String = joinedFact(
    snapshotRelativeTime(backup.savedAt),
    if (backup.isOnDevice) stringResource(R.string.save_channels_backup_on_device) else null
)

@Composable
private fun joinedFact(first: String?, second: String?): String = when {
    first.isNullOrEmpty() -> second.orEmpty()
    second.isNullOrEmpty() -> first
    else -> stringResource(R.string.save_channels_row_fact_joined, first, second)
}
