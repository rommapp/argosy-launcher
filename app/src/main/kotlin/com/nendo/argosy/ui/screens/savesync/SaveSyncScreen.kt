package com.nendo.argosy.ui.screens.savesync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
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
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowChevronDirection
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowIconTint
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusInfo
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusRow
import com.nendo.argosy.ui.screens.gamedetail.components.mapSaveSyncStatus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatRelativeTimeVerbose
import java.time.Instant

private const val THIS_DEVICE_KEY = "this"
private const val WEB_DEVICE_KEY = "web"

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
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val focusedListIndex = uiState.focusedListIndex

    LaunchedEffect(
        focusedListIndex,
        uiState.attentionRows.size,
        uiState.inProgressRows.size,
        uiState.gameRows.size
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
            onBack = onBack,
            onScan = viewModel::forceSaveCheck,
            onDismissResult = viewModel::dismissForceCheckStatus
        )
        DevicesGroup(
            state = uiState,
            focused = focusedKey == OtherDevicesRow.key,
            onOpen = viewModel::toggleOtherDevices
        )
        uiState.accessNotice?.let { notice -> AccessNotice(notice) }
        Spacer(modifier = Modifier.height(Dimens.spacingSm))

        if (uiState.isEmpty && !uiState.isLoading) {
            EmptyState(isConnected = uiState.deviceCard.isConnected)
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = withNavBarClearance(Dimens.spacingLg)),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                if (uiState.attentionRows.isNotEmpty()) {
                    item(key = "header:attention") {
                        SectionHeader(stringResource(R.string.savesync_section_attention))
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
                        SectionHeader(stringResource(R.string.savesync_section_in_progress))
                    }
                    itemsIndexed(uiState.inProgressRows, key = { _, row -> row.key }) { _, row ->
                        InProgressRowItem(row = row, isFocused = row.key == focusedKey)
                    }
                }

                if (uiState.gameRows.isNotEmpty()) {
                    item(key = "header:games") {
                        SectionHeader(stringResource(R.string.savesync_section_games))
                    }
                    itemsIndexed(uiState.gameRows, key = { _, row -> row.key }) { _, row ->
                        GameSaveRowItem(
                            row = row,
                            isFocused = row.key == focusedKey,
                            onClick = { viewModel.tapGameRow(row, onNavigateToGame) }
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
private fun SectionHeader(title: String) {
    GroupHeader(
        title = title,
        modifier = Modifier.padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs),
        ruled = true
    )
}

@Composable
private fun SaveSyncHeader(
    state: SaveSyncUiState,
    forceCheck: ForceSaveCheckUiState,
    scanFocused: Boolean,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onDismissResult: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val running = forceCheck is ForceSaveCheckUiState.Running
    val hasResult = forceCheck is ForceSaveCheckUiState.Complete || forceCheck is ForceSaveCheckUiState.Failed
    val verdictColor = when {
        forceCheck is ForceSaveCheckUiState.Failed -> theme.statusCritical
        forceCheck != ForceSaveCheckUiState.Idle -> theme.textSecondary
        state.verdict == SaveSyncVerdict.CONFLICTS -> theme.statusWarning
        else -> theme.textSecondary
    }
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.savesync_screen_title),
                style = type.screenTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = verdictText(state, forceCheck),
                style = type.body,
                color = verdictColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (hasResult) Modifier.clickableNoFocus(onClick = onDismissResult) else Modifier
            )
        }
        if (state.scanRow != null) {
            ActionButton(
                label = stringResource(R.string.savesync_action_scan),
                onClick = onScan,
                focused = scanFocused,
                enabled = !running,
                glyph = InputButton.Y,
                icon = Icons.Default.CloudSync
            )
        }
    }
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
        SaveSyncVerdict.CONFLICTS -> stringResource(R.string.savesync_verdict_conflicts, state.attentionRows.size)
        SaveSyncVerdict.SYNCING -> stringResource(R.string.savesync_verdict_syncing)
        SaveSyncVerdict.LOADING -> ""
        SaveSyncVerdict.UP_TO_DATE -> stringResource(R.string.savesync_verdict_up_to_date)
    }
}

@Composable
private fun DevicesGroup(state: SaveSyncUiState, focused: Boolean, onOpen: () -> Unit) {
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
    var line = ""
    parts.forEach { part ->
        line = if (line.isEmpty()) part else stringResource(R.string.savesync_devices_joined, line, part)
    }
    val openable = state.devicesRow != null
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    ArgosyRow(focused = focused && openable, onClick = if (openable) onOpen else null) {
        Icon(
            painter = state.deviceCard.kind.icon,
            contentDescription = null,
            tint = rowIconTint(focused && openable),
            modifier = Modifier.size(Dimens.iconMd)
        )
        Text(
            text = line,
            style = LocalArgosyType.current.body,
            color = rowLabelColor(focused && openable),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (openable) RowChevron(focused = focused, direction = RowChevronDirection.Down)
    }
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
                    kindIcon = { tint -> DeviceKindIcon(thisDevice.kind.icon, tint) },
                    focused = focusedIndex == 0
                )
            }
            itemsIndexed(others, key = { _, device -> device.deviceId ?: WEB_DEVICE_KEY }) { index, device ->
                DeviceRow(
                    name = device.deviceName,
                    detail = device.latestSyncAt?.let { formatRelativeTimeVerbose(context, it) },
                    saveCount = device.saveCount,
                    kindIcon = { tint -> DeviceKindIcon(device.kind.icon, tint) },
                    focused = focusedIndex == index + 1
                )
            }
        }
    }
}

@Composable
private fun DeviceKindIcon(painter: androidx.compose.ui.graphics.painter.Painter, tint: Color) {
    Icon(painter = painter, contentDescription = null, tint = tint, modifier = Modifier.size(Dimens.iconMd))
}

@Composable
private fun DeviceRow(
    name: String,
    detail: String?,
    saveCount: Int,
    kindIcon: @Composable (Color) -> Unit,
    focused: Boolean
) {
    ArgosyRow(focused = focused, minHeight = Dimens.menuRowHeightLg) {
        kindIcon(rowIconTint(focused))
        RowText(
            label = name,
            supporting = detail,
            focused = focused,
            labelMaxLines = 1,
            supportingMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.savesync_device_saves, saveCount),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun AccessNotice(notice: SaveAccessNoticeUi) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(focused = false, minHeight = Dimens.menuRowHeightLg) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = theme.statusWarning,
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
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
}

@Composable
private fun AttentionRowItem(
    row: AttentionRow,
    isFocused: Boolean,
    selectedAction: AttentionAction,
    onActionClick: (AttentionAction) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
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
    ArgosyRow(focused = isFocused, minHeight = Dimens.menuRowHeightLg, below = choices) {
        CoverThumbnail(coverPath = row.coverPath)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = theme.statusWarning,
                    modifier = Modifier.size(Dimens.iconSm)
                )
                Text(
                    text = row.title,
                    style = type.row,
                    color = rowLabelColor(isFocused),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = row.channelDisplay,
                style = type.caption,
                color = theme.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            ConflictSide(
                icon = Icons.Default.PhoneAndroid,
                label = stringResource(R.string.savesync_conflict_side_local),
                time = row.localTime,
                device = stringResource(R.string.savesync_conflict_device_this),
                isNewer = row.isLocalNewer
            )
            ConflictSide(
                icon = Icons.Default.Cloud,
                label = stringResource(R.string.savesync_conflict_side_server),
                time = row.serverTime,
                device = row.serverDeviceName ?: stringResource(R.string.savesync_conflict_device_other),
                isNewer = !row.isLocalNewer
            )
        }
    }
}

@Composable
private fun ConflictSide(
    icon: ImageVector,
    label: String,
    time: Instant?,
    device: String,
    isNewer: Boolean
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val timeText = time?.let { formatRelativeTimeVerbose(LocalContext.current, it) }
        ?: stringResource(R.string.savesync_conflict_time_unknown)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(
            text = stringResource(R.string.savesync_conflict_side_summary, label, timeText, device),
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (isNewer) {
            Text(
                text = stringResource(R.string.savesync_conflict_newer_badge),
                style = type.caption,
                color = theme.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InProgressRowItem(row: InProgressRow, isFocused: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val progress: @Composable ColumnScope.() -> Unit = {
        Spacer(modifier = Modifier.height(Dimens.spacingXs))
        ArgosyProgressBar(progress = row.progress.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
    }
    ArgosyRow(
        focused = isFocused,
        minHeight = Dimens.menuRowHeightLg,
        below = if (row.progress > 0f) progress else null
    ) {
        CoverThumbnail(coverPath = row.coverPath)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = type.row,
                color = rowLabelColor(isFocused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                Icon(
                    imageVector = if (row.direction == SyncDirection.UPLOAD) {
                        Icons.Default.ArrowUpward
                    } else {
                        Icons.Default.ArrowDownward
                    },
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(Dimens.iconSm)
                )
                Text(text = row.statusLabel, style = type.body, color = theme.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GameSaveRowItem(row: GameSaveRow, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    ArgosyRow(focused = isFocused, minHeight = Dimens.menuRowHeightLg, onClick = onClick) {
        CoverThumbnail(coverPath = row.coverPath)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Text(
                    text = row.title,
                    style = type.row,
                    color = rowLabelColor(isFocused),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (row.isJustSynced) {
                    Text(
                        text = stringResource(R.string.savesync_game_pill_just_synced),
                        style = type.caption,
                        color = theme.statusGood,
                        maxLines = 1
                    )
                }
            }
            row.slots.forEach { slot -> SaveSlotLines(slot) }
        }
    }
}

@Composable
private fun SaveSlotLines(slot: SaveSlotEntry) {
    val savedAt = slot.savedAt
    SaveStatusRow(
        status = SaveStatusInfo(
            status = mapSaveSyncStatus(slot.syncStatus),
            channelName = slot.channelDisplay,
            activeSaveTimestamp = savedAt?.toEpochMilli(),
            lastSyncTime = savedAt
        )
    )
    val deviceText = when {
        slot.isLastSyncThisDevice ->
            stringResource(R.string.savesync_game_last_write_this_device)
        slot.lastSyncDeviceName != null ->
            stringResource(R.string.savesync_game_last_write_device, slot.lastSyncDeviceName)
        else -> stringResource(R.string.savesync_game_last_write_unknown)
    }
    val lastWriteText = savedAt?.let {
        stringResource(
            R.string.savesync_game_last_write_time,
            deviceText,
            formatRelativeTimeVerbose(LocalContext.current, it)
        )
    } ?: deviceText
    Text(
        text = lastWriteText,
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textFaint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun CoverThumbnail(coverPath: String?) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val model = rememberFileImageModel(coverPath)
    Box(
        modifier = Modifier.size(Dimens.saveSyncRowCover).clip(shape),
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
                modifier = Modifier.size(Dimens.iconMd)
            )
        }
    }
}
