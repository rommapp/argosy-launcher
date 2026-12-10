package com.nendo.argosy.ui.screens.stream

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.nendo.argosy.ui.components.Scrim
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.BusyIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * What the stream window draws over the page: the launch wait, the end of the session, and the
 * hold-Back controls.
 */
@Composable
fun StreamPlayerOverlay(
    state: StreamPlayerUiState,
    onRow: (StreamControlRow) -> Unit,
    onCloseControls: () -> Unit,
    onLeave: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    when {
        state.stage == StreamPlayerStage.LAUNCHING -> Centered {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BusyIndicator(modifier = Modifier.size(Dimens.iconMd))
                Spacer(Modifier.width(Dimens.spacingMd))
                Column {
                    Text(
                        text = stringResource(R.string.stream_player_starting, state.containerLabel),
                        style = MaterialTheme.typography.titleMedium,
                        color = theme.textPrimary
                    )
                    if (state.preparing) {
                        Text(
                            text = stringResource(R.string.stream_player_preparing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = theme.textSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.height(Dimens.spacingLg))
            ActionButton(
                label = stringResource(R.string.stream_player_cancel),
                icon = Icons.Default.Close,
                focused = true,
                onClick = onLeave
            )
        }
        state.stage == StreamPlayerStage.ENDED -> Centered {
            Text(
                text = if (state.launchFailed) {
                    stringResource(R.string.stream_player_launch_failed)
                } else {
                    stringResource(R.string.stream_player_ended)
                },
                style = MaterialTheme.typography.titleMedium,
                color = theme.textPrimary
            )
            Spacer(Modifier.height(Dimens.spacingLg))
            ActionButton(
                label = stringResource(R.string.stream_player_close),
                icon = Icons.Default.Close,
                focused = true,
                onClick = onLeave
            )
        }
        state.controlsOpen -> ControlsPanel(state, onRow, onCloseControls)
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(LocalArgosyTheme.current.surfaceBase),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ControlsPanel(
    state: StreamPlayerUiState,
    onRow: (StreamControlRow) -> Unit,
    onClose: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    Scrim(
        color = Color.Black.copy(alpha = SCRIM_ALPHA),
        modifier = Modifier
            .fillMaxSize()
            .clickableNoFocus(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(Dimens.modalWidth)
                .background(theme.surfaceOverlay, RoundedCornerShape(Dimens.radiusContainer))
                .clickableNoFocus {}
                .padding(Dimens.spacingLg)
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleMedium,
                color = theme.textPrimary
            )
            Text(
                text = stringResource(R.string.stream_controls_subtitle, state.containerLabel),
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary
            )
            Spacer(Modifier.height(Dimens.spacingMd))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                items(state.rows, key = { it.name }) { row ->
                    ActionButton(
                        label = stringResource(row.labelRes()),
                        icon = row.icon(),
                        destructive = row == StreamControlRow.SAVE_AND_EXIT,
                        focused = state.focusedRow == row,
                        onClick = { onRow(row) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            state.notice?.let {
                Spacer(Modifier.height(Dimens.spacingSm))
                Text(text = stringResource(it), style = MaterialTheme.typography.bodySmall, color = theme.textSecondary)
            }
        }
    }
}

private fun StreamControlRow.icon(): ImageVector = when (this) {
    StreamControlRow.RESUME -> Icons.Default.PlayArrow
    StreamControlRow.SAVE_STATE -> Icons.Default.Save
    StreamControlRow.LOAD_STATE -> Icons.Default.Restore
    StreamControlRow.NEXT_DISC -> Icons.Default.Album
    StreamControlRow.SAVE_AND_EXIT -> Icons.Default.PowerSettingsNew
    StreamControlRow.LEAVE -> Icons.AutoMirrored.Filled.ExitToApp
}

private fun StreamControlRow.labelRes(): Int = when (this) {
    StreamControlRow.RESUME -> R.string.stream_controls_resume
    StreamControlRow.SAVE_STATE -> R.string.stream_controls_save_state
    StreamControlRow.LOAD_STATE -> R.string.stream_controls_load_state
    StreamControlRow.NEXT_DISC -> R.string.stream_controls_next_disc
    StreamControlRow.SAVE_AND_EXIT -> R.string.stream_controls_save_and_exit
    StreamControlRow.LEAVE -> R.string.stream_controls_leave
}

private const val SCRIM_ALPHA = 0.55f
