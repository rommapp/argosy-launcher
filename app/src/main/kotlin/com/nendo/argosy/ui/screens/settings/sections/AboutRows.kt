package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.data.update.BuildChannel
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeToggleFileLogging
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.SystemAppState
import com.nendo.argosy.util.SystemAppStatus

/**
 * Opens the licenses dialog that the About section owns.
 */
internal val LocalOpenLicenses = staticCompositionLocalOf<() -> Unit> { {} }

internal fun systemizeRow() = SettingsRow.Custom(
    key = "systemizeHelper",
    labelRes = R.string.settings_about_systemize_title,
    onConfirm = { vm, _ ->
        SystemAppStatus.systemAppScript(vm.context)?.let(vm::applyRootScript)
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { _, viewModel, isFocused, _ ->
        val context = LocalContext.current
        val systemState = remember(context) { SystemAppStatus.state(context) }
        ActionPreference(
            icon = Icons.Default.HealthAndSafety,
            title = stringResource(
                when (systemState) {
                    SystemAppState.SYSTEMIZED -> R.string.settings_about_unsystemize_title
                    else -> R.string.settings_about_systemize_title
                }
            ),
            subtitle = stringResource(
                when (systemState) {
                    SystemAppState.ORDINARY -> R.string.settings_about_systemize_subtitle
                    SystemAppState.SYSTEMIZED -> R.string.settings_about_unsystemize_subtitle
                    SystemAppState.PART_OF_SYSTEM -> R.string.settings_about_system_image_subtitle
                }
            ),
            isFocused = isFocused,
            onClick = { SystemAppStatus.systemAppScript(context)?.let(viewModel::applyRootScript) }
        )
    }
)

internal fun exportDiagnosticsRow() = SettingsRow.Custom(
    key = "exportDiagnostics",
    labelRes = R.string.about_tools_export_title,
    onConfirm = { vm, _ ->
        vm.aboutTools.exportDiagnostics()
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { _, viewModel, isFocused, _ ->
        val tools by viewModel.aboutTools.state.collectAsState()
        ActionPreference(
            icon = Icons.Default.Share,
            title = stringResource(R.string.about_tools_export_title),
            subtitle = stringResource(
                if (tools.exporting) {
                    R.string.about_tools_export_subtitle_busy
                } else {
                    R.string.about_tools_export_subtitle
                }
            ),
            isFocused = isFocused,
            onClick = { viewModel.aboutTools.exportDiagnostics() }
        )
    }
)

internal fun showUpdatePromptRow() = SettingsRow.Custom(
    key = "showUpdatePrompt",
    labelRes = R.string.about_tools_prompt_title,
    onConfirm = { vm, _ ->
        vm.aboutTools.showUpdatePromptNow()
        InputResult.HANDLED
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    visibleWhen = { BuildChannel.isPrereleaseBuild },
    content = { _, viewModel, isFocused, _ ->
        val tools by viewModel.aboutTools.state.collectAsState()
        ActionPreference(
            icon = Icons.Default.SystemUpdate,
            title = stringResource(R.string.about_tools_prompt_title),
            subtitle = stringResource(
                if (tools.promptLoading) {
                    R.string.about_tools_prompt_subtitle_busy
                } else {
                    R.string.about_tools_prompt_subtitle
                }
            ),
            isFocused = isFocused,
            onClick = { viewModel.aboutTools.showUpdatePromptNow() }
        )
    }
)

internal fun fileLoggingRow() = SettingsRow.Custom(
    key = "fileLogging",
    labelRes = R.string.settings_about_file_logging_title,
    onConfirm = { vm, state ->
        if (state.fileLoggingPath != null) {
            routeToggleFileLogging(vm, !state.fileLoggingEnabled)
        } else {
            vm.openLogFolderPicker()
        }
        InputResult.handled(SoundType.TOGGLE)
    },
    onAdjust = { _, _, _ -> InputResult.UNHANDLED },
    content = { uiState, viewModel, isFocused, _ ->
        val path = uiState.fileLoggingPath
        if (path != null) {
            SwitchPreference(
                icon = Icons.Default.Description,
                title = stringResource(R.string.settings_about_file_logging_title),
                subtitle = formatLoggingPath(LocalContext.current, path),
                isEnabled = uiState.fileLoggingEnabled,
                isFocused = isFocused,
                onToggle = { routeToggleFileLogging(viewModel, it) },
                onLabelClick = { viewModel.openLogFolderPicker() }
            )
        } else {
            ActionPreference(
                icon = Icons.Default.Description,
                title = stringResource(R.string.settings_about_file_logging_enable_title),
                isFocused = isFocused,
                onClick = { viewModel.openLogFolderPicker() }
            )
        }
    }
)

@Composable
internal fun VersionInfoRow(uiState: SettingsUiState) {
    val rommVersion = uiState.server.rommVersion
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacingXs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl)
        ) {
            VersionColumn(
                label = stringResource(R.string.settings_about_version_argosy_label),
                version = uiState.appVersion
            )
            if (rommVersion != null) {
                VersionColumn(
                    label = stringResource(R.string.settings_about_version_romm_label),
                    version = stringResource(R.string.settings_about_version_romm_value, rommVersion)
                )
            }
        }
        LicensesButton(onClick = LocalOpenLicenses.current)
    }
}

@Composable
private fun VersionColumn(label: String, version: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = version,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LicensesButton(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        modifier = Modifier
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
    ) {
        Text(
            text = stringResource(R.string.settings_about_licenses_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Icon(
            imageVector = Icons.Outlined.Article,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Dimens.iconSm)
        )
    }
}

private fun formatLoggingPath(context: Context, rawPath: String): String {
    val primaryRoot = StoragePathUtils.primaryExternalRoot
    return when {
        rawPath.startsWith(primaryRoot) ->
            rawPath.replaceFirst(primaryRoot, context.getString(R.string.settings_about_log_path_internal))
        rawPath.startsWith("/storage/") -> {
            val parts = rawPath.removePrefix("/storage/").split("/", limit = 2)
            if (parts.size == 2) {
                context.getString(R.string.settings_about_log_path_sd_card, parts[1])
            } else {
                rawPath
            }
        }
        else -> rawPath
    }
}
