package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.navigation.LocalAppPages
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel

@Composable
fun rememberRetroHomeInput(viewModel: HomeViewModel, home: InputHandler): RetroHomeInput {
    val pages by rememberUpdatedState(LocalAppPages.current)
    return remember(viewModel, home) {
        RetroHomeInput(home, viewModel, viewModel.retroBar, viewModel::setFocusIndex) { pages }
    }
}

/**
 * The 16-bit Home over [viewModel]'s rows. [onHold] opens what a long press on the focused item does.
 */
@Composable
fun RetroHomeHost(
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    input: RetroHomeInput,
    onHold: () -> Unit,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator
) {
    val currentOnHold by rememberUpdatedState(onHold)
    DisposableEffect(viewModel) { onDispose { viewModel.retroBar.release() } }
    val actions = remember(viewModel, input) {
        RetroHomeActions(
            onSection = { index ->
                viewModel.retroBar.release()
                viewModel.uiState.value.availableRows.getOrNull(index)?.let(viewModel::selectRow)
            },
            onTap = { index ->
                viewModel.retroBar.release()
                if (viewModel.focusForTap(index)) input.onConfirm()
            },
            onHold = { index ->
                viewModel.retroBar.release()
                viewModel.focusForTap(index)
                currentOnHold()
            },
            onSwipe = input::swipeGames,
            onJump = { delta -> if (delta < 0) input.onPrevTrigger() else input.onNextTrigger() },
            onCoverFailed = viewModel::repairCoverImage
        )
    }
    RetroHomeSurface(uiState, input, viewModel.retroBar, indicatorFor, actions)
}
