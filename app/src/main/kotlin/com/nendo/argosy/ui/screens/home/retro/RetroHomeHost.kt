package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.LocalAppPages
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel

@Composable
fun rememberRetroHomeInput(viewModel: HomeViewModel, home: InputHandler): RetroHomeInput {
    val pages by rememberUpdatedState(LocalAppPages.current)
    return remember(viewModel, home) {
        val openDrawer = {
            val game = viewModel.uiState.value.focusedGame
            game?.let { viewModel.retroDrawer.open(viewModel.viewModelScope, it, showsSaves = it.isDownloaded) }
            game != null
        }
        RetroHomeInput(home, viewModel, viewModel.retroBar, viewModel::setFocusIndex, openDrawer) { pages }
    }
}

@Composable
private fun rememberDrawerInput(viewModel: HomeViewModel, onGameSelect: (Long) -> Unit): RetroDrawerInput {
    val running by rememberUpdatedState(LocalRunningGames.current)
    val currentOnGameSelect by rememberUpdatedState(onGameSelect)
    return remember(viewModel) {
        RetroDrawerInput(
            drawer = viewModel.retroDrawer,
            scope = viewModel.viewModelScope,
            game = { viewModel.uiState.value.focusedGame },
            isRunning = { running.isRunning(it) },
            start = viewModel::activateGame,
            details = { currentOnGameSelect(it) }
        )
    }
}

/**
 * The 16-bit Home over [viewModel]'s rows. [onHold] opens what a long press on the focused item
 * does, and [onGameSelect] a game's page. The bottom bar [holdsDock] on the screen that has the app
 * dock.
 */
@Composable
fun RetroHomeHost(
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    input: RetroHomeInput,
    holdsDock: Boolean,
    onHold: () -> Unit,
    onGameSelect: (Long) -> Unit,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator
) {
    val drawer by viewModel.retroDrawer.drawer.collectAsState()
    val saveCounts by viewModel.retroDrawer.saveCounts.collectAsState()
    val slot by viewModel.retroBar.slot.collectAsState()
    val drawerInput = rememberDrawerInput(viewModel, onGameSelect)
    ModalInputEffect(active = drawer != null, handler = drawerInput)
    KeepDrawerOnGame(viewModel, drawer, uiState)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.retroDrawer.recountSaves() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.retroDrawer.close() }

    val focused = uiState.focusedItem
    val indicator = focused?.let(indicatorFor) ?: GameDownloadIndicator.NONE
    RetroHomeSurface(
        uiState = uiState,
        input = input,
        slot = slot,
        row = RetroRowState(
            drawer = drawer,
            saveCounts = saveCounts,
            hasFocus = slot == null,
            triggersJump = input.triggersJump(),
            holdsDock = holdsDock,
            indicatorFor = indicatorFor
        ),
        buttons = drawer?.let { retroDrawerButtons(it, viewModel.retroDrawer.canPin(it), uiState.focusedGame, indicator) }
            ?: retroHomeButtons(uiState, slot != null, indicator),
        actions = rememberActions(viewModel, input, drawerInput, onHold)
    )
}

@Composable
private fun rememberActions(
    viewModel: HomeViewModel,
    input: RetroHomeInput,
    drawerInput: RetroDrawerInput,
    onHold: () -> Unit
): RetroHomeActions {
    val currentOnHold by rememberUpdatedState(onHold)
    return remember(viewModel, input, drawerInput) {
        val drawers = viewModel.retroDrawer
        fun leaveBars(): Boolean {
            viewModel.retroBar.release()
            val wasOpen = drawers.drawer.value != null
            drawers.close()
            return !wasOpen
        }
        RetroHomeActions(
            onSection = { index ->
                leaveBars()
                viewModel.uiState.value.availableRows.getOrNull(index)?.let(viewModel::selectRow)
            },
            onTap = { index -> if (leaveBars() && viewModel.focusForTap(index)) input.onConfirm() },
            onHold = { index ->
                leaveBars()
                viewModel.focusForTap(index)
                currentOnHold()
            },
            onSwipe = { delta -> if (leaveBars()) input.swipeGames(delta) },
            onJump = { delta -> if (delta < 0) input.onPrevTrigger() else input.onNextTrigger() },
            onCoverFailed = viewModel::repairCoverImage,
            onDrawerTap = { place -> if (drawers.focus(viewModel.viewModelScope, place)) drawerInput.onConfirm() },
            onCountSaves = { ids -> drawers.countSaves(viewModel.viewModelScope, ids) }
        )
    }
}

@Composable
private fun KeepDrawerOnGame(viewModel: HomeViewModel, drawer: RetroDrawer?, uiState: HomeUiState) {
    val game = uiState.focusedGame
    val drawers = viewModel.retroDrawer
    LaunchedEffect(drawer?.gameId, game?.id) {
        if (drawer != null && drawer.gameId != game?.id) drawers.close()
    }
    val wasHere = remember(drawer?.gameId) { game?.isDownloaded }
    LaunchedEffect(drawer?.gameId, game?.isDownloaded) {
        if (drawer != null && game != null && wasHere == false && game.isDownloaded) {
            drawers.open(viewModel.viewModelScope, game, showsSaves = true)
        }
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.retroBar.release()
            drawers.close()
        }
    }
}
