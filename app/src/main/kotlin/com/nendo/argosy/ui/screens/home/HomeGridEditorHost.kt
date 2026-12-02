package com.nendo.argosy.ui.screens.home

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCardStrip
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.EditorLevelPill
import com.nendo.argosy.ui.components.EditorPageThumbRow
import com.nendo.argosy.ui.components.GamepadHoldTracker
import com.nendo.argosy.ui.components.pageThumbs
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.theme.Dimens

/**
 * The edit mode's pill and card strip. Drawn over the grid, or with [overFolder] over an opened folder
 * while the editor is zoomed into it; only the one matching the zoom is drawn.
 */
@Composable
fun BoxScope.HomeGridEditorHost(grid: CustomGridState, viewModel: HomeViewModel, overFolder: Boolean = false) {
    val editor = grid.editor ?: return
    if (grid.isFolderZoomed != overFolder) return
    val tracker = remember { GamepadHoldTracker() }
    val gamepad = LocalGamepadInputHandler.current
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
    if (grid.isEditing) return
    EditorLevelPill(
        level = editor.level,
        focused = editor.area == EditorArea.PILL,
        scrolling = grid.isScrolling,
        folderName = (grid.openFolder?.target as? HomeTileTargetRef.Folder)?.name?.takeIf { overFolder },
        onLevel = viewModel::setEditorLevel,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = Dimens.spacingSm)
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = Dimens.spacingSm)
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
