package com.nendo.argosy.ui.screens.home

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorCardStrip
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.EditorLevelPill
import com.nendo.argosy.ui.components.EditorPageThumbRow
import com.nendo.argosy.ui.components.GamepadHoldTracker
import com.nendo.argosy.ui.components.frostedVisualChromeHeight
import com.nendo.argosy.ui.components.pageThumbs
import com.nendo.argosy.ui.components.rememberHoldProgress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The custom grid with its edit mode's pill above and its card strip below. While the pill and strip
 * draw on this screen the grid is drawn scaled into the space between them, keeping its measured
 * shape; with [remote] the other screen draws them and the grid keeps the whole area.
 */
@Composable
fun HomeGridEditorFrame(
    grid: CustomGridState,
    viewModel: HomeViewModel,
    remote: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reserves = grid.editor != null && !remote
    var pillReserve by remember { mutableStateOf(0.dp) }
    var stripReserve by remember { mutableStateOf(0.dp) }
    val reduced = reducedMotion()
    val spec = if (reduced) snap<Dp>() else tween<Dp>(Motion.durationContent, easing = Motion.argosyEase)
    val top by animateDpAsState(if (reserves) pillReserve else 0.dp, spec, label = "editor-pill-reserve")
    val bottom by animateDpAsState(if (reserves) stripReserve else 0.dp, spec, label = "editor-strip-reserve")
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val full = maxHeight
        val scale = if (full > 0.dp) ((full - top - bottom) / full).coerceIn(0f, 1f) else 1f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = top.toPx()
                }
        ) {
            content()
        }
        HomeGridEditorHost(
            grid = grid,
            viewModel = viewModel,
            remote = remote,
            onPillHeight = { pillReserve = it },
            onStripHeight = { stripReserve = it }
        )
    }
}

/**
 * The edit mode's pill and card strip. Drawn over the grid, or with [overFolder] over an opened folder
 * while the editor is zoomed into it; only the one matching the zoom is drawn. With [remote] the other
 * screen draws them and this host keeps only the gamepad hold, whose start it reports for that screen's
 * ring and whose completion it commits. [onPillHeight] and [onStripHeight] receive the space the pill
 * row and the strip rows take.
 */
@Composable
fun BoxScope.HomeGridEditorHost(
    grid: CustomGridState,
    viewModel: HomeViewModel,
    remote: Boolean,
    overFolder: Boolean = false,
    onPillHeight: (Dp) -> Unit = {},
    onStripHeight: (Dp) -> Unit = {}
) {
    val editor = grid.editor ?: return
    if (grid.isFolderZoomed != overFolder) return
    val tracker = remember { GamepadHoldTracker() }
    val gamepad = LocalGamepadInputHandler.current
    val density = LocalDensity.current
    val armed = grid.editorHoldTarget != null
    DisposableEffect(gamepad, armed) {
        if (gamepad == null || !armed) return@DisposableEffect onDispose { tracker.forceRelease() }
        gamepad.setRawKeyEventFilter { event ->
            when (gamepad.mapKeyToEvent(event.keyCode, event.deviceId)) {
                GamepadEvent.Confirm -> {
                    when (event.action) {
                        KeyEvent.ACTION_DOWN -> tracker.onConfirmKeyDown(isRepeat = event.repeatCount > 0)
                        KeyEvent.ACTION_UP -> tracker.onConfirmKeyUp()
                    }
                    true
                }
                GamepadEvent.Back -> if (tracker.isHeld) {
                    if (event.action == KeyEvent.ACTION_DOWN) tracker.forceRelease()
                    true
                } else {
                    false
                }
                else -> tracker.isHeld
            }
        }
        onDispose {
            tracker.forceRelease()
            gamepad.setRawKeyEventFilter(null)
        }
    }
    if (remote) {
        RemoteEditorHold(target = grid.editorHoldTarget, tracker = tracker, viewModel = viewModel)
        return
    }
    if ((grid.isEditing && editor.solo == null) || grid.activePicker != null) return
    EditorLevelPill(
        level = editor.level,
        focused = editor.area == EditorArea.PILL,
        scrolling = grid.isScrolling,
        folderName = (grid.openFolder?.target as? HomeTileTargetRef.Folder)?.name?.takeIf { overFolder },
        onLevel = viewModel::setEditorLevel,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .onSizeChanged { onPillHeight(with(density) { it.height.toDp() }) }
            .padding(
                top = if (overFolder) Dimens.spacingLg + frostedVisualChromeHeight + Dimens.spacingSm else 0.dp,
                bottom = ComponentDefaults.GridEditor.pillGridGapDp.dp
            )
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .onSizeChanged { onStripHeight(with(density) { it.height.toDp() }) }
            .padding(
                top = Dimens.spacingSm,
                bottom = Dimens.spacingSm + ComponentDefaults.HintCluster.pillHeight.dp +
                    ComponentDefaults.HintCluster.edgeMargin.dp
            )
    ) {
        if (editor.level == EditorLevel.ALL) {
            val thumbs = remember(grid) { pageThumbs(grid) }
            EditorPageThumbRow(
                thumbs = thumbs,
                focusedIndex = editor.thumbIndex,
                focused = editor.area == EditorArea.GRID && editor.solo == null,
                currentPage = grid.page,
                scrollAxis = grid.scrollAxis,
                onFocusThumb = viewModel::focusEditorThumb,
                onActivateThumb = viewModel::activateEditorThumb
            )
        }
        if (grid.showsEditorStrip) {
            EditorCardStrip(
                cards = grid.editorStrip,
                focusedIndex = editor.cardIndex,
                focused = editor.area == EditorArea.STRIP,
                solo = editor.solo,
                holdTracker = tracker,
                onFocusCard = viewModel::focusEditorCard,
                onStepCard = viewModel::stepEditorCard,
                onActivateCard = viewModel::activateEditorCard,
                onSlide = viewModel::slideEditorCard,
                onHoldConfirmed = viewModel::confirmEditorDestructive
            )
        }
    }
}

@Composable
private fun RemoteEditorHold(target: EditorCardId?, tracker: GamepadHoldTracker, viewModel: HomeViewModel) {
    val currentTarget by rememberUpdatedState(target)
    val held = target != null && tracker.isHeld
    rememberHoldProgress(
        held = held,
        holdMs = ComponentDefaults.GridEditor.removeHoldMs.toLong(),
        gamepadTracker = tracker.takeIf { target != null },
        onHoldStart = { currentTarget?.let { viewModel.editorHoldStarted(it, SystemClock.uptimeMillis()) } },
        onConfirmed = { currentTarget?.let(viewModel::confirmEditorDestructive) }
    )
    LaunchedEffect(held) {
        if (!held) viewModel.editorHoldEnded()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.editorHoldEnded() }
    }
}
