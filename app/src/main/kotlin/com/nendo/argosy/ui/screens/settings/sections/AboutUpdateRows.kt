package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.R
import com.nendo.argosy.data.update.BuildChannel
import com.nendo.argosy.ui.components.preferenceContentColor
import com.nendo.argosy.ui.components.preferenceModifier
import com.nendo.argosy.ui.components.preferenceSecondaryColor
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.screens.settings.AboutUpdateAction
import com.nendo.argosy.ui.screens.settings.UpdateCheckState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeMoveUpdateActionFocus
import com.nendo.argosy.ui.screens.settings.routeOpenChangelog
import com.nendo.argosy.ui.screens.settings.routeUpdateAction
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal fun checkUpdatesRow() = SettingsRow.Custom(
    key = "checkUpdates",
    labelRes = R.string.settings_about_update_title_check,
    onConfirm = { vm, state ->
        val actions = aboutUpdateActions(state.updateCheck)
        val action = actions[state.aboutUpdateActionIndex.coerceIn(0, actions.lastIndex)]
        if (updateActionEnabled(action, state.updateCheck)) {
            routeUpdateAction(vm, action)
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    },
    onAdjust = { vm, _, direction ->
        routeMoveUpdateActionFocus(vm, direction)
        InputResult.HANDLED
    },
    visibleWhen = { BuildChannel.selfUpdates },
    content = { uiState, viewModel, isFocused, _ ->
        UpdateActionsRow(
            updateCheck = uiState.updateCheck,
            isFocused = isFocused,
            actionIndex = uiState.aboutUpdateActionIndex,
            onAction = { routeUpdateAction(viewModel, it) }
        )
    }
)

internal fun changelogPreviewRow() = SettingsRow.Custom(
    key = "changelogPreview",
    labelRes = R.string.settings_search_label_about_changelog,
    onConfirm = { vm, _ ->
        routeOpenChangelog(vm)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    visibleWhen = { it.updateCheck.latest?.notes != null },
    content = { uiState, viewModel, isFocused, _ ->
        ChangelogPreview(
            version = uiState.updateCheck.latest?.tag.orEmpty(),
            body = uiState.updateCheck.latest?.notes.orEmpty(),
            isFocused = isFocused,
            onClick = { routeOpenChangelog(viewModel) }
        )
    }
)

@Composable
private fun updateTitleAndSubtitle(updateCheck: UpdateCheckState): Pair<String, String?> {
    val checkTitle = stringResource(R.string.settings_about_update_title_check)
    val latestVersion = updateCheck.latest?.displayVersion.orEmpty()
    return when {
        BuildConfig.DEBUG && !updateCheck.updateAvailable -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_debug)
        updateCheck.isDownloading -> stringResource(R.string.settings_about_update_title_downloading) to
            stringResource(R.string.settings_about_update_subtitle_progress, updateCheck.downloadProgress)
        updateCheck.isInstalling -> stringResource(R.string.settings_about_update_title_installing) to latestVersion
        updateCheck.isChecking -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_checking)
        updateCheck.awaitingRestart -> stringResource(R.string.settings_about_update_title_available) to
            stringResource(R.string.settings_about_update_subtitle_restart, latestVersion)
        updateCheck.error != null -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_error, updateCheck.error)
        updateCheck.updateAvailable && updateCheck.isSkipped ->
            stringResource(R.string.settings_about_update_title_available) to
                stringResource(R.string.settings_about_update_subtitle_skipped, latestVersion)
        updateCheck.updateAvailable && updateCheck.isStored ->
            stringResource(R.string.settings_about_update_title_available) to
                stringResource(R.string.settings_about_update_subtitle_stored, latestVersion)
        updateCheck.updateAvailable -> stringResource(R.string.settings_about_update_title_available) to
            stringResource(R.string.settings_about_update_subtitle_available, latestVersion)
        updateCheck.hasChecked && BuildChannel.isPrereleaseBuild -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_current_prerelease)
        updateCheck.hasChecked -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_current)
        BuildChannel.isPrereleaseBuild -> checkTitle to
            stringResource(R.string.settings_about_update_subtitle_on_prerelease)
        else -> checkTitle to null
    }
}

@Composable
private fun updateActionLabel(action: AboutUpdateAction, updateCheck: UpdateCheckState): String = stringResource(
    when (action) {
        AboutUpdateAction.PRIMARY -> when {
            updateCheck.awaitingRestart -> R.string.settings_about_update_action_restart
            updateCheck.updateAvailable -> R.string.settings_about_update_action_install
            else -> R.string.settings_about_update_action_check
        }
        AboutUpdateAction.REDOWNLOAD -> R.string.settings_about_update_action_redownload
        AboutUpdateAction.CHANGELOG -> R.string.settings_about_update_action_changelog
    }
)

internal fun updateActionEnabled(action: AboutUpdateAction, updateCheck: UpdateCheckState): Boolean {
    val busy = updateCheck.isChecking || updateCheck.isDownloading || updateCheck.isInstalling
    return when (action) {
        AboutUpdateAction.PRIMARY -> !busy && (updateCheck.updateAvailable || !BuildConfig.DEBUG)
        AboutUpdateAction.REDOWNLOAD -> !busy
        AboutUpdateAction.CHANGELOG -> true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateActionsRow(
    updateCheck: UpdateCheckState,
    isFocused: Boolean,
    actionIndex: Int,
    onAction: (AboutUpdateAction) -> Unit
) {
    BoxWithConstraints(modifier = preferenceModifier(isFocused)) {
        if (maxWidth >= ComponentDefaults.RowFrame.sideActionsMinWidthDp.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UpdateSummary(updateCheck, isFocused, Modifier.weight(1f))
                Spacer(modifier = Modifier.width(Dimens.spacingMd))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    UpdateActionButtons(updateCheck, isFocused, actionIndex, onAction)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                UpdateSummary(updateCheck, isFocused, Modifier.fillMaxWidth())
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    UpdateActionButtons(updateCheck, isFocused, actionIndex, onAction)
                }
            }
        }
    }
}

@Composable
private fun UpdateSummary(updateCheck: UpdateCheckState, isFocused: Boolean, modifier: Modifier) {
    val (title, subtitle) = updateTitleAndSubtitle(updateCheck)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.Sync,
            contentDescription = null,
            tint = if (isFocused) MaterialTheme.colorScheme.onPrimaryContainer
                   else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = preferenceContentColor(isFocused)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = preferenceSecondaryColor(isFocused)
                )
            }
        }
    }
}

@Composable
private fun UpdateActionButtons(
    updateCheck: UpdateCheckState,
    isFocused: Boolean,
    actionIndex: Int,
    onAction: (AboutUpdateAction) -> Unit
) {
    val actions = aboutUpdateActions(updateCheck)
    val focusedAction = actionIndex.coerceIn(0, actions.lastIndex)
    actions.forEachIndexed { index, action ->
        ActionButton(
            label = updateActionLabel(action, updateCheck),
            icon = when (action) {
                AboutUpdateAction.PRIMARY -> Icons.Default.SystemUpdate
                AboutUpdateAction.REDOWNLOAD -> Icons.Default.Download
                AboutUpdateAction.CHANGELOG -> Icons.Default.NewReleases
            },
            onClick = { onAction(action) },
            focused = isFocused && focusedAction == index,
            primary = action == AboutUpdateAction.PRIMARY,
            enabled = updateActionEnabled(action, updateCheck)
        )
    }
}

@Composable
private fun ChangelogPreview(
    version: String,
    body: String,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    Column(modifier = preferenceModifier(isFocused, onClick = onClick)) {
        Text(
            text = stringResource(R.string.settings_about_changelog_preview_title, version),
            style = MaterialTheme.typography.titleMedium,
            color = preferenceContentColor(isFocused)
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = if (isFocused) preferenceSecondaryColor(true) else theme.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
