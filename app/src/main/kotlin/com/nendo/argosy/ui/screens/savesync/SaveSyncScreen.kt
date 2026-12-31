package com.nendo.argosy.ui.screens.savesync

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Save
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.ui.common.groupedStringResource
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.savechannel.SaveHistoryNode
import com.nendo.argosy.ui.common.savechannel.saveHistoryNodeLines
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.InputButton
import androidx.compose.ui.draw.clipToBounds
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sync
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.HeaderActionButton
import com.nendo.argosy.ui.primitives.HeaderActionsRow
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowChevronDirection
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rememberTitleWidth
import com.nendo.argosy.ui.primitives.rowIconTint
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatRelativeTimeVerbose
import com.nendo.argosy.util.formatSaveTimestamp
import com.nendo.argosy.util.formatSaveSize
import com.nendo.argosy.ui.components.SegmentedPreference
import com.nendo.argosy.ui.primitives.EnumHost
import com.nendo.argosy.domain.model.UnifiedSaveEntry
import java.time.Instant

private const val THIS_DEVICE_KEY = "this"
private const val WEB_DEVICE_KEY = "web"
private const val LIST_WEIGHT = 0.6f
private const val PANE_WEIGHT = 0.4f
private val PANE_MIN_WIDTH = DimensionTokens.Layout.saveOverviewPaneMinWidth.dp
private val COVER_WIDTH = DimensionTokens.Layout.saveOverviewCoverWidth.dp
private val SAVE_DETAIL_DRAWER_WIDTH = DimensionTokens.Layout.saveOverviewDetailDrawerWidth.dp

@Composable
fun SaveSyncScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    onNavigateToGame: (Long) -> Unit,
    viewModel: SaveSyncViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack, onNavigateToGame) {
        viewModel.createInputHandler(onBack = onBack, onNavigateToGame = onNavigateToGame)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SAVE_SYNC)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SAVE_SYNC)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsState()
    val focusedKey = uiState.focusedRow?.key
    val forceCheck by viewModel.forceCheckStatus.collectAsState()
    val saveDetail by viewModel.saveDetail.collectAsState()
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focusedListIndex = uiState.focusedListIndex

    LaunchedEffect(
        focusedListIndex,
        uiState.attentionRows.size,
        uiState.inProgressRows.size,
        uiState.waitingRows.size,
        uiState.settledRows.size
    ) {
        if (listState.layoutInfo.totalItemsCount == 0) return@LaunchedEffect
        if (focusedListIndex == null) {
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            return@LaunchedEffect
        }
        listState.animateScrollToItemCentered(focusedListIndex, reduced)
    }

    SaveSyncPresentation(viewModel)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = Dimens.spacingLg, end = Dimens.spacingLg, top = Dimens.spacingLg)
    ) {
        SaveSyncHeader(
            state = uiState,
            forceCheck = forceCheck,
            scanFocused = focusedKey == ScanRow.key,
            devicesFocused = focusedKey == OtherDevicesRow.key,
            onOpenDevices = viewModel::toggleOtherDevices,
            onBack = onBack,
            onScan = viewModel::forceSaveCheck,
            onDismissResult = viewModel::dismissForceCheckStatus
        )
        uiState.accessNotice?.let { notice -> AccessNotice(notice) }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        if (uiState.isEmpty && uiState.isLoading) {
            CenteredState { BusyIndicator() }
        } else if (uiState.isEmpty) {
            CenteredState { EmptyState(isConnected = uiState.deviceCard.isConnected) }
        } else BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showsPane = maxWidth >= PANE_MIN_WIDTH
            LaunchedEffect(showsPane) { viewModel.setPaneVisible(showsPane) }
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(LIST_WEIGHT).fillMaxHeight().scrollEdgeFade(listState),
                    contentPadding = PaddingValues(bottom = withNavBarClearance(Dimens.spacingLg)),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                ) {
                    if (uiState.attentionRows.isNotEmpty()) {
                        item(key = "header:attention") {
                            SectionHeader(R.string.savesync_group_conflict, uiState.attentionRows.size)
                        }
                        itemsIndexed(uiState.attentionRows, key = { _, row -> row.key }) { _, row ->
                            AttentionRowItem(
                                row = row,
                                isFocused = row.key == focusedKey,
                                selectedAction = uiState.attentionAction,
                                onActionClick = { action ->
                                    viewModel.setAttentionAction(action)
                                    viewModel.resolveFocusedAttention(action, row.key)
                                }
                            )
                        }
                    }

                    if (uiState.inProgressRows.isNotEmpty()) {
                        item(key = "header:progress") {
                            SectionHeader(R.string.savesync_group_in_progress, uiState.inProgressRows.size)
                        }
                        itemsIndexed(uiState.inProgressRows, key = { _, row -> row.key }) { _, row ->
                            InProgressRowItem(row = row, isFocused = row.key == focusedKey)
                        }
                    }

                    val waitingRows = uiState.waitingRows
                    if (waitingRows.isNotEmpty()) {
                        item(key = "header:waiting") {
                            SectionHeader(R.string.savesync_group_waiting, waitingRows.size)
                        }
                        itemsIndexed(waitingRows, key = { _, row -> row.key }) { _, row ->
                            GameSaveRowItem(
                                row = row,
                                summary = summarizeGameSaves(row.slots, uiState.conflictsFor(row.gameId)),
                                isFocused = row.key == focusedKey,
                                onClick = { viewModel.tapGameRow(row, onNavigateToGame) }
                            )
                        }
                    }

                    val settledRows = uiState.settledRows
                    if (settledRows.isNotEmpty()) {
                        item(key = "header:games") {
                            SectionHeader(
                                if (uiState.settledGamesSynced) {
                                    R.string.savesync_group_synced
                                } else {
                                    R.string.savesync_group_games
                                },
                                settledRows.size
                            )
                        }
                        itemsIndexed(settledRows, key = { _, row -> row.key }) { _, row ->
                            GameSaveRowItem(
                                row = row,
                                summary = summarizeGameSaves(row.slots, uiState.conflictsFor(row.gameId)),
                                isFocused = row.key == focusedKey,
                                onClick = { viewModel.tapGameRow(row, onNavigateToGame) }
                            )
                        }
                    }
                }
                if (showsPane) {
                    SaveDetailPane(
                        row = uiState.focusedRow,
                        attentionAction = uiState.attentionAction,
                        detail = saveDetail,
                        onSelectPlaythrough = viewModel::selectPlaythrough,
                        modifier = Modifier.weight(PANE_WEIGHT)
                    )
                } else if (saveDetail.isFocused) {
                    Overlay(
                        onDismiss = viewModel::closeDetail,
                        tier = OverlayTier.Drawer,
                        maxWidth = SAVE_DETAIL_DRAWER_WIDTH,
                        fillHeight = true
                    ) {
                        SaveDetailPane(
                            row = uiState.focusedRow,
                            attentionAction = uiState.attentionAction,
                            detail = saveDetail,
                            onSelectPlaythrough = viewModel::selectPlaythrough,
                            framed = false,
                            modifier = Modifier.padding(Dimens.spacingLg)
                        )
                    }
                }
            }
        }
    }

    if (uiState.otherDevicesExpanded) {
        DevicesModal(
            thisDevice = uiState.deviceCard,
            others = uiState.otherDevices,
            onClose = viewModel::toggleOtherDevices
        )
    }
}

@Composable
private fun SectionHeader(titleRes: Int, count: Int) {
    GroupHeader(
        title = stringResource(R.string.savesync_group_counted, stringResource(titleRes), count),
        modifier = Modifier.padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs),
        ruled = true
    )
}

@Composable
private fun CenteredState(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun SaveSyncHeader(
    state: SaveSyncUiState,
    forceCheck: ForceSaveCheckUiState,
    scanFocused: Boolean,
    devicesFocused: Boolean,
    onOpenDevices: () -> Unit,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onDismissResult: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val running = forceCheck is ForceSaveCheckUiState.Running
    val idle = forceCheck == ForceSaveCheckUiState.Idle
    val hasResult = forceCheck is ForceSaveCheckUiState.Complete || forceCheck is ForceSaveCheckUiState.Failed
    val syncedGames = state.gameRows.count { summarizeGameSaves(it.slots).state == GameSaveState.SYNCED }
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.savesync_footer_back),
                onClick = onBack
            )
            val title = stringResource(R.string.savesync_screen_title)
            HeaderActionsRow(
                titleWidth = rememberTitleWidth(title),
                gap = Dimens.spacingMd,
                modifier = Modifier.weight(1f),
                actions = { labelled ->
                    if (state.scanRow != null) {
                        HeaderActionButton(
                            label = stringResource(R.string.savesync_action_scan),
                            icon = Icons.Default.CloudSync,
                            labelled = labelled,
                            onClick = onScan,
                            focused = scanFocused,
                            enabled = !running,
                            glyph = InputButton.Y,
                            raised = true
                        )
                    }
                }
            ) {
                Text(
                    text = title,
                    style = type.screenTitle,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                if (idle) VerdictMark(state.verdict)
                Text(
                    text = verdictText(state, forceCheck),
                    style = type.body,
                    fontWeight = if (idle) FontWeight.Bold else FontWeight.Normal,
                    color = if (forceCheck is ForceSaveCheckUiState.Failed) theme.statusCritical else theme.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .then(if (hasResult) Modifier.clickableNoFocus(onClick = onDismissResult) else Modifier)
                )
                if (idle && syncedGames > 0 && state.verdict != SaveSyncVerdict.UP_TO_DATE) {
                    Text(
                        text = stringResource(R.string.savesync_verdict_synced_count, syncedGames),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
            DevicesPill(
                state = state,
                focused = devicesFocused,
                onOpen = onOpenDevices,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

@Composable
private fun VerdictMark(verdict: SaveSyncVerdict) {
    val theme = LocalArgosyTheme.current
    val icon = when (verdict) {
        SaveSyncVerdict.CONFLICTS -> Icons.Default.Warning
        SaveSyncVerdict.SYNCING -> Icons.Default.Sync
        SaveSyncVerdict.WAITING -> Icons.Default.Schedule
        SaveSyncVerdict.UP_TO_DATE -> Icons.Default.CheckCircle
        SaveSyncVerdict.NOT_CONNECTED -> Icons.Default.CloudOff
        SaveSyncVerdict.LOADING -> return
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = when (verdict) {
            SaveSyncVerdict.CONFLICTS -> theme.statusWarning
            SaveSyncVerdict.UP_TO_DATE -> theme.statusGood
            else -> theme.textSecondary
        },
        modifier = Modifier.size(Dimens.iconSm)
    )
}

@Composable
private fun verdictText(state: SaveSyncUiState, forceCheck: ForceSaveCheckUiState): String = when (forceCheck) {
    ForceSaveCheckUiState.Running -> stringResource(R.string.savesync_force_check_running)
    is ForceSaveCheckUiState.Complete -> when {
        forceCheck.message != null -> forceCheck.message
        forceCheck.queued == 0 -> pluralStringResource(
            R.plurals.savesync_force_check_up_to_date,
            forceCheck.inspected,
            forceCheck.inspected
        )
        else -> pluralStringResource(
            R.plurals.savesync_force_check_queued,
            forceCheck.queued,
            forceCheck.queued,
            forceCheck.inspected,
            forceCheck.downloaded
        )
    }
    is ForceSaveCheckUiState.Failed -> stringResource(R.string.savesync_force_check_failed, forceCheck.message)
    ForceSaveCheckUiState.Idle -> when (state.verdict) {
        SaveSyncVerdict.NOT_CONNECTED -> stringResource(R.string.savesync_device_not_connected)
        SaveSyncVerdict.CONFLICTS -> state.attentionRows.size.let { conflicts ->
            pluralStringResource(R.plurals.savesync_verdict_conflicts, conflicts, conflicts)
        }
        SaveSyncVerdict.SYNCING -> stringResource(R.string.savesync_verdict_syncing)
        SaveSyncVerdict.LOADING -> ""
        SaveSyncVerdict.WAITING -> waitingLine(state.waitingSaves)
        SaveSyncVerdict.UP_TO_DATE -> stringResource(R.string.savesync_verdict_up_to_date)
    }
}

@Composable
private fun waitingLine(waiting: Int): String =
    pluralStringResource(R.plurals.savesync_row_waiting, waiting, waiting)

@Composable
private fun joined(parts: List<String>): String {
    var line = ""
    parts.forEach { part ->
        line = if (line.isEmpty()) part else stringResource(R.string.savesync_devices_joined, line, part)
    }
    return line
}

@Composable
private fun DevicesPill(state: SaveSyncUiState, focused: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val thisName = state.deviceCard.deviceName
    if (thisName == null && state.otherDevices.isEmpty()) return
    val context = LocalContext.current
    val group = remember(state.otherDevices) { saveSyncDeviceGroup(state.otherDevices) }
    val parts = mutableListOf<String>()
    if (thisName != null) parts.add(stringResource(R.string.savesync_devices_this, thisName))
    group.named.forEach { device ->
        val time = device.latestSyncAt?.let { formatRelativeTimeVerbose(context, it) }
        parts.add(
            if (time != null) stringResource(R.string.savesync_devices_other, device.deviceName, time)
            else device.deviceName
        )
    }
    if (group.more > 0) parts.add(stringResource(R.string.savesync_devices_more, group.more))
    val openable = state.devicesRow != null
    val active = focused && openable
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusPill)
    Text(
        text = joined(parts),
        style = LocalArgosyType.current.fact,
        color = if (active) rowLabelColor(true) else theme.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha), shape)
            .argosyFocusIndicators(focused = active, indicators = FocusIndicators.Pill, shape = shape)
            .clip(shape)
            .then(if (openable) Modifier.clickableNoFocus(onClick = onOpen) else Modifier)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingXs)
    )
}

@Composable
private fun DevicesModal(thisDevice: ThisDeviceCard, others: List<DeviceSummary>, onClose: () -> Unit) {
    val rowCount = others.size + 1
    var focusedIndex by remember { mutableIntStateOf(0) }
    val currentRowCount by rememberUpdatedState(rowCount)
    val currentOnClose by rememberUpdatedState(onClose)
    val inputHandler = remember {
        object : InputHandler {
            override fun onUp(): InputResult {
                focusedIndex = (focusedIndex - 1).mod(currentRowCount)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                focusedIndex = (focusedIndex + 1).mod(currentRowCount)
                return InputResult.HANDLED
            }

            override fun onConfirm(): InputResult {
                currentOnClose()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onBack(): InputResult {
                currentOnClose()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = true, handler = inputHandler)

    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusedIndex)
    val context = LocalContext.current

    Modal(title = stringResource(R.string.savesync_devices_modal_title), onDismiss = onClose) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            item(key = THIS_DEVICE_KEY) {
                DeviceRow(
                    name = thisDevice.deviceName ?: stringResource(R.string.savesync_device_not_connected),
                    detail = stringResource(R.string.savesync_device_this_label),
                    saveCount = thisDevice.saveCount,
                    kindIcon = thisDevice.kind.icon,
                    focused = focusedIndex == 0
                )
            }
            itemsIndexed(others, key = { _, device -> device.deviceId ?: WEB_DEVICE_KEY }) { index, device ->
                DeviceRow(
                    name = device.deviceName,
                    detail = device.latestSyncAt?.let { formatRelativeTimeVerbose(context, it) },
                    saveCount = device.saveCount,
                    kindIcon = device.kind.icon,
                    focused = focusedIndex == index + 1
                )
            }
        }
    }
}

@Composable
private fun DeviceRow(name: String, detail: String?, saveCount: Int, kindIcon: Painter, focused: Boolean) {
    ArgosyRow(focused = focused, minHeight = Dimens.menuRowHeightLg) {
        Icon(
            painter = kindIcon,
            contentDescription = null,
            tint = rowIconTint(focused),
            modifier = Modifier.size(Dimens.iconMd)
        )
        RowText(
            label = name,
            supporting = detail,
            focused = focused,
            labelMaxLines = 1,
            supportingMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = groupedStringResource(R.string.savesync_device_saves, saveCount),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun AccessNotice(notice: SaveAccessNoticeUi) {
    ArgosyRow(focused = false, minHeight = Dimens.menuRowHeightLg) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = LocalArgosyTheme.current.statusWarning,
            modifier = Modifier.size(Dimens.iconMd)
        )
        RowText(
            label = pluralStringResource(R.plurals.savesync_access_notice_title, notice.count, notice.count),
            supporting = notice.emulatorNames.joinToString(", "),
            labelMaxLines = 1,
            supportingMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun EmptyState(isConnected: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = if (isConnected) Icons.Default.CloudSync else Icons.Default.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(Dimens.iconXl),
            tint = theme.textFaint
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Text(
            text = stringResource(
                if (isConnected) R.string.savesync_empty_title_connected
                else R.string.savesync_empty_title_disconnected
            ),
            style = type.sectionTitle,
            color = theme.textPrimary
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        Text(
            text = stringResource(
                if (isConnected) R.string.savesync_empty_message_connected
                else R.string.savesync_empty_message_disconnected
            ),
            style = type.body,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun RowTitle(title: String, platformSlug: String, focused: Boolean) {
    val platform = remember(platformSlug) { PlatformDefinitions.getBySlug(platformSlug)?.shortName }
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        GameTitle(
            title = title,
            titleStyle = LocalArgosyType.current.row,
            titleColor = rowLabelColor(focused),
            modifier = Modifier.weight(1f, fill = false).alignBy(LastBaseline)
        )
        if (platform != null) RowFact(platform, modifier = Modifier.alignBy(LastBaseline))
    }
}

@Composable
private fun FactPill(text: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Text(
        text = text,
        style = LocalArgosyType.current.fact,
        color = theme.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(theme.surfaceSunken, RoundedCornerShape(Dimens.radiusPill))
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingXs)
    )
}

@Composable
private fun RowLine(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun RowFact(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalArgosyType.current.fact,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
private fun relativeTime(instant: Instant?): String? =
    instant?.let { formatRelativeTimeVerbose(LocalContext.current, it) }

@Composable
private fun conflictSides(row: AttentionRow): String {
    val unknown = stringResource(R.string.savesync_conflict_time_unknown)
    val local = stringResource(R.string.savesync_conflict_this, relativeTime(row.localTime) ?: unknown)
    val server = stringResource(
        R.string.savesync_conflict_other,
        row.serverDeviceName ?: stringResource(R.string.savesync_conflict_side_server),
        relativeTime(row.serverTime) ?: unknown
    )
    return joined(if (row.isLocalNewer) listOf(local, server) else listOf(server, local))
}

@Composable
private fun AttentionRowItem(
    row: AttentionRow,
    isFocused: Boolean,
    selectedAction: AttentionAction,
    onActionClick: (AttentionAction) -> Unit
) {
    val choices: @Composable ColumnScope.() -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingSm),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionButton(
                label = stringResource(R.string.savesync_attention_button_keep_local),
                icon = Icons.Default.PhoneAndroid,
                focused = isFocused && selectedAction == AttentionAction.KEEP_LOCAL,
                onClick = { onActionClick(AttentionAction.KEEP_LOCAL) }
            )
            ActionButton(
                label = stringResource(R.string.savesync_attention_button_keep_server),
                icon = Icons.Default.Cloud,
                focused = isFocused && selectedAction == AttentionAction.KEEP_SERVER,
                onClick = { onActionClick(AttentionAction.KEEP_SERVER) }
            )
            ActionButton(
                label = stringResource(R.string.savesync_attention_button_skip),
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                focused = isFocused && selectedAction == AttentionAction.SKIP,
                onClick = { onActionClick(AttentionAction.SKIP) }
            )
        }
    }
    ArgosyRow(focused = isFocused, restFill = true, minHeight = Dimens.menuRowHeightLg, below = choices) {
        GameCover(coverPath = row.coverPath)
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title = row.title, platformSlug = row.platformDisplayName, focused = isFocused)
            RowLine(stringResource(R.string.savesync_row_conflict))
        }
        StateMark(GameSaveState.CONFLICT)
        FactPill(conflictSides(row))
    }
}

@Composable
private fun InProgressRowItem(row: InProgressRow, isFocused: Boolean) {
    val progress: @Composable ColumnScope.() -> Unit = {
        Spacer(modifier = Modifier.height(Dimens.spacingXs))
        ArgosyProgressBar(progress = row.progress.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
    }
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.menuRowHeightLg,
        below = if (row.progress > 0f) progress else null
    ) {
        GameCover(coverPath = row.coverPath)
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title = row.title, platformSlug = row.platformDisplayName, focused = isFocused)
            RowLine(row.statusLabel)
        }
        Icon(
            imageVector = if (row.direction == SyncDirection.UPLOAD) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
            contentDescription = null,
            tint = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
    }
}

@Composable
private fun stateLine(summary: GameSaveSummary): String {
    val time = relativeTime(summary.newestAt)
    return when (summary.state) {
        GameSaveState.CONFLICT -> stringResource(R.string.savesync_row_conflict)
        GameSaveState.NONE -> stringResource(R.string.savesync_row_none)
        GameSaveState.WAITING_UPLOAD -> waitingLine(summary.waiting)
        GameSaveState.SERVER_NEWER -> stringResource(R.string.savesync_row_server_newer)
        GameSaveState.SYNCED -> when {
            time == null -> stringResource(R.string.savesync_slot_synced)
            summary.lastWriteThisDevice -> stringResource(R.string.savesync_row_last_saved_this, time)
            summary.lastDeviceName != null ->
                stringResource(R.string.savesync_row_last_saved_device, summary.lastDeviceName, time)
            else -> stringResource(R.string.savesync_row_last_saved, time)
        }
    }
}

@Composable
private fun StateMark(state: GameSaveState) {
    val theme = LocalArgosyTheme.current
    val icon = when (state) {
        GameSaveState.CONFLICT -> Icons.Default.Warning
        GameSaveState.WAITING_UPLOAD, GameSaveState.SERVER_NEWER -> Icons.Default.Schedule
        GameSaveState.SYNCED, GameSaveState.NONE -> return
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (state == GameSaveState.CONFLICT) theme.statusWarning else theme.textSecondary,
        modifier = Modifier.size(Dimens.iconSm)
    )
}

@Composable
private fun GameSaveRowItem(
    row: GameSaveRow,
    summary: GameSaveSummary,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    ArgosyRow(focused = isFocused, restFill = true, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        GameCover(coverPath = row.coverPath)
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title = row.title, platformSlug = row.platformDisplayName, focused = isFocused)
            RowLine(stateLine(summary))
        }
        StateMark(summary.state)
        when (gameRowTrailingFact(summary)) {
            GameRowTrailingFact.PLAYTHROUGHS ->
                RowFact(stringResource(R.string.savesync_row_playthroughs, summary.playthroughs))
            GameRowTrailingFact.THIS_DEVICE_HAS_IT ->
                RowFact(stringResource(R.string.savesync_row_this_device_has_it))
            GameRowTrailingFact.NONE -> Unit
        }
    }
}

private fun playthroughName(
    context: Context,
    channelName: String?,
    channelDisplay: String,
    versionName: String?
): String {
    val playthrough = if (channelName != null && SaveSyncApiClient.isAutosaveChannel(channelName)) {
        context.getString(R.string.savesync_playthrough_main)
    } else {
        channelDisplay
    }
    return versionName?.let { context.getString(R.string.save_channels_row_fact_joined, it, playthrough) } ?: playthrough
}

private enum class PaneStatus(val icon: ImageVector, @StringRes val label: Int) {
    SYNCED(Icons.Default.CloudDone, R.string.savesync_pane_fact_synced),
    LOCAL_ONLY(Icons.Default.Save, R.string.savesync_pane_fact_this_device_only);

    fun tint(theme: ArgosyThemeTokens): Color = when (this) {
        SYNCED -> theme.statusGood
        LOCAL_ONLY -> theme.textPrimary
    }
}

private class PaneEntry(
    val key: String,
    val title: String,
    val facts: List<String>,
    val current: Boolean,
    val status: PaneStatus? = null
)

private fun UnifiedSaveEntry.paneKey(): String = when {
    localCacheId != null -> "cache:$localCacheId"
    serverSaveId != null -> "server:$serverSaveId"
    else -> "time:${timestamp.toEpochMilli()}"
}

@Composable
private fun historyEntry(entry: UnifiedSaveEntry, current: Boolean): PaneEntry = PaneEntry(
    key = entry.paneKey(),
    title = formatSaveTimestamp(LocalContext.current, entry.timestamp.toEpochMilli()),
    facts = listOf(formatSaveSize(entry.size)),
    current = current,
    status = if (entry.source == UnifiedSaveEntry.Source.LOCAL) PaneStatus.LOCAL_ONLY else PaneStatus.SYNCED
)


@Composable
private fun paneEntry(
    key: String,
    time: Instant?,
    device: String?,
    playthrough: String,
    state: String?,
    current: Boolean
): PaneEntry {
    val clock = time?.let { formatSaveTimestamp(LocalContext.current, it.toEpochMilli()) }
    return PaneEntry(
        key = key,
        title = clock ?: playthrough,
        facts = listOfNotNull(device, playthrough.takeIf { clock != null }, state),
        current = current
    )
}

@Composable
private fun slotEntry(slot: SaveSlotEntry, current: Boolean): PaneEntry = paneEntry(
    key = "slot:${slot.saveSyncId}",
    time = slot.savedAt,
    device = if (slot.isLastSyncThisDevice) {
        stringResource(R.string.savesync_pane_fact_this_device)
    } else {
        slot.lastSyncDeviceName?.takeIf { it.isNotBlank() }
    },
    playthrough = playthroughName(LocalContext.current, slot.channelName, slot.channelDisplay, slot.versionName),
    state = when (summarizeGameSaves(listOf(slot)).state) {
        GameSaveState.SYNCED -> stringResource(R.string.savesync_pane_fact_synced)
        GameSaveState.WAITING_UPLOAD -> stringResource(R.string.savesync_pane_fact_waiting)
        GameSaveState.SERVER_NEWER -> stringResource(R.string.savesync_pane_fact_server_newer)
        GameSaveState.CONFLICT, GameSaveState.NONE -> null
    },
    current = current
)

@Composable
private fun conflictEntries(row: AttentionRow, action: AttentionAction): List<PaneEntry> {
    val playthrough = playthroughName(LocalContext.current, row.channelName, row.channelDisplay, row.versionName)
    val kept = stringResource(R.string.savesync_pane_fact_kept)
    val keepsLocal = action == AttentionAction.KEEP_LOCAL
    val keepsServer = action == AttentionAction.KEEP_SERVER
    val local = paneEntry(
        key = "conflict:${row.conflictId}:local",
        time = row.localTime,
        device = stringResource(R.string.savesync_pane_fact_this_device),
        playthrough = playthrough,
        state = kept.takeIf { keepsLocal },
        current = keepsLocal
    )
    val server = paneEntry(
        key = "conflict:${row.conflictId}:server",
        time = row.serverTime,
        device = row.serverDeviceName ?: stringResource(R.string.savesync_conflict_side_server),
        playthrough = playthrough,
        state = kept.takeIf { keepsServer },
        current = keepsServer
    )
    return if (row.isLocalNewer) listOf(local, server) else listOf(server, local)
}

@Composable
private fun SaveDetailPane(
    row: SaveSyncRow?,
    attentionAction: AttentionAction,
    detail: SaveDetailUi,
    onSelectPlaythrough: (Int) -> Unit,
    modifier: Modifier = Modifier,
    framed: Boolean = true
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val heading = when (row) {
        is GameSaveRow -> row.title to row.platformDisplayName
        is AttentionRow -> row.title to row.platformDisplayName
        is InProgressRow -> row.title to row.platformDisplayName
        OtherDevicesRow, ScanRow, null -> null
    }
    if (heading == null) {
        Spacer(modifier = modifier)
        return
    }
    val (title, platformSlug) = heading
    val platform = remember(platformSlug) { PlatformDefinitions.getBySlug(platformSlug)?.name }
    val playthrough = (row as? GameSaveRow)?.slots?.getOrNull(detail.playthroughIndex)
    val entries = when (row) {
        is GameSaveRow -> when {
            playthrough == null -> emptyList()
            detail.history.isEmpty() -> listOf(slotEntry(playthrough, current = true))
            else -> detail.history.mapIndexed { index, entry -> historyEntry(entry, current = index == 0) }
        }
        is AttentionRow -> conflictEntries(row, attentionAction)
        else -> emptyList()
    }
    Column(
        modifier = modifier
            .then(if (framed) Modifier.background(pageCardFill(), RoundedCornerShape(Dimens.radiusContainer)) else Modifier)
            .padding(if (framed) Dimens.spacingLg else 0.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            if (platform != null) RowFact(platform)
            GameTitle(title = title, titleStyle = type.sectionTitle, titleColor = theme.textPrimary, maxLines = 2)
        }
        if (row is GameSaveRow && hasPlaythroughChoice(row)) {
            val context = LocalContext.current
            SegmentedPreference(
                title = stringResource(R.string.savesync_detail_playthrough),
                options = remember(row.slots, context) {
                    row.slots.map { playthroughName(context, it.channelName, it.channelDisplay, it.versionName) }
                },
                selectedIndex = detail.playthroughIndex,
                isFocused = detail.playthroughFocused,
                onSelect = onSelectPlaythrough,
                alwaysStacked = true,
                pickerRequestToken = detail.pickerRequest,
                host = EnumHost.Narrow
            )
        }
        val historyState = rememberLazyListState()
        val reduced = reducedMotion()
        LaunchedEffect(row?.key, detail.playthroughIndex) { historyState.scrollToItem(0) }
        LaunchedEffect(detail.focusedEntry) {
            detail.focusedEntry?.let { historyState.animateScrollToItemCentered(it, reduced) }
        }
        LazyColumn(
            state = historyState,
            modifier = Modifier.weight(1f, fill = false).scrollEdgeFade(historyState)
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                PaneNode(index = index, count = entries.size, entry = entry, focused = row is GameSaveRow && detail.focusedEntry == index)
            }
        }
        if (row is InProgressRow) RowLine(row.statusLabel)
    }
}

@Composable
private fun PaneNode(index: Int, count: Int, entry: PaneEntry, focused: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clipToBounds()
            .padding(horizontal = Dimens.spacingXs, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SaveHistoryNode(lines = saveHistoryNodeLines(index, count), current = entry.current)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = type.body,
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.facts.isNotEmpty()) {
                Text(
                    text = joined(entry.facts),
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        entry.status?.let { status ->
            Icon(
                imageVector = status.icon,
                contentDescription = stringResource(status.label),
                tint = status.tint(theme),
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
    }
}

@Composable
private fun GameCover(coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val model = rememberFileImageModel(coverPath)
    Box(
        modifier = Modifier
            .width(COVER_WIDTH)
            .aspectRatio(LocalBoxArtStyle.current.aspectRatio).nativeCover(coverPath)
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken),
        contentAlignment = Alignment.Center
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.CloudSync,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
    }
}
