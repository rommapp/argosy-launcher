package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Monitor
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.preferences.SettingsBackupRepository
import com.nendo.argosy.data.update.BuildChannel
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.AboutUpdateAction
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.UpdateCheckState
import com.nendo.argosy.ui.screens.settings.components.SettingsSectionPane
import com.nendo.argosy.ui.screens.settings.dialogs.LicensesDialog
import com.nendo.argosy.ui.screens.settings.menu.SettingsGroup
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeAutoCheckForUpdates
import com.nendo.argosy.ui.screens.settings.routeExportSettings
import com.nendo.argosy.ui.screens.settings.routeRequestImportSettings
import com.nendo.argosy.ui.screens.settings.routeSetAutoUpdateCheckEnabled
import com.nendo.argosy.ui.screens.settings.routeSetBetaUpdatesEnabled
import com.nendo.argosy.ui.screens.settings.routeSetDebugUpdateChecksEnabled
import com.nendo.argosy.ui.screens.settings.routeSetFileLogLevel
import com.nendo.argosy.ui.screens.settings.routeSetSaveDebugLoggingEnabled
import com.nendo.argosy.util.LogLevel

internal val aboutSettings = SettingsSectionList(
    spacedGroups = true,
    compactHeadings = true,
    groups = listOf(
        SettingsGroup(
            key = "version",
            titleRes = R.string.settings_about_section_version,
            items = listOf(
                licensesRow(),
                checkUpdatesRow(),
                changelogPreviewRow(),
                SettingsRow.Toggle(
                    key = "autoUpdateCheck",
                    labelRes = R.string.settings_about_auto_update_check_title,
                    isOn = { it.autoUpdateCheckEnabled },
                    change = ::routeSetAutoUpdateCheckEnabled,
                    visibleWhen = { BuildChannel.selfUpdates }
                ),
                SettingsRow.Toggle(
                    key = "betaUpdates",
                    labelRes = R.string.settings_about_beta_updates_title,
                    isOn = { it.betaUpdatesEnabled },
                    change = ::routeSetBetaUpdatesEnabled,
                    visibleWhen = { BuildChannel.selfUpdates }
                )
            )
        ),
        SettingsGroup(
            key = "backup",
            titleRes = R.string.settings_about_section_backup,
            items = listOf(
                SettingsRow.Action(
                    key = "exportSettings",
                    labelRes = R.string.settings_about_export_title,
                    icon = Icons.Outlined.Upload,
                    perform = ::routeExportSettings,
                    subtitle = {
                        stringResource(R.string.settings_about_export_subtitle, SettingsBackupRepository.FILE_NAME)
                    }
                ),
                SettingsRow.Action(
                    key = "importSettings",
                    labelRes = R.string.settings_about_import_title,
                    icon = Icons.Outlined.Download,
                    perform = ::routeRequestImportSettings,
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
                )
            )
        ),
        SettingsGroup(
            key = "system",
            titleRes = R.string.settings_about_section_system_app,
            items = listOf(
                systemizeRow(),
                SettingsRow.Action(
                    key = "restartApp",
                    labelRes = R.string.settings_about_restart_title,
                    icon = Icons.Outlined.RestartAlt,
                    perform = { it.restartApp() }
                )
            )
        ),
        SettingsGroup(
            key = "debug",
            titleRes = R.string.settings_about_section_debug,
            items = listOf(
                SettingsRow.Action(
                    key = "controllerTest",
                    labelRes = R.string.about_tools_controller_title,
                    icon = Icons.Default.SportsEsports,
                    perform = { it.aboutTools.openControllerTest() },
                    subtitle = { stringResource(R.string.about_tools_controller_subtitle) },
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
                ),
                SettingsRow.Action(
                    key = "displayInfo",
                    labelRes = R.string.about_tools_display_title,
                    icon = Icons.Outlined.Monitor,
                    perform = { it.aboutTools.openDisplayInfo() },
                    subtitle = { stringResource(R.string.about_tools_display_subtitle) },
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL)
                ),
                exportDiagnosticsRow(),
                SettingsRow.Action(
                    key = "runSetupAgain",
                    labelRes = R.string.about_tools_setup_title,
                    icon = Icons.Default.Replay,
                    perform = { it.runSetupAgain() },
                    subtitle = { stringResource(R.string.about_tools_setup_subtitle) },
                    visibleWhen = { BuildChannel.isPrereleaseBuild }
                ),
                showUpdatePromptRow(),
                SettingsRow.Action(
                    key = "resetNotices",
                    labelRes = R.string.about_tools_reset_title,
                    icon = Icons.Default.Restore,
                    perform = { it.aboutTools.requestResetNotices() },
                    subtitle = { stringResource(R.string.about_tools_reset_subtitle) },
                    confirmResult = InputResult.handled(SoundType.OPEN_MODAL),
                    visibleWhen = { BuildChannel.isPrereleaseBuild }
                ),
                SettingsRow.Toggle(
                    key = "debugUpdateChecks",
                    labelRes = R.string.settings_about_debug_update_checks_title,
                    isOn = { it.debugUpdateChecksEnabled },
                    change = ::routeSetDebugUpdateChecksEnabled,
                    subtitle = {
                        stringResource(
                            if (it.debugUpdateChecksEnabled) {
                                R.string.settings_about_debug_update_checks_subtitle_on
                            } else {
                                R.string.settings_about_debug_update_checks_subtitle_off
                            }
                        )
                    },
                    visibleWhen = { BuildConfig.DEBUG }
                ),
                fileLoggingRow(),
                SettingsRow.Choice(
                    key = "logLevel",
                    labelRes = R.string.settings_about_log_level_title,
                    options = LogLevel.entries,
                    optionLabelRes = { it.labelRes },
                    current = { it.fileLogLevel },
                    change = ::routeSetFileLogLevel,
                    visibleWhen = { it.fileLoggingPath != null }
                ),
                SettingsRow.Toggle(
                    key = "saveDebugLogging",
                    labelRes = R.string.settings_about_save_debug_title,
                    isOn = { it.saveDebugLoggingEnabled },
                    change = ::routeSetSaveDebugLoggingEnabled,
                    visibleWhen = { it.fileLoggingPath != null }
                )
            )
        )
    )
)

internal fun aboutUpdateActions(updateCheck: UpdateCheckState): List<AboutUpdateAction> = buildList {
    add(AboutUpdateAction.PRIMARY)
    if (updateCheck.updateAvailable && updateCheck.isStored && !updateCheck.isDownloading) {
        add(AboutUpdateAction.REDOWNLOAD)
    }
    add(AboutUpdateAction.CHANGELOG)
}

@Composable
fun AboutSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val updateCheck = uiState.updateCheck
    val tools by viewModel.aboutTools.state.collectAsState()

    LaunchedEffect(Unit) {
        if (!updateCheck.isChecking && !updateCheck.isDownloading) {
            routeAutoCheckForUpdates(viewModel)
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.aboutTools.setLicensesOpen(false) }
    }

    if (tools.licensesOpen) {
        LicensesDialog(onDismiss = { viewModel.aboutTools.setLicensesOpen(false) })
    }

    SettingsSectionPane(aboutSettings, uiState, viewModel)
}
