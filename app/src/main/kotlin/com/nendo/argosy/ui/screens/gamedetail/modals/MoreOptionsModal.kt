package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsController
import com.nendo.argosy.ui.gameoptions.GameOptionsMenu
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUiState
import com.nendo.argosy.ui.screens.gamedetail.moreOptionRows

/**
 * Game Details' Options menu. Left and right on the Launch On Display row step the screen
 * through [onCycleLaunchDisplay].
 */
@Composable
fun MoreOptionsModal(
    uiState: GameDetailUiState,
    controller: GameOptionsController,
    hasSteamBackups: Boolean,
    wrapMode: () -> MenuWrapMode,
    onAction: (GameOptionRow) -> InputResult,
    onCycleLaunchDisplay: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val rows = remember(uiState, hasSteamBackups) {
        if (uiState.showMoreOptions && uiState.game != null) {
            moreOptionRows(uiState.moreOptionsContext(hasSteamBackups))
        } else {
            emptyList()
        }
    }
    GameOptionsMenu(
        controller = controller,
        title = uiState.game?.title.orEmpty(),
        rows = rows,
        onAction = onAction,
        onDismiss = onDismiss,
        wrapMode = wrapMode,
        onAdjust = { row, delta -> if (row.id == GameOptionId.LAUNCH_ON_DISPLAY) onCycleLaunchDisplay(delta) }
    )
}
