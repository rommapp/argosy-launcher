package com.nendo.argosy.ui.screens.gamedetail

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.ui.ArgosyViewModel
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarClearance
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.input.RightStickStepper
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.gamedetail.components.GameDetailSkeleton
import com.nendo.argosy.ui.screens.gamedetail.components.ReviewEditorOverlay
import com.nendo.argosy.ui.screens.gamedetail.components.descriptionScrollTarget
import com.nendo.argosy.ui.screens.gamedetail.layout.GameDetailBackdrop
import com.nendo.argosy.ui.screens.gamedetail.layout.GameDetailLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val CONTENT_SCROLL_FRACTION = 0.2f
private const val SECTION_SCROLL_FRACTION = 0.6f

private suspend fun ScrollState.moveTo(target: Int, reduced: Boolean) {
    if (reduced) scrollTo(target) else animateScrollTo(target)
}

@Composable
fun GameDetailScreen(
    gameId: Long,
    argosyViewModel: ArgosyViewModel,
    onBack: () -> Unit,
    onNavigateToPlatformSettings: (platformId: Long) -> Unit = {},
    onNavigateToGame: (gameId: Long) -> Unit = {},
    onOpenSaveTimeline: (gameId: Long) -> Unit = {},
    onOpenRAWebApiKeySettings: () -> Unit = {},
    initialAchievementRaId: Long? = null,
    viewModel: GameDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    com.nendo.argosy.ui.common.ReportCoverGlowFocus(
        gameId = uiState.game?.id,
        coverPath = uiState.game?.coverPath
    )

    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        if (viewModel.achievementComments.state.value?.needsKey == true) viewModel.achievementComments.retry()
        onPauseOrDispose { }
    }

    LaunchedEffect(gameId) {
        viewModel.loadGame(gameId)
        initialAchievementRaId?.let(viewModel::openAchievementsOnEntry)
    }

    val pendingLaunch by argosyViewModel.pendingLaunch.collectAsState()
    val sessionEndSyncing = uiState.syncOverlayState != null || uiState.sessionEndRunning
    LaunchedEffect(pendingLaunch, uiState.game?.id, sessionEndSyncing) {
        val pending = pendingLaunch ?: return@LaunchedEffect
        if (pending.gameId == gameId && uiState.game?.id == gameId && !sessionEndSyncing) {
            argosyViewModel.consumePendingLaunch()
            if (pending.discId != null || pending.displayId != null) {
                viewModel.playGame(discId = pending.discId, origin = pending.origin, displayId = pending.displayId)
            } else {
                viewModel.primaryAction(
                    origin = pending.origin,
                    requestedElsewhere = true,
                    allowStream = pending.allowStream
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.launchEvents.collectLatest { event ->
            when (event) {
                is LaunchEvent.LaunchIntent -> {
                    try {
                        context.startActivity(event.intent)
                    } catch (e: Exception) {
                        viewModel.showLaunchError(
                            NotificationText.Res(
                                R.string.gamedetail_notice_launch_failed,
                                listOf(e.message ?: "null")
                            )
                        )
                    }
                }
                is LaunchEvent.NavigateBack -> onBack()
                is LaunchEvent.OpenSaveTimeline -> onOpenSaveTimeline(event.gameId)
            }
        }
    }

    val inputDispatcher = LocalInputDispatcher.current
    val overviewScroll = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var descriptionTop by remember { mutableIntStateOf(0) }
    var descriptionHeight by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.game?.id, uiState.detailFocus.section) {
        overviewScroll.scrollTo(0)
    }

    val descriptionEndSlack = with(LocalDensity.current) { Dimens.spacingXl.roundToPx() }
    val reducedNow by rememberUpdatedState(reducedMotion())
    val inputHandler = remember(onBack) {
        viewModel.createInputHandler(
            onBack = onBack,
            onScrollDescription = { direction ->
                val target = if (viewModel.uiState.value.detailFocus.section == DetailSection.PLAY_TIME) {
                    val step = (overviewScroll.viewportSize * SECTION_SCROLL_FRACTION).toInt() * direction
                    (overviewScroll.value + step).coerceIn(0, overviewScroll.maxValue).takeIf { it != overviewScroll.value }
                } else {
                    descriptionScrollTarget(
                        scroll = overviewScroll.value,
                        viewport = overviewScroll.viewportSize,
                        top = descriptionTop,
                        height = descriptionHeight + descriptionEndSlack,
                        direction = direction
                    )
                }
                if (target != null) coroutineScope.launch { overviewScroll.moveTo(target, reducedNow) }
                target != null
            },
            onScrollContent = { direction ->
                val section = viewModel.uiState.value.detailFocus.section
                val scrolls = section == DetailSection.OVERVIEW || section == DetailSection.PLAY_TIME
                if (scrolls) {
                    val step = overviewScroll.viewportSize * CONTENT_SCROLL_FRACTION * direction
                    coroutineScope.launch {
                        if (reducedNow) {
                            overviewScroll.scrollBy(step)
                        } else {
                            overviewScroll.animateScrollBy(
                                step,
                                tween(RightStickStepper.STEP_INTERVAL_MS.toInt(), easing = LinearEasing)
                            )
                        }
                    }
                }
                scrolls
            },
            onNavigateToGame = onNavigateToGame
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_GAME_DETAIL)
                viewModel.republishCompanionDetail()
                viewModel.refreshSteamLauncher()
            } else if (event == Lifecycle.Event.ON_STOP) {
                viewModel.clearCompanionDetail()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_GAME_DETAIL)
        viewModel.republishCompanionDetail()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
        }
    }

    val memcardPickerInputHandler = remember(viewModel) {
        com.nendo.argosy.ui.input.MemcardPickerInputHandler(
            getCards = { uiState.memcardPickerState?.cards ?: emptyList() },
            getFocusIndex = { uiState.memcardPickerFocusIndex },
            onFocusChange = { viewModel.setMemcardPickerFocusIndex(it) },
            onSelect = { viewModel.selectMemcard(it) },
            onDismiss = { viewModel.dismissMemcardPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
    }

    val showMemcardPicker = uiState.memcardPickerState != null
    LaunchedEffect(showMemcardPicker) {
        if (showMemcardPicker) viewModel.setMemcardPickerFocusIndex(0)
    }
    ModalInputEffect(active = showMemcardPicker, handler = memcardPickerInputHandler)

    val launchVariantPickerInputHandler = remember(viewModel) {
        com.nendo.argosy.ui.input.VariantPickerInputHandler(
            getVariants = { uiState.launchVariantPickerState?.variants ?: emptyList() },
            getFocusIndex = { uiState.launchVariantPickerFocusIndex },
            onFocusChange = { viewModel.setLaunchVariantPickerFocusIndex(it) },
            onSelect = { viewModel.selectLaunchVariant(it) },
            onDismiss = { viewModel.dismissLaunchVariantPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
    }

    val showLaunchVariantPicker = uiState.launchVariantPickerState != null
    LaunchedEffect(showLaunchVariantPicker) {
        if (showLaunchVariantPicker) viewModel.setLaunchVariantPickerFocusIndex(0)
    }
    ModalInputEffect(active = showLaunchVariantPicker, handler = launchVariantPickerInputHandler)

    val perGameSettingsInputHandler = remember(viewModel, onNavigateToPlatformSettings) {
        viewModel.createPerGameSettingsInputHandler(onNavigateToPlatformSettings)
    }

    ModalInputEffect(active = uiState.perGameSettings.visible, handler = perGameSettingsInputHandler)

    val documentReader by viewModel.documentReader.collectAsState()
    ModalInputEffect(active = documentReader != null, handler = viewModel.documentReaderInput)

    val game = uiState.game
    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.isLoading || game == null) {
            GameDetailSkeleton()
        } else {
            GameDetailContent(
                game = game,
                uiState = uiState,
                viewModel = viewModel,
                inputHandler = inputHandler,
                overviewScroll = overviewScroll,
                onDescriptionPositioned = { top, height ->
                    descriptionTop = top
                    descriptionHeight = height
                },
                onBack = onBack,
                onNavigateToPlatformSettings = onNavigateToPlatformSettings,
                onNavigateToGame = onNavigateToGame,
                onOpenRAWebApiKeySettings = onOpenRAWebApiKeySettings
            )
        }
        documentReader?.let { reader ->
            com.nendo.argosy.ui.screens.gamedetail.components.DocumentReaderOverlay(
                state = reader,
                onLinesPerPageMeasured = { viewModel.setDocumentLinesPerPage(it) },
                onDismiss = { viewModel.dismissDocumentReader() },
                onTurnPage = { viewModel.turnDocumentPage(it) },
                onToggleHighlight = { viewModel.toggleDocumentHighlightAt(it) },
                onCycleHighlightColor = { viewModel.cycleDocumentHighlightColor(it) },
                onSpreadsMeasured = { viewModel.setDocumentShowsSpreads(it) }
            )
        }
    }
}

@Composable
private fun GameDetailContent(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    viewModel: GameDetailViewModel,
    inputHandler: InputHandler,
    overviewScroll: ScrollState,
    onDescriptionPositioned: (top: Int, height: Int) -> Unit,
    onBack: () -> Unit,
    onNavigateToPlatformSettings: (Long) -> Unit,
    onNavigateToGame: (Long) -> Unit,
    onOpenRAWebApiKeySettings: () -> Unit
) {
    val pickerState by viewModel.pickerModalDelegate.state.collectAsState()
    val isAnySyncing = uiState.isSyncing || uiState.syncOverlayState != null
    val showAnyOverlay = uiState.showMoreOptions || uiState.showPlayOptions || uiState.showDescription ||
        uiState.showRatingsStatusMenu || pickerState.hasAnyPickerOpen ||
        uiState.showRatingPicker || uiState.showMissingDiscPrompt || isAnySyncing ||
        uiState.showSaveCacheDialog || uiState.showRenameDialog || uiState.showScreenshotViewer ||
        uiState.showExtractionFailedPrompt || uiState.reviewEditor != null || uiState.perGameSettings.visible ||
        viewModel.steamBackupsDelegate.state.collectAsState().value.visible ||
        viewModel.documentReader.collectAsState().value != null ||
        viewModel.siblingChoiceState.collectAsState().value != null
    val heroOnOtherScreen = DualScreenManagerHolder.instance
        ?.isCompanionActive?.collectAsState()?.value == true

    Box(modifier = Modifier.fillMaxSize()) {
        GameDetailBackdrop(
            game = game,
            uiState = uiState,
            onRepairBackground = { failedPath -> viewModel.repairBackgroundImage(game.id, failedPath) }
        )
        GameDetailLayout(
            game = game,
            uiState = uiState,
            viewModel = viewModel,
            downloadProgress = viewModel.downloadProgress.collectAsState(),
            overviewScroll = overviewScroll,
            heroOnOtherScreen = heroOnOtherScreen,
            onBackTap = { inputHandler.onBack() },
            onNavigateToGame = onNavigateToGame,
            onOpenRAWebApiKeySettings = onOpenRAWebApiKeySettings,
            onDescriptionPositioned = onDescriptionPositioned,
            modifier = Modifier.padding(bottom = LocalNavBarClearance.current)
        )

        if (!showAnyOverlay) {
            GameDetailHints(
                game = game,
                uiState = uiState,
                isSyncing = isAnySyncing || uiState.sessionEndRunning,
                onStartOptions = viewModel::showPlayOptions,
                onTogglePrivacy = viewModel::togglePrivacy,
                onToggleFavorite = viewModel::toggleFavorite
            )
        }

        GameDetailModals(
            game = game,
            uiState = uiState,
            viewModel = viewModel,
            inputHandler = inputHandler,
            onBack = onBack,
            onNavigateToPlatformSettings = onNavigateToPlatformSettings
        )

        uiState.reviewEditor?.let { editor ->
            ReviewEditorOverlay(state = editor, viewModel = viewModel)
        }
    }
}

@Composable
private fun GameDetailHints(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    isSyncing: Boolean,
    onStartOptions: () -> Unit,
    onTogglePrivacy: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val startOptionsHint = if (isSyncing) {
        stringResource(R.string.gamedetail_footer_play_syncing)
    } else {
        stringResource(R.string.gamedetail_footer_new_game)
    }
    val privacyHint = if (uiState.isPrivate) {
        stringResource(R.string.gamedetail_footer_shortcut_make_public)
    } else {
        stringResource(R.string.gamedetail_footer_shortcut_make_private)
    }
    val favoriteHint = if (game.isFavorite) {
        stringResource(R.string.gamedetail_footer_shortcut_unfavorite)
    } else {
        stringResource(R.string.gamedetail_footer_shortcut_favorite)
    }
    val offersPrivacy = uiState.hasSocialAccount && game.igdbId != null
    val favoriteOnScreen = uiState.detailFocus.section == DetailSection.OVERVIEW
    FooterHints(
        hints = buildList {
            if (!favoriteOnScreen) add(InputButton.X to favoriteHint)
            if (uiState.offersStartOptions) {
                add(InputButton.Y to startOptionsHint)
            } else if (offersPrivacy) {
                add(InputButton.Y to privacyHint)
            }
        },
        onHintClick = { button ->
            when (button) {
                InputButton.Y -> {
                    if (uiState.offersStartOptions) {
                        onStartOptions()
                    } else if (offersPrivacy) {
                        onTogglePrivacy()
                    }
                }
                InputButton.X -> onToggleFavorite()
                else -> Unit
            }
        }
    )
}
