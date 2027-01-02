package com.nendo.argosy.ui.screens.downloads

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.resolve
import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.retryStatusLabelRes
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatBytes

private const val HEADER_ACTIVE = "header-active"
private const val HEADER_QUEUED = "header-queued"
private const val HEADER_FINISHED = "header-finished"
private const val PERCENT = 100

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    onNavigateToGame: (Long) -> Unit,
    onFreeSpace: () -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onNavigateToGame, onFreeSpace) {
        viewModel.createInputHandler(
            onBack = onBack,
            onNavigateToGame = onNavigateToGame,
            onFreeSpace = onFreeSpace
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_DOWNLOADS)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_DOWNLOADS)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val uiState by viewModel.uiState.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !uiState.isLoaded -> BusyIndicator(modifier = Modifier.align(Alignment.Center))
            uiState.orderedGroups.isEmpty() -> DownloadsEmpty(modifier = Modifier.align(Alignment.Center))
            else -> DownloadsList(
                uiState = uiState,
                onRowTap = { viewModel.tapRow(it, onNavigateToGame, onFreeSpace) },
                onCancelTap = viewModel::tapCancel,
                onStartAll = viewModel::startAllPaused,
                onClearFinished = viewModel::clearFinished
            )
        }
        CancelDownloadConfirm(
            pending = uiState.pendingCancelGroup,
            onConfirm = viewModel::confirmCancel,
            onDismiss = viewModel::dismissCancel
        )
    }
}

@Composable
private fun DownloadsEmpty(modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            modifier = Modifier.size(Dimens.iconXl),
            tint = theme.textFaint
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Text(
            text = stringResource(R.string.downloads_empty_title),
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        Text(
            text = stringResource(R.string.downloads_empty_subtitle),
            style = type.body,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun CancelDownloadConfirm(
    pending: DownloadGroup?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val shown = remember { mutableStateOf(pending) }
    SideEffect { if (pending != null) shown.value = pending }
    val group = pending ?: shown.value
    ArgosyConfirmModalHost(
        visible = pending != null,
        title = stringResource(R.string.downloads_cancel_dialog_title),
        message = stringResource(
            R.string.downloads_cancel_dialog_message,
            group?.primary?.displayTitle.orEmpty(),
            formatBytes(group?.items?.sumOf { it.bytesDownloaded } ?: 0L)
        ),
        confirmLabel = stringResource(R.string.downloads_cancel_dialog_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
        cancelLabel = stringResource(R.string.downloads_cancel_dialog_keep),
        confirmIcon = Icons.Default.Delete
    )
}

@Composable
private fun DownloadsList(
    uiState: DownloadsUiState,
    onRowTap: (Long) -> Unit,
    onCancelTap: (Long) -> Unit,
    onStartAll: () -> Unit,
    onClearFinished: () -> Unit
) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focusedListIndex = uiState.focusedListIndex
    LaunchedEffect(focusedListIndex, uiState.isTouchMode) {
        if (!uiState.isTouchMode) listState.animateScrollToItemCentered(focusedListIndex, reduced)
    }

    val activeGroups = uiState.activeGroups
    val queuedGroups = uiState.queuedGroups
    val finishedGroups = uiState.completedGroups
    val layout = uiState.focusLayout
    val focusedStop = uiState.focusedStop
    val focus = RowFocus(
        rowId = (focusedStop as? DownloadsStop.Row)?.id,
        onCancel = uiState.isCancelFocused
    )
    val availableStorage = uiState.downloadState.availableStorageBytes
    val startAll: (@Composable () -> Unit)? = if (layout.hasStartAll) {
        {
            ActionButton(
                label = stringResource(R.string.downloads_action_start_all),
                icon = Icons.Default.PlayArrow,
                focused = focusedStop == DownloadsStop.StartAll,
                onClick = onStartAll
            )
        }
    } else {
        null
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState),
        contentPadding = PaddingValues(
            start = Dimens.spacingLg,
            end = Dimens.spacingLg,
            top = Dimens.spacingLg,
            bottom = withNavBarClearance(Dimens.spacingLg)
        ),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        if (activeGroups.isNotEmpty()) {
            item(key = HEADER_ACTIVE) {
                val speed = activeGroups.sumOf { group -> group.items.sumOf { it.bytesPerSecond } }
                DownloadsSectionHeader(
                    title = stringResource(activeHeaderRes(activeGroups.map { it.state }, speed)),
                    detail = if (speed > 0) formatSpeed(speed) else null,
                    action = startAll.takeIf { layout.startAllInActive }
                )
            }
            downloadRows(activeGroups, finished = false, focus, availableStorage, onRowTap, onCancelTap)
        }
        if (queuedGroups.isNotEmpty()) {
            item(key = HEADER_QUEUED) {
                DownloadsSectionHeader(
                    title = stringResource(R.string.downloads_section_header_queued),
                    action = startAll.takeIf { layout.startAllInQueued }
                )
            }
            downloadRows(queuedGroups, finished = false, focus, availableStorage, onRowTap, onCancelTap)
        }
        if (finishedGroups.isNotEmpty()) {
            item(key = HEADER_FINISHED) {
                DownloadsSectionHeader(
                    title = stringResource(R.string.downloads_section_header_finished),
                    action = {
                        ActionButton(
                            label = stringResource(R.string.downloads_action_clear_finished),
                            icon = Icons.Default.DeleteSweep,
                            focused = focusedStop == DownloadsStop.ClearFinished,
                            onClick = onClearFinished
                        )
                    }
                )
            }
            downloadRows(finishedGroups, finished = true, focus, availableStorage, onRowTap, onCancelTap)
        }
    }
}

private data class RowFocus(val rowId: Long?, val onCancel: Boolean)

@StringRes
internal fun activeHeaderRes(states: List<DownloadState>, bytesPerSecond: Long): Int = when {
    DownloadState.MOVING in states -> R.string.downloads_section_header_moving
    DownloadState.EXTRACTING in states -> R.string.downloads_section_header_extracting
    bytesPerSecond > 0 -> R.string.downloads_section_header_downloading
    else -> R.string.downloads_section_header_active
}

private fun LazyListScope.downloadRows(
    groups: List<DownloadGroup>,
    finished: Boolean,
    focus: RowFocus,
    availableStorage: Long,
    onRowTap: (Long) -> Unit,
    onCancelTap: (Long) -> Unit
) {
    items(groups, key = { it.primary.id }) { group ->
        val rowId = group.primary.id
        val download = group.aggregate(LocalContext.current)
        val focused = focus.rowId == rowId
        Column {
            DownloadRow(
                download = download,
                model = downloadRowModel(download, finished = finished, isSideDownload = group.isSideDownload),
                availableStorage = availableStorage,
                rowFocused = focused && !focus.onCancel,
                cancelFocused = focused && focus.onCancel,
                onActivate = { onRowTap(rowId) },
                onCancel = { onCancelTap(rowId) }
            )
            if (group.isGroup && !finished) GroupFileRows(group)
        }
    }
}

@Composable
private fun DownloadsSectionHeader(
    title: String,
    detail: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    GroupHeader(
        title = title,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.buttonHeight)
    ) {
        if (detail != null) {
            Text(
                text = detail,
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        if (action != null) action()
    }
}

@Composable
private fun DownloadRow(
    download: DownloadProgress,
    model: DownloadRowModel,
    availableStorage: Long,
    rowFocused: Boolean,
    cancelFocused: Boolean,
    onActivate: () -> Unit,
    onCancel: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        ArgosyRow(
            focused = rowFocused,
            modifier = Modifier.weight(1f),
            restFill = true,
            minHeight = ComponentDefaults.DownloadItem.rowHeight.dp,
            onClick = onActivate
        ) {
            DownloadCover(download)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    Text(
                        text = download.displayTitle,
                        style = type.row,
                        color = rowLabelColor(rowFocused),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    MainActionTag(action = model.mainAction, focused = rowFocused)
                }
                Text(
                    text = download.sideKindRes?.let { stringResource(it) } ?: platformFact(download.platformSlug),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                DownloadBar(download = download, bar = model.bar)
                DownloadStatusLine(
                    download = download,
                    model = model,
                    availableStorage = availableStorage
                )
            }
            DownloadRowStateIcon(icon = model.icon)
        }
        val cancelActive = rowFocused || cancelFocused
        IconActionButton(
            icon = Icons.Default.Delete,
            contentDescription = stringResource(
                if (model.removes) R.string.downloads_row_remove_cd else R.string.downloads_row_cancel_cd
            ),
            onClick = onCancel,
            focused = cancelFocused,
            destructive = true,
            tint = theme.statusCritical.copy(alpha = ComponentDefaults.DownloadItem.cancelRestAlpha)
                .takeUnless { cancelActive }
        )
    }
}

private fun platformFact(platformSlug: String): String =
    PlatformDefinitions.getBySlug(platformSlug)?.shortName ?: platformSlug.uppercase()

@Composable
private fun MainActionTag(action: DownloadMainAction, focused: Boolean) {
    val (icon, label) = when (action) {
        DownloadMainAction.NONE -> return
        DownloadMainAction.PAUSE -> Icons.Default.Pause to R.string.downloads_action_pause
        DownloadMainAction.RESUME -> Icons.Default.PlayArrow to R.string.downloads_action_resume
        DownloadMainAction.RETRY -> Icons.Default.Refresh to R.string.downloads_action_retry
        DownloadMainAction.FREE_SPACE -> Icons.Default.Storage to R.string.downloads_action_free_space
        DownloadMainAction.VIEW -> Icons.Default.Info to R.string.downloads_action_view
    }
    val theme = LocalArgosyTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) theme.accent else theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(
            text = stringResource(label),
            style = LocalArgosyType.current.body,
            color = if (focused) theme.textPrimary else theme.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun DownloadBar(download: DownloadProgress, bar: DownloadRowBar) {
    when (bar) {
        DownloadRowBar.NONE -> Unit
        DownloadRowBar.ACTIVE ->
            ArgosyProgressBar(progress = download.progressPercent, style = ProgressBarStyle.Active)
        DownloadRowBar.PAUSED ->
            ArgosyProgressBar(progress = download.progressPercent, style = ProgressBarStyle.Paused)
        DownloadRowBar.WORKING ->
            ArgosyProgressBar(progress = download.extractionPercent, style = ProgressBarStyle.Working)
        DownloadRowBar.WORKING_UNKNOWN ->
            ArgosyProgressBar(progress = null, style = ProgressBarStyle.Working)
    }
}

@Composable
private fun DownloadStatusLine(
    download: DownloadProgress,
    model: DownloadRowModel,
    availableStorage: Long
) {
    val theme = LocalArgosyTheme.current
    when (model.icon) {
        DownloadRowIcon.MOVING ->
            StatusFact(stringResource(R.string.downloads_item_status_moving), theme.textSecondary)
        DownloadRowIcon.EXTRACTING -> StatusFact(
            download.statusMessage ?: stringResource(R.string.downloads_item_status_extracting_fallback),
            theme.textSecondary
        )
        DownloadRowIcon.CONVERTING ->
            StatusFact(stringResource(R.string.downloads_item_status_converting), theme.textSecondary)
        DownloadRowIcon.DOWNLOADING -> TransferFacts(download = download, reason = null)
        DownloadRowIcon.STALLED -> TransferFacts(
            download = download,
            reason = stringResource(
                download.state.retryStatusLabelRes ?: R.string.downloads_item_status_waiting_for_server
            )
        )
        DownloadRowIcon.PAUSED -> StatusFact(byteFact(download), theme.textFaint)
        DownloadRowIcon.NO_SPACE -> StatusFact(
            stringResource(
                R.string.downloads_item_status_insufficient_storage,
                formatBytes(download.requiredStorageBytes ?: (download.totalBytes - download.bytesDownloaded)),
                formatBytes(availableStorage)
            ),
            theme.statusCritical
        )
        DownloadRowIcon.FAILED -> StatusFact(
            download.errorReason?.toNotificationText()?.resolve() ?: stringResource(
                if (model.removes) {
                    R.string.downloads_completed_status_failed_fallback
                } else {
                    R.string.downloads_item_status_failed_fallback
                }
            ),
            theme.statusCritical
        )
        DownloadRowIcon.QUEUED -> StatusFact(
            download.statusMessage ?: stringResource(R.string.downloads_item_status_queued_fallback),
            theme.textFaint
        )
        DownloadRowIcon.INSTALLED -> StatusFact(
            stringResource(
                if (download.isSideDownload) {
                    R.string.downloads_completed_status_downloaded
                } else {
                    R.string.downloads_completed_status_installed
                }
            ),
            theme.statusGood
        )
    }
}

@Composable
private fun byteFact(download: DownloadProgress): String = stringResource(
    R.string.downloads_item_bytes,
    formatBytes(download.bytesDownloaded),
    formatBytes(download.totalBytes)
)

@Composable
private fun StatusFact(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalArgosyType.current.fact,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun TransferFacts(download: DownloadProgress, reason: String?) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        StatusFact(byteFact(download), theme.textSecondary)
        download.statusMessage?.let { StatusFact(it, theme.textSecondary) }
        if (reason != null) StatusFact(reason, theme.statusWarning)
        Spacer(modifier = Modifier.weight(1f))
        if (download.bytesPerSecond > 0) StatusFact(formatSpeed(download.bytesPerSecond), theme.textFaint)
    }
}

@Composable
private fun DownloadRowStateIcon(icon: DownloadRowIcon) {
    val theme = LocalArgosyTheme.current
    val (vector, tint) = when (icon) {
        DownloadRowIcon.QUEUED -> Icons.Default.Schedule to theme.textFaint
        DownloadRowIcon.DOWNLOADING -> Icons.Default.Download to theme.accentInk
        DownloadRowIcon.CONVERTING -> Icons.Default.Sync to theme.progressColor
        DownloadRowIcon.STALLED -> Icons.Default.Download to theme.statusWarning
        DownloadRowIcon.EXTRACTING -> Icons.Default.FolderZip to theme.progressColor
        DownloadRowIcon.MOVING -> Icons.Filled.DriveFileMove to theme.progressColor
        DownloadRowIcon.PAUSED -> Icons.Default.Pause to theme.textFaint
        DownloadRowIcon.NO_SPACE -> Icons.Default.Warning to theme.statusCritical
        DownloadRowIcon.FAILED -> Icons.Default.Error to theme.statusCritical
        DownloadRowIcon.INSTALLED -> Icons.Default.CheckCircle to theme.statusGood
    }
    StateIcon(vector = vector, tint = tint)
}

@Composable
private fun StateIcon(vector: ImageVector, tint: Color) {
    Icon(
        imageVector = vector,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(Dimens.iconMd)
    )
}

@Composable
private fun GroupFileRows(group: DownloadGroup) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier.padding(start = Dimens.spacingXl, top = Dimens.spacingXs, end = Dimens.spacingXl),
        verticalArrangement = Arrangement.spacedBy(Dimens.borderMedium)
    ) {
        group.items.forEach { file ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = file.fileName.ifEmpty { file.gameTitle },
                    style = type.caption,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = fileStateLabel(file),
                    style = type.caption,
                    color = theme.textFaint,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun fileStateLabel(file: DownloadProgress): String = when (file.state) {
    DownloadState.COMPLETED -> stringResource(R.string.downloads_file_state_done)
    DownloadState.EXTRACTING -> stringResource(R.string.downloads_file_state_extracting)
    DownloadState.MOVING -> stringResource(R.string.downloads_file_state_moving)
    DownloadState.CONVERTING -> stringResource(R.string.downloads_file_state_converting)
    DownloadState.RETRYING -> stringResource(R.string.downloads_file_state_retrying)
    DownloadState.WAITING_FOR_NETWORK -> stringResource(R.string.downloads_file_state_waiting_for_network)
    DownloadState.DOWNLOADING -> if (file.isAwaitingServer) {
        stringResource(R.string.downloads_file_state_waiting_for_server)
    } else {
        stringResource(R.string.downloads_file_state_percent, (file.progressPercent * PERCENT).toInt())
    }
    DownloadState.FAILED -> stringResource(R.string.downloads_file_state_failed)
    else -> stringResource(R.string.downloads_file_state_queued)
}

@Composable
private fun DownloadCover(download: DownloadProgress) {
    val theme = LocalArgosyTheme.current
    val boxArtStyle = LocalBoxArtStyle.current
    val aspectRatio = if (boxArtStyle.nativeAspectRatio) {
        rememberCoverAspectRatio(download.coverPath, boxArtStyle.aspectRatio)
    } else {
        boxArtStyle.aspectRatio
    }
    Box(
        modifier = Modifier.size(ComponentDefaults.DownloadItem.thumbSize.dp),
        contentAlignment = Alignment.Center
    ) {
        val frame = Modifier
            .then(if (aspectRatio >= 1f) Modifier.fillMaxWidth() else Modifier.fillMaxHeight())
            .aspectRatio(aspectRatio, matchHeightConstraintsFirst = aspectRatio < 1f)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken)
        if (download.coverPath != null) {
            AsyncImage(
                model = rememberFileImageModel(download.coverPath),
                contentDescription = null,
                modifier = frame,
                contentScale = ContentScale.Crop
            )
        } else {
            Box(modifier = frame, contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.iconMd),
                    tint = theme.textFaint
                )
            }
        }
    }
}

@Composable
private fun formatSpeed(bytesPerSecond: Long): String =
    stringResource(R.string.downloads_speed_suffix, formatBytes(bytesPerSecond))
