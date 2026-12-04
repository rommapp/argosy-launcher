package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Sync
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.CoreDownloadProgress
import com.nendo.argosy.ui.primitives.ArgosyIndeterminateProgressBar
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.screens.setup.SetupMetadataScan
import com.nendo.argosy.ui.theme.Dimens

@Composable
fun SetupDoneSummary(
    serverName: String,
    gameCount: Int,
    romPath: String?,
    saveSyncOn: Boolean,
    cores: CoreDownloadProgress,
    localLibrary: Boolean,
    scan: SetupMetadataScan,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SetupSummaryRow(
            icon = Icons.Default.Check,
            label = stringResource(R.string.setup_done_summary_library),
            value = if (localLibrary) {
                stringResource(R.string.setup_done_library_local)
            } else {
                pluralStringResource(R.plurals.setup_done_library_value, gameCount, serverName, gameCount)
            },
        )
        romPath?.let { path ->
            SetupSummaryRow(
                icon = Icons.Default.Check,
                label = stringResource(R.string.setup_done_summary_games),
                value = path,
            )
        }
        if (!localLibrary) {
            SetupSummaryRow(
                icon = Icons.Default.Check,
                label = stringResource(R.string.setup_done_summary_save_sync),
                value = stringResource(if (saveSyncOn) R.string.setup_done_summary_on else R.string.setup_done_summary_off),
            )
        }
        if (localLibrary) MetadataScanSummary(scan)
        EmulatorSummary(cores)
    }
}

@Composable
private fun MetadataScanSummary(scan: SetupMetadataScan) {
    if (!scan.running && scan.total == 0) return
    SetupSummaryRow(
        icon = if (scan.running) Icons.Default.Sync else Icons.Default.Check,
        label = stringResource(R.string.setup_done_summary_metadata),
        value = if (scan.running) {
            pluralStringResource(R.plurals.setup_done_metadata_progress, scan.total, scan.evaluated, scan.total)
        } else {
            stringResource(R.string.setup_done_metadata_done)
        },
    )
    if (scan.running) {
        val indent = Modifier
            .padding(start = Dimens.iconSm + Dimens.spacingMd)
            .fillMaxWidth()
        if (scan.total > 0) {
            ArgosyProgressBar(
                progress = scan.evaluated.toFloat() / scan.total.toFloat(),
                modifier = indent
            )
        } else {
            ArgosyIndeterminateProgressBar(modifier = indent)
        }
    }
}

@Composable
private fun EmulatorSummary(cores: CoreDownloadProgress) {
    if (cores.total == 0) return
    val value = when {
        cores.running -> pluralStringResource(
            R.plurals.setup_done_emulators_downloading,
            cores.total,
            cores.completed + cores.failed,
            cores.total
        )
        cores.failed > 0 -> pluralStringResource(R.plurals.setup_done_emulators_partial, cores.total, cores.completed, cores.total)
        else -> stringResource(R.string.setup_done_emulators_done)
    }
    SetupSummaryRow(
        icon = if (cores.running) Icons.Default.Download else Icons.Default.Check,
        label = stringResource(R.string.setup_done_summary_emulators),
        value = value,
    )
    if (cores.running) {
        ArgosyIndeterminateProgressBar(
            modifier = Modifier
                .padding(start = Dimens.iconSm + Dimens.spacingMd)
                .fillMaxWidth()
        )
    }
}
