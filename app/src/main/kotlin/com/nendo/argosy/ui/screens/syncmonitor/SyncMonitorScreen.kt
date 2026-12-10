package com.nendo.argosy.ui.screens.syncmonitor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.util.scrollEdgeFade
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.PlatformSyncState
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.PlatformIconAssets
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatRelativeTime

private const val DISABLED_HEADER_KEY = "disabled-header"
private const val ENABLED_HEADER_KEY = "enabled-header"
private const val LIST_WEIGHT = 0.6f
private const val PANE_WEIGHT = 0.4f
private val PANE_MIN_WIDTH = DimensionTokens.Layout.saveOverviewPaneMinWidth.dp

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
                        focused = !uiState.isHeaderFocused && index == uiState.focusedIndex,
                        canAct = uiState.canSyncRow(row),
                        onFocus = { viewModel.focusRow(index) },
                        onAct = {
                            viewModel.focusRow(index)
                            viewModel.activateFocusedRow()
                        }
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
                            focused = !uiState.isHeaderFocused && rowIndex == uiState.focusedIndex,
                            canAct = true,
                            onFocus = { viewModel.focusRow(rowIndex) },
                            onAct = {
                                viewModel.focusRow(rowIndex)
                                viewModel.activateFocusedRow()
                            }
                        )
                    }
                }
            }
            val paneRow = uiState.focusedRow.takeIf { showsPane && !uiState.isHeaderFocused }
            if (paneRow != null) {
                PlatformPane(row = paneRow, modifier = Modifier.weight(PANE_WEIGHT))
            } else if (showsPane) {
                Spacer(modifier = Modifier.weight(PANE_WEIGHT))
            }
            }
        }
    }
}

@Composable
private fun PlatformPane(row: SyncMonitorRow, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = modifier
            .background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusContainer))
            .padding(Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = row.name,
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        PaneFact(stringResource(R.string.syncmonitor_pane_games), row.games)
        PaneFact(stringResource(R.string.syncmonitor_pane_on_device), row.downloaded)
        PaneFact(stringResource(R.string.syncmonitor_pane_with_saves), row.withSaves)
        if (row.state == PlatformSyncState.DONE) {
            PaneFact(stringResource(R.string.syncmonitor_pane_added), row.added)
        }
    }
}

@Composable
private fun PaneFact(label: String, value: Int) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = type.body, color = theme.textSecondary, modifier = Modifier.weight(1f))
        Text(text = value.toString(), style = type.fact, color = theme.textPrimary)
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.syncmonitor_title),
                    style = type.screenTitle,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = verdict(state),
                    style = type.body,
                    color = if (!state.isSyncing && state.failedCount > 0) theme.statusCritical else theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ActionButton(
                label = stringResource(R.string.syncmonitor_action_sync_everything),
                onClick = onSyncAll,
                focused = state.isHeaderFocused,
                enabled = state.canSyncAll,
                glyph = InputButton.Y,
                icon = Icons.Default.Sync
            )
        }
        Spacer(Modifier.height(Dimens.spacingXs))
        Text(
            text = stringResource(
                R.string.syncmonitor_library_summary,
                state.rows.size,
                state.totalGames,
                state.totalDownloaded
            ),
            style = type.fact,
            color = theme.textFaint
        )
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
private fun verdict(state: SyncMonitorUiState): String = when {
    state.isSyncing ->
        state.rows.getOrNull(state.activeIndex)?.name
            ?.let { stringResource(R.string.syncmonitor_verdict_syncing, it) }
            ?: stringResource(R.string.syncmonitor_progress_starting)
    state.failedCount > 0 ->
        stringResource(R.string.syncmonitor_finished_with_failures, state.failedCount)
    !state.isConnected -> stringResource(R.string.syncmonitor_not_connected)
    state.lastSyncedAt != null -> stringResource(
        R.string.syncmonitor_last_synced,
        formatRelativeTime(LocalContext.current, state.lastSyncedAt)
    )
    else -> stringResource(R.string.syncmonitor_never_synced)
}

@Composable
private fun PlatformRow(
    row: SyncMonitorRow,
    focused: Boolean,
    canAct: Boolean,
    onFocus: () -> Unit,
    onAct: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    val iconUri = remember(row.slug) { PlatformIconAssets.resolveAssetUri(context, row.slug) }
    val failed = row.syncEnabled && row.state == PlatformSyncState.FAILED
    val syncing = row.syncEnabled && row.state == PlatformSyncState.SYNCING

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
        minHeight = Dimens.menuRowHeightLg,
        onClick = if (focused) onAct else onFocus,
        below = if (syncing) ownProgress else null
    ) {
        if (iconUri != null) {
            AsyncImage(
                model = iconUri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(Dimens.iconLg)
                    .alpha(if (row.syncEnabled) 1f else ColorTokens.Text.disabledAlpha)
            )
        } else {
            Spacer(Modifier.size(Dimens.iconLg))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.name,
                style = type.row,
                color = if (row.syncEnabled) rowLabelColor(focused) else theme.textDisabled,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = rowLine(row),
                style = type.body,
                color = when {
                    !row.syncEnabled -> theme.textDisabled
                    failed -> theme.statusCritical
                    else -> theme.textSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (row.syncEnabled) RowStateIcon(row.state)

        if (focused && canAct) {
            Row(
                modifier = Modifier.clickableNoFocus(onClick = onAct),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                InputGlyph(button = InputButton.A)
                Text(
                    text = stringResource(
                        if (row.syncEnabled) R.string.syncmonitor_action_sync else R.string.syncmonitor_action_enable
                    ),
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun rowLine(row: SyncMonitorRow): String = when (syncMonitorRowLine(row)) {
    SyncMonitorRowLine.GAMES -> stringResource(R.string.syncmonitor_row_games, row.games)
    SyncMonitorRowLine.GAMES_WITH_NEW -> stringResource(R.string.syncmonitor_row_games_new, row.games, row.added)
    SyncMonitorRowLine.WAITING -> stringResource(R.string.syncmonitor_state_waiting)
    SyncMonitorRowLine.PROGRESS -> stringResource(R.string.syncmonitor_state_syncing_of, row.gamesDone, row.gamesTotal)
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
    val turning = state == PlatformSyncState.SYNCING && !reducedMotion()
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .size(Dimens.iconSm)
            .then(if (turning) Modifier.rotate(turningAngle()) else Modifier)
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
