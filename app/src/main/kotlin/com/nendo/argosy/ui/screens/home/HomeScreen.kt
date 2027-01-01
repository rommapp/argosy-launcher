package com.nendo.argosy.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.nendo.argosy.ui.components.LocalFrostedBackdrop
import com.nendo.argosy.ui.components.frostedBackdropSource
import com.nendo.argosy.ui.components.materialColor
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.theme.SurfaceRole
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.nendo.argosy.ui.primitives.BusyIndicator
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.nendo.argosy.ui.common.backgroundBlurDp
import com.nendo.argosy.ui.common.reservesOverlayChrome
import com.nendo.argosy.ui.common.settingsSection
import com.nendo.argosy.ui.common.color
import com.nendo.argosy.ui.components.columns
import com.nendo.argosy.ui.icons.InputIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.blur
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.LocalSurfaceBackdrop
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.platform.LocalContext
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.domain.model.ReleaseOffer
import com.nendo.argosy.ui.inputtour.InputTourInputHandler
import com.nendo.argosy.ui.inputtour.InputTourModal
import com.nendo.argosy.ui.components.AddToCollectionModal
import com.nendo.argosy.ui.components.ChangelogModal
import com.nendo.argosy.ui.components.CollectionItem
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.cardart.CardArtHost
import com.nendo.argosy.ui.cardart.CardArtViewModel
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.screens.home.games.HomeGamesSurface
import com.nendo.argosy.ui.screens.home.overview.HomeOverviewPage
import com.nendo.argosy.ui.screens.home.overview.HomeSectionsEditPage
import com.nendo.argosy.ui.components.HomeCustomGridPage
import com.nendo.argosy.ui.components.pickerUi
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.screens.home.carousel.CarouselArt
import com.nendo.argosy.ui.screens.home.carousel.CarouselArtLook
import com.nendo.argosy.ui.screens.home.carousel.CarouselBackdrop
import com.nendo.argosy.ui.screens.home.carousel.CarouselCoverActions
import com.nendo.argosy.ui.screens.home.carousel.CarouselCoverStyle
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.carousel.CarouselScrim
import com.nendo.argosy.ui.screens.home.carousel.CarouselTravel
import com.nendo.argosy.ui.screens.home.carousel.HomeCarouselSurface
import com.nendo.argosy.ui.screens.home.carousel.rememberCarouselSurfaceState
import com.nendo.argosy.ui.screens.home.carousel.rememberCarouselTravel
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.components.DiscPickerModal
import com.nendo.argosy.ui.components.MemcardPickerModal
import com.nendo.argosy.ui.components.SystemStatusBar
import com.nendo.argosy.ui.components.LocalArtworkScraping
import com.nendo.argosy.ui.components.LocalStatusBarItems
import com.nendo.argosy.ui.components.hasStatusBarContent
import com.nendo.argosy.ui.components.GameVideoPlayer
import com.nendo.argosy.ui.input.ChangelogInputHandler
import com.nendo.argosy.ui.input.DiscPickerInputHandler
import com.nendo.argosy.ui.screens.media.modals.MediaItemMenuHost
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.navigation.LocalNavTransitionOrigin
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.TransformOrigin
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.launch

private const val HOME_RETURN_ZOOM_SCALE = 1.04f

@Composable
fun HomeScreen(
    isDefaultView: Boolean,
    onGameSelect: (Long) -> Unit,
    onNavigateToLibrary: (
        platformId: Long?,
        sourceFilter: String?,
        filters: String?
    ) -> Unit = { _, _, _ -> },
    onNavigateToCollections: (collectionId: Long) -> Unit = {},
    onNavigateToDefault: () -> Unit,
    onDrawerToggle: () -> Unit,
    onChangelogAction: (RequiredAction) -> Unit = {},
    onNavigateToSettings: (String) -> Unit = {},
    onNavigateToApps: () -> Unit = {},
    onPlayMedia: (itemId: String, startOver: Boolean) -> Unit = { _, _ -> },
    onMediaSelect: (String) -> Unit = {},
    onOpenGameAchievements: (gameId: Long, achievementRaId: Long?) -> Unit = { _, _ -> },
    videoPreviewBlocked: Boolean = false,
    videoPreviewMenuOpen: Boolean = false,
    videoPreviewMuted: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel(),
    cardArt: CardArtViewModel = hiltViewModel()
) {
    val arts by cardArt.arts.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val videoMuted = uiState.muteVideoPreview || videoPreviewMuted
    val hasPresentationScreen by (
        com.nendo.argosy.DualScreenManagerHolder.instance?.hasPresentationScreen
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
        ).collectAsState()
    val presentationUp by (
        com.nendo.argosy.DualScreenManagerHolder.instance?.presentationUp
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
        ).collectAsState()
    val dockPlacement by (
        com.nendo.argosy.DualScreenManagerHolder.instance?.dockPlacement
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.nendo.argosy.domain.model.DockPlacement.HIDDEN) }
        ).collectAsState()
    val dockOnControl = dockPlacement == com.nendo.argosy.domain.model.DockPlacement.CONTROL
    val gridEditorRemote by (
        com.nendo.argosy.DualScreenManagerHolder.instance?.gridEditorChromeOnPresentation
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
        ).collectAsState()
    val downloadIndicators = viewModel.downloadIndicators.collectAsState()
    val streamFirst by viewModel.streamLauncher.streamFirst.collectAsState()
    val mediaDownloadProgress = viewModel.mediaDownloadProgress.collectAsState()
    val isCarousel = uiState.layoutKind == HomeLayoutKind.CAROUSEL
    val isAutoGrid = uiState.layoutKind == HomeLayoutKind.AUTO_GRID
    val isCustomGrid = uiState.layoutKind == HomeLayoutKind.CUSTOM_GRID
    val isColumns = uiState.layoutKind == HomeLayoutKind.COLUMNS
    val isRetro = uiState.layoutKind == HomeLayoutKind.RETRO
    val fillsScreen = isCarousel || isAutoGrid || isColumns || isRetro
    val showDownloadedDot = !uiState.installedOnlyHome || uiState.currentRow == HomeRow.Recommendations
    val dockReorder by viewModel.dockReorder.collectAsState()
    val dockIsRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dockReorderInputHandler = remember(viewModel, dockIsRtl) {
        viewModel.createDockReorderInputHandler(dockIsRtl)
    }
    LaunchedEffect(dockOnControl) {
        if (!dockOnControl) viewModel.releaseAppBar()
    }
    com.nendo.argosy.ui.input.ModalInputEffect(
        active = dockOnControl && dockReorder?.controller == true && uiState.appBarFocused,
        handler = dockReorderInputHandler,
        onInputLost = viewModel::cancelAppBarReorder
    )
    if (dockOnControl && dockReorder?.controller == true) com.nendo.argosy.ui.input.ModalPresenceEffect()
    val scope = rememberCoroutineScope()
    var suppressVideoPreview by remember { mutableStateOf(false) }
    var videoPlayedForGameId by remember { mutableStateOf<Long?>(null) }
    val swipeThreshold = with(LocalDensity.current) { 50.dp.toPx() }

    val toggleDrawer: () -> Unit = remember(onDrawerToggle, viewModel) {
        {
            viewModel.dismissAppBarTools()
            onDrawerToggle()
        }
    }
    val currentOnDrawerToggle by rememberUpdatedState(toggleDrawer)

    BackHandler(enabled = true) {
    }

    val context = LocalContext.current
    val openSearch by rememberUpdatedState(com.nendo.argosy.ui.navigation.LocalOpenSearch.current)
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.LaunchIntent -> {
                    try {
                        context.startActivity(event.intent, event.options)
                    } catch (e: Exception) {
                        android.util.Log.e("HomeScreen", "Failed to start activity", e)
                    }
                }
                is HomeEvent.NavigateToLibrary -> {
                    onNavigateToLibrary(
                        event.platformId,
                        event.sourceFilter,
                        event.tileFilters?.let {
                            com.nendo.argosy.ui.screens.library.LibraryFilterArgs.encode(it)
                        }
                    )
                }
                is HomeEvent.NavigateToCollections -> onNavigateToCollections(event.collectionId)
                is HomeEvent.NavigateToSettings -> onNavigateToSettings(event.section)
                HomeEvent.NavigateToApps -> onNavigateToApps()
                HomeEvent.OpenSearch -> openSearch(null)
                is HomeEvent.OpenCardArt -> cardArt.open(
                    event.section.key,
                    event.section.name
                        ?: event.section.key.labelRes(viewModel.uiState.value.layoutKind)?.let(context::getString).orEmpty()
                )
                is HomeEvent.PlayMedia -> onPlayMedia(event.itemId, event.startOver)
                is HomeEvent.NavigateToMediaDetail -> onMediaSelect(event.itemId)
                is HomeEvent.OpenGameAchievements -> onOpenGameAchievements(event.gameId, event.achievementRaId)
            }
        }
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onGameSelect, toggleDrawer, isDefaultView, dockIsRtl) {
        viewModel.createInputHandler(
            isDefaultView = isDefaultView,
            onGameSelect = onGameSelect,
            onNavigateToDefault = onNavigateToDefault,
            onDrawerToggle = toggleDrawer,
            dockIsRtl = dockIsRtl
        )
    }
    val retroInput = com.nendo.argosy.ui.screens.home.retro.rememberRetroHomeInput(viewModel, inputHandler)
    val viewHandler = if (isRetro) retroInput else inputHandler

    LaunchedEffect(viewModel) { viewModel.followFocusLeds() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val returnZoom = remember { Animatable(1f) }
    var returnZoomPivot by remember { mutableStateOf(TransformOrigin.Center) }
    val transitionOrigin = LocalNavTransitionOrigin.current
    val skipReturnZoom by rememberUpdatedState(reducedMotion() || isRetro)
    DisposableEffect(lifecycleOwner, viewHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(viewHandler, forRoute = Screen.ROUTE_HOME)
                viewModel.onResume()
                viewModel.refreshPlatforms()
                viewModel.refreshFavorites()
                viewModel.refreshRecentGames()
                viewModel.republishCompanionDetail()
                viewModel.onHomeShown()
                scope.launch {
                    if (returnZoom.value != 1f) {
                        returnZoom.animateTo(1f, tween(Motion.durationPage, easing = Motion.argosyEase))
                    }
                }
            }
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.cancelAppBarReorder()
                if (viewModel.onHomeStopped() && !skipReturnZoom) {
                    returnZoomPivot = (lifecycleOwner as? NavBackStackEntry)
                        ?.let { entry -> transitionOrigin?.pivotFor(entry) }
                        ?: TransformOrigin.Center
                    scope.launch { returnZoom.snapTo(HOME_RETURN_ZOOM_SCALE) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(viewHandler, forRoute = Screen.ROUTE_HOME)
        viewModel.republishCompanionDetail()
        viewModel.onHomeShown()
        onDispose {
            viewModel.cancelAppBarReorder()
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearCompanionDetail()
            viewModel.dismissAppBarTools()
            viewModel.onHomeHidden()
        }
    }

    val siblingChoiceOpen = viewModel.siblingChoiceState.collectAsState().value != null
    val changelogInputHandler = remember(viewModel) {
        ChangelogInputHandler(
            getEntry = { uiState.changelogEntry },
            getFocus = { uiState.changelogFocus },
            onFocusChange = viewModel::focusChangelogButton,
            onDismiss = { viewModel.dismissChangelog() },
            onAction = { action ->
                onChangelogAction(viewModel.handleChangelogAction(action))
            },
            onOffer = { offer ->
                viewModel.dismissChangelog()
                onNavigateToSettings(offer.settingsSection.name)
            }
        )
    }

    val discPickerInputHandler = remember(viewModel) {
        DiscPickerInputHandler(
            getDiscs = { uiState.discPickerState?.discs ?: emptyList() },
            getFocusIndex = { uiState.discPickerFocusIndex },
            onFocusChange = { viewModel.setDiscPickerFocusIndex(it) },
            onSelect = { viewModel.selectDisc(it) },
            onDismiss = { viewModel.dismissDiscPicker() },
            wrapMode = { viewModel.menuWrapMode }
        )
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

    ModalInputEffect(
        active = uiState.changelogEntry != null,
        handler = changelogInputHandler,
        inputDispatcher = inputDispatcher
    )

    val finishInputTour: () -> Unit = remember(viewModel) { { viewModel.dismissChangelog() } }
    val navigateToSettings by rememberUpdatedState(onNavigateToSettings)
    val openControlsFromTour: () -> Unit = remember(viewModel) {
        {
            viewModel.dismissChangelog()
            navigateToSettings(ReleaseOffer.SEE_CONTROLS.settingsSection.name)
        }
    }
    val inputTourHandler = remember(viewModel) {
        InputTourInputHandler(
            tour = viewModel.inputTour,
            onFinish = finishInputTour,
            onOpenControls = openControlsFromTour
        )
    }
    ModalInputEffect(
        active = uiState.inputTourOpen,
        handler = inputTourHandler,
        inputDispatcher = inputDispatcher
    )
    val classicOfferHandler = remember(viewModel) {
        ClassicOfferInputHandler(
            focus = { viewModel.uiState.value.classicOffer },
            onFocus = viewModel::focusClassicOffer,
            onAnswer = viewModel::answerClassicOffer
        )
    }
    ModalInputEffect(
        active = uiState.classicOffer != null && !uiState.isLoading,
        handler = classicOfferHandler,
        inputDispatcher = inputDispatcher
    )

    val showDiscPicker = uiState.discPickerState != null
    LaunchedEffect(showDiscPicker) {
        if (showDiscPicker) viewModel.setDiscPickerFocusIndex(0)
    }
    ModalInputEffect(
        active = showDiscPicker,
        handler = discPickerInputHandler,
        inputDispatcher = inputDispatcher
    )

    val showMemcardPicker = uiState.memcardPickerState != null
    LaunchedEffect(showMemcardPicker) {
        if (showMemcardPicker) viewModel.setMemcardPickerFocusIndex(0)
    }
    ModalInputEffect(
        active = showMemcardPicker,
        handler = memcardPickerInputHandler,
        inputDispatcher = inputDispatcher
    )

    LaunchedEffect(uiState.focusedGame?.id) {
        val currentGameId = uiState.focusedGame?.id
        if (currentGameId != videoPlayedForGameId) {
            videoPlayedForGameId = null
            suppressVideoPreview = false
        }
    }

    val dsmForFocus = com.nendo.argosy.DualScreenManagerHolder.instance
    val focusPickerOpen by (
        dsmForFocus?.focusPickerOpen
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }
        ).collectAsState()
    val launchTakeover = homeLaunchTakeover(enabled = isColumns || isCarousel)
    val previewBlocked = homeVideoPreviewBlocked(
        overlayOpen = videoPreviewBlocked || launchTakeover != null || focusPickerOpen ||
            uiState.discPickerState != null || uiState.memcardPickerState != null ||
            uiState.syncOverlayState != null || uiState.changelogEntry != null || uiState.inputTourOpen ||
            uiState.classicOffer != null ||
            siblingChoiceOpen || uiState.customGrid.isEditMode,
        menuOpen = videoPreviewMenuOpen || uiState.showGameMenu || uiState.appBarMenu != null ||
            uiState.showAddToCollectionModal || uiState.showCreateCollectionDialog || dockReorder != null,
        style = uiState.videoWallpaperStyle
    )
    val currentPreviewBlocked by rememberUpdatedState(previewBlocked)
    val videoReduced = reducedMotion()

    LaunchedEffect(
        uiState.focusedGame?.id,
        uiState.focusedGame?.youtubeVideoId,
        uiState.focusedGame?.videoNormalizedPath,
        uiState.focusedGame?.downloadIndicator?.isActive,
        uiState.videoWallpaperEnabled,
        uiState.videoWallpaperDelayMs,
        uiState.layoutKind,
        previewBlocked,
        suppressVideoPreview,
        videoReduced
    ) {
        scheduleHomeVideoPreview(
            state = uiState,
            blocked = previewBlocked,
            suppressed = suppressVideoPreview,
            reducedMotion = videoReduced,
            alreadyPlayed = videoPlayedForGameId == uiState.focusedGame?.id,
            clipFor = viewModel::videoClipFor,
            canStart = { gameId ->
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    uiState.videoWallpaperEnabled && !currentPreviewBlocked &&
                    !suppressVideoPreview && videoPlayedForGameId != gameId
            },
            deactivate = viewModel::deactivateVideoPreview,
            start = { gameId, clip ->
                videoPlayedForGameId = gameId
                viewModel.startVideoPreviewLoading(gameId, clip)
            }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setHomeStarted(true)
                Lifecycle.Event.ON_STOP -> viewModel.setHomeStarted(false)
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.dismissAppBarTools()
                    viewModel.deactivateVideoPreview()
                    videoPlayedForGameId = uiState.focusedGame?.id
                }
                Lifecycle.Event.ON_RESUME -> {
                    suppressVideoPreview = true
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setHomeStarted(false)
        }
    }

    val backgroundAlpha by animateFloatAsState(
        targetValue = if (uiState.isVideoPreviewActive) 0f else 1f,
        animationSpec = motionSpec(tween(Motion.durationMedium)),
        label = "backgroundAlpha"
    )

    val videoModeFooterOffset by animateDpAsState(
        targetValue = if (uiState.isVideoPreviewActive) 48.dp else 0.dp,
        animationSpec = motionSpec(tween(Motion.durationMedium)),
        label = "footerOffset"
    )

    val videoModeHeaderOffset by animateDpAsState(
        targetValue = if (uiState.isVideoPreviewActive) (-60).dp else 0.dp,
        animationSpec = motionSpec(tween(Motion.durationMedium)),
        label = "headerOffset"
    )

    val videoModeRailOffsetX by animateDpAsState(
        targetValue = if (uiState.isVideoPreviewActive) (-40).dp else 0.dp,
        animationSpec = motionSpec(tween(Motion.durationMedium)),
        label = "railOffsetX"
    )

    val columnsTakeover = rememberHomeTakeoverProgress(
        videoExpanded = isColumns && uiState.videoPreviewPhase.isExpanded,
        launch = launchTakeover
    )
    var focusedColumnBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val columnsVideo: @Composable () -> Unit = {
        com.nendo.argosy.ui.screens.home.columns.ColumnsVideoTakeover(
            uiState = uiState,
            muted = videoMuted,
            windowBounds = { focusedColumnBounds },
            progress = { if (uiState.videoBehindMenu) 0f else columnsTakeover.box },
            expands = !uiState.videoBehindMenu,
            dimAlpha = if (uiState.videoBehindMenu) uiState.videoWallpaperDim.alpha else 0f,
            onReady = { videoId ->
                viewModel.activateVideoPreview(
                    videoId,
                    currentPreviewBlocked,
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                )
            },
            onError = { videoId ->
                if (viewModel.uiState.value.videoPreviewId == videoId) viewModel.cancelVideoPreviewLoading()
            },
            onBeginTakeover = viewModel::beginVideoTakeover,
            onShowInfo = viewModel::showVideoTakeoverInfo,
            onFinishRestore = viewModel::finishVideoTakeoverRestore,
            onTap = {
                viewModel.releaseAppBar()
                if (!viewModel.restoreVideoTakeover()) inputHandler.onConfirm()
            },
            onLongPress = {
                viewModel.releaseAppBar()
                if (!viewModel.restoreVideoTakeover()) inputHandler.onTouchLongPress()
            },
            onCoverLoadFailed = viewModel::repairCoverImage,
            onCoverLoaded = viewModel::extractGradientForGame
        )
    }
    var screenBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    val saturationFraction = uiState.backgroundSaturation / 100f
    val opacityFraction = uiState.backgroundOpacity / 100f

    val backdropEnabled = LocalSurfaceBackdrop.current.enabled
    val drawsScreenArt = when (uiState.layoutKind) {
        HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID -> true
        HomeLayoutKind.CUSTOM_GRID, HomeLayoutKind.COLUMNS, HomeLayoutKind.RETRO -> false
    }
    val showArtLayer = drawsScreenArt && uiState.homeBackground != HomeBackground.BACKDROP
    val usesGameArt = uiState.homeBackground == HomeBackground.GAME_ART

    var backgroundIsScreenshot = false
    val runningFrame = uiState.focusedGame
        ?.takeIf { usesGameArt }
        ?.let { com.nendo.argosy.ui.common.LocalRunningGames.current.markFor(it.id) }
        ?.takeIf { it.snapshotPath != null }
    val runningFrameKey = runningFrame?.let { "${it.snapshotPath}@${it.snapshotTakenAtMillis}" }
    val effectiveBackgroundPath = if (runningFrame != null) {
        runningFrame.snapshotPath
    } else if (usesGameArt) {
        uiState.focusedGame?.let { game ->
            val art = rememberHomeBackgroundArt(game)
            backgroundIsScreenshot = art?.isScreenshot == true
            art?.path
        } ?: uiState.focusedMedia?.let { it.backdropUrl ?: it.posterUrl.takeIf(String::isNotEmpty) }
    } else {
        uiState.customBackgroundPath
    }
    val carouselArtIsLaunchPicture = isCarousel && usesGameArt && runningFrame == null
    OfferHomeLaunchHero(
        enabled = (isColumns && !uiState.videoPreviewPhase.isExpanded) || carouselArtIsLaunchPicture,
        item = if (isColumns) uiState.columns.focusedItem else uiState.focusedItem,
        bounds = if (isColumns) focusedColumnBounds else screenBounds,
        fromColumn = isColumns
    )
    val carouselTravel = if (isCarousel) rememberCarouselTravel(uiState) else CarouselTravel()

    AnimatedContent(
        targetState = uiState.isLoading,
        transitionSpec = {
            fadeIn(tween(Motion.durationOverlay)) togetherWith fadeOut(tween(Motion.durationOverlay))
        },
        label = "loading"
    ) { isLoading ->
        if (isLoading) {
            SplashOverlay()
        } else {
    androidx.compose.runtime.CompositionLocalProvider(
        com.nendo.argosy.ui.screens.stream.LocalStreamFirst provides streamFirst
    ) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { screenBounds = it.boundsInRoot() }
            .graphicsLayer {
                scaleX = returnZoom.value
                scaleY = returnZoom.value
                transformOrigin = returnZoomPivot
            }
    ) {
        val isPortrait = maxWidth <= maxHeight
        val compactHeader = maxHeight < ComponentDefaults.FrostedSurface.compactHeaderViewportHeightDp.dp
        val headerHorizontalPadding = if (compactHeader || isPortrait) Dimens.spacingMd else Dimens.spacingLg
        val chromeVerticalPadding = if (compactHeader) {
            ComponentDefaults.FrostedSurface.compactChromeVerticalPaddingDp.dp
        } else {
            headerHorizontalPadding
        }
        val defaultHeaderHeight = Dimens.headerHeight
        var headerBlockHeight by remember { mutableStateOf(defaultHeaderHeight) }
        var headerBlockWidth by remember { mutableStateOf(0.dp) }
        var dockHeight by remember { mutableStateOf(0.dp) }
        val gridPickerUi = uiState.customGrid.pickerUi()
        val localDensity = LocalDensity.current
    val edgeThresholdPx = with(LocalDensity.current) {
        ComponentDefaults.Carousel.edgeTouchHeightDp.dp.toPx()
    }

        val swipeGestureModifier = Modifier
            .pointerInput(swipeThreshold, isColumns) {
                var totalDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDragY = 0f },
                    onDragEnd = {
                        when {
                            isColumns && totalDragY < -swipeThreshold -> viewModel.stepColumnGame(1)
                            isColumns && totalDragY > swipeThreshold -> viewModel.stepColumnGame(-1)
                            totalDragY < -swipeThreshold -> viewModel.nextRow()
                            totalDragY > swipeThreshold -> viewModel.previousRow()
                        }
                    },
                    onVerticalDrag = { _, dragAmount -> totalDragY += dragAmount }
                )
            }
            .pointerInput(swipeThreshold, edgeThresholdPx) {
                var totalDragX = 0f
                var startX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        totalDragX = 0f
                        startX = offset.x
                    },
                    onDragEnd = {
                        if (startX < edgeThresholdPx && totalDragX > swipeThreshold) {
                            currentOnDrawerToggle()
                        }
                    },
                    onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount }
                )
            }
        val frostedBackdrop = LocalFrostedBackdrop.current
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (frostedBackdrop != null) Modifier.frostedBackdropSource(frostedBackdrop)
                else Modifier
            )
        ) {
            val coverGame = uiState.focusedCoverGame
            com.nendo.argosy.ui.common.ReportCoverGlowFocus(
                gameId = coverGame?.id,
                coverPath = coverGame?.coverPath
            )
            val columnsOwnBackdrop = isColumns &&
                com.nendo.argosy.ui.screens.home.columns.columnsDrawOwnBackdrop()
            if (backdropEnabled && !columnsOwnBackdrop && !isRetro) {
                Box(modifier = Modifier.fillMaxSize().surfaceBackdrop(BackdropRole.CONTENT))
            }
            if (isCustomGrid) {
                val pageSettings = uiState.customGrid.shownPageSettings
                val glowPage = pageSettings.backgroundKind ==
                    com.nendo.argosy.data.local.entity.PageBackgroundKind.COVER_GLOW
                Crossfade(
                    targetState = glowPage to pageSettings.backgroundPath.takeIf { pageSettings.hasBackground },
                    animationSpec = tween(Motion.durationSlide, easing = Motion.argosyEase),
                    label = "page-backdrop",
                    modifier = Modifier.fillMaxSize()
                ) { (glow, path) ->
                    if (glow) {
                        com.nendo.argosy.ui.components.CoverGlowBackdrop(
                            palette = com.nendo.argosy.ui.common.rememberCoverGlowPalette(),
                            modifier = Modifier.fillMaxSize()
                        )
                        val glowDim = pageSettings.dimAlpha
                        if (glowDim > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = glowDim))
                            )
                        }
                    } else if (path != null) {
                        val pageBlur = pageSettings.backdropBlurPercent.backgroundBlurDp
                        com.nendo.argosy.ui.components.PageBackdrop(
                            path = path,
                            modifier = Modifier
                                .fillMaxSize()
                                .let { if (pageBlur > 0.dp) it.blur(pageBlur) else it }
                        )
                        val dimAlpha = pageSettings.dimAlpha
                        if (dimAlpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = dimAlpha))
                            )
                        }
                    }
                }
            }
            if (showArtLayer) {
                CarouselBackdrop(
                    art = effectiveBackgroundPath?.let { CarouselArt(it, backgroundIsScreenshot, runningFrameKey) },
                    look = CarouselArtLook(
                        blur = uiState.homeArtBlur.backgroundBlurDp,
                        saturation = saturationFraction,
                        opacity = opacityFraction
                    ),
                    travel = carouselTravel,
                    settle = { columnsTakeover.box },
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = backgroundAlpha }
                )
            }

            if (!isColumns && !previewBlocked && (uiState.isVideoPreviewLoading || uiState.isVideoPreviewActive)) {
                val videoAlpha by animateFloatAsState(
                    targetValue = if (uiState.isVideoPreviewActive) 1f else 0f,
                    animationSpec = tween(Motion.durationMedium),
                    label = "videoAlpha"
                )
                uiState.videoPreviewClip?.let { clip ->
                    val videoId = clip.key
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = videoAlpha }
                    ) {
                        GameVideoPlayer(
                            clip = clip,
                            muted = videoMuted,
                            onReady = {
                                viewModel.activateVideoPreview(
                                    videoId,
                                    currentPreviewBlocked,
                                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                )
                            },
                            onError = {
                                if (viewModel.uiState.value.videoPreviewId == videoId) {
                                    viewModel.cancelVideoPreviewLoading()
                                }
                            }
                        )
                        if (uiState.videoBehindMenu) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .background(Color.Black.copy(alpha = uiState.videoWallpaperDim.alpha))
                            )
                        }
                    }
                }
            }

            if (isCarousel && showArtLayer) {
                CarouselScrim(
                    showsData = !presentationUp,
                    shown = { 1f - columnsTakeover.push },
                    modifier = Modifier.fillMaxSize()
                )
            }

        BoxWithConstraints(modifier = Modifier
            .fillMaxSize()
            .then(swipeGestureModifier)
        ) {
            val footerHeight = if (presentationUp) {
                (if (dockOnControl) dockHeight else 0.dp) + chromeVerticalPadding
            } else {
                withNavBarClearance(0.dp)
            }
            val edge = if (maxWidth.value < ComponentDefaults.Carousel.compactWidthDp) {
                Dimens.spacingMd
            } else {
                Dimens.spacingLg
            }
            val railHeight = if (fillsScreen) {
                maxHeight
            } else {
                (maxHeight - headerBlockHeight - footerHeight - edge).coerceAtLeast(0.dp)
            }
            val railTop = if (fillsScreen) 0.dp else headerBlockHeight
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .offset(y = railTop)
                    .then(
                        if (isColumns || fillsScreen) {
                            Modifier
                        } else {
                            Modifier.offset(x = videoModeRailOffsetX, y = videoModeFooterOffset)
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(railHeight)
                ) {
                    when {
                        uiState.isLoading -> {
                            LoadingState()
                        }
                        uiState.isEditingSections -> HomeSectionsEditPage(uiState, arts, viewModel)
                        isCustomGrid -> {
                            val showsTiles = uiState.customGrid.tiles.isNotEmpty()
                            LaunchedEffect(showsTiles) {
                                if (showsTiles && com.nendo.argosy.ui.startup.HomeBootLog.claim("compose.tiles")) {
                                    com.nendo.argosy.ui.startup.HomeBootLog.mark(
                                        "HomeScreen first composition with tiles, pending ${uiState.pendingTileIds.size}"
                                    )
                                }
                            }
                            val pageSettings = uiState.customGrid.heardPageSettings
                            com.nendo.argosy.ui.components.PageThemePlayer(
                                filePath = pageSettings.audioPath.takeIf {
                                    pageSettings.audioKind ==
                                        com.nendo.argosy.data.local.entity.PageAudioKind.THEME
                                }
                            )
                            androidx.compose.runtime.CompositionLocalProvider(LocalFrostedBackdrop provides null) {
                            HomeGridEditorFrame(
                                grid = uiState.customGrid,
                                viewModel = viewModel,
                                remote = gridEditorRemote,
                                modifier = Modifier.padding(top = if (presentationUp) edge else 0.dp)
                            ) {
                            com.nendo.argosy.ui.components.CustomGridSurface(
                                state = uiState.customGrid,
                                contentFor = { tile -> uiState.tileContentFor(tile, context) },
                                columns = uiState.customGrid.gridConfig.columns,
                                rows = uiState.customGrid.gridConfig.rows,
                                showCursor = !uiState.appBarFocused && uiState.customGrid.showsGridCursor,
                                highlightedSection = uiState.customGrid.focusedSectionLines
                                    ?.takeUnless { uiState.appBarFocused },
                                onCellTap = { cell ->
                                    val grid = uiState.customGrid
                                    val onFocused = grid.tileAt(cell)
                                        ?.let { it == grid.focusedTile }
                                        ?: (cell == grid.cell)
                                    when {
                                        grid.isEditing -> viewModel.moveEditingTileTo(cell)
                                        uiState.appBarFocused -> {
                                            viewModel.releaseAppBar()
                                            viewModel.setCustomGridCell(cell)
                                        }
                                        onFocused && grid.isEditMode -> {
                                            viewModel.setCustomGridCell(cell)
                                            inputHandler.onConfirm()
                                        }
                                        onFocused -> inputHandler.onConfirm()
                                        else -> viewModel.setCustomGridCell(cell)
                                    }
                                },
                                onSwipePage = { delta ->
                                    viewModel.releaseAppBar()
                                    viewModel.turnCustomGridPage(delta)
                                },
                                onTileDrag = { cell -> viewModel.moveEditingTileTo(cell) },
                                onTileResize = { cell -> viewModel.resizeEditingTileTo(cell) },
                                onToggleEditMode = { viewModel.toggleTileEditMode() },
                                onCommitEdit = { viewModel.commitTileEdit() },
                                onTakeAudio = { viewModel.videoPreviewDelegate.holdForTileAudio() },
                                onReleaseAudio = { viewModel.videoPreviewDelegate.releaseTileAudio() },
                                onPlaybackPosition = { path, position ->
                                    viewModel.rememberTilePlaybackPosition(path, position)
                                },
                                showEmptySlots = uiState.customGrid.gridConfig.showEmptySlots,
                                onShapeResolved = viewModel::setCustomGridShape,
                                onAddPage = { viewModel.confirmAddPage() },
                                onHiddenTilesTap = viewModel::openHiddenCustomGridTiles,
                                onTileLongPress = { cell ->
                                    viewModel.releaseAppBar()
                                    viewModel.setCustomGridCell(cell)
                                    if (uiState.customGrid.isEditMode) {
                                        if (uiState.customGrid.tileAt(cell) != null) {
                                            inputHandler.onLongConfirm()
                                        } else {
                                            inputHandler.onConfirm()
                                        }
                                    } else {
                                        inputHandler.onTouchLongPress()
                                    }
                                },
                                onBadgeTap = { tileId, index ->
                                    viewModel.releaseAppBar()
                                    viewModel.openRaTileBadge(tileId, index)
                                },
                                onBandTap = {
                                    viewModel.releaseAppBar()
                                    inputHandler.onConfirm()
                                },
                                onStackCardTap = { index ->
                                    viewModel.releaseAppBar()
                                    if (!viewModel.moveLibraryStackTo(index)) inputHandler.onConfirm()
                                },
                                onStackStep = { delta -> viewModel.stepLibraryStack(delta) },
                                downloadIndicatorFor = {
                                    downloadIndicators.value[it] ?: GameDownloadIndicator.NONE
                                },
                                onCoverLoadFailed = viewModel::repairCoverImage,
                                onCoverLoaded = viewModel::extractGradientForGame,
                                onPosterLoaded = viewModel::extractGradientForMedia,
                                useBoxArt = uiState.boxArt3d,
                                modifier = Modifier.fillMaxSize()
                            )
                            }
                            }
                        }
                        isColumns && !uiState.columns.isLoaded -> LoadingState()
                        isColumns && uiState.columns.columns.isEmpty() -> EmptyState(
                            serverState = uiState.serverState,
                            currentRow = HomeRow.Continue,
                            isPinnedLoading = false,
                            onSync = { viewModel.syncFromRomm() }
                        )
                        isColumns -> com.nendo.argosy.ui.screens.home.columns.HomeColumnsSurface(
                            uiState = uiState,
                            showFocus = !uiState.appBarFocused,
                            takeover = columnsTakeover,
                            onSlotCount = viewModel::setColumnSlotCount,
                            onFocusedWindow = { focusedColumnBounds = it },
                            onColumnTap = { offset ->
                                viewModel.releaseAppBar()
                                if (offset == 0) inputHandler.onConfirm() else viewModel.moveColumn(offset)
                            },
                            onColumnLongPress = {
                                viewModel.releaseAppBar()
                                inputHandler.onTouchLongPress()
                            },
                            onCoverLoadFailed = viewModel::repairCoverImage,
                            onCoverLoaded = viewModel::extractGradientForGame,
                            downloadIndicatorFor = { item ->
                                when (item) {
                                    is HomeRowItem.Game ->
                                        downloadIndicators.value[item.game.id] ?: GameDownloadIndicator.NONE
                                    is HomeRowItem.Media -> mediaDownloadProgress.value.indicatorFor(item.media)
                                    is HomeRowItem.ViewAll, is HomeRowItem.Section -> GameDownloadIndicator.NONE
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            bottomInset = footerHeight,
                            underText = {
                                if (!previewBlocked && uiState.videoBehindMenu) columnsVideo()
                            }
                        )
                        isCarousel -> {
                            val carouselActions = remember(viewModel, inputHandler) {
                                CarouselCoverActions(
                                    onTap = { index -> if (viewModel.focusForTap(index)) inputHandler.onConfirm() },
                                    onLongPress = viewModel::handleItemLongPress,
                                    onFocus = { index -> viewModel.focusForTap(index) },
                                    onCoverLoadFailed = viewModel::repairCoverImage,
                                    onCoverLoaded = viewModel::extractGradientForGame,
                                    onPosterLoaded = viewModel::extractGradientForMedia
                                )
                            }
                            HomeCarouselSurface(
                                state = rememberCarouselSurfaceState(uiState, showsData = !presentationUp),
                                travel = carouselTravel,
                                style = CarouselCoverStyle(
                                    showPlatformBadge = uiState.carouselConfig.showPlatformBadge &&
                                        uiState.currentRow !is HomeRow.Platform &&
                                        uiState.currentRow != HomeRow.Steam && uiState.currentRow != HomeRow.Android,
                                    useBoxArt = uiState.boxArt3d,
                                    newBadgePlacement = uiState.newBadgePlacement,
                                    showDownloadedIndicator = showDownloadedDot,
                                    repairedCoverPaths = uiState.repairedCoverPaths
                                ),
                                bottomInset = footerHeight,
                                leaving = { columnsTakeover.push },
                                downloadIndicatorFor = { item ->
                                    when (item) {
                                        is HomeRowItem.Game ->
                                            downloadIndicators.value[item.game.id] ?: GameDownloadIndicator.NONE
                                        is HomeRowItem.Media -> mediaDownloadProgress.value.indicatorFor(item.media)
                                        is HomeRowItem.ViewAll, is HomeRowItem.Section -> GameDownloadIndicator.NONE
                                    }
                                },
                                actions = carouselActions,
                                onSelectSection = { index ->
                                    uiState.availableRows.getOrNull(index)?.let(viewModel::selectRow)
                                },
                                placeholder = {
                                    if (uiState.isOverview) {
                                        HomeOverviewPage(
                                            uiState = uiState,
                                            arts = arts,
                                            viewModel = viewModel,
                                            sidePadding = ComponentDefaults.HomeCarousel.edgeDp.dp,
                                            bottomInset = footerHeight,
                                            onConfirm = { inputHandler.onConfirm() },
                                            onHold = { inputHandler.onTouchLongPress() }
                                        )
                                    } else {
                                        HomeRowFallbackContent(uiState, onSync = { viewModel.syncFromRomm() })
                                    }
                                }
                            )
                        }
                        isRetro -> com.nendo.argosy.ui.screens.home.retro.RetroHomeHost(
                            uiState = uiState,
                            viewModel = viewModel,
                            input = retroInput,
                            holdsDock = dockOnControl,
                            onHold = { inputHandler.onTouchLongPress() },
                            onGameSelect = onGameSelect,
                            indicatorFor = { item ->
                                when (item) {
                                    is HomeRowItem.Game ->
                                        downloadIndicators.value[item.game.id] ?: GameDownloadIndicator.NONE
                                    is HomeRowItem.Media -> mediaDownloadProgress.value.indicatorFor(item.media)
                                    is HomeRowItem.ViewAll, is HomeRowItem.Section -> GameDownloadIndicator.NONE
                                }
                            }
                        )
                        isAutoGrid -> HomeGamesSurface(
                            uiState = uiState,
                            arts = arts,
                            viewModel = viewModel,
                            dimsArt = showArtLayer,
                            bottomInset = footerHeight,
                            statusWidth = headerBlockWidth,
                            downloadIndicatorFor = { downloadIndicators.value[it] ?: GameDownloadIndicator.NONE },
                            onConfirm = { inputHandler.onConfirm() },
                            onHold = { inputHandler.onTouchLongPress() }
                        )
                    }
                }

                val focusedGame = uiState.focusedGame
                if (dockReorder?.controller == true) {
                    FooterHints(
                        hints = com.nendo.argosy.ui.components.liftedReorderHints(
                            move = stringResource(R.string.dock_hint_move),
                            cancel = stringResource(R.string.dock_hint_cancel),
                            moveButton = InputButton.DPAD_HORIZONTAL
                        ),
                        forced = true,
                        onHintClick = { button ->
                            when (button) {
                                InputButton.A -> dockReorderInputHandler.onConfirm()
                                InputButton.B -> dockReorderInputHandler.onBack()
                                else -> Unit
                            }
                        }
                    )
                    NavBarClearanceSpacer()
                } else if (uiState.appBarFocused) {
                    if (uiState.appBarIndex in uiState.homeApps.indices) {
                        NavBarClearanceSpacer()
                    }
                } else if (isRetro || (isColumns && focusedGame == null && uiState.focusedMedia == null)) {
                    NavBarClearanceSpacer()
                } else if (isCustomGrid) {
                    com.nendo.argosy.ui.home.grid.CustomGridFooterHints(
                        grid = uiState.customGrid,
                        hasFocusedGame = focusedGame != null,
                        focusedIsFavorite = focusedGame?.isFavorite == true,
                        pickerUi = gridPickerUi,
                        viewModel = viewModel,
                        inputHandler = inputHandler
                    )
                    NavBarClearanceSpacer()
                } else if (uiState.isEditingSections || (isCarousel && uiState.carouselRow == CarouselFocusRow.SECTIONS)) {
                    NavBarClearanceSpacer()
                } else if (uiState.isOverview) {
                    if (!isAutoGrid || uiState.gamesFocus.onGames) {
                        FooterHints(
                            hints = listOf(
                                InputButton.Y to stringResource(R.string.home_sections_hint_edit),
                                InputButton.X to stringResource(R.string.card_art_hint_home)
                            ),
                            onHintClick = { button ->
                                if (button == InputButton.X) inputHandler.onContextMenu() else inputHandler.onSecondaryAction()
                            }
                        )
                    }
                    NavBarClearanceSpacer()
                } else if (uiState.isMediaRow || uiState.focusedMedia != null) {
                    val focusedMedia = uiState.focusedMedia
                    val mediaRefreshLabel = stringResource(R.string.home_footer_media_refresh)
                    val mediaDetailsLabel = stringResource(R.string.home_footer_media_details)
                    FooterHints(
                        hints = listOf(
                            if (focusedMedia == null) {
                                InputButton.A to mediaRefreshLabel
                            } else {
                                InputButton.Y to mediaDetailsLabel
                            }
                        ),
                        onHintClick = { button ->
                            when (button) {
                                InputButton.A -> inputHandler.onConfirm()
                                InputButton.Y -> inputHandler.onSecondaryAction()
                                else -> Unit
                            }
                        }
                    )
                    NavBarClearanceSpacer()
                } else {
                    val coverFocused = focusedGame != null &&
                        (!isAutoGrid || (uiState.gamesFocus.onGames && uiState.gamesConfig.mode != GamesLayoutMode.LIST))
                    if (coverFocused) {
                        FooterHints(
                            hints = cornerGameButtonHints(
                                view = GameButtonView.HOME,
                                focusedIsFavorite = focusedGame?.isFavorite == true,
                                overTiles = isAutoGrid
                            ),
                            onHintClick = LocalHintTapDispatch.current
                        )
                    }
                    NavBarClearanceSpacer()
                }
            }
        }
        }

        if (isColumns && !previewBlocked && !uiState.videoBehindMenu) columnsVideo()

        Box(
            modifier = Modifier
                .align(if (fillsScreen) Alignment.TopEnd else Alignment.TopCenter)
                .then(if (fillsScreen) Modifier else Modifier.fillMaxWidth())
                .graphicsLayer {
                    val push = columnsTakeover.push
                    translationY = -push * size.height
                    alpha = 1f - push
                }
                .then(if (fillsScreen) Modifier else swipeGestureModifier)
                .onSizeChanged { size ->
                    val measured = with(localDensity) { size.height.toDp() }
                    if (measured != headerBlockHeight) headerBlockHeight = measured
                    val measuredWidth = with(localDensity) { size.width.toDp() }
                    if (measuredWidth != headerBlockWidth) headerBlockWidth = measuredWidth
                }
        ) {
            val runningUnderCursor = uiState.focusedGame?.id
                ?.takeIf { com.nendo.argosy.ui.common.LocalRunningGames.current.isRunning(it) }
            androidx.compose.runtime.CompositionLocalProvider(
                com.nendo.argosy.ui.common.LocalHighlightedRunningGame provides runningUnderCursor
            ) {
            HomeHeader(
                isStacked = isPortrait,
                showStatus = !presentationUp && !isRetro &&
                    (!isPortrait || com.nendo.argosy.ui.components.LocalTransientHomeStatusVisible.current),
                statusCovered = com.nendo.argosy.ui.components.LocalStatusPillCovered.current ||
                    (gridPickerUi != null && !gridEditorRemote),
                edgePadding = if (isCarousel || isColumns) {
                    ComponentDefaults.HomeCarousel.statusTopDp.dp
                } else {
                    ComponentDefaults.Carousel.headerEdgePaddingDp.dp
                },
                sidePadding = if (isCarousel || isColumns) {
                    ComponentDefaults.HomeCarousel.edgeDp.dp
                } else {
                    ComponentDefaults.Carousel.headerEdgePaddingDp.dp
                },
                bottomPadding = chromeVerticalPadding,
                headerOffset = if (isColumns || fillsScreen) 0.dp else videoModeHeaderOffset,
                fillsWidth = !fillsScreen,
                showsNowPlayingLabel = !isCarousel && !isColumns
            )
            }
        }

        val focusPickerIndex by (
            dsmForFocus?.focusPickerIndex
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }
            ).collectAsState()
        val focusDisplays = remember(hasPresentationScreen, focusPickerOpen) {
            dsmForFocus?.focusableDisplays()?.map { screen ->
                com.nendo.argosy.ui.components.DisplayFocusTarget(screen.displayId, screen.number)
            }.orEmpty()
        }
        val canSwapRoles = com.nendo.argosy.ui.dualscreen.selectSwapModeState() != null
        if (dockOnControl && !uiState.isEditingSections) {
            val dock: @Composable (Modifier) -> Unit = { place ->
                com.nendo.argosy.ui.components.LauncherDock(
                    apps = uiState.homeApps,
                    reorder = dockReorder,
                    onAppClick = { viewModel.launchTileApp(it) },
                    onAppHold = { viewModel.openDockAppMenuFor(it) },
                    onOpenDrawer = { viewModel.openAppsScreen() },
                    focusDisplays = focusDisplays,
                    focusPickerOpen = focusPickerOpen,
                    focusPickerIndex = focusPickerIndex,
                    canSwapRoles = canSwapRoles,
                    toolsOpen = uiState.appBarToolsOpen,
                    toolIndex = uiState.appBarToolIndex,
                    onToolsToggle = viewModel::toggleAppBarTools,
                    onToolFocus = viewModel::focusAppBarTool,
                    onToolsDismiss = viewModel::dismissAppBarTools,
                    topPadding = chromeVerticalPadding,
                    focusedIndex = if (uiState.appBarFocused) {
                        uiState.appBarIndex
                    } else {
                        com.nendo.argosy.ui.components.APP_BAR_NOTHING_FOCUSED
                    },
                    onKeyboardToggle = {
                        com.nendo.argosy.DualScreenManagerHolder.instance?.toggleUpperKeyboard()
                    },
                    onHeightChanged = { if (it != dockHeight) dockHeight = it },
                    modifier = place
                )
            }
            if (isRetro) {
                com.nendo.argosy.ui.screens.home.retro.RetroDock(uiState, Modifier.matchParentSize(), dock)
            } else {
                dock(Modifier.align(Alignment.BottomCenter))
            }
        }

        uiState.appBarMenu?.let { menu ->
            com.nendo.argosy.ui.components.AppLaunchMenu(
                appLabel = menu.label,
                rows = menu.rows,
                focusIndex = menu.focusIndex,
                isOnSecondaryHome = menu.isPinned,
                onSelect = { index ->
                    viewModel.moveAppBarAppMenu(index - menu.focusIndex)
                    viewModel.confirmAppBarAppMenu()
                },
                onDismiss = { viewModel.dismissAppBarAppMenu() }
            )
        }

        val gameMenuPaused = uiState.focusedGame?.let { downloadIndicators.value[it.id]?.isPaused } == true
        com.nendo.argosy.ui.gameoptions.GameOptionsMenu(
            controller = viewModel.gameMenuDelegate.options,
            title = uiState.focusedGame?.title.orEmpty(),
            rows = remember(uiState, gameMenuPaused) { homeGameOptionRows(uiState, gameMenuPaused) },
            onAction = { row -> viewModel.runGameOption(row, onGameSelect) },
            onDismiss = viewModel::closeGameMenu,
            wrapMode = { viewModel.menuWrapMode }
        )

        CardArtHost(cardArt)
        com.nendo.argosy.ui.screens.home.games.HomeSettingsPanelHost(uiState, viewModel.gamesLayout)
        com.nendo.argosy.ui.common.GameConfirmHost(viewModel.gameConfirm)
        com.nendo.argosy.ui.screens.running.RunningGameCloseHost(viewModel.runningGameMenu)
        com.nendo.argosy.ui.screens.stream.StreamLaunchHost(viewModel.streamLauncher)

        val siblingChoiceState by viewModel.siblingChoiceState.collectAsState()
        com.nendo.argosy.ui.screens.common.SiblingChoiceModalHost(
            state = siblingChoiceState,
            onMove = viewModel::moveSiblingChoiceFocus,
            onFocus = viewModel::setSiblingChoiceFocus,
            onConfirm = viewModel::confirmSiblingChoice,
            onDismiss = viewModel::dismissSiblingChoice
        )

        val pendingTileAdd = uiState.customGrid.pendingAdd
        if (pendingTileAdd != null) {
            com.nendo.argosy.ui.primitives.ArgosyConfirmModal(
                title = stringResource(R.string.home_tile_add_title),
                message = stringResource(R.string.home_tile_add_message, pendingTileAdd.title),
                confirmLabel = stringResource(R.string.home_tile_add_confirm),
                cancelLabel = stringResource(R.string.home_tile_add_cancel),
                focusedIndex = uiState.customGrid.pendingAddFocusIndex,
                onConfirm = viewModel::confirmPendingTileAdd,
                onDismiss = viewModel::dismissPendingTileAdd
            )
        }

        com.nendo.argosy.ui.home.grid.CustomGridTileMenu(
            uiState = uiState,
            onSelect = { index ->
                viewModel.moveTileMenuFocus(index - uiState.customGrid.menuFocusIndex)
                viewModel.confirmTileMenu()
            },
            onDismiss = viewModel::closeTileMenu
        )

        val openFolder = uiState.customGrid.openFolder
        val folderOverlay = uiState.customGrid.folderOverlay
        if (openFolder != null && folderOverlay != null) {
            val folderTarget = openFolder.target as? com.nendo.argosy.domain.model.HomeTileTargetRef.Folder
            val folderLook = uiState.customGrid.openFolderAppearance
            val editingFolder = uiState.customGrid.isEditMode
            com.nendo.argosy.ui.components.FolderOverlay(
                title = folderTarget?.name.orEmpty(),
                countLabel = uiState.tileContentFor(openFolder, context)?.subtitle,
                members = uiState.customGrid.openFolderMembers,
                contentFor = { tile -> uiState.tileContentFor(tile, context) },
                focusIndex = folderOverlay.focusIndex,
                isLoading = folderOverlay.isLoading,
                isAuto = uiState.customGrid.isOpenFolderAuto,
                columns = folderLook.memberSize.columns,
                accent = folderLook.accent.color,
                backdropPath = uiState.folderBackdropPath(openFolder),
                blurBackdrop = folderLook.backdrop == com.nendo.argosy.domain.model.FolderBackdropStyle.COVER_BLURRED,
                inputHandler = inputHandler.folderOverlayInput,
                isFocusLifted = uiState.customGrid.isHoldingMember,
                onFocusMember = viewModel::focusFolderMember,
                onActivateFocused = {
                    viewModel.focusFolderMember(folderOverlay.focusIndex)
                    inputHandler.folderOverlayInput.onConfirm()
                },
                onRemoveFocused = if (uiState.customGrid.isOpenFolderAuto || editingFolder) {
                    null
                } else {
                    { viewModel.removeFocusedFolderMember() }
                },
                onDismiss = {
                    if (editingFolder) {
                        viewModel.setEditorLevel(com.nendo.argosy.ui.components.EditorLevel.TILE)
                    } else {
                        viewModel.closeFolder()
                    }
                }
            )
            if (uiState.customGrid.isFolderZoomed) {
                Box(modifier = Modifier.fillMaxSize()) {
                    HomeGridEditorHost(
                        grid = uiState.customGrid,
                        viewModel = viewModel,
                        remote = gridEditorRemote,
                        overFolder = true
                    )
                }
            }
        }

        val folderNaming = uiState.customGrid.folderNaming
        if (folderNaming != null) {
            androidx.compose.runtime.key(folderNaming) {
                com.nendo.argosy.ui.screens.collections.dialogs.CollectionNameDialog(
                    title = stringResource(R.string.ui_folder_name_title_rename),
                    label = stringResource(R.string.ui_folder_name_label),
                    confirmLabel = stringResource(R.string.ui_folder_name_confirm),
                    cancelLabel = stringResource(R.string.ui_folder_name_cancel),
                    initialName = folderNaming.initialName,
                    gamepadInput = true,
                    onDismiss = viewModel::cancelFolderNaming,
                    onSubmit = viewModel::submitFolderName
                )
            }
        }

        val gridPickers = viewModel.gridPickers
        val gridPickerInput = remember(gridPickers) { com.nendo.argosy.ui.home.grid.GridPickerInput(gridPickers) }
        com.nendo.argosy.ui.input.ModalInputEffect(active = gridPickerUi != null, handler = gridPickerInput)
        val remotePickerSearch = gridPickerUi?.search?.takeIf { gridEditorRemote }
        if (remotePickerSearch != null) {
            com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession(
                open = remotePickerSearch.keyboardOpen,
                label = remotePickerSearch.placeholderRes?.let { stringResource(it) }
                    ?: stringResource(R.string.ui_modal_search_placeholder),
                text = remotePickerSearch.query,
                onTextChange = gridPickers::setQuery,
                onSubmit = gridPickers::closeKeyboard,
                onClose = gridPickers::closeKeyboard,
                submitLabel = stringResource(R.string.ui_modal_search_keyboard_submit)
            )
        }
        com.nendo.argosy.ui.components.PickerDrawer(
            ui = gridPickerUi?.takeIf { !gridEditorRemote },
            onSelectTab = gridPickers::selectTab,
            onSelectRow = gridPickers::selectRow,
            onDismiss = gridPickers::dismiss,
            onQueryChange = gridPickers::setQuery,
            onOpenKeyboard = { gridPickers.openSearch() },
            onCloseKeyboard = gridPickers::closeKeyboard
        )

        val mediaTileSetup = uiState.mediaTileSetup
        if (mediaTileSetup != null && uiState.showMediaTileSetup) {
            com.nendo.argosy.ui.components.MediaTileSetupModal(
                setup = mediaTileSetup,
                onSelect = viewModel::confirmMediaTileSetupAt,
                onCommit = {
                    viewModel.confirmMediaTileSetupAt(mediaTileSetup.picker.confirmIndex)
                },
                onDismiss = viewModel::backFromMediaTileSetup
            )
        }

        val mediaTileNotice = uiState.mediaTileNotice
        if (mediaTileNotice != null) {
            com.nendo.argosy.ui.primitives.ArgosyConfirmModal(
                title = if (mediaTileNotice.placesOnDecline) {
                    stringResource(R.string.home_media_tile_notice_local_title)
                } else {
                    stringResource(R.string.home_media_tile_notice_download_title)
                },
                message = listOfNotNull(
                    mediaTileNotice.message,
                    mediaTileNotice.warning
                ).joinToString("\n\n"),
                confirmLabel = stringResource(mediaTileNotice.confirmLabelRes),
                cancelLabel = stringResource(mediaTileNotice.declineLabelRes),
                focusedIndex = mediaTileNotice.buttonIndex,
                onConfirm = viewModel::confirmMediaTileNotice,
                onDismiss = viewModel::dismissMediaTileNotice
            )
        }

        if (uiState.showTileFileBrowser) {
            val choosingBackground = uiState.customGrid.pendingBackgroundPage != null
            val choosingDecor = uiState.customGrid.pendingPicture != null
            com.nendo.argosy.ui.filebrowser.FileBrowserScreen(
                mode = com.nendo.argosy.ui.filebrowser.FileBrowserMode.FILE_SELECTION,
                title = when {
                    choosingBackground -> stringResource(R.string.home_tile_file_browser_backdrop_title)
                    choosingDecor -> stringResource(R.string.home_tile_file_browser_decor_title)
                    else -> stringResource(R.string.home_tile_file_browser_video_title)
                },
                fileFilter = com.nendo.argosy.ui.filebrowser.FileFilter(
                    extensions = when {
                        choosingBackground -> PAGE_BACKGROUND_EXTENSIONS
                        choosingDecor -> DECOR_IMAGE_EXTENSIONS
                        else -> com.nendo.argosy.core.media.VideoFileTypes.EXTENSIONS
                    }
                ),
                initialPath = when {
                    choosingBackground -> uiState.customGrid.pendingBackgroundFile
                    choosingDecor -> uiState.customGrid.pendingPictureFile
                    else -> null
                },
                onPathSelected = viewModel::placeLocalVideoTile,
                onDismiss = viewModel::closeTileFileBrowser
            )
        }

        AnimatedVisibility(
            visible = uiState.showAddToCollectionModal,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AddToCollectionModal(
                collections = uiState.collections.map { c ->
                    CollectionItem(c.id, c.name, c.isInCollection)
                },
                focusIndex = uiState.collectionModalFocusIndex,
                showCreateOption = true,
                onToggleCollection = viewModel::toggleGameInCollection,
                onCreate = viewModel::showCreateCollectionFromModal,
                onDismiss = viewModel::dismissAddToCollectionModal
            )
        }

        if (uiState.showCreateCollectionDialog) {
            CreateCollectionDialog(
                onDismiss = viewModel::hideCreateCollectionDialog,
                onCreate = { name ->
                    viewModel.createCollectionFromModal(name)
                }
            )
        }

        uiState.discPickerState?.let { pickerState ->
            DiscPickerModal(
                discs = pickerState.discs,
                focusIndex = uiState.discPickerFocusIndex,
                onSelectDisc = viewModel::selectDisc,
                onDismiss = viewModel::dismissDiscPicker
            )
        }

        uiState.memcardPickerState?.let { pickerState ->
            MemcardPickerModal(
                cards = pickerState.cards,
                focusIndex = uiState.memcardPickerFocusIndex,
                selectedCardPath = null,
                onSelectCard = viewModel::selectMemcard,
                onDismiss = viewModel::dismissMemcardPicker
            )
        }

        MediaItemMenuHost(
            itemMenu = viewModel.mediaDelegate.itemMenu,
            onOpenDetails = onMediaSelect,
            onStartOver = viewModel::startMediaOver
        )

        uiState.changelogEntry?.let { entry ->
            ChangelogModal(
                entry = entry,
                focusedButton = uiState.changelogFocus,
                onDismiss = { viewModel.dismissChangelog() },
                onAction = { action ->
                    onChangelogAction(viewModel.handleChangelogAction(action))
                },
                onOffer = { offer ->
                    viewModel.dismissChangelog()
                    onNavigateToSettings(offer.settingsSection.name)
                }
            )
        }

        if (uiState.inputTourOpen) {
            InputTourModal(
                tour = viewModel.inputTour,
                onFinish = finishInputTour,
                onOpenControls = openControlsFromTour
            )
        }
        uiState.classicOffer?.takeUnless { uiState.isLoading }?.let { focus ->
            ClassicOfferModal(focus, onAnswer = viewModel::answerClassicOffer) { modifier ->
                com.nendo.argosy.ui.screens.home.retro.RetroHomePreview(uiState, retroInput, modifier)
            }
        }
    }
    }
        }
    }
}

@Composable
private fun SplashOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(materialColor(SurfaceRole.CANVAS)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            Text(
                text = "ARGOSY",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 8.sp
            )
            BusyIndicator(
                modifier = Modifier.size(Dimens.iconLg),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun HomeHeader(
    isStacked: Boolean,
    showStatus: Boolean,
    statusCovered: Boolean,
    edgePadding: Dp,
    sidePadding: Dp,
    bottomPadding: Dp,
    headerOffset: androidx.compose.ui.unit.Dp = 0.dp,
    fillsWidth: Boolean = true,
    showsNowPlayingLabel: Boolean = true
) {
    val statusVisible = showStatus && hasStatusBarContent(
        LocalStatusBarItems.current,
        LocalArtworkScraping.current
    )
    val statusAlpha by animateFloatAsState(
        targetValue = if (statusCovered) 0f else 1f,
        animationSpec = tween(if (reducedMotion()) 0 else Motion.durationSlide),
        label = "home-status-pill"
    )
    val statusFade = Modifier.graphicsLayer { alpha = statusAlpha }
    if (!statusVisible) return
    val statusCorners = if (isStacked) TOP_CORNERS else END_TOP_CORNER
    Row(
        modifier = Modifier
            .then(if (fillsWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(start = sidePadding, top = edgePadding, end = sidePadding, bottom = bottomPadding)
            .offset(y = headerOffset),
        horizontalArrangement = if (isStacked) Arrangement.Center else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SystemStatusBar(
            modifier = statusFade,
            reservesCorners = statusCorners,
            showsNowPlayingLabel = showsNowPlayingLabel
        )
    }
}

private val TOP_CORNERS = setOf(NoticeCorner.TOP_START, NoticeCorner.TOP_END)
private val END_TOP_CORNER = setOf(NoticeCorner.TOP_END)

private val DECOR_IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp")

private val PAGE_BACKGROUND_EXTENSIONS: Set<String> =
    setOf("png", "jpg", "jpeg", "webp", "gif") + com.nendo.argosy.core.media.VideoFileTypes.EXTENSIONS


