package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.settings.DriverDownloadState
import com.nendo.argosy.ui.screens.settings.DriverGroupUi
import com.nendo.argosy.ui.screens.settings.DriverReleaseUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
fun DriverVersionPickerModal(
    group: DriverGroupUi,
    focusIndex: Int,
    download: DriverDownloadState?,
    downloadedFiles: List<String>,
    onItemTap: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusIndex)

    val terminal = download != null && (download.isComplete || download.error != null)
    val hints = when {
        download != null && !terminal -> listOf(
            InputButton.B to stringResource(R.string.settings_driver_picker_hint_hide)
        )
        download != null -> listOf(
            InputButton.A to stringResource(R.string.settings_driver_picker_hint_close)
        )
        else -> listOf(
            InputButton.A to stringResource(R.string.settings_driver_picker_hint_download),
            InputButton.B to stringResource(R.string.settings_driver_picker_hint_cancel)
        )
    }

    Modal(
        centered = true,
        title = stringResource(R.string.settings_driver_picker_title),
        subtitle = group.name,
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = hints,
        onHintClick = { button ->
            when (button) {
                InputButton.A -> when {
                    download == null -> onConfirm()
                    terminal -> onDismiss()
                    else -> Unit
                }
                InputButton.B -> onDismiss()
                else -> Unit
            }
        }
    ) {
        when {
            download != null -> DownloadStatusBlock(download)
            group.error != null -> Text(text = group.error, style = type.body, color = theme.statusCritical)
            group.releases.isEmpty() -> Text(
                text = stringResource(R.string.settings_driver_picker_empty),
                style = type.body,
                color = theme.textSecondary
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                itemsIndexed(group.releases, key = { _, r -> r.tagName }) { index, release ->
                    OptionItem(
                        label = release.title.ifBlank { release.tagName },
                        subtext = releaseSubtitle(release),
                        badge = when {
                            release.isLatestStable -> stringResource(R.string.settings_driver_picker_latest_badge)
                            release.prerelease -> stringResource(R.string.settings_driver_picker_prerelease_badge)
                            else -> null
                        },
                        isFocused = index == focusIndex,
                        isSelected = release.artifacts.any { it.name in downloadedFiles },
                        onClick = { onItemTap(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun releaseSubtitle(release: DriverReleaseUi): String {
    val firstArtifact = release.artifacts.firstOrNull()
        ?: return stringResource(R.string.settings_driver_picker_no_asset)
    return if (release.artifacts.size == 1) {
        formatBytes(firstArtifact.size)
    } else {
        pluralStringResource(
            R.plurals.settings_driver_picker_assets_count,
            release.artifacts.size,
            formatBytes(firstArtifact.size),
            release.artifacts.size
        )
    }
}

@Composable
private fun DownloadStatusBlock(download: DriverDownloadState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        when {
            download.error != null -> {
                Text(text = download.artifactName, style = type.row, color = theme.textPrimary)
                Text(text = download.error, style = type.body, color = theme.statusCritical)
            }
            download.isComplete -> {
                Text(
                    text = stringResource(R.string.settings_driver_picker_saved_to_header),
                    style = type.row,
                    color = theme.textPrimary
                )
                Text(
                    text = stringResource(R.string.settings_driver_picker_saved_to_path),
                    style = type.body,
                    color = theme.textSecondary
                )
                Text(text = download.artifactName, style = type.body, color = theme.textPrimary)
            }
            else -> {
                Text(text = download.artifactName, style = type.row, color = theme.textPrimary)
                val progress = if (download.total > 0) download.downloaded.toFloat() / download.total else 0f
                ArgosyProgressBar(progress = progress.coerceIn(0f, 1f))
                Text(
                    text = stringResource(
                        R.string.settings_driver_picker_download_progress,
                        formatBytes(download.downloaded),
                        formatBytes(download.total)
                    ),
                    style = type.fact,
                    color = theme.textSecondary
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return "%.1f %s".format(value, units[unit])
}
