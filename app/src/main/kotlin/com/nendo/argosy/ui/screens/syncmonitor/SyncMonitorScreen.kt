package com.nendo.argosy.ui.screens.syncmonitor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Sync
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.PlatformSyncState
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.groupedStringResource
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.HeaderActionButton
import com.nendo.argosy.ui.primitives.HeaderActionsRow
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.rememberTitleWidth
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatRelativeTime

private const val DISABLED_HEADER_KEY = "disabled-header"
private const val ENABLED_HEADER_KEY = "enabled-header"
private const val LIST_WEIGHT = 0.6f
private const val PANE_WEIGHT = 0.4f
private val PANE_MIN_WIDTH = DimensionTokens.Layout.saveOverviewPaneMinWidth.dp
private val ROW_TRAILING_MAX_WIDTH = ComponentDefaults.RowFrame.valueMaxWidthDp.dp

@Composable
fun SyncMonitorScreen(
    onBack: () -> Unit,
    onDrawerToggle: () -> Unit,
    viewModel: SyncMonitorViewModel = hiltViewModel()
) {
    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack) { viewModel.createInputHandler(onBack = onBack) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SYNC_MONITOR)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SYNC_MONITOR)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val reduced = reducedMotion()

    LaunchedEffect(uiState.focusedListIndex, uiState.isHeaderFocused, uiState.rows.size) {
        if (!uiState.hasRows) return@LaunchedEffect
        if (uiState.isHeaderFocused) {
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        } else {
            listState.animateScrollToItemCentered(uiState.focusedListIndex, reduced)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(Dimens.spacingLg)) {
        SyncMonitorHeader(state = uiState, onBack = onBack, onSyncAll = viewModel::syncAll)

        Spacer(Modifier.height(Dimens.spacingMd))

        if (!uiState.hasRows) {
            SyncMonitorEmpty(isConnected = uiState.isConnected)
        } else BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val showsPane = maxWidth >= PANE_MIN_WIDTH
            LaunchedEffect(showsPane) { viewModel.setPaneVisible(showsPane) }
            val actOnRow: (Int) -> Unit = { index ->
                viewModel.focusRow(index)
                if (showsPane) viewModel.activateFocusedRow() else viewModel.openDetail()
            }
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
                    if (uiState.enabledRows.isNotEmpty()) {
                        item(key = ENABLED_HEADER_KEY) {
                            GroupHeader(
                                title = stringResource(
                                    R.string.syncmonitor_group_counted,
                                    stringResource(
                                        if (uiState.isSettled) R.string.syncmonitor_group_synced
                                        else R.string.syncmonitor_group_platforms
                                    ),
                                    uiState.enabledRows.size
                                ),
                                modifier = Modifier.padding(bottom = Dimens.spacingXs),
                                ruled = true
                            )
                        }
                    }
                    itemsIndexed(uiState.enabledRows, key = { _, row -> row.platformId }) { index, row ->
                        PlatformRow(
                            row = row,
                            isSyncing = uiState.isSyncing,
                            focused = !uiState.isHeaderFocused && index == uiState.focusedIndex,
                            onFocus = { viewModel.focusRow(index) },
                            onAct = { actOnRow(index) }
                        )
                    }

                    if (uiState.disabledRows.isNotEmpty()) {
                        item(key = DISABLED_HEADER_KEY) {
                            GroupHeader(
                                title = stringResource(
                                    R.string.syncmonitor_group_counted,
                                    stringResource(R.string.syncmonitor_group_disabled),
                                    uiState.disabledRows.size
                                ),
                                modifier = Modifier.padding(top = Dimens.spacingMd, bottom = Dimens.spacingXs),
                                ruled = true,
                                dimmed = true
                            )
                        }
                        itemsIndexed(uiState.disabledRows, key = { _, row -> row.platformId }) { index, row ->
                            val rowIndex = uiState.enabledRows.size + index
                            PlatformRow(
                                row = row,
                                isSyncing = uiState.isSyncing,
                                focused = !uiState.isHeaderFocused && rowIndex == uiState.focusedIndex,
                                onFocus = { viewModel.focusRow(rowIndex) },
                                onAct = { actOnRow(rowIndex) }
                            )
                        }
                    }
                }
                val paneRow = uiState.focusedRow.takeIf { showsPane && !uiState.isHeaderFocused }
                if (paneRow != null) {
                    PlatformPane(
                        row = paneRow,
                        state = uiState,
                        onAct = viewModel::activateFocusedRow,
                        modifier = Modifier.weight(PANE_WEIGHT)
                    )
                } else if (showsPane) {
                    Spacer(modifier = Modifier.weight(PANE_WEIGHT))
                }
            }
        }
    }

    val detailRow = uiState.detailRow
    ModalInputEffect(active = detailRow != null, handler = viewModel.detailInputHandler)
    if (detailRow != null) {
        PlatformDetailModal(
            row = detailRow,
            state = uiState,
            onClose = viewModel::closeDetail,
            onAct = { viewModel.actOnDetailRow() }
        )
    }
}

@Composable
private fun PlatformPane(
    row: SyncMonitorRow,
    state: SyncMonitorUiState,
    onAct: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = modifier
            .background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusContainer))
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            PlatformIcon(slug = row.slug, size = Dimens.iconXl, dimmed = !row.syncEnabled)
            Text(
                text = row.name,
                style = LocalArgosyType.current.sectionTitle,
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        PlatformDetailBody(row = row, state = state)
        if (syncMonitorRowOffersAction(row)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ActionButton(
                    label = detailActionLabel(row),
                    onClick = onAct,
                    enabled = state.canActOn(row),
                    glyph = InputButton.A,
                    icon = Icons.Default.Sync,
                    raised = true
                )
            }
        }
    }
}

@Composable
private fun PlatformDetailModal(
    row: SyncMonitorRow,
    state: SyncMonitorUiState,
    onClose: () -> Unit,
    onAct: () -> Unit
) {
    val acts = syncMonitorRowOffersAction(row)
    Modal(
        title = row.name,
        onDismiss = onClose,
        actions = {
            ActionButton(
                label = stringResource(R.string.syncmonitor_detail_close),
                onClick = onClose,
                focused = !acts || state.detailFocus == SyncDetailButton.CLOSE,
                glyph = InputButton.B,
                icon = Icons.Default.Close
            )
            if (acts) {
                ActionButton(
                    label = detailActionLabel(row),
                    onClick = onAct,
                    focused = state.detailFocus == SyncDetailButton.ACT,
                    enabled = state.canActOn(row),
                    glyph = InputButton.A,
                    icon = Icons.Default.Sync
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            PlatformDetailBody(row = row, state = state)
        }
    }
}

@Composable
private fun detailActionLabel(row: SyncMonitorRow): String = stringResource(
    if (row.syncEnabled) R.string.syncmonitor_action_sync_now else R.string.syncmonitor_action_enable
)

@Composable
private fun ColumnScope.PlatformDetailBody(row: SyncMonitorRow, state: SyncMonitorUiState) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val syncing = row.syncEnabled && row.state == PlatformSyncState.SYNCING
    if (syncing && row.gamesTotal > 0) {
        Text(
            text = groupedStringResource(R.string.syncmonitor_state_syncing_of, row.gamesDone, row.gamesTotal),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        PaneStat(stringResource(R.string.syncmonitor_pane_games), row.games, Modifier.weight(1f))
        PaneStat(stringResource(R.string.syncmonitor_pane_on_device), row.downloaded, Modifier.weight(1f))
        PaneStat(stringResource(R.string.syncmonitor_pane_with_saves), row.withSaves, Modifier.weight(1f))
    }
    if (row.syncEnabled && row.state == PlatformSyncState.DONE) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.syncmonitor_pane_added),
                style = type.body,
                color = theme.textSecondary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.syncmonitor_pane_added_value, row.added),
                style = type.body,
                color = theme.textPrimary
            )
        }
    }
    if (row.syncEnabled && row.state == PlatformSyncState.FAILED) {
        Text(
            text = row.error ?: stringResource(R.string.syncmonitor_state_failed),
            style = type.body,
            color = theme.statusCritical
        )
    }
    if (state.isSyncing) {
        Text(
            text = stringResource(R.string.syncmonitor_pane_background),
            style = type.body,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun PaneStat(label: String, value: Int, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = modifier
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha),
                RoundedCornerShape(Dimens.radiusControl)
            )
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Text(
            text = label,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.syncmonitor_pane_count, value),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun PlatformIcon(slug: String, size: Dp, dimmed: Boolean) {
    val context = LocalContext.current
    val iconUri = remember(slug) { PlatformIconAssets.resolveAssetUri(context, slug) }
    if (iconUri != null) {
        AsyncImage(
            model = iconUri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .alpha(if (dimmed) ColorTokens.Text.disabledAlpha else 1f)
        )
    } else {
        Spacer(Modifier.size(size))
    }
}

@Composable
private fun SyncMonitorEmpty(isConnected: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(
                if (isConnected) R.string.syncmonitor_empty_idle else R.string.syncmonitor_empty_disconnected
            ),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary
        )
    }
}

@Composable
private fun SyncMonitorHeader(
    state: SyncMonitorUiState,
    onBack: () -> Unit,
    onSyncAll: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val verdict = syncMonitorVerdict(state)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.syncmonitor_footer_back),
                onClick = onBack
            )
            val title = stringResource(R.string.syncmonitor_title)
            HeaderActionsRow(
                titleWidth = rememberTitleWidth(title),
                gap = Dimens.spacingMd,
                modifier = Modifier.weight(1f),
                actions = { labelled ->
                    HeaderActionButton(
                        label = stringResource(R.string.syncmonitor_action_sync_everything),
                        icon = Icons.Default.Sync,
                        labelled = labelled,
                        onClick = onSyncAll,
                        focused = state.isHeaderFocused,
                        enabled = state.canSyncAll,
                        glyph = InputButton.Y,
                        raised = true
                    )
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                    Text(
                        text = title,
                        style = type.screenTitle,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    VerdictLine(state, verdict)
                }
            }
        }
        if (state.isSyncing) {
            Spacer(Modifier.height(Dimens.spacingSm))
            if (state.enabledRows.any { it.gamesTotal > 0 }) {
                InterpolatedProgressBar(
                    target = state.passFraction,
                    style = ProgressBarStyle.Active,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                ArgosyProgressBar(
                    progress = null,
                    style = ProgressBarStyle.Working,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun VerdictLine(state: SyncMonitorUiState, verdict: SyncMonitorVerdict) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        VerdictIcon(verdict)
        Text(
            text = verdictWord(state, verdict),
            style = type.row,
            color = if (verdict == SyncMonitorVerdict.FAILED) theme.statusCritical else theme.textPrimary,
            maxLines = 1
        )
        Text(
            text = verdictFact(state, verdict),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun VerdictIcon(verdict: SyncMonitorVerdict) {
    val theme = LocalArgosyTheme.current
    when (verdict) {
        SyncMonitorVerdict.SYNCING -> StateIcon(Icons.Default.Sync, theme.progressColor, Dimens.iconMd, turning = true)
        SyncMonitorVerdict.FAILED -> StateIcon(Icons.Default.ErrorOutline, theme.statusCritical, Dimens.iconMd)
        SyncMonitorVerdict.UP_TO_DATE -> StateIcon(Icons.Default.CheckCircle, theme.statusGood, Dimens.iconMd)
        SyncMonitorVerdict.DISCONNECTED, SyncMonitorVerdict.WAITING, SyncMonitorVerdict.NEVER -> Unit
    }
}

@Composable
private fun verdictWord(state: SyncMonitorUiState, verdict: SyncMonitorVerdict): String = when (verdict) {
    SyncMonitorVerdict.SYNCING -> stringResource(R.string.syncmonitor_verdict_syncing_word)
    SyncMonitorVerdict.FAILED -> stringResource(R.string.syncmonitor_finished_with_failures, state.failedCount)
    SyncMonitorVerdict.DISCONNECTED -> stringResource(R.string.syncmonitor_not_connected)
    SyncMonitorVerdict.WAITING -> stringResource(R.string.syncmonitor_verdict_waiting)
    SyncMonitorVerdict.NEVER -> stringResource(R.string.syncmonitor_never_synced)
    SyncMonitorVerdict.UP_TO_DATE -> stringResource(R.string.syncmonitor_verdict_up_to_date)
}

@Composable
private fun verdictFact(state: SyncMonitorUiState, verdict: SyncMonitorVerdict): String {
    val platforms = state.enabledRows.size
    val games = state.enabledRows.sumOf { it.games }
    val lastSyncedAt = state.lastSyncedAt
    return when {
        verdict == SyncMonitorVerdict.SYNCING -> {
            val active = state.rows.getOrNull(state.activeIndex)?.name
            when {
                active != null && state.countsPlatforms -> stringResource(
                    R.string.syncmonitor_header_progress,
                    active,
                    state.platformsDone,
                    platforms
                )
                active != null -> active
                else -> stringResource(R.string.syncmonitor_progress_starting)
            }
        }
        verdict == SyncMonitorVerdict.UP_TO_DATE && lastSyncedAt != null -> stringResource(
            R.string.syncmonitor_header_facts_synced,
            formatRelativeTime(LocalContext.current, lastSyncedAt),
            games,
            platforms
        )
        else -> stringResource(R.string.syncmonitor_header_facts, games, platforms)
    }
}

@Composable
private fun PlatformRow(
    row: SyncMonitorRow,
    isSyncing: Boolean,
    focused: Boolean,
    onFocus: () -> Unit,
    onAct: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val failed = row.syncEnabled && row.state == PlatformSyncState.FAILED
    val syncing = row.syncEnabled && row.state == PlatformSyncState.SYNCING
    val waiting = row.syncEnabled && row.state == PlatformSyncState.QUEUED

    val ownProgress: @Composable ColumnScope.() -> Unit = {
        Spacer(Modifier.height(Dimens.spacingXs))
        InterpolatedProgressBar(
            target = if (row.gamesTotal > 0) row.gamesDone.toFloat() / row.gamesTotal else 0f,
            style = ProgressBarStyle.Active,
            modifier = Modifier.fillMaxWidth()
        )
    }

    ArgosyRow(
        focused = focused,
        restFill = true,
        minHeight = Dimens.menuRowHeightLg,
        onClick = if (focused) onAct else onFocus,
        below = if (syncing) ownProgress else null
    ) {
        PlatformIcon(slug = row.slug, size = Dimens.iconLg, dimmed = !row.syncEnabled)

        Text(
            text = row.name,
            style = type.row,
            color = when {
                !row.syncEnabled -> theme.textDisabled
                waiting && !focused -> theme.textSecondary
                else -> rowLabelColor(focused)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (syncMonitorRowShowsStateIcon(row, isSyncing)) RowStateIcon(row.state)

        if (syncMonitorRowFinishedInRun(row, isSyncing)) {
            Text(
                text = stringResource(R.string.syncmonitor_row_done),
                style = type.body,
                color = theme.statusGood,
                maxLines = 1
            )
        }

        Text(
            text = rowLine(row),
            style = type.body,
            color = when {
                !row.syncEnabled -> theme.textDisabled
                failed -> theme.statusCritical
                waiting -> theme.textFaint
                focused -> theme.textPrimary
                else -> theme.textSecondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = ROW_TRAILING_MAX_WIDTH)
        )
    }
}

@Composable
private fun rowLine(row: SyncMonitorRow): String = when (syncMonitorRowLine(row)) {
    SyncMonitorRowLine.GAMES -> groupedPluralResource(R.plurals.syncmonitor_row_games, row.games, row.games)
    SyncMonitorRowLine.GAMES_WITH_NEW ->
        groupedPluralResource(R.plurals.syncmonitor_row_games_new, row.games, row.games, row.added)
    SyncMonitorRowLine.WAITING -> stringResource(R.string.syncmonitor_state_waiting)
    SyncMonitorRowLine.PROGRESS -> stringResource(R.string.syncmonitor_row_progress, row.gamesDone, row.gamesTotal)
    SyncMonitorRowLine.STARTING -> stringResource(R.string.syncmonitor_progress_starting)
    SyncMonitorRowLine.FAILED -> row.error ?: stringResource(R.string.syncmonitor_state_failed)
}

@Composable
private fun RowStateIcon(state: PlatformSyncState) {
    val theme = LocalArgosyTheme.current
    val icon = when (state) {
        PlatformSyncState.IDLE -> return
        PlatformSyncState.QUEUED -> Icons.Default.MoreHoriz
        PlatformSyncState.SYNCING -> Icons.Default.Sync
        PlatformSyncState.DONE, PlatformSyncState.ALREADY_SYNCED -> Icons.Default.CheckCircle
        PlatformSyncState.FAILED -> Icons.Default.ErrorOutline
    }
    val tint: Color = when (state) {
        PlatformSyncState.SYNCING -> theme.progressColor
        PlatformSyncState.DONE, PlatformSyncState.ALREADY_SYNCED -> theme.statusGood
        PlatformSyncState.FAILED -> theme.statusCritical
        else -> theme.textSecondary
    }
    StateIcon(icon, tint, Dimens.iconSm, turning = state == PlatformSyncState.SYNCING)
}

@Composable
private fun StateIcon(icon: ImageVector, tint: Color, size: Dp, turning: Boolean = false) {
    val turns = turning && !reducedMotion()
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .size(size)
            .then(if (turns) Modifier.rotate(turningAngle()) else Modifier)
    )
}

@Composable
private fun turningAngle(): Float {
    val transition = rememberInfiniteTransition(label = "sync-row-turn")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.spinMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync-row-angle"
    )
    return angle
}

@Composable
private fun InterpolatedProgressBar(
    target: Float,
    style: ProgressBarStyle,
    modifier: Modifier = Modifier
) {
    val animatable = remember { Animatable(target) }
    LaunchedEffect(target) {
        animatable.animateTo(targetValue = target, animationSpec = MotionTokens.Spring.focusReduced)
    }
    ArgosyProgressBar(progress = animatable.value, style = style, modifier = modifier)
}
