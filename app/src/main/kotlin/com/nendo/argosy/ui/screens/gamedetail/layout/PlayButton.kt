package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.actionButtonIconColor
import com.nendo.argosy.ui.screens.gamedetail.DownloadWaitStatus
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUiState
import com.nendo.argosy.ui.screens.gamedetail.GameDownloadStatus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.util.formatBytes

@Composable
internal fun PlayButton(
    uiState: GameDetailUiState,
    downloadProgress: State<Float>,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val status = uiState.downloadStatus
    val leadingStream = uiState.stream?.takeIf { it.leads }
    val running = uiState.running?.takeIf { status == GameDownloadStatus.DOWNLOADED }
    val closing = running?.isClosing == true
    val failed = status == GameDownloadStatus.FAILED && leadingStream == null
    val label = when {
        leadingStream != null && leadingStream.isLive ->
            stringResource(R.string.stream_entry_gamedetail_primary_resume)
        leadingStream != null ->
            stringResource(R.string.stream_entry_gamedetail_primary, leadingStream.containerLabel)
        closing -> stringResource(R.string.gamedetail_menu_play_button_saving)
        running != null -> stringResource(R.string.gamedetail_menu_play_button_resume_game)
        else -> playStatusLabel(status, downloadProgress, uiState.downloadWaitStatus)
    }
    val icon = if (leadingStream != null) {
        ImageVector.vectorResource(R.drawable.ic_stream_play_network)
    } else {
        status.playIcon
    }
    val short = isShortScreen()
    val downloadSize = uiState.downloadSizeBytes
        ?.takeIf { status == GameDownloadStatus.NOT_DOWNLOADED && leadingStream == null && !short }
    ActionButton(
        onClick = onClick,
        modifier = modifier,
        focused = focused && !closing,
        enabled = !closing,
        destructive = failed,
        onArt = true
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = actionButtonIconColor(focused = focused, enabled = !closing, destructive = failed),
            modifier = Modifier.size(ComponentDefaults.ActionButton.iconSize.dp)
        )
        Spacer(modifier = Modifier.width(ComponentDefaults.ActionButton.iconGap.dp))
        Text(
            text = label,
            style = type.body.copy(fontWeight = FontWeight.Bold),
            color = when {
                closing -> theme.textDisabled
                failed -> theme.statusCritical
                else -> theme.textPrimary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (downloadSize != null) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            Text(
                text = formatBytes(downloadSize),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PlayProgress(status: GameDownloadStatus, waitStatus: DownloadWaitStatus?, downloadProgress: State<Float>) {
    val converting = status == GameDownloadStatus.DOWNLOADING && waitStatus == DownloadWaitStatus.CONVERTING
    val style = when (status) {
        GameDownloadStatus.DOWNLOADING, GameDownloadStatus.QUEUED ->
            if (converting) ProgressBarStyle.Working else ProgressBarStyle.Active
        GameDownloadStatus.EXTRACTING -> ProgressBarStyle.Working
        GameDownloadStatus.PAUSED, GameDownloadStatus.WAITING_FOR_STORAGE -> ProgressBarStyle.Paused
        else -> return
    }
    ArgosyProgressBar(
        progress = if (converting) null else downloadProgress.value,
        style = style,
        modifier = Modifier
            .padding(top = Dimens.spacingSm)
            .width(ComponentDefaults.GameDetail.downloadBarWidthDp.dp)
            .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
    )
}

private val GameDownloadStatus.playIcon: ImageVector
    get() = when (this) {
        GameDownloadStatus.DOWNLOADED -> Icons.Default.PlayArrow
        GameDownloadStatus.NEEDS_INSTALL -> Icons.Default.InstallMobile
        GameDownloadStatus.QUEUED -> Icons.Default.Schedule
        GameDownloadStatus.PAUSED -> Icons.Default.Pause
        GameDownloadStatus.WAITING_FOR_STORAGE -> Icons.Default.Warning
        else -> Icons.Default.Download
    }

@Composable
private fun playStatusLabel(
    status: GameDownloadStatus,
    downloadProgress: State<Float>,
    waitStatus: DownloadWaitStatus?
): String = when (status) {
    GameDownloadStatus.NO_FILE -> stringResource(R.string.gamedetail_menu_play_button_no_file)
    GameDownloadStatus.EXTRACTING -> stringResource(R.string.gamedetail_menu_play_button_extracting)
    GameDownloadStatus.DOWNLOADING -> if (waitStatus != null) {
        stringResource(waitStatus.menuLabelRes)
    } else {
        stringResource(
            R.string.gamedetail_menu_play_button_progress_percent,
            (downloadProgress.value * PERCENT).toInt()
        )
    }
    GameDownloadStatus.QUEUED -> stringResource(R.string.gamedetail_menu_play_button_queued)
    GameDownloadStatus.WAITING_FOR_STORAGE -> stringResource(R.string.gamedetail_menu_play_button_no_space)
    GameDownloadStatus.PAUSED -> stringResource(R.string.gamedetail_menu_play_button_resume)
    GameDownloadStatus.FAILED -> stringResource(R.string.gamedetail_menu_play_button_retry)
    GameDownloadStatus.DOWNLOADED -> stringResource(R.string.gamedetail_menu_play_button_play)
    GameDownloadStatus.NEEDS_INSTALL -> stringResource(R.string.gamedetail_menu_play_button_install)
    GameDownloadStatus.NOT_DOWNLOADED -> stringResource(R.string.gamedetail_menu_play_button_download)
}

private const val PERCENT = 100
