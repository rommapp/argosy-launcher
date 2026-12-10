package com.nendo.argosy.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.promptMessageRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.focusable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import android.content.Intent
import com.nendo.argosy.ui.util.doubleTapNoFocus
import com.nendo.argosy.ui.util.launcherContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.nendo.argosy.libretro.LibretroActivity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nendo.argosy.ui.components.BackgroundSyncConflictDialog
import com.nendo.argosy.ui.components.SyncOverlay
import com.nendo.argosy.ui.components.FloatingNavBar
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.revealOnBottomEdgeTouch
import com.nendo.argosy.ui.components.FooterHost
import com.nendo.argosy.ui.components.FooterHostController
import com.nendo.argosy.ui.components.LocalFooterHost
import com.nendo.argosy.ui.components.LocalFooterHostVisible
import com.nendo.argosy.ui.components.isBarVisible
import com.nendo.argosy.ui.components.LocalNavBarClearance
import com.nendo.argosy.ui.components.LocalFrostedBackdrop
import com.nendo.argosy.ui.components.frostedBackdropSource
import com.nendo.argosy.ui.components.rememberFrostedBackdrop
import com.nendo.argosy.ui.components.LocalStatusPillCovered
import com.nendo.argosy.ui.components.LocalTransientHomeStatusVisible
import com.nendo.argosy.data.sync.ConflictResolution
import com.nendo.argosy.ui.components.MainDrawer
import com.nendo.argosy.ui.components.QuickSettingsInputRouter
import com.nendo.argosy.ui.components.QuickSettingsPage
import com.nendo.argosy.ui.components.QuickSettingsPanel
import com.nendo.argosy.ui.components.connections.QuickConnectionsEffects
import com.nendo.argosy.ui.components.connections.QuickConnectionsInputHandler
import com.nendo.argosy.ui.components.connections.QuickConnectionsModals
import com.nendo.argosy.ui.components.connections.QuickSettingsConnectionsPage
import com.nendo.argosy.ui.components.friends.QuickFriendsInputHandler
import com.nendo.argosy.ui.components.friends.QuickFriendsModals
import com.nendo.argosy.ui.components.friends.QuickSettingsFriendsPage
import com.nendo.argosy.ui.components.musicplayer.MusicPlayerInputHandler
import com.nendo.argosy.ui.components.musicplayer.MusicPlayerViewModel
import com.nendo.argosy.ui.components.musicplayer.QuickSettingsMusicPage
import com.nendo.argosy.ui.components.NetplayInviteModal
import com.nendo.argosy.ui.components.NetplayJoinModal
import com.nendo.argosy.ui.input.NetplayJoinInputHandler
import com.nendo.argosy.data.netplay.NetplayJoinState
import com.nendo.argosy.data.netplay.VerifySubState
import com.nendo.argosy.ui.components.CoreCrashModal
import com.nendo.argosy.ui.components.SaveConflictModal
import com.nendo.argosy.ui.components.ScreenDimmerOverlay
import com.nendo.argosy.ui.input.BackgroundConflictInputHandler
import com.nendo.argosy.ui.input.CapturingInputHandler
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.HapticPattern
import com.nendo.argosy.ui.input.HomePress
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.input.LocalABIconsSwapped
import com.nendo.argosy.ui.input.LocalXYIconsSwapped
import com.nendo.argosy.ui.input.LocalSwapStartSelect
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.input.UiShortcutGate
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.navigation.NavBarVisibility
import com.nendo.argosy.ui.navigation.NavGraph
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.RouteRestore
import com.nendo.argosy.ui.navigation.concreteRoute
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.player.PlayerActivity
import com.nendo.argosy.ui.screens.player.PlayerArgs
import com.nendo.argosy.core.notification.NotificationHost
import com.nendo.argosy.ui.quickmenu.QuickMenuInputHandler
import com.nendo.argosy.ui.quickmenu.QuickMenuOverlay
import com.nendo.argosy.ui.quickmenu.QuickMenuViewModel
import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val KEY_SINK_RECLAIM_GRACE_MS = 250L
private const val NAV_READY_TIMEOUT_MS = 45_000L

@Composable
fun ArgosyApp(
    viewModel: ArgosyViewModel = launcherViewModel(),
    quickMenuViewModel: QuickMenuViewModel = launcherViewModel(),
    musicPlayerViewModel: MusicPlayerViewModel = launcherViewModel(),
    onStartupComplete: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val uiState by viewModel.uiState.collectAsState()
    val drawerUiState by viewModel.drawerUiState.collectAsState()
    val isDrawerOpen by viewModel.isDrawerOpen.collectAsState()
    val isQuickSettingsOpen by viewModel.quickSettings.isOpen.collectAsState()
    val quickSettingsFocusIndex by viewModel.quickSettings.focusIndex.collectAsState()
    val quickSettingsPage by viewModel.quickSettings.page.collectAsState()
    val quickSettingsState by viewModel.quickSettings.state.collectAsState()
    val quickFriendsState by viewModel.quickFriends.state.collectAsState()
    val quickConnectionsState by viewModel.quickConnections.state.collectAsState()
    val musicPlayerUiState by musicPlayerViewModel.uiState.collectAsState()
    val screenDimmerPrefs by viewModel.screenDimmerPreferences.collectAsState()
    val isEmulatorRunning by viewModel.isEmulatorRunning.collectAsState()
    val quickMenuState by quickMenuViewModel.uiState.collectAsState()
    val saveConflictInfo by viewModel.saveConflicts.saveConflictInfo.collectAsState()
    val saveConflictButtonIndex by viewModel.saveConflicts.saveConflictButtonIndex.collectAsState()
    val backgroundConflictInfo by viewModel.saveConflicts.backgroundConflictInfo.collectAsState()
    val backgroundConflictButtonIndex by viewModel.saveConflicts.backgroundConflictButtonIndex.collectAsState()
    val backgroundConflictSnapshot by viewModel.saveConflicts.backgroundConflictSnapshot.collectAsState()
    val coreCrashPrompt by viewModel.coreCrashController.prompt.collectAsState()
    val pushedApkPrompt by viewModel.apkInstallManager.pushedPrompt.collectAsState()
    val privilegedAccessPrompt by viewModel.privilegedAccess.prompt.collectAsState()
    val sideloadCoreNotice by viewModel.retroArchSideloadCores.notice.collectAsState()
    val coreCrashFocusIndex by viewModel.coreCrashController.focusIndex.collectAsState()
    val coreCrashDownloading by viewModel.coreCrashController.downloading.collectAsState()
    val netplayInvitePrompt by viewModel.netplayInvitePrompt.collectAsState()
    val netplayInviteFocusIndex by viewModel.netplayInviteFocusIndex.collectAsState()
    val netplayJoinState by viewModel.netplayJoinState.collectAsState()
    val navRingState by viewModel.navRingState.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? com.nendo.argosy.ArgosyActivity
    val dsm = remember { com.nendo.argosy.DualScreenManagerHolder.instance }

    val companionActive by dsm?.isCompanionActive?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val isDualScreenDevice by dsm?.isDualScreenDevice?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val isRolesSwapped by dsm?.isRolesSwapped?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val menuOnPresentation by dsm?.navigationMenuOnPresentation?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val isOnHomeScreen = currentRoute == Screen.Home.route

    val isDualActive = isDualScreenDevice && companionActive
    LaunchedEffect(isDualActive, isRolesSwapped) {
        viewModel.quickSettings.setDualScreen(active = isDualActive, rolesSwapped = isRolesSwapped)
    }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) onStartupComplete()
    }

    val isOnWizard = currentRoute == Screen.FirstRun.route
    val setupActive by rememberUpdatedState(uiState.setupIncomplete || isOnWizard)
    var wasOnWizard by remember { mutableStateOf(isOnWizard) }
    LaunchedEffect(isOnWizard) {
        if (wasOnWizard && !isOnWizard && !uiState.setupIncomplete) {
            viewModel.triggerPostWizardSync {
                navController.navigate(Screen.BuildingLibrary.route)
            }
        }
        wasOnWizard = isOnWizard
    }

    LaunchedEffect(isOnWizard) {
        activity?.holdStatusBarHidden(isOnWizard)
    }

    LaunchedEffect(isOnHomeScreen) {
        activity?.isOnHomeScreen = isOnHomeScreen
        dsm?.setPrimaryOnHome(isOnHomeScreen)
    }

    val carriedRoute = remember { dsm?.primaryRoute?.value }
    LaunchedEffect(Unit) {
        val stack = carriedRoute?.let(RouteRestore::restoreStack).orEmpty()
        if (stack.isEmpty()) return@LaunchedEffect
        val entry = withTimeoutOrNull(NAV_READY_TIMEOUT_MS) {
            navController.currentBackStackEntryFlow.first()
        } ?: return@LaunchedEffect
        if (entry.destination.route != Screen.Home.route || navController.previousBackStackEntry != null) {
            return@LaunchedEffect
        }
        stack.forEach { navController.navigate(it) }
    }

    LaunchedEffect(navBackStackEntry) {
        navBackStackEntry?.let { dsm?.setPrimaryRoute(it.concreteRoute()) }
    }

    val navigateFromDrawer: (String) -> Unit = remember {
        { requested ->
            val route = if (requested == EDIT_HOME_DRAWER_ITEM.route) {
                viewModel.requestHomeEditor()
                Screen.Home.route
            } else {
                requested
            }
            val current = navController.currentDestination?.route
            if (route != current) {
                navController.navigate(route) {
                    popUpTo(Screen.Home.route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    val handleDeepLink: suspend (android.net.Uri) -> Unit = { uri ->
        android.util.Log.d("ArgosyApp", "Handling deep link: $uri")
        val showDeepLinkNotice: (Int) -> Unit = { messageRes ->
            android.widget.Toast.makeText(context, messageRes, android.widget.Toast.LENGTH_LONG).show()
        }
        val awaitNavGraph: suspend () -> Boolean = {
            val ready = withTimeoutOrNull(NAV_READY_TIMEOUT_MS) {
                navController.currentBackStackEntryFlow.first()
            } != null
            if (!ready) {
                android.util.Log.w("ArgosyApp", "Nav graph not ready, dropping deep link $uri")
                showDeepLinkNotice(R.string.ui_deep_link_startup_timeout)
            }
            ready
        }
        if (uri.scheme == "argosy") {
            when (uri.host) {
                com.nendo.argosy.ArgosyHomeIntent.GAME_DEEP_LINK_HOST -> {
                    val gameId = uri.lastPathSegment?.toLongOrNull()
                    if (gameId != null && awaitNavGraph()) {
                        navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                            launchSingleTop = true
                        }
                    }
                }
                "play" -> {
                    val gameId = uri.lastPathSegment?.toLongOrNull()
                    if (gameId != null && awaitNavGraph()) {
                        viewModel.initiateGameLaunch(gameId)
                        navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                            launchSingleTop = true
                        }
                    }
                }
                "apps" -> {
                    if (awaitNavGraph()) {
                        navController.navigate(Screen.Apps.route) {
                            launchSingleTop = true
                        }
                    }
                }
                com.nendo.argosy.ArgosyHomeIntent.RUNNING_DEEP_LINK_HOST -> {
                    if (!setupActive && awaitNavGraph()) {
                        navigateFromDrawer(Screen.Running.route)
                    }
                }
                "launch" -> {
                    val request = com.nendo.argosy.ui.deeplink.DeepLinkParser.parse(uri)
                    if (request == null) {
                        android.util.Log.w("ArgosyApp", "Deep link carried no target: $uri")
                    } else {
                        when (val outcome = viewModel.resolveDeepLinkLaunch(request)) {
                            is com.nendo.argosy.ui.deeplink.DeepLinkLaunch.Ready -> {
                                if (awaitNavGraph()) {
                                    navController.navigate(
                                        Screen.GameDetail.createRoute(outcome.gameId)
                                    ) {
                                        launchSingleTop = true
                                    }
                                    viewModel.awaitDeepLinkSyncReady(outcome.gameId)
                                    viewModel.initiateGameLaunch(
                                        outcome.gameId,
                                        outcome.channelName,
                                        origin = com.nendo.argosy.data.emulator.LaunchOrigin.EXTERNAL
                                    )
                                }
                            }
                            is com.nendo.argosy.ui.deeplink.DeepLinkLaunch.Failed -> {
                                showDeepLinkNotice(outcome.messageRes)
                            }
                        }
                    }
                }
            }
        }
    }
    val currentHandleDeepLink by rememberUpdatedState(handleDeepLink)
    val inputLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val runningGamesUi by viewModel.runningGamesUi.collectAsState()
    val runningBreath = com.nendo.argosy.ui.common.rememberRunningBreath(active = runningGamesUi.isAnyRunning)
    val openRunningGames: () -> Unit = remember(navigateFromDrawer) { { navigateFromDrawer(Screen.Running.route) } }
    LaunchedEffect(inputLifecycle) {
        inputLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            viewModel.watchRunningGames()
        }
    }
    LaunchedEffect(dsm, inputLifecycle) {
        val manager = dsm ?: return@LaunchedEffect
        manager.pendingDeepLink.flowWithLifecycle(inputLifecycle).filterNotNull().collect { uri ->
            if (manager.consumeDeepLink(uri)) currentHandleDeepLink(uri)
        }
    }

    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed
    )

    val inputDispatcher = remember {
        InputDispatcher(
            hapticManager = viewModel.hapticManager,
            soundManager = viewModel.soundManager
        )
    }

    val unconfiguredScreenSet by (
        dsm?.unconfiguredScreenSet
            ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }
        ).collectAsState()

    var screenSetPromptVisible by remember { mutableStateOf(false) }

    LaunchedEffect(unconfiguredScreenSet, setupActive) {
        if (unconfiguredScreenSet == null || setupActive) {
            screenSetPromptVisible = false
            if (unconfiguredScreenSet != null) dsm?.clearUnconfiguredScreenSet()
            return@LaunchedEffect
        }
        screenSetPromptVisible = true
        delay(com.nendo.argosy.core.notification.SCREEN_SET_PROMPT_MS)
        screenSetPromptVisible = false
        dsm?.clearUnconfiguredScreenSet()
    }

    val screenSetPromptHandler = remember(navController) {
        object : InputHandler {
            override fun onContextMenu(): InputResult {
                screenSetPromptVisible = false
                dsm?.clearUnconfiguredScreenSet()
                navController.navigate(
                    Screen.Settings.createRoute(section = SettingsSection.SCREENS.name)
                ) { launchSingleTop = true }
                return InputResult.HANDLED
            }
        }
    }

    LaunchedEffect(screenSetPromptVisible) {
        inputDispatcher.setInterceptHandler(
            if (screenSetPromptVisible) screenSetPromptHandler else null
        )
    }

    val presentationShowsHints by dsm?.presentationShowsHints?.collectAsState()
        ?: remember { mutableStateOf(false) }

    val footerHostController = remember { FooterHostController() }

    val rootFocusRequester = remember { FocusRequester() }
    var resumeCount by remember { mutableStateOf(0) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (dsm?.isOverlayFocused != true) {
            inputDispatcher.blockInputFor(200)
            inputDispatcher.resetToMainView()
            viewModel.resetAllModals()
            resumeCount++
        }
        viewModel.refreshControllerDetection()
        try { rootFocusRequester.requestFocus() } catch (_: Exception) {}
    }

    if (dsm != null) {
        val swappedGameActive by dsm.swappedIsGameActive.collectAsState()
        LaunchedEffect(isRolesSwapped, companionActive, swappedGameActive) {
            inputDispatcher.resetToMainView()
            val liveRoute = navController.currentBackStackEntry?.destination?.route
            inputDispatcher.clearPendingViewSubscription(keepRoute = liveRoute)
            if (dsm.isOverlayFocused) {
                dsm.isOverlayFocused = false
                dsm.controlCompanion?.onOverlayClosed()
            }
            viewModel.setDrawerOpen(false)
            viewModel.quickSettings.setOpen(false)
            quickMenuViewModel.hide()
        }
    }

    val startDestination = remember(uiState.isLoading) {
        when {
            uiState.setupIncomplete -> Screen.FirstRun.route
            else -> Screen.Home.route
        }
    }

    val drawerInputHandler = remember {
        viewModel.createDrawerInputHandler(
            onNavigate = { route ->
                inputDispatcher.unsubscribeDrawer()
                viewModel.setDrawerOpen(false)
                scope.launch { drawerState.close() }
                navigateFromDrawer(route)
            },
            onDismiss = {
                inputDispatcher.unsubscribeDrawer()
                viewModel.setDrawerOpen(false)
            }
        )
    }

    val openDrawer = remember(drawerInputHandler) {
        wizardGuard@{
            if (setupActive) return@wizardGuard
            viewModel.hideNavBar()
            inputDispatcher.subscribeDrawer(drawerInputHandler)
            viewModel.setDrawerOpen(true)
            val parentRoute = navController.previousBackStackEntry?.destination?.route
            viewModel.initDrawerFocus(currentRoute, parentRoute)
            viewModel.onDrawerOpened()
            viewModel.soundManager.play(SoundType.OPEN_MODAL)
        }
    }

    val closeDrawer = remember {
        {
            inputDispatcher.unsubscribeDrawer()
            viewModel.setDrawerOpen(false)
        }
    }

    val openRommSignIn: () -> Unit = remember(viewModel, musicPlayerViewModel, inputDispatcher, navController) {
        {
            musicPlayerViewModel.closeBrowse()
            inputDispatcher.unsubscribeDrawer()
            viewModel.quickSettings.setOpen(false)
            navController.navigate(
                Screen.Settings.createRoute(section = SettingsSection.ROMM.name)
            ) { launchSingleTop = true }
        }
    }

    val openDeviceAccess: () -> Unit = remember(viewModel, inputDispatcher, navController) {
        {
            inputDispatcher.unsubscribeDrawer()
            viewModel.quickSettings.setOpen(false)
            navController.navigate(
                Screen.Settings.createRoute(section = SettingsSection.PERMISSIONS.name)
            ) { launchSingleTop = true }
        }
    }

    val quickFriendsInputHandler = remember(viewModel, inputDispatcher) {
        QuickFriendsInputHandler(
            controller = viewModel.quickFriends,
            showQuayPass = { viewModel.quickSettings.state.value.isSocialLinked },
            quayPassEnabled = { viewModel.quickSettings.state.value.quayPassEnabled },
            wrapMode = { viewModel.uiState.value.menuWrapMode },
            onToggleQuayPass = { viewModel.quickSettings.toggleQuayPass() },
            onOpenProfile = { userId ->
                inputDispatcher.unsubscribeDrawer()
                viewModel.quickSettings.setOpen(false)
                navigateFromDrawer(Screen.UserProfile.createRoute(userId))
            },
            onEditAvatar = {
                inputDispatcher.unsubscribeDrawer()
                viewModel.quickSettings.setOpen(false)
                navigateFromDrawer(Screen.AvatarDoodle.route)
            }
        )
    }

    val quickConnectionsInputHandler = remember(viewModel) {
        QuickConnectionsInputHandler(
            controller = viewModel.quickConnections,
            wrapMode = { viewModel.uiState.value.menuWrapMode }
        )
    }

    val openQuickRoute: (String) -> Unit = remember(viewModel, inputDispatcher, navigateFromDrawer) {
        { route ->
            inputDispatcher.unsubscribeDrawer()
            viewModel.quickSettings.setOpen(false)
            navigateFromDrawer(route)
        }
    }
    val openNowPlaying: () -> Unit = remember(closeDrawer, openQuickRoute) {
        { closeDrawer(); openQuickRoute(Screen.NowPlaying.route) }
    }
    com.nendo.argosy.ui.components.nowplaying.NowPlayingPillOpenRequests(onOpen = openNowPlaying)

    val quickSettingsInputHandler = remember(
        viewModel, musicPlayerViewModel, inputDispatcher, openRommSignIn, openDeviceAccess, quickFriendsInputHandler,
        quickConnectionsInputHandler, openQuickRoute
    ) {
        QuickSettingsInputRouter(
            panelHandler = viewModel.quickSettings.createInputHandler(
                onDismiss = {
                    inputDispatcher.unsubscribeDrawer()
                    viewModel.quickSettings.setOpen(false)
                },
                onOpenDeviceAccess = openDeviceAccess,
                onOpenRoute = openQuickRoute
            ),
            pageHandlers = mapOf(
                QuickSettingsPage.FRIENDS to quickFriendsInputHandler,
                QuickSettingsPage.CONNECTIONS to quickConnectionsInputHandler,
                QuickSettingsPage.MUSIC to MusicPlayerInputHandler(
                    musicPlayerViewModel,
                    openRommSignIn,
                    onOpenNowPlaying = { openQuickRoute(Screen.NowPlaying.route) }
                )
            ),
            activePage = { viewModel.quickSettings.activePage() }
        )
    }

    val musicPageVisible = isQuickSettingsOpen && quickSettingsPage == QuickSettingsPage.MUSIC
    LaunchedEffect(musicPageVisible) {
        if (!musicPageVisible) musicPlayerViewModel.onPageHidden()
    }

    QuickConnectionsEffects(
        controller = viewModel.quickConnections,
        pageVisible = isQuickSettingsOpen && quickSettingsPage == QuickSettingsPage.CONNECTIONS
    )

    val openQuickSettings = remember(quickSettingsInputHandler) {
        wizardGuard@{
            if (setupActive) return@wizardGuard
            viewModel.hideNavBar()
            inputDispatcher.subscribeDrawer(quickSettingsInputHandler)
            viewModel.quickSettings.setOpen(true)
            viewModel.soundManager.play(SoundType.OPEN_MODAL)
        }
    }

    val closeQuickSettings = remember {
        {
            inputDispatcher.unsubscribeDrawer()
            viewModel.quickSettings.setOpen(false)
        }
    }

    val closeQuickMenu = remember {
        {
            inputDispatcher.unsubscribeDrawer()
            quickMenuViewModel.hide()
        }
    }

    val playFromQuickMenu: (Long) -> Unit = remember(navController, closeQuickMenu) {
        { gameId ->
            closeQuickMenu()
            viewModel.initiateGameLaunch(gameId)
            navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                launchSingleTop = true
            }
        }
    }

    val searchFromQuickMenu: (String?) -> Unit = remember(navController, closeQuickMenu) {
        { query ->
            closeQuickMenu()
            navController.navigate(Screen.Search.createRoute(query)) {
                launchSingleTop = true
            }
        }
    }

    val quickMenuInputHandler = remember(quickMenuViewModel, navController, closeQuickMenu, playFromQuickMenu, searchFromQuickMenu) {
        QuickMenuInputHandler(
            viewModel = quickMenuViewModel,
            onGameSelect = { gameId ->
                closeQuickMenu()
                navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                    launchSingleTop = true
                }
            },
            onGamePlay = playFromQuickMenu,
            onOpenSearch = searchFromQuickMenu,
            onDismiss = { closeQuickMenu() }
        )
    }

    val openQuickMenu = remember(quickMenuInputHandler) {
        wizardGuard@{
            if (setupActive) return@wizardGuard
            if (isDrawerOpen) closeDrawer()
            if (isQuickSettingsOpen) closeQuickSettings()
            viewModel.hideNavBar()
            inputDispatcher.subscribeDrawer(quickMenuInputHandler)
            quickMenuViewModel.show()
            viewModel.soundManager.play(SoundType.OPEN_MODAL)
        }
    }

    val pendingOverlay by dsm?.pendingOverlayEvent?.collectAsState()
        ?: remember { mutableStateOf(null) }
    LaunchedEffect(pendingOverlay) {
        val eventName = pendingOverlay ?: return@LaunchedEffect
        when (eventName) {
            DualScreenManager.OVERLAY_QUICK_MENU -> openQuickMenu()
            DualScreenManager.OVERLAY_QUICK_SETTINGS -> openQuickSettings()
            else -> openDrawer()
        }
        dsm?.clearPendingOverlay()
    }

    val saveConflictInputHandler = remember(viewModel) {
        object : InputHandler {
            override fun onLeft(): InputResult {
                viewModel.saveConflicts.moveSaveConflictFocus(-1)
                return InputResult.HANDLED
            }
            override fun onRight(): InputResult {
                viewModel.saveConflicts.moveSaveConflictFocus(1)
                return InputResult.HANDLED
            }
            override fun onUp(): InputResult {
                viewModel.saveConflicts.moveSaveConflictFocus(-1)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                viewModel.saveConflicts.moveSaveConflictFocus(1)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                viewModel.saveConflicts.confirmSaveConflict()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onBack(): InputResult {
                viewModel.saveConflicts.dismissSaveConflict()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onMenu() = InputResult.HANDLED
            override fun onSelect() = InputResult.HANDLED
            override fun onPrevSection() = InputResult.HANDLED
            override fun onNextSection() = InputResult.HANDLED
            override fun onPrevTrigger() = InputResult.HANDLED
            override fun onNextTrigger() = InputResult.HANDLED
            override fun onSecondaryAction() = InputResult.HANDLED
            override fun onContextMenu() = InputResult.HANDLED
            override fun onLeftStickClick() = InputResult.HANDLED
            override fun onRightStickClick() = InputResult.HANDLED
        }
    }

    val backgroundConflictInputHandler = remember(viewModel) {
        BackgroundConflictInputHandler(
            moveFocus = viewModel.saveConflicts::moveBackgroundConflictFocus,
            confirm = viewModel.saveConflicts::confirmBackgroundConflict,
            skip = { viewModel.saveConflicts.resolveBackgroundConflict(ConflictResolution.SKIP) }
        )
    }

    val steamLauncherLinkInputHandler = remember(viewModel) {
        object : CapturingInputHandler {
            override fun onLeft(): InputResult {
                viewModel.steamLauncherLinkController.moveFocus(-1)
                return InputResult.HANDLED
            }
            override fun onRight(): InputResult {
                viewModel.steamLauncherLinkController.moveFocus(1)
                return InputResult.HANDLED
            }
            override fun onUp(): InputResult {
                viewModel.steamLauncherLinkController.moveFocus(-1)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                viewModel.steamLauncherLinkController.moveFocus(1)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                viewModel.steamLauncherLinkController.confirmFocused()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onBack(): InputResult {
                viewModel.steamLauncherLinkController.dismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
        }
    }

    val netplayInviteInputHandler = remember(viewModel) {
        object : CapturingInputHandler {
            override fun onLeft(): InputResult {
                viewModel.moveNetplayInviteFocus(-1)
                return InputResult.HANDLED
            }
            override fun onRight(): InputResult {
                viewModel.moveNetplayInviteFocus(1)
                return InputResult.HANDLED
            }
            override fun onUp(): InputResult {
                viewModel.moveNetplayInviteFocus(-1)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                viewModel.moveNetplayInviteFocus(1)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                if (viewModel.netplayInviteFocusIndex.value == 1) {
                    viewModel.acceptNetplayInvite()
                } else {
                    viewModel.dismissNetplayInvite()
                }
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onBack(): InputResult {
                viewModel.dismissNetplayInvite()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
        }
    }

    val netplayJoinNeedsInput = netplayJoinState.let {
        it is NetplayJoinState.VerifyingGame &&
            (it.sub is VerifySubState.AmbiguousCandidates || it.sub is VerifySubState.HashMismatchVariants)
    }
    val netplayJoinModalActive = netplayJoinState !is NetplayJoinState.Idle &&
        netplayJoinState !is NetplayJoinState.Cancelled &&
        netplayJoinState !is NetplayJoinState.LaunchReady

    val netplayJoinInputHandler = remember(viewModel) {
        NetplayJoinInputHandler(
            service = viewModel.netplayJoinService(),
            onDismiss = { viewModel.cancelNetplayJoin() }
        )
    }

    val steamLauncherLinkPrompt by viewModel.steamLauncherLinkController.prompt.collectAsState()

    val coreCrashInputHandler = remember(viewModel) {
        object : InputHandler {
            override fun onUp(): InputResult { viewModel.coreCrashController.moveFocus(-1); return InputResult.HANDLED }
            override fun onDown(): InputResult { viewModel.coreCrashController.moveFocus(1); return InputResult.HANDLED }
            override fun onLeft(): InputResult { viewModel.coreCrashController.moveFocus(-1); return InputResult.HANDLED }
            override fun onRight(): InputResult { viewModel.coreCrashController.moveFocus(1); return InputResult.HANDLED }
            override fun onConfirm(): InputResult {
                val dl = viewModel.coreCrashController.downloading.value
                if (dl?.done == true && !dl.failed) {
                    viewModel.launchFromCoreCrash()
                } else {
                    viewModel.coreCrashController.confirmFocused()
                }
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onBack(): InputResult {
                viewModel.coreCrashController.dismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }
            override fun onMenu() = InputResult.HANDLED
            override fun onSelect() = InputResult.HANDLED
            override fun onPrevSection() = InputResult.HANDLED
            override fun onNextSection() = InputResult.HANDLED
            override fun onPrevTrigger() = InputResult.HANDLED
            override fun onNextTrigger() = InputResult.HANDLED
            override fun onSecondaryAction() = InputResult.HANDLED
            override fun onContextMenu() = InputResult.HANDLED
            override fun onLeftStickClick() = InputResult.HANDLED
            override fun onRightStickClick() = InputResult.HANDLED
        }
    }

    LaunchedEffect(coreCrashPrompt, saveConflictInfo, backgroundConflictInfo, netplayInvitePrompt, netplayJoinModalActive, netplayJoinNeedsInput, steamLauncherLinkPrompt, resumeCount) {
        inputDispatcher.setCriticalHandler(
            when {
                coreCrashPrompt != null -> coreCrashInputHandler
                saveConflictInfo != null -> saveConflictInputHandler
                backgroundConflictInfo != null -> backgroundConflictInputHandler
                else -> null
            }
        )
        when {
            steamLauncherLinkPrompt != null -> inputDispatcher.subscribeDrawer(steamLauncherLinkInputHandler)
            netplayJoinNeedsInput || netplayJoinModalActive -> inputDispatcher.subscribeDrawer(netplayJoinInputHandler)
            netplayInvitePrompt != null -> inputDispatcher.subscribeDrawer(netplayInviteInputHandler)
            else -> {
                val released = listOf(
                    steamLauncherLinkInputHandler,
                    netplayJoinInputHandler,
                    netplayInviteInputHandler
                ).any { inputDispatcher.releaseDrawer(it) }
                if (released) {
                    when {
                        viewModel.quickSettings.isOpen.value -> inputDispatcher.subscribeDrawer(quickSettingsInputHandler)
                        viewModel.isDrawerOpen.value -> inputDispatcher.subscribeDrawer(drawerInputHandler)
                        quickMenuViewModel.uiState.value.isVisible -> inputDispatcher.subscribeDrawer(quickMenuInputHandler)
                    }
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.coreCrashLaunch.collect { gameId ->
            navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                launchSingleTop = true
            }
            viewModel.initiateGameLaunch(gameId)
        }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute != null) {
            inputDispatcher.blockInputFor(Motion.transitionDebounceMs)
        }
        inputDispatcher.setCurrentRoute(currentRoute)
    }

    LaunchedEffect(uiState.isLoading, uiState.setupIncomplete, currentRoute) {
        if (uiState.isLoading || !uiState.setupIncomplete) return@LaunchedEffect
        if (currentRoute == null || currentRoute == Screen.FirstRun.route) return@LaunchedEffect
        if (isDrawerOpen) closeDrawer()
        if (isQuickSettingsOpen) closeQuickSettings()
        if (quickMenuState.isVisible) closeQuickMenu()
        navController.navigate(Screen.FirstRun.route) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    LaunchedEffect(currentRoute, setupActive, navRingState.destinations.isEmpty()) {
        if (!setupActive && viewModel.isNavRingRoute(currentRoute)) {
            viewModel.showNavBar()
        } else {
            viewModel.hideNavBar()
        }
    }

    LaunchedEffect(isDrawerOpen, menuOnPresentation) {
        val drawsHere = isDrawerOpen && !menuOnPresentation
        if (drawsHere && !drawerState.isOpen) {
            drawerState.open()
        } else if (!drawsHere && drawerState.isOpen) {
            drawerState.close()
        }
    }

    val notifyOverlayClosed: () -> Unit = remember {
        {
            if (dsm != null && dsm.isOverlayFocused) {
                dsm.isOverlayFocused = false
                dsm.controlCompanion?.onOverlayClosed()
                dsm.controlCompanion?.refocusSelf()
            }
        }
    }

    LaunchedEffect(isDualScreenDevice) {
        if (!isDualScreenDevice) return@LaunchedEffect
        var wasOpen = false
        viewModel.isDrawerOpen.collect { open ->
            if (wasOpen && !open) {
                val onHome = navController.currentDestination?.route == Screen.Home.route
                if (onHome) {
                    notifyOverlayClosed()
                } else {
                    dsm?.controlCompanion?.onBackgroundForward()
                }
            }
            wasOpen = open
        }
    }

    LaunchedEffect(isDualScreenDevice, companionActive) {
        if (!isDualScreenDevice || !companionActive) return@LaunchedEffect
        var wasOnHome = true
        snapshotFlow { navBackStackEntry?.destination?.route == Screen.Home.route }
            .collect { onHome ->
                if (!wasOnHome && onHome) {
                    notifyOverlayClosed()
                }
                wasOnHome = onHome
            }
    }

    LaunchedEffect(isDualScreenDevice) {
        if (!isDualScreenDevice) return@LaunchedEffect
        var wasOpen = false
        viewModel.quickSettings.isOpen.collect { open ->
            if (wasOpen && !open) {
                val onHome = navController.currentDestination?.route == Screen.Home.route
                if (onHome) {
                    notifyOverlayClosed()
                } else {
                    dsm?.controlCompanion?.onBackgroundForward()
                }
            }
            wasOpen = open
        }
    }

    LaunchedEffect(isDualScreenDevice) {
        if (!isDualScreenDevice) return@LaunchedEffect
        var wasVisible = false
        quickMenuViewModel.uiState.collect { state ->
            if (wasVisible && !state.isVisible) {
                val onHome = navController.currentDestination?.route == Screen.Home.route
                if (onHome) {
                    notifyOverlayClosed()
                } else {
                    dsm?.controlCompanion?.onBackgroundForward()
                }
            }
            wasVisible = state.isVisible
        }
    }

    LaunchedEffect(drawerState.isOpen) {
        if (!drawerState.isOpen && isDrawerOpen) {
            inputDispatcher.unsubscribeDrawer()
            viewModel.setDrawerOpen(false)
        }
    }

    LaunchedEffect(isDrawerOpen) {
        inputDispatcher.blockInputFor(Motion.transitionDebounceMs)
    }

    LaunchedEffect(inputLifecycle) {
        viewModel.gamepadInputHandler.eventFlow().flowWithLifecycle(inputLifecycle).collect { input ->            val result = inputDispatcher.dispatch(input)
            val event = input.event
            val isBumper = event == GamepadEvent.PrevSection || event == GamepadEvent.NextSection
            if (!isBumper || inputDispatcher.hasActiveModal()) viewModel.hideNavBar()
            if (!result.handled && !inputDispatcher.hasCapturingOverlay()) {
                when (event) {
                    GamepadEvent.PrevSection, GamepadEvent.NextSection -> {
                        val delta = if (event == GamepadEvent.PrevSection) -1 else 1
                        val target = if (
                            !input.isRepeat &&
                            !setupActive &&
                            !isDrawerOpen &&
                            !isQuickSettingsOpen &&
                            !quickMenuState.isVisible
                        ) {
                            viewModel.navRingRouteFrom(navController.currentDestination?.route, delta)
                        } else {
                            null
                        }
                        if (target != null) {
                            viewModel.hapticManager.vibrate(HapticPattern.FOCUS_CHANGE)
                            viewModel.soundManager.play(SoundType.SECTION_CHANGE)
                            navigateFromDrawer(target)
                            viewModel.showNavBar()
                        }
                    }
                    GamepadEvent.Menu -> {
                        if (isDrawerOpen) {
                            closeDrawer()
                        } else {
                            if (isQuickSettingsOpen) closeQuickSettings()
                            if (quickMenuState.isVisible) closeQuickMenu()
                            openDrawer()
                        }
                    }
                    GamepadEvent.Left -> {
                        if (!input.isRepeat &&
                            !isDrawerOpen &&
                            !isQuickSettingsOpen &&
                            !quickMenuState.isVisible
                        ) {
                            openDrawer()
                        }
                    }
                    GamepadEvent.Select -> {
                        if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) dsm?.swapRoles()
                    }
                    GamepadEvent.LongSelect -> {
                        if (com.nendo.argosy.ui.dualscreen.selectHoldSwapsRoles()) dsm?.swapRoles()
                    }
                    GamepadEvent.LeftStickClick -> {
                        if (quickMenuState.isVisible) {
                            closeQuickMenu()
                        } else {
                            if (isDrawerOpen) closeDrawer()
                            if (isQuickSettingsOpen) closeQuickSettings()
                            openQuickMenu()
                        }
                    }
                    GamepadEvent.RightStickClick -> {
                        if (isQuickSettingsOpen) {
                            closeQuickSettings()
                        } else {
                            if (isDrawerOpen) closeDrawer()
                            if (quickMenuState.isVisible) closeQuickMenu()
                            openQuickSettings()
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    val shortcutGate = remember(inputDispatcher, navController) {
        object : UiShortcutGate {
            override fun hotkeysAllowed(): Boolean =
                !setupActive &&
                    !isEmulatorRunning &&
                    navController.currentDestination?.route != Screen.FirstRun.route &&
                    !inputDispatcher.hasCapturingOverlay()

            override fun longBackAllowed(): Boolean =
                hotkeysAllowed() &&
                    !isDrawerOpen &&
                    !isQuickSettingsOpen &&
                    !quickMenuState.isVisible
        }
    }

    DisposableEffect(shortcutGate) {
        val handler = viewModel.gamepadInputHandler
        handler.attachShortcutGate(shortcutGate)
        onDispose { handler.detachShortcutGate(shortcutGate) }
    }

    LaunchedEffect(inputLifecycle) {
        viewModel.gamepadInputHandler.shortcutEventFlow().flowWithLifecycle(inputLifecycle).collect { shortcut ->
            when (shortcut) {
                UiShortcut.OPEN_NAVIGATION -> {
                    if (isDrawerOpen) {
                        closeDrawer()
                    } else {
                        if (isQuickSettingsOpen) closeQuickSettings()
                        if (quickMenuState.isVisible) closeQuickMenu()
                        openDrawer()
                    }
                }
                UiShortcut.OPEN_QUICK_PANEL -> {
                    if (isQuickSettingsOpen) {
                        closeQuickSettings()
                    } else {
                        if (isDrawerOpen) closeDrawer()
                        if (quickMenuState.isVisible) closeQuickMenu()
                        openQuickSettings()
                    }
                }
            }
        }
    }

    LaunchedEffect(inputLifecycle) {
        viewModel.gamepadInputHandler.homeEventFlow().flowWithLifecycle(inputLifecycle).collect { press ->
            val route = navController.currentDestination?.route
            if (route == null || setupActive) return@collect
            if (isDrawerOpen) closeDrawer()
            if (isQuickSettingsOpen) closeQuickSettings()
            if (quickMenuState.isVisible) closeQuickMenu()
            if (press == HomePress.HOLD && runningGamesUi.appCount > 0) {
                navigateFromDrawer(Screen.Running.route)
            } else if (!route.startsWith(Screen.Home.route)) {
                navController.navigate(Screen.Home.route) {
                    popUpTo(Screen.Home.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    val isScrapingArtwork by viewModel.imageCacheManager.progress
        .collectAsState()
        .let { state -> remember { derivedStateOf { state.value.isProcessing } } }

    val localAvatarInfo by remember {
        derivedStateOf {
            com.nendo.argosy.ui.components.friends.LocalUserAvatarInfo(
                userId = drawerUiState.localUser?.id,
                doodle = drawerUiState.localAvatarDoodle
            )
        }
    }

    val frostedBackdrop = rememberFrostedBackdrop()
    val screenFrostedBackdrop = rememberFrostedBackdrop()
    val launcherChrome = remember { com.nendo.argosy.ui.common.LauncherChrome() }
    val hasCapturingOverlay = inputDispatcher.hasCapturingOverlay()
    LaunchedEffect(hasCapturingOverlay) {
        if (hasCapturingOverlay) viewModel.hideNavBar()
    }
    CompositionLocalProvider(
        LocalInputDispatcher provides inputDispatcher,
        com.nendo.argosy.ui.input.LocalModalPresence provides inputDispatcher,
        LocalGamepadInputHandler provides viewModel.gamepadInputHandler,
        LocalABIconsSwapped provides uiState.abIconsSwapped,
        LocalXYIconsSwapped provides uiState.xyIconsSwapped,
        LocalSwapStartSelect provides uiState.swapStartSelect,
        LocalFooterHost provides footerHostController,
        LocalFooterHostVisible provides (!presentationShowsHints && !navRingState.footerYieldsToBar),
        LocalFrostedBackdrop provides frostedBackdrop,
        com.nendo.argosy.ui.common.LocalLauncherChrome provides launcherChrome,
        com.nendo.argosy.ui.common.LocalImageCacheManager provides viewModel.imageCacheManager,
        com.nendo.argosy.ui.components.LocalArtworkScraping provides isScrapingArtwork,
        com.nendo.argosy.ui.components.LocalStatusBarItems provides
            com.nendo.argosy.ui.components.StatusBarItems(
                clock = uiState.showStatusClock,
                battery = uiState.showStatusBattery,
                network = uiState.showStatusNetwork,
                compact = uiState.compactStatusBar
            ),
        com.nendo.argosy.ui.components.friends.LocalUserAvatarState provides localAvatarInfo,
        com.nendo.argosy.ui.common.LocalRunningGames provides runningGamesUi,
        com.nendo.argosy.ui.common.LocalRunningBreath provides runningBreath,
        com.nendo.argosy.ui.common.LocalOpenRunningGames provides openRunningGames,
        com.nendo.argosy.ui.components.LocalOpenNowPlaying provides
            openNowPlaying.takeIf { currentRoute != Screen.ROUTE_NOW_PLAYING }
    ) {
        if (uiState.isLoading) {
            AppSplashScreen(statusRes = uiState.startupStatusRes)
            return@CompositionLocalProvider
        }

        val scrimColor = com.nendo.argosy.ui.components.mainDrawerScrimColor()
        val lastUserActivityAtMs by (
            dsm?.lastUserActivityAtMs
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) }
            ).collectAsState()
        val mediaPlayback by (
            dsm?.mediaPlayback
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }
            ).collectAsState()
        val dimmerEnabled = dsm != null && screenDimmerPrefs.enabled && !isEmulatorRunning &&
            !setupActive && mediaPlayback == null
        val bottomReserved = gripReserveBottomInset()

        ScreenDimmerOverlay(
            enabled = dimmerEnabled,
            timeoutMs = screenDimmerPrefs.timeoutMinutes * 60_000L,
            dimLevel = screenDimmerPrefs.level / 100f,
            lastActivityAtMs = lastUserActivityAtMs,
            onWake = { dsm?.notifyUserActivity("mainDimmerTap") }
        ) {
            var keySinkFocused by remember { mutableStateOf(false) }
            val imeManager = remember(context) {
                context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            }

            val onRingDestination = navRingState.destinations.any { NavRing.routeMatches(it.route, currentRoute) }
            val homeAppBarOwnsBottom = currentRoute == Screen.Home.route &&
                presentationShowsHints
            val appPromptShowing = saveConflictInfo != null ||
                backgroundConflictInfo != null ||
                coreCrashPrompt != null ||
                netplayInvitePrompt != null ||
                netplayJoinModalActive ||
                steamLauncherLinkPrompt != null
            val navBarAllowed = onRingDestination &&
                !hasCapturingOverlay &&
                !homeAppBarOwnsBottom &&
                !setupActive &&
                !isDrawerOpen &&
                !isQuickSettingsOpen &&
                !quickMenuState.isVisible &&
                !appPromptShowing
            val currentNavBarAllowed by rememberUpdatedState(navBarAllowed)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        com.nendo.argosy.ui.components.materialColor(com.nendo.argosy.ui.theme.SurfaceRole.CANVAS)
                    )
                    .windowInsetsPadding(WindowInsets.launcherContent)
                    .clipToBounds()
                    .padding(bottom = bottomReserved)
                    .revealOnBottomEdgeTouch(edgeHeight = Dimens.footerHeight) { windowPosition ->
                        val ringAtPress = viewModel.navRingState.value
                        val pressOnFooterHint = footerHostController.hasTappableHintAt(windowPosition)
                        val claimsPress = NavBarVisibility.revealClaimsPress(
                            navBarAllowed = currentNavBarAllowed,
                            barVisible = ringAtPress.isBarVisible,
                            destinationCount = ringAtPress.destinations.size,
                            pressOnFooterHint = pressOnFooterHint
                        )
                        if (NavBarVisibility.revealRaisesBar(currentNavBarAllowed, pressOnFooterHint)) {
                            viewModel.showNavBar()
                        }
                        claimsPress
                    }
                    .onFocusChanged { keySinkFocused = it.isFocused }
                    .focusRequester(rootFocusRequester)
                    .focusable()
                    .doubleTapNoFocus { openQuickMenu() }
            ) {
                /**
                 * The key sink has to take focus back whenever something else has had it.
                 *
                 * Gamepad input reaches the app through this node, and on a dual-screen handheld it
                 * is also what forwards keys to the lower display, so a composable that takes focus
                 * and does not give it back leaves both screens deaf until a touch clears it.
                 *
                 * Every tap is a way to lose it: Compose makes a clickable node focusable and moves
                 * focus to it on press, so watching for a lost sink is the only reclaim that covers
                 * the real cause rather than the few state changes we thought to enumerate. Typing
                 * is the one time something else is meant to hold focus, and a raised keyboard is
                 * what says so.
                 *
                 * A text field takes focus before the keyboard it asks for is up, so the reclaim
                 * waits out that gap and then asks the input manager directly whether a field is
                 * connected. The window inset is not trusted for this: it reads zero here even
                 * with the keyboard on screen, which is what made every text field unusable.
                 */
                LaunchedEffect(keySinkFocused, drawerState.isOpen, setupActive) {
                    if (!keySinkFocused && !drawerState.isOpen) {
                        delay(KEY_SINK_RECLAIM_GRACE_MS)
                        if (imeManager?.isAcceptingText == true) return@LaunchedEffect
                        rootFocusRequester.requestFocus()
                    }
                }

                val keyboardToggle by dsm?.keyboardToggleEvent?.collectAsState()
                    ?: remember { mutableStateOf(0L) }
                LaunchedEffect(keyboardToggle) {
                    if (keyboardToggle == 0L) return@LaunchedEffect
                    delay(KEY_SINK_RECLAIM_GRACE_MS)
                    @Suppress("DEPRECATION")
                    imeManager?.toggleSoftInput(android.view.inputmethod.InputMethodManager.SHOW_FORCED, 0)
                }

                var drawerWidthPx by remember { mutableStateOf(0f) }

                val navigateFromMainDrawer: (String) -> Unit = { route ->
                    inputDispatcher.unsubscribeDrawer()
                    viewModel.setDrawerOpen(false)
                    scope.launch { drawerState.close() }
                    navigateFromDrawer(route)
                }

                if (menuOnPresentation && isDrawerOpen) {
                    FooterHints(hints = emptyList())
                    com.nendo.argosy.ui.components.MainDrawerOnPresentation(
                        holder = viewModel,
                        items = viewModel.drawerItems,
                        currentRoute = currentRoute,
                        drawerState = drawerUiState,
                        routeAtFocus = viewModel::routeAtDrawerFocus,
                        onNavigate = navigateFromMainDrawer,
                        onDismiss = closeDrawer
                    )
                }

                ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !setupActive && !menuOnPresentation,
                scrimColor = scrimColor,
                drawerContent = {
                    val drawerOpenFraction by remember(drawerState) {
                        derivedStateOf {
                            val offset = drawerState.currentOffset
                            val width = drawerWidthPx
                            if (offset.isNaN() || width <= 0f) 0f else (1f + offset / width).coerceIn(0f, 1f)
                        }
                    }
                    val drawerShade = scrimColor.copy(alpha = scrimColor.alpha * drawerOpenFraction)
                    CompositionLocalProvider(
                        com.nendo.argosy.ui.components.LocalBackdropShade provides drawerShade
                    ) {
                        MainDrawer(
                            items = viewModel.drawerItems,
                            currentRoute = currentRoute,
                            drawerState = drawerUiState,
                            isOpen = isDrawerOpen && !menuOnPresentation,
                            onNavigate = navigateFromMainDrawer,
                            modifier = Modifier.onSizeChanged { drawerWidthPx = it.width.toFloat() }
                        )
                    }
                }
            ) {
                val drawerBlurProgress by remember(drawerState) {
                    derivedStateOf {
                        val offset = drawerState.currentOffset
                        val width = drawerWidthPx
                        if (offset.isNaN() || width <= 0f) {
                            0f
                        } else {
                            (1f + offset / width).coerceIn(0f, 1f)
                        }
                    }
                }
                val drawerBlurRadius = Motion.tierModalBlur(
                    com.nendo.argosy.ui.theme.LocalMotionTier.current,
                    Motion.blurRadiusDrawer
                )
                val drawerBlur = (drawerBlurProgress * drawerBlurRadius.value).dp
                val quickMenuBlur by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (quickMenuState.isVisible) drawerBlurRadius else 0.dp,
                    animationSpec = androidx.compose.animation.core.tween(Motion.durationSlide),
                    label = "quickMenuBlur"
                )
                val launchRecapBlur = com.nendo.argosy.ui.components.launchRecapBackdropBlur()
                val monthlyRecapBlur = com.nendo.argosy.ui.components.recap.monthlyRecapBackdropBlur()
                val contentBlur = maxOf(drawerBlur, quickMenuBlur, launchRecapBlur, monthlyRecapBlur)

                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize()
                ) {
                    val monthlyRecapShowing = com.nendo.argosy.ui.components.recap.monthlyRecapShowing()
                    val density = LocalDensity.current
                    var navBarHeight by remember { mutableStateOf(0.dp) }
                    val navBarHoldsSpace = navRingState.isAlwaysVisible && onRingDestination &&
                        !homeAppBarOwnsBottom && !setupActive && navBarHeight > 0.dp
                    val navBarClearance = if (navBarHoldsSpace) navBarHeight + Dimens.spacingSm else 0.dp
                    val navBarOverlays = !navRingState.isAlwaysVisible && onRingDestination &&
                        navRingState.destinations.size > 1 && !homeAppBarOwnsBottom && !setupActive &&
                        navBarHeight > 0.dp
                    val navBarOverlayInset = if (navBarOverlays) navBarHeight + Dimens.spacingSm else 0.dp
                    val navBarLift by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (
                            navRingState.isAlwaysVisible && !presentationShowsHints && footerHostController.isBarVisible
                        ) {
                            Dimens.footerHeight
                        } else {
                            0.dp
                        },
                        animationSpec = tween(Motion.durationSlide),
                        label = "navBarLift"
                    )
                    CompositionLocalProvider(
                        LocalTransientHomeStatusVisible provides (
                            currentRoute == Screen.Home.route && maxWidth <= maxHeight &&
                                !presentationShowsHints && navBarAllowed && navRingState.isBarVisible
                            ),
                        LocalFrostedBackdrop provides screenFrostedBackdrop,
                        LocalNavBarClearance provides navBarClearance,
                        com.nendo.argosy.ui.components.LocalNavBarOverlayInset provides navBarOverlayInset,
                        LocalStatusPillCovered provides (isDrawerOpen || isQuickSettingsOpen)
                    ) {
                        NavGraph(
                            navController = navController,
                            startDestination = startDestination,
                            onDrawerToggle = { if (isDrawerOpen) closeDrawer() else openDrawer() },
                            argosyViewModel = viewModel,
                            videoPreviewBlocked = presentationShowsHints || isDrawerOpen || isQuickSettingsOpen ||
                                quickMenuState.isVisible || appPromptShowing || monthlyRecapShowing,
                            onPlayMedia = { itemId, startOver ->
                                dsm?.playMediaItem(itemId, startOver)
                                    ?: PlayerActivity.start(
                                        context = context,
                                        args = PlayerArgs(
                                            itemId = itemId,
                                            startPositionMs = if (startOver) 0L else -1L
                                        )
                                    )
                            },
                            modifier = Modifier
                                .frostedBackdropSource(frostedBackdrop)
                                .blur(contentBlur)
                        )
                    }

                    FloatingNavBar(
                        visible = navBarAllowed && navRingState.isBarVisible,
                        destinations = navRingState.destinations,
                        currentRoute = currentRoute,
                        onNavigate = { route ->
                            navigateFromDrawer(route)
                            viewModel.showNavBar()
                        },
                        onInteract = { viewModel.showNavBar() },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = Dimens.spacingSm + navBarLift)
                            .onSizeChanged { size ->
                                if (size.height > 0) navBarHeight = with(density) { size.height.toDp() }
                            },
                        badgeFor = drawerUiState::badgeCountFor
                    )
                }
            }

            com.nendo.argosy.ui.components.recap.MonthlyRecapOverlay()

            val updatePromptKeyboard by com.nendo.argosy.ui.components.keyboard.ControllerKeyboard.active.collectAsState()
            com.nendo.argosy.ui.components.update.UpdatePromptOverlay(
                idle = !setupActive &&
                    !isEmulatorRunning &&
                    !hasCapturingOverlay &&
                    !isDrawerOpen &&
                    !isQuickSettingsOpen &&
                    !quickMenuState.isVisible &&
                    !appPromptShowing &&
                    !com.nendo.argosy.ui.components.recap.monthlyRecapShowing() &&
                    updatePromptKeyboard == null
            )

            val overlayShade = remember { com.nendo.argosy.ui.components.OverlayShade() }
            com.nendo.argosy.ui.components.LaunchOverlay(appPromptShowing = appPromptShowing, overlayShade = overlayShade)

            val mutedNotificationKeys = if (
                currentRoute == Screen.SyncMonitor.route || currentRoute == Screen.BuildingLibrary.route
            ) {
                com.nendo.argosy.domain.usecase.sync.SyncNotificationKeys.ALL
            } else {
                emptySet()
            }
            LaunchedEffect(mutedNotificationKeys) { dsm?.setMutedNotificationKeys(mutedNotificationKeys) }
            val notificationsOnPresentation by dsm?.companionHoldsPrimary?.collectAsState()
                ?: remember { mutableStateOf(false) }
            val keyboardHeightPx by com.nendo.argosy.ui.components.keyboard.ControllerKeyboard.dockedHeightPx
                .collectAsState()
            val keyboardHeight = with(LocalDensity.current) { keyboardHeightPx.toDp() }
            val noticePreferences by viewModel.notificationManager.preferences.collectAsState()
            val launchStatus = com.nendo.argosy.ui.components.launchStatusPhase()
            val overlayRequests = listOfNotNull(
                com.nendo.argosy.ui.common.OverlayRequest(
                    com.nendo.argosy.ui.common.OverlayKind.SCREEN_SET_PROMPT,
                    com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_END
                ).takeIf { screenSetPromptVisible },
                com.nendo.argosy.ui.common.OverlayRequest(
                    com.nendo.argosy.ui.common.OverlayKind.NOTICES,
                    noticePreferences.corner
                ).takeIf { !notificationsOnPresentation },
                com.nendo.argosy.ui.common.OverlayRequest(
                    com.nendo.argosy.ui.common.OverlayKind.LAUNCH_STATUS,
                    com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_START
                ).takeIf { launchStatus != null }
            )
            com.nendo.argosy.ui.common.OverlayCornerLayer(
                requests = overlayRequests,
                bottomReserve = Dimens.footerHeight,
                modifier = Modifier.padding(bottom = keyboardHeight)
            ) { placements ->
                CompositionLocalProvider(
                    com.nendo.argosy.ui.components.LocalBackdropShade provides overlayShade.combined
                ) {
                    placements[com.nendo.argosy.ui.common.OverlayKind.NOTICES]?.let { placement ->
                        NotificationHost(
                            manager = viewModel.notificationManager,
                            placement = placement,
                            mutedKeys = mutedNotificationKeys,
                            criticalOnly = isOnWizard
                        )
                    }
                    com.nendo.argosy.ui.components.launch.LaunchStatusLine(
                        phase = launchStatus,
                        placement = placements[com.nendo.argosy.ui.common.OverlayKind.LAUNCH_STATUS]
                    )
                    com.nendo.argosy.core.notification.ScreenSetPrompt(
                        visible = screenSetPromptVisible,
                        placement = placements[com.nendo.argosy.ui.common.OverlayKind.SCREEN_SET_PROMPT]
                    )
                }
            }

            com.nendo.argosy.ui.common.OverlayPanelEffect(open = quickMenuState.isVisible)
            com.nendo.argosy.ui.common.OverlayPanelEffect(open = isQuickSettingsOpen)

            QuickMenuOverlay(
                viewModel = quickMenuViewModel,
                onGameSelect = { gameId ->
                    closeQuickMenu()
                    navController.navigate(Screen.GameDetail.createRoute(gameId)) {
                        launchSingleTop = true
                    }
                },
                onGamePlay = playFromQuickMenu,
                onOpenSearch = searchFromQuickMenu,
                closeQuickMenu = closeQuickMenu
            )

            val musicNeedsSignIn = musicPageVisible &&
                musicPlayerUiState.browse?.notice ==
                com.nendo.argosy.ui.components.musicplayer.MusicBrowseNotice.SIGN_IN_FOR_PLAYLISTS
            val signInHint = stringResource(R.string.ui_quick_settings_music_hint_sign_in)
            QuickSettingsPanel(
                onHintClick = { button ->
                    if (button == com.nendo.argosy.ui.components.InputButton.Y && musicNeedsSignIn) {
                        openRommSignIn()
                    }
                },
                isVisible = isQuickSettingsOpen,
                state = quickSettingsState,
                page = quickSettingsPage,
                focusedIndex = quickSettingsFocusIndex,
                controller = viewModel.quickSettings,
                onOpenDeviceAccess = openDeviceAccess,
                onOpenRoute = openQuickRoute,
                friendsPage = {
                    QuickSettingsFriendsPage(
                        state = quickFriendsState,
                        showQuayPass = quickSettingsState.isSocialLinked,
                        quayPassEnabled = quickSettingsState.quayPassEnabled,
                        onRowClick = { quickFriendsInputHandler.tapRow(it) },
                        onRowLongClick = { quickFriendsInputHandler.longPressRow(it) },
                        onActionClick = { index, action -> quickFriendsInputHandler.tapAction(index, action) }
                    )
                },
                connectionsPage = {
                    QuickSettingsConnectionsPage(
                        state = quickConnectionsState,
                        forgetHold = viewModel.quickConnections.forgetHold,
                        onRowClick = quickConnectionsInputHandler::tapRow,
                        onShowList = quickConnectionsInputHandler::tapList,
                        onFocusRow = quickConnectionsInputHandler::focusRow,
                        onForget = quickConnectionsInputHandler::forget
                    )
                },
                musicPage = {
                    QuickSettingsMusicPage(
                        viewModel = musicPlayerViewModel,
                        onOpenRommSignIn = openRommSignIn,
                        onOpenNowPlaying = { openQuickRoute(Screen.NowPlaying.route) }
                    )
                },
                onDismiss = closeQuickSettings,
                footerHints = listOfNotNull(
                    (com.nendo.argosy.ui.components.InputButton.Y to signInHint).takeIf { musicNeedsSignIn }
                )
            )

            QuickFriendsModals(
                state = quickFriendsState,
                controller = viewModel.quickFriends,
                onOpenProfile = quickFriendsInputHandler::openProfile,
                onEditAvatar = quickFriendsInputHandler::editAvatar
            )

            QuickConnectionsModals(state = quickConnectionsState, controller = viewModel.quickConnections)

            com.nendo.argosy.ui.components.power.QuickPowerModals(controller = viewModel.quickSettings.power)

            com.nendo.argosy.ui.components.tuning.QuickTuningModals(
                controller = viewModel.quickSettings.tuningSheets,
                tuning = quickSettingsState.tuning
            )

            saveConflictInfo?.let { info ->
                SaveConflictModal(
                    info = info,
                    focusedButton = saveConflictButtonIndex,
                    onKeepLocal = { viewModel.saveConflicts.dismissSaveConflict() },
                    onOverwrite = { viewModel.saveConflicts.forceUploadConflictSave() },
                    onSnapshotChoice = viewModel.saveConflicts::answerSnapshotConflict
                )
            }

            backgroundConflictInfo?.let { info ->
                BackgroundSyncConflictDialog(
                    conflictInfo = info,
                    focusIndex = backgroundConflictButtonIndex,
                    onKeepLocal = { viewModel.saveConflicts.resolveBackgroundConflict(ConflictResolution.KEEP_LOCAL) },
                    onKeepServer = { viewModel.saveConflicts.resolveBackgroundConflict(ConflictResolution.KEEP_SERVER) },
                    onSkip = { viewModel.saveConflicts.resolveBackgroundConflict(ConflictResolution.SKIP) },
                    snapshotConflict = backgroundConflictSnapshot,
                    onSnapshotChoice = viewModel.saveConflicts::resolveBackgroundSnapshotConflict
                )
            }

            val sessionEndOverlay by viewModel.sessionEndOverlay.collectAsState()
            SyncOverlay(
                syncProgress = sessionEndOverlay?.syncProgress,
                gameTitle = sessionEndOverlay?.gameTitle,
                onGrantPermission = sessionEndOverlay?.onGrantPermission,
                onDisableSync = sessionEndOverlay?.onDisableSync,
                onOpenSettings = sessionEndOverlay?.onOpenSettings,
                onSkip = sessionEndOverlay?.onSkip
            )

            coreCrashPrompt?.let { prompt ->
                CoreCrashModal(
                    prompt = prompt,
                    focusedIndex = coreCrashFocusIndex,
                    downloading = coreCrashDownloading,
                    onSelect = { index ->
                        viewModel.coreCrashController.setFocus(index)
                        viewModel.coreCrashController.confirmFocused()
                    },
                    onDismiss = { viewModel.coreCrashController.dismiss() }
                )
            }

            val pushedApk = pushedApkPrompt
            com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost(
                visible = pushedApk != null,
                title = stringResource(R.string.ui_pushed_apk_title, pushedApk?.title.orEmpty()),
                message = stringResource(
                    R.string.ui_pushed_apk_message,
                    pushedApk?.serverHost ?: stringResource(R.string.ui_pushed_apk_unknown_server),
                    pushedApk?.packageName.orEmpty(),
                    pushedApk?.signerSha256 ?: stringResource(R.string.ui_pushed_apk_unknown_signer)
                ),
                confirmLabel = stringResource(R.string.ui_pushed_apk_install),
                cancelLabel = stringResource(R.string.ui_pushed_apk_not_now),
                onConfirm = { viewModel.apkInstallManager.confirmPushedInstall() },
                onDismiss = { viewModel.apkInstallManager.dismissPushedInstall() }
            )

            val offeredRoute = privilegedAccessPrompt
            com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost(
                visible = offeredRoute != null && pushedApk == null,
                title = stringResource(R.string.privileged_access_prompt_title, offeredRoute?.productName.orEmpty()),
                message = stringResource(
                    offeredRoute?.promptMessageRes ?: R.string.privileged_access_prompt_message_root,
                    offeredRoute?.productName.orEmpty()
                ),
                confirmLabel = stringResource(R.string.privileged_access_prompt_enable),
                cancelLabel = stringResource(R.string.privileged_access_prompt_not_now),
                onConfirm = { viewModel.privilegedAccess.answerPrompt(enable = true) },
                onDismiss = { viewModel.privilegedAccess.answerPrompt(enable = false) }
            )

            val sideloadNotice = sideloadCoreNotice
            com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost(
                visible = sideloadNotice != null && pushedApk == null && offeredRoute == null,
                title = stringResource(R.string.retroarch_sideload_core_title, sideloadNotice?.coreName.orEmpty()),
                message = stringResource(
                    if (sideloadNotice?.placed == false) {
                        R.string.retroarch_sideload_core_message_not_placed
                    } else {
                        R.string.retroarch_sideload_core_message
                    },
                    sideloadNotice?.coreName.orEmpty(),
                    sideloadNotice?.folder.orEmpty()
                ),
                confirmLabel = stringResource(R.string.retroarch_sideload_core_open),
                cancelLabel = stringResource(R.string.retroarch_sideload_core_dismiss),
                onConfirm = { viewModel.retroArchSideloadCores.openRetroArch() },
                onDismiss = { viewModel.retroArchSideloadCores.dismiss() }
            )

            com.nendo.argosy.ui.components.permissions.PermissionSheetHost(controller = viewModel.permissionSheets)

            netplayInvitePrompt?.let { invite ->
                NetplayInviteModal(
                    invite = invite,
                    focusedButton = netplayInviteFocusIndex,
                    onJoin = { viewModel.acceptNetplayInvite() },
                    onDismiss = { viewModel.dismissNetplayInvite() }
                )
            }

            NetplayJoinModal(
                state = netplayJoinState,
                onDismiss = { viewModel.cancelNetplayJoin() }
            )

            val steamLauncherLinkFocusIndex by viewModel.steamLauncherLinkController.focusIndex.collectAsState()
            val steamMarkOptions by viewModel.steamLauncherLinkController.markOptions.collectAsState()
            steamLauncherLinkPrompt?.let { prompt ->
                com.nendo.argosy.ui.components.SteamLauncherLinkModal(
                    prompt = prompt,
                    focusIndex = steamLauncherLinkFocusIndex,
                    markOptions = steamMarkOptions,
                    onMarkAsInstalled = { pkg -> viewModel.steamLauncherLinkController.confirmMarkInstalled(pkg) },
                    onDismiss = { viewModel.steamLauncherLinkController.dismiss() }
                )
            }

            if (presentationShowsHints) {
                val topEntry = footerHostController.top
                val relayed = topEntry?.hints.orEmpty().map {
                    com.nendo.argosy.ui.dualscreen.CompanionHint(it.button, it.action, forced = topEntry?.forced == true)
                }
                LaunchedEffect(relayed) {
                    com.nendo.argosy.DualScreenManagerHolder.instance?.publishControlHints(relayed)
                }
            } else {
                val keyboardOpen by com.nendo.argosy.ui.components.keyboard.ControllerKeyboard.active.collectAsState()
                AnimatedVisibility(
                    visible = !navRingState.footerYieldsToBar && keyboardOpen == null,
                    enter = slideInVertically(tween(Motion.durationSlide)) { it },
                    exit = slideOutVertically(tween(Motion.durationSlide)) { it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    FooterHost(controller = footerHostController)
                }
            }

            com.nendo.argosy.ui.components.keyboard.ControllerKeyboardHost()
            }
        }
    }
}

@Composable
private fun AppSplashScreen(@StringRes statusRes: Int?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            androidx.compose.material3.Text(
                text = androidx.compose.ui.res.stringResource(R.string.argosyapp_splash_title),
                style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                letterSpacing = 8.sp
            )
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconLg),
                color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                trackColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                strokeWidth = Dimens.borderMedium
            )
            if (statusRes != null) {
                androidx.compose.material3.Text(
                    text = stringResource(statusRes),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
        }
    }
}
