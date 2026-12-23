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
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal sealed interface SnapshotPanelSubject {
    data class Save(val card: SnapshotCardUi, val index: Int, val channelLabel: String?) : SnapshotPanelSubject
    data class Channel(val tile: SnapshotTileUi) : SnapshotPanelSubject
    data class Backup(val backup: SnapshotBackupUi) : SnapshotPanelSubject
}

internal fun snapshotPanelSubject(state: SnapshotViewState): SnapshotPanelSubject? = when (val stop = state.stop) {
    SnapshotStop.Cards -> state.expanded?.let { open ->
        open.focusedCard?.let { card ->
            SnapshotPanelSubject.Save(card, open.focusIndex, state.tile(open.channelId)?.label)
        }
    }
    SnapshotStop.MineTiles, SnapshotStop.CommunityTiles -> state.focusedTile?.let(SnapshotPanelSubject::Channel)
    is SnapshotStop.Backup -> state.backups.getOrNull(stop.index)?.let(SnapshotPanelSubject::Backup)
    SnapshotStop.Timeline, SnapshotStop.NewChannel -> null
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
    val type = LocalArgosyType.current
    Column(
        modifier = modifier
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha),
                RoundedCornerShape(Dimens.radiusContainer)
            )
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        SnapshotThumb(
            url = subject.thumbnailUrl,
            fallbackPath = coverPath,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Dimens.radiusControl)
        )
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
            if (subject is SnapshotPanelSubject.Save) SnapshotCardBadges(subject.card, theme.statusWarning)
        }
        if (subject is SnapshotPanelSubject.Save) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ActionButton(
                    label = stringResource(R.string.save_channels_panel_action_open),
                    onClick = { actions.tapCard(subject.index) },
                    enabled = !state.isBusy,
                    glyph = InputButton.A.takeIf { state.isStopFocused(SnapshotStop.Cards) },
                    icon = Icons.Default.MoreHoriz
                )
            }
        }
    }
}

private val SnapshotPanelSubject.thumbnailUrl: String?
    get() = when (this) {
        is SnapshotPanelSubject.Save -> card.thumbnailUrl
        is SnapshotPanelSubject.Channel -> tile.thumbnailUrl
        is SnapshotPanelSubject.Backup -> backup.thumbnailUrl
    }

@Composable
private fun panelTitle(subject: SnapshotPanelSubject): String = when (subject) {
    is SnapshotPanelSubject.Save -> snapshotRelativeTime(subject.card.savedAt) ?: subject.card.fileName.orEmpty()
    is SnapshotPanelSubject.Channel -> subject.tile.label
    is SnapshotPanelSubject.Backup -> subject.backup.fileName
}

@Composable
private fun panelLine(subject: SnapshotPanelSubject): String = when (subject) {
    is SnapshotPanelSubject.Save -> {
        val card = subject.card
        val source = if (card.isOlderClient) card.fileName.orEmpty() else (card.device ?: SnapshotDeviceUi.Unknown).label()
        joinedFact(subject.channelLabel, source)
    }
    is SnapshotPanelSubject.Channel -> {
        val time = snapshotRelativeTime(subject.tile.savedAt)
        if (time == null) {
            stringResource(R.string.save_channels_tile_subtitle_empty)
        } else {
            joinedFact(time, subject.tile.device?.label())
        }
    }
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
