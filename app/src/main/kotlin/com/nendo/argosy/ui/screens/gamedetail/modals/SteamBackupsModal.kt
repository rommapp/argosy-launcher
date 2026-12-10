package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.NestedModal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.screens.gamedetail.delegates.SteamBackupRowUi
import com.nendo.argosy.ui.screens.gamedetail.delegates.SteamBackupsDelegate
import com.nendo.argosy.ui.screens.gamedetail.delegates.SteamBackupsState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatSaveSize
import com.nendo.argosy.util.formatSaveTimestamp

@Composable
fun SteamBackupsModal(
    gameTitle: String,
    state: SteamBackupsState,
    delegate: SteamBackupsDelegate
) {
    val inputDispatcher = LocalInputDispatcher.current
    val currentState = rememberUpdatedState(state)

    val inputHandler = remember(delegate) {
        object : InputHandler {
            override fun onUp(): InputResult {
                delegate.moveFocus(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                delegate.moveFocus(1)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult =
                if (delegate.confirmFocused()) InputResult.HANDLED else InputResult.handled(SoundType.SILENT)

            override fun onBack(): InputResult {
                val closingConfirm = currentState.value.pendingDelete != null
                delegate.dismiss()
                return InputResult.handled(if (closingConfirm) SoundType.BACK else SoundType.SILENT)
            }

            override fun onSecondaryAction(): InputResult =
                if (delegate.requestDeleteFocused()) InputResult.HANDLED else InputResult.handled(SoundType.SILENT)

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
        }
    }

    ModalInputEffect(active = true, handler = inputHandler, inputDispatcher = inputDispatcher)

    val listState = rememberLazyListState()
    FocusedScroll(
        listState = listState,
        focusedIndex = (state.focusIndex - SteamBackupsState.BACKUP_ROW_OFFSET).coerceAtLeast(0)
    )

    val deleteHint = stringResource(R.string.gamedetail_steam_backups_hint_delete)
    val backupFocused = state.focusedBackup != null && state.pendingDelete == null

    Modal(
        title = stringResource(R.string.gamedetail_steam_backups_title),
        subtitle = gameTitle,
        onDismiss = { delegate.dismiss() },
        footerHints = if (backupFocused) listOf(InputButton.Y to deleteHint) else null,
        onFooterHintClick = { button ->
            if (button == InputButton.Y) delegate.requestDeleteFocused()
        }
    ) {
        OptionItem(
            icon = Icons.Default.CloudUpload,
            label = stringResource(R.string.gamedetail_steam_backups_back_up_now),
            value = if (state.isBackingUp) stringResource(R.string.gamedetail_steam_backups_backing_up) else null,
            subtext = state.lastResult?.let { stringResource(it.messageRes) },
            isFocused = state.focusIndex == SteamBackupsState.BACK_UP_NOW_INDEX,
            onClick = { delegate.confirmAt(SteamBackupsState.BACK_UP_NOW_INDEX) }
        )
        if (state.isBackingUp) {
            ArgosyProgressBar(
                progress = null,
                style = ProgressBarStyle.Working,
                modifier = Modifier.padding(top = Dimens.spacingSm)
            )
        }
        HorizontalDivider(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacingSm),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        when {
            state.isLoading -> ArgosyProgressBar(progress = null, style = ProgressBarStyle.Working)
            state.loadFailed -> BackupsNotice(stringResource(R.string.gamedetail_steam_backups_load_failed))
            state.backups.isEmpty() -> BackupsNotice(stringResource(R.string.gamedetail_steam_backups_empty))
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                itemsIndexed(state.backups, key = { _, row -> row.cacheId }) { index, row ->
                    val rowIndex = index + SteamBackupsState.BACKUP_ROW_OFFSET
                    BackupRow(
                        row = row,
                        isFocused = state.focusIndex == rowIndex,
                        onClick = { delegate.confirmAt(rowIndex) },
                        onDelete = { delegate.requestDeleteAt(rowIndex) }
                    )
                }
            }
        }
    }

    state.pendingDelete?.let { row ->
        NestedModal(
            title = stringResource(R.string.gamedetail_steam_backups_delete_title),
            onDismiss = { delegate.cancelDelete() },
            footerHints = listOf(
                InputButton.A to stringResource(R.string.gamedetail_steam_backups_delete_confirm),
                InputButton.B to stringResource(R.string.gamedetail_steam_backups_delete_cancel)
            ),
            onHintClick = { button ->
                when (button) {
                    InputButton.A -> delegate.confirmDelete()
                    InputButton.B -> delegate.cancelDelete()
                    else -> Unit
                }
            }
        ) {
            Text(
                text = stringResource(
                    R.string.gamedetail_steam_backups_delete_message,
                    formatSaveTimestamp(LocalContext.current, row.cachedAtMillis)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BackupRow(
    row: SteamBackupRowUi,
    isFocused: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            OptionItem(
                label = formatSaveTimestamp(LocalContext.current, row.cachedAtMillis),
                value = formatSaveSize(row.sizeBytes),
                isFocused = isFocused,
                onClick = onClick
            )
        }
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = stringResource(R.string.gamedetail_steam_backups_delete_description),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(Dimens.radiusControl))
                .clickableNoFocus(onClick = onDelete)
                .padding(Dimens.spacingSm)
                .size(Dimens.iconSm)
        )
    }
}

@Composable
private fun BackupsNotice(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Dimens.spacingMd)
    )
}
