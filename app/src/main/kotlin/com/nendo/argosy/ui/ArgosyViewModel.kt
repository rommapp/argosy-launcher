package com.nendo.argosy.ui

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.annotation.StringRes
import com.nendo.argosy.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.net.URLEncoder
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.netplay.NetplayPreflightResult
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplayInvitePayload
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.emulator.EmulatorUpdateManager
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.DisplayRefreshController
import com.nendo.argosy.hardware.DevicePerformanceResolver
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.ui.components.QuickSettingsController
import com.nendo.argosy.ui.components.friends.QuickFriendsController
import com.nendo.argosy.ui.components.connections.QuickConnectionsController
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.ui.input.InputDispatcher.Companion.computeWrappedIndex
import com.nendo.argosy.ui.input.GamepadInputHandler
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.applyFeedbackPreferences
import com.nendo.argosy.ui.input.buttonGlyphSwaps
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.navigation.NavBarVisibility
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.core.notification.DownloadNotificationObserver
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.SyncNotificationObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import com.nendo.argosy.ui.common.toRunningGamesUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val RECONNECT_SETTLE_MS = 5_000L

data class ArgosyUiState(
    val setupIncomplete: Boolean = true,
    val isLoading: Boolean = true,
    @StringRes val startupStatusRes: Int? = null,
    val showStatusClock: Boolean = true,
    val showStatusBattery: Boolean = true,
    val showStatusNetwork: Boolean = false,
    val abIconsSwapped: Boolean = false,
    val xyIconsSwapped: Boolean = false,
    val swapStartSelect: Boolean = false,
    val menuWrapMode: MenuWrapMode = MenuWrapMode.HARD_STOP
)

/**
 * Focus index of the drawer's account row, which sits above the [DrawerItem] list and is not one
 * of them. [DRAWER_NAV_ITEM_OFFSET] converts between a drawerItems index and a drawer focus index.
 */
internal const val DRAWER_ACCOUNT_ROW_INDEX = 0
internal const val DRAWER_NAV_ITEM_OFFSET = 1
internal const val ACCOUNTS_SECTION_NAME = "ACCOUNTS"

internal fun drawerRouteAt(items: List<DrawerItem>, focusIndex: Int): String? =
    if (focusIndex == DRAWER_ACCOUNT_ROW_INDEX) {
        Screen.Settings.createRoute(section = ACCOUNTS_SECTION_NAME)
    } else {
        items.getOrNull(focusIndex - DRAWER_NAV_ITEM_OFFSET)?.route
    }

internal fun drawerFocusIndexOf(items: List<DrawerItem>, route: String): Int? {
    if (route == drawerRouteAt(items, DRAWER_ACCOUNT_ROW_INDEX)) return DRAWER_ACCOUNT_ROW_INDEX
    val itemIndex = items.indexOfFirst { it.route == route }
    return if (itemIndex >= 0) itemIndex + DRAWER_NAV_ITEM_OFFSET else null
}

data class DrawerState(
    val rommConnected: Boolean = false,
    val rommConnecting: Boolean = false,
    val localUser: SocialUser? = null,
    val localAvatarDoodle: String? = null,
    val rommUsername: String? = null,
    val rommAvatarUrl: String? = null,
    val downloadCount: Int = 0,
    val saveSyncAttentionCount: Int = 0,
    val pendingUpdateCount: Int = 0,
    val runningCount: Int = 0,
    val navFocusIndex: Int = 0
) {
    fun badgeCountFor(route: String): Int? = when (route) {
        Screen.Downloads.route -> downloadCount
        Screen.Running.route -> runningCount
        Screen.SaveSync.route -> saveSyncAttentionCount
        Screen.Settings.route -> pendingUpdateCount
        else -> 0
    }.takeIf { it > 0 }
}

data class ScreenDimmerPreferences(
    val enabled: Boolean = true,
    val timeoutMinutes: Int = 2,
    val level: Int = 30
)

fun UserPreferences.toScreenDimmerPreferences() = ScreenDimmerPreferences(
    enabled = screenDimmerEnabled,
    timeoutMinutes = screenDimmerTimeoutMinutes,
    level = screenDimmerLevel
)

data class DrawerItem(
    val route: String,
    @StringRes val labelRes: Int
)

internal val EDIT_HOME_DRAWER_ITEM = DrawerItem("drawer-action/edit-home", R.string.ui_drawer_nav_edit_home)

data class NavRingState(
    val destinations: List<DrawerItem> = emptyList(),
    val pages: List<DrawerItem> = emptyList(),
    val isBarVisible: Boolean = false,
    val isAlwaysVisible: Boolean = false
) {
    val footerYieldsToBar: Boolean get() = isBarVisible && !isAlwaysVisible
}

private fun isNavRouteAvailable(
    route: String,
    socialConnected: Boolean,
    mediaSignedIn: Boolean,
    hasMusicSources: Boolean
): Boolean =
    when (route) {
        Screen.Social.route -> socialConnected
        Screen.MediaLibrary.route -> mediaSignedIn
        Screen.Music.route -> hasMusicSources
        else -> true
    }

@HiltViewModel
class ArgosyViewModel @Inject constructor(
    private val application: Application,
    private val preferencesRepository: UserPreferencesRepository,
    private val quickNavigationSource: com.nendo.argosy.data.preferences.QuickNavigationSource,
    val gamepadInputHandler: GamepadInputHandler,
    val hapticManager: HapticFeedbackManager,
    val soundManager: SoundFeedbackManager,
    val imageCacheManager: com.nendo.argosy.data.cache.ImageCacheManager,
    val notificationManager: NotificationManager,
    downloadNotificationObserver: DownloadNotificationObserver,
    syncNotificationObserver: SyncNotificationObserver,
    private val gameRepository: GameRepository,
    private val romMRepository: RomMRepository,
    private val downloadManager: DownloadManager,
    private val modalResetSignal: ModalResetSignal,
    private val playSessionTracker: PlaySessionTracker,
    private val launcherStartup: com.nendo.argosy.ui.startup.LauncherStartupCoordinator,
    sessionEndCoordinator: com.nendo.argosy.ui.screens.common.SessionEndCoordinator,
    private val emulatorUpdateManager: EmulatorUpdateManager,
    private val coreVersionRepository: com.nendo.argosy.data.repository.CoreVersionRepository,
    private val syncCoordinator: com.nendo.argosy.data.sync.SyncCoordinator,
    private val syncConflictNotifier: com.nendo.argosy.data.sync.SyncConflictNotifier,
    private val socialSyncCoordinator: com.nendo.argosy.data.sync.SocialSyncCoordinator,
    private val brightnessController: BrightnessController,
    private val volumeController: VolumeController,
    private val performanceResolver: DevicePerformanceResolver,
    private val performanceModeStore: com.nendo.argosy.hardware.PerformanceModeStore,
    private val displayRefreshController: DisplayRefreshController,
    private val hardwareStatsReader: com.nendo.argosy.hardware.HardwareStatsReader,
    private val ledController: com.nendo.argosy.hardware.LEDController,
    private val radioController: com.nendo.argosy.hardware.RadioController,
    private val platformSyncQueue: com.nendo.argosy.data.sync.PlatformSyncQueue,
    private val socialRepository: SocialRepository,
    private val mediaDownloadManager: com.nendo.argosy.data.download.MediaDownloadManager,
    val steamLauncherLinkController: com.nendo.argosy.data.steam.SteamLauncherLinkController,
    val coreCrashController: com.nendo.argosy.libretro.CoreCrashController,
    private val netplayPreflightChecker: NetplayPreflightChecker,
    private val netplayJoinService: com.nendo.argosy.data.netplay.NetplayJoinService,
    private val launchGameUseCase: LaunchGameUseCase,
    private val pendingConflictDao: com.nendo.argosy.data.local.dao.PendingConflictDao,
    val saveConflicts: com.nendo.argosy.ui.conflict.SaveConflictPrompts,
    private val deepLinkLaunchCoordinator: com.nendo.argosy.ui.deeplink.DeepLinkLaunchCoordinator,
    private val gameStartRouter: com.nendo.argosy.ui.screens.common.GameStartRouter,
    private val connectedControllerTracker: com.nendo.argosy.core.input.ConnectedControllerTracker,
    val apkInstallManager: com.nendo.argosy.data.update.ApkInstallManager,
    val privilegedAccess: com.nendo.argosy.data.access.PrivilegedAccess,
    private val runningGames: com.nendo.argosy.data.emulator.background.RunningGames,
    private val setupStateRepository: com.nendo.argosy.data.setup.SetupStateRepository,
    val permissionSheets: com.nendo.argosy.data.permissions.PermissionSheetController,
    private val powerActions: com.nendo.argosy.hardware.PowerActions,
    private val syncQueueManager: com.nendo.argosy.data.sync.SyncQueueManager,
    private val activityHistory: com.nendo.argosy.core.notification.ActivityHistory,
    private val activeControllerProfiles: com.nendo.argosy.data.preferences.ActiveControllerProfiles,
    musicLibrary: com.nendo.argosy.data.music.library.MusicLibrary,
    private val homeEditorRequest: com.nendo.argosy.ui.home.grid.HomeEditorRequest
) : ViewModel() {

    private val hasMusicSources: StateFlow<Boolean> = musicLibrary.configuredSources()
        .map { it.isNotEmpty() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val runningGamesUi: StateFlow<com.nendo.argosy.ui.common.RunningGamesUi> = runningGames.state
        .map { it.toRunningGamesUi() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = com.nendo.argosy.ui.common.RunningGamesUi()
        )

    private val runningCount = runningGamesUi.map { it.appCount }

    /**
     * Keeps the running list polled while the calling coroutine runs; the app root holds it for
     * as long as Argosy is started.
     */
    suspend fun watchRunningGames() = runningGames.watch()

    suspend fun resolveDeepLinkLaunch(
        request: com.nendo.argosy.domain.model.DeepLinkRequest
    ): com.nendo.argosy.ui.deeplink.DeepLinkLaunch = deepLinkLaunchCoordinator.resolve(request)

    suspend fun awaitDeepLinkSyncReady() = deepLinkLaunchCoordinator.awaitConnectionIfSyncing()

    val netplayJoinState: StateFlow<com.nendo.argosy.data.netplay.NetplayJoinState> get() = netplayJoinService.state

    fun cancelNetplayJoin() = netplayJoinService.cancel()
    fun netplayJoinService(): com.nendo.argosy.data.netplay.NetplayJoinService = netplayJoinService

    private val contentResolver get() = application.contentResolver

    val sessionEndOverlay: StateFlow<com.nendo.argosy.ui.screens.common.SyncOverlayState?> =
        sessionEndCoordinator.syncOverlayState

    private val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            quickSettings.refreshDisplayLevels()
        }
    }


    init {
        downloadNotificationObserver.observe(viewModelScope)
        syncNotificationObserver.observe(viewModelScope)
        launcherStartup.start()
        observeFeedbackSettings(preferencesRepository)
        downloadManager.clearCompleted()
        saveConflicts.start(viewModelScope)
        observeConnectionForSync()
        observeSocialConnectionForSync()
        observeNetplayInvites()
        observeNetplayJoinLaunch()
        registerSettingsObserver()
    }

    override fun onCleared() {
        super.onCleared()
        application.contentResolver.unregisterContentObserver(settingsObserver)
    }

    private fun registerSettingsObserver() {
        application.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            settingsObserver
        )
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeConnectionForSync() {
        syncConflictNotifier.start()
        viewModelScope.launch {
            romMRepository.connectionState
                .map { it is ConnectionState.Connected }
                .distinctUntilChanged()
                .debounce(RECONNECT_SETTLE_MS)
                .filter { it }
                .collect { syncCoordinator.reconcileAfterReconnect() }
        }
    }

    private fun observeSocialConnectionForSync() {
        viewModelScope.launch {
            var wasConnected = false
            socialRepository.connectionState.collect { state ->
                val isConnected = state is SocialConnectionState.Connected
                if (isConnected && !wasConnected) {
                    socialSyncCoordinator.processQueue()
                }
                wasConnected = isConnected
            }
        }
    }

    fun refreshControllerDetection() = connectedControllerTracker.refresh()

    /**
     * Starts the first library sync after setup. [onLibrarySyncQueued] runs on the main thread
     * once a RomM sync is queued, and never when no server is connected.
     */
    fun triggerPostWizardSync(onLibrarySyncQueued: () -> Unit) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            romMRepository.initialize()
            if (romMRepository.isConnected()) {
                platformSyncQueue.enqueueLibrary(initializeFirst = false)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onLibrarySyncQueued() }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun ownedConflictCount() = preferencesRepository.userPreferences
        .map { it.rommUserId }
        .distinctUntilChanged()
        .flatMapLatest {
            pendingConflictDao.getOpenCountFlow(
                com.nendo.argosy.data.local.entity.PendingConflictEntity.ownerScope(it)
            )
        }

    private fun observeFeedbackSettings(preferencesRepository: UserPreferencesRepository) {
        viewModelScope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                applyFeedbackPreferences(prefs, hapticManager, soundManager)
                _isMediaSignedIn = prefs.isJellyfinSignedIn
            }
        }
    }

    val uiState: StateFlow<ArgosyUiState> = combine(
        preferencesRepository.userPreferences,
        connectedControllerTracker.activePad,
        launcherStartup.complete,
        launcherStartup.status,
        setupStateRepository.needsSetup
    ) { prefs, activePad, startupDone, status, needsSetup ->
        val glyphSwaps = prefs.buttonGlyphSwaps(activePad)
        ArgosyUiState(
            setupIncomplete = needsSetup,
            isLoading = !startupDone,
            startupStatusRes = status,
            showStatusClock = prefs.showStatusClock,
            showStatusBattery = prefs.showStatusBattery,
            showStatusNetwork = prefs.showStatusNetwork,
            abIconsSwapped = glyphSwaps.ab,
            xyIconsSwapped = glyphSwaps.xy,
            swapStartSelect = glyphSwaps.startSelect,
            menuWrapMode = prefs.menuWrapMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ArgosyUiState()
    )

    private val _navFocusIndex = MutableStateFlow(0)

    val quickFriends = QuickFriendsController(socialRepository, preferencesRepository, viewModelScope)

    val quickConnections = QuickConnectionsController(radioController, viewModelScope)

    val quickSettings = QuickSettingsController(
        preferencesRepository = preferencesRepository,
        activeControllerProfiles = activeControllerProfiles,
        brightnessController = brightnessController,
        volumeController = volumeController,
        performanceResolver = performanceResolver,
        performanceStore = performanceModeStore,
        refreshController = displayRefreshController,
        hardwareStatsReader = hardwareStatsReader,
        ledController = ledController,
        socialRepository = socialRepository,
        hapticManager = hapticManager,
        soundManager = soundManager,
        quickFriends = quickFriends,
        power = com.nendo.argosy.ui.components.power.QuickPowerController(powerActions, viewModelScope),
        activity = com.nendo.argosy.ui.components.activity.QuickActivityController(
            downloadManager = downloadManager,
            syncQueueManager = syncQueueManager,
            history = activityHistory,
            scope = viewModelScope
        ),
        wrapMode = { uiState.value.menuWrapMode },
        scope = viewModelScope
    )

    val drawerUiState: StateFlow<DrawerState> = combine(
        listOf(
            romMRepository.connectionState,
            downloadManager.state,
            combine(
                emulatorUpdateManager.assignedUpdateCount,
                coreVersionRepository.observeUpdateCount()
            ) { emulators, cores -> emulators + cores },
            _navFocusIndex,
            socialRepository.connectionState,
            ownedConflictCount(),
            preferencesRepository.userPreferences,
            mediaDownloadManager.activeDownload,
            mediaDownloadManager.downloadQueue,
            runningCount
        )
    ) { values ->
        val connection = values[0] as ConnectionState
        val downloads = values[1] as DownloadQueueState
        val pendingUpdateCount = values[2] as Int
        val navIndex = values[3] as Int
        val socialConnection = values[4] as SocialConnectionState
        val saveSyncAttentionCount = values[5] as Int
        val userPrefs = values[6] as com.nendo.argosy.data.preferences.UserPreferences
        val mediaActiveDownload = values[7] as com.nendo.argosy.data.download.MediaDownloadProgress?
        @Suppress("UNCHECKED_CAST")
        val mediaQueue = values[8] as List<com.nendo.argosy.data.download.QueuedMediaDownload>

        val downloadCount = downloads.activeDownloads.size + downloads.queue.size +
            (if (mediaActiveDownload != null) 1 else 0) + mediaQueue.size
        DrawerState(
            rommConnected = connection is ConnectionState.Connected,
            rommConnecting = connection is ConnectionState.Connecting,
            localUser = (socialConnection as? SocialConnectionState.Connected)?.user,
            localAvatarDoodle = userPrefs.socialAvatarDoodle.takeIf { userPrefs.socialAvatarUseDoodle },
            rommUsername = userPrefs.rommUsername?.takeIf { it.isNotBlank() },
            rommAvatarUrl = rommAvatarUrl(userPrefs),
            downloadCount = downloadCount,
            saveSyncAttentionCount = saveSyncAttentionCount,
            pendingUpdateCount = pendingUpdateCount,
            runningCount = values[9] as Int,
            navFocusIndex = navIndex
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DrawerState()
    )

    private val allDrawerItems = NavRing.PAGES

    private var _isMediaSignedIn = false

    val drawerItems: List<DrawerItem>
        get() {
            val socialConnected = socialRepository.connectionState.value is SocialConnectionState.Connected
            val pages = allDrawerItems.filter {
                isNavRouteAvailable(it.route, socialConnected, _isMediaSignedIn, hasMusicSources.value)
            }
            val customGrid = preferencesRepository.latest?.homeLayout?.selected ==
                com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID
            if (!customGrid) return pages
            val afterHome = pages.indexOfFirst { it.route == Screen.Home.route } + 1
            return pages.take(afterHome) + EDIT_HOME_DRAWER_ITEM + pages.drop(afterHome)
        }

    /**
     * Asks Home to open its edit mode at the tile level once it is shown.
     */
    fun requestHomeEditor() = homeEditorRequest.request(com.nendo.argosy.ui.components.EditorLevel.TILE)

    private val navBarVisibility = NavBarVisibility(viewModelScope)

    val navRingState: StateFlow<NavRingState> = combine(
        socialRepository.connectionState,
        preferencesRepository.userPreferences,
        quickNavigationSource.enabled,
        navBarVisibility.raised,
        hasMusicSources
    ) { social, prefs, quickNavigation, raised, musicSources ->
        val socialConnected = social is SocialConnectionState.Connected
        val pages = allDrawerItems.filter {
            isNavRouteAvailable(it.route, socialConnected, prefs.isJellyfinSignedIn, musicSources)
        }
        val ring = if (quickNavigation) {
            NavRing.resolve(prefs.navRingRoutes).mapNotNull { token ->
                pages.firstOrNull { NavRing.token(it.route) == token }
            }
        } else {
            emptyList()
        }
        NavRingState(
            destinations = ring,
            pages = pages,
            isBarVisible = NavBarVisibility.isVisible(quickNavigation, prefs.navBarAutoHide, raised),
            isAlwaysVisible = NavBarVisibility.isAlwaysVisible(quickNavigation, prefs.navBarAutoHide)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NavRingState()
    )

    fun isNavRingRoute(route: String?): Boolean =
        navRingState.value.destinations.any { NavRing.routeMatches(it.route, route) }

    fun navRingRouteFrom(currentRoute: String?, delta: Int): String? {
        val state = navRingState.value
        return NavRing.routeFrom(state.destinations, state.pages, currentRoute, delta)
    }

    fun showNavBar() {
        val state = navRingState.value
        if (state.destinations.isEmpty()) return
        navBarVisibility.show(autoHide = !state.isAlwaysVisible)
    }

    fun hideNavBar() = navBarVisibility.hide()

    private val _isDrawerOpen = MutableStateFlow(false)
    val isDrawerOpen: StateFlow<Boolean> = _isDrawerOpen.asStateFlow()

    fun setDrawerOpen(open: Boolean) {
        _isDrawerOpen.value = open
    }

    fun closeDrawer() {
        _isDrawerOpen.value = false
    }

    fun resetAllModals() {
        _isDrawerOpen.value = false
        quickSettings.setOpen(false)
        modalResetSignal.emit()
    }

    /**
     * The drawer's navigation column carries one row that is not a [DrawerItem]: the account row
     * at index 0. Every nav item therefore sits at `drawerItems index + 1`, and this is the only
     * place that offset is defined.
     */
    private val drawerNavLastIndex: Int get() = drawerItems.size

    fun routeAtDrawerFocus(focusIndex: Int): String? = drawerRouteAt(drawerItems, focusIndex)

    fun initDrawerFocus(currentRoute: String?, parentRoute: String? = null) {
        var index = drawerItems.indexOfFirst { NavRing.routeMatches(it.route, currentRoute) }
        if (index < 0 && parentRoute != null) {
            index = drawerItems.indexOfFirst { NavRing.routeMatches(it.route, parentRoute) }
        }
        if (index < 0) {
            index = drawerItems.indexOfFirst { it.route == Screen.Home.route }
        }
        _navFocusIndex.value = if (index >= 0) index + DRAWER_NAV_ITEM_OFFSET else 0
    }

    private fun moveWrappedFocus(
        focusFlow: MutableStateFlow<Int>,
        delta: Int,
        maxIndex: Int,
        wrapMode: MenuWrapMode
    ): InputResult {
        val next = computeWrappedIndex(focusFlow.value, delta, maxIndex, wrapMode)
        val moved = next != focusFlow.value
        focusFlow.value = next
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    fun createDrawerInputHandler(
        onNavigate: (String) -> Unit,
        onDismiss: () -> Unit
    ): InputHandler = object : InputHandler {
        override fun onUp(): InputResult =
            moveWrappedFocus(_navFocusIndex, -1, drawerNavLastIndex, uiState.value.menuWrapMode)

        override fun onDown(): InputResult =
            moveWrappedFocus(_navFocusIndex, 1, drawerNavLastIndex, uiState.value.menuWrapMode)

        override fun onConfirm(): InputResult {
            routeAtDrawerFocus(_navFocusIndex.value)?.let { route ->
                Log.d("ArgosyViewModel", "Navigating to drawer item: $route")
                onNavigate(route)
            }
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            onDismiss()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onRight(): InputResult {
            onDismiss()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onMenu(): InputResult {
            onDismiss()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
    }

    fun onDrawerOpened() {
        viewModelScope.launch {
            romMRepository.checkConnection()
            syncCoordinator.processQueue()
            downloadManager.recheckStorageAndResume()
        }
        viewModelScope.launch(Dispatchers.IO) { runningGames.refresh() }
    }

    val screenDimmerPreferences: StateFlow<ScreenDimmerPreferences> = preferencesRepository.userPreferences
        .map { it.toScreenDimmerPreferences() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ScreenDimmerPreferences()
        )

    val isEmulatorRunning: StateFlow<Boolean> = playSessionTracker.activeSession
        .map { it?.isStream == false }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _netplayInvitePrompt = MutableStateFlow<NetplayInvitePayload?>(null)
    val netplayInvitePrompt: StateFlow<NetplayInvitePayload?> = _netplayInvitePrompt.asStateFlow()

    private val _netplayInviteFocusIndex = MutableStateFlow(0)
    val netplayInviteFocusIndex: StateFlow<Int> = _netplayInviteFocusIndex.asStateFlow()

    private val _coreCrashLaunch =
        kotlinx.coroutines.flow.MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val coreCrashLaunch: kotlinx.coroutines.flow.SharedFlow<Long> = _coreCrashLaunch

    fun launchFromCoreCrash() {
        val gameId = coreCrashController.prompt.value?.gameId ?: return
        coreCrashController.dismiss()
        _coreCrashLaunch.tryEmit(gameId)
    }

    private fun observeNetplayJoinLaunch() {
        viewModelScope.launch {
            netplayJoinService.state
                .filterIsInstance<com.nendo.argosy.data.netplay.NetplayJoinState.LaunchReady>()
                .collect { ready ->
                    gameStartRouter.start(ready.gameId, ready.intent)
                    netplayJoinService.reset()
                }
        }
    }

    private fun observeNetplayInvites() {
        viewModelScope.launch {
            socialRepository.netplayInvites.collect { payload ->
                _netplayInvitePrompt.value = payload
                _netplayInviteFocusIndex.value = 0
            }
        }
    }

    fun moveNetplayInviteFocus(direction: Int) {
        val newIndex = (_netplayInviteFocusIndex.value + direction).coerceIn(0, 1)
        _netplayInviteFocusIndex.value = newIndex
    }

    fun dismissNetplayInvite() {
        _netplayInvitePrompt.value = null
        _netplayInviteFocusIndex.value = 0
    }

    @Suppress("unused")
    private fun legacyJoinFriendNetplaySession(friend: Friend) {
        val session = friend.currentGame?.netplaySession ?: return
        if (!session.joinable) return
        viewModelScope.launch {
            notificationManager.show(
                title = NotificationText.Raw("Joining ${session.gameTitle}"),
                subtitle = NotificationText.Raw("Checking compatibility..."),
                duration = NotificationDuration.LONG
            )
            val preflight = netplayPreflightChecker.check(session)
            if (preflight !is NetplayPreflightResult.Joinable) {
                val reason = when (preflight) {
                    NetplayPreflightResult.RomNotFound -> "ROM not found"
                    NetplayPreflightResult.RomVersionMismatch -> "Different ROM version"
                    NetplayPreflightResult.CoreVersionMismatch -> "Different core version"
                    NetplayPreflightResult.CoreNotSupported -> "Core unsupported"
                    is NetplayPreflightResult.Joinable -> return@launch
                }
                notificationManager.show(
                    title = NotificationText.Raw("Can't join ${session.gameTitle}"),
                    subtitle = NotificationText.Raw(reason),
                    type = NotificationType.ERROR,
                    duration = NotificationDuration.MEDIUM
                )
                return@launch
            }
            val gameId = preflight.gameId ?: run {
                val igdbId = session.gameIgdbId?.toLong() ?: run {
                    notificationManager.show(
                        title = NotificationText.Raw("Can't join ${session.gameTitle}"),
                        subtitle = NotificationText.Raw("Missing game id for session"),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                    return@launch
                }
                gameRepository.getByIgdbId(igdbId)?.id ?: run {
                    notificationManager.show(
                        title = NotificationText.Raw("Can't join ${session.gameTitle}"),
                        subtitle = NotificationText.Raw("Local game not found"),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                    return@launch
                }
            }
            when (val result = launchGameUseCase(gameId = gameId, allowVariantPrompt = false)) {
                is LaunchResult.Success -> {
                    val decorated = android.content.Intent(result.intent).apply {
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_SESSION_ID, session.sessionId)
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_HOST_USER_ID, friend.id)
                        if (preflight.resolvedCorePath != null) {
                            putExtra(LibretroActivity.EXTRA_CORE_PATH, preflight.resolvedCorePath)
                        }
                    }
                    gameStartRouter.start(gameId, decorated)
                }
                is LaunchResult.Error -> {
                    notificationManager.show(
                        title = NotificationText.Raw("Can't join ${session.gameTitle}"),
                        subtitle = NotificationText.Raw(result.message),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                }
                LaunchResult.Cancelled -> Unit
                else -> {
                    notificationManager.show(
                        title = NotificationText.Raw("Can't join ${session.gameTitle}"),
                        subtitle = NotificationText.Raw("Couldn't launch game"),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                }
            }
        }
    }

    fun acceptNetplayInvite() {
        val invite = _netplayInvitePrompt.value ?: return
        _netplayInvitePrompt.value = null
        _netplayInviteFocusIndex.value = 0
        viewModelScope.launch {
            val session = NetplaySession(
                sessionId = invite.sessionId,
                gameIgdbId = invite.gameIgdbId,
                gameTitle = invite.gameTitle,
                coreId = invite.coreId,
                romHashPrefix = invite.romHashPrefix,
                coreHash = invite.coreHash,
                joinable = true,
                protocolVersion = invite.protocolVersion
            )
            val preflight = netplayPreflightChecker.check(session)
            if (preflight !is NetplayPreflightResult.Joinable) {
                val reason = when (preflight) {
                    NetplayPreflightResult.RomNotFound ->
                        application.getString(R.string.ui_netplay_invite_reason_rom_missing)
                    NetplayPreflightResult.RomVersionMismatch ->
                        application.getString(R.string.ui_netplay_invite_reason_rom_version)
                    NetplayPreflightResult.CoreVersionMismatch ->
                        application.getString(R.string.ui_netplay_invite_reason_core_version)
                    NetplayPreflightResult.CoreNotSupported ->
                        application.getString(R.string.ui_netplay_invite_reason_core_unsupported)
                    is NetplayPreflightResult.Joinable -> return@launch
                }
                notificationManager.show(
                    title = NotificationText.Res(
                        R.string.ui_netplay_invite_failed_title,
                        listOf(invite.gameTitle)
                    ),
                    subtitle = NotificationText.Raw(reason),
                    type = NotificationType.ERROR,
                    duration = NotificationDuration.MEDIUM
                )
                return@launch
            }
            val igdbId = invite.gameIgdbId?.toLong() ?: run {
                notificationManager.show(
                    title = NotificationText.Res(
                        R.string.ui_netplay_invite_failed_title,
                        listOf(invite.gameTitle)
                    ),
                    subtitle = NotificationText.Res(
                        R.string.ui_netplay_invite_reason_missing_game_id
                    ),
                    type = NotificationType.ERROR,
                    duration = NotificationDuration.MEDIUM
                )
                return@launch
            }
            val game = gameRepository.getByIgdbId(igdbId) ?: run {
                notificationManager.show(
                    title = NotificationText.Res(
                        R.string.ui_netplay_invite_failed_title,
                        listOf(invite.gameTitle)
                    ),
                    subtitle = NotificationText.Res(
                        R.string.ui_netplay_invite_reason_game_not_local
                    ),
                    type = NotificationType.ERROR,
                    duration = NotificationDuration.MEDIUM
                )
                return@launch
            }
            when (val result = launchGameUseCase(gameId = game.id, allowVariantPrompt = false)) {
                is LaunchResult.Success -> {
                    val decorated = android.content.Intent(result.intent).apply {
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_SESSION_ID, invite.sessionId)
                        putExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_HOST_USER_ID, invite.hostUserId)
                        if (preflight.resolvedCorePath != null) {
                            putExtra(LibretroActivity.EXTRA_CORE_PATH, preflight.resolvedCorePath)
                        }
                    }
                    gameStartRouter.start(game.id, decorated)
                }
                is LaunchResult.Error -> {
                    notificationManager.show(
                        title = NotificationText.Res(
                            R.string.ui_netplay_invite_failed_title,
                            listOf(invite.gameTitle)
                        ),
                        subtitle = NotificationText.Raw(result.message),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                }
                LaunchResult.Cancelled -> Unit
                else -> {
                    notificationManager.show(
                        title = NotificationText.Res(
                            R.string.ui_netplay_invite_failed_title,
                            listOf(invite.gameTitle)
                        ),
                        subtitle = NotificationText.Res(
                            R.string.ui_netplay_invite_reason_launch_failed
                        ),
                        type = NotificationType.ERROR,
                        duration = NotificationDuration.MEDIUM
                    )
                }
            }
        }
    }

    data class PendingLaunch(
        val gameId: Long,
        val channelName: String? = null,
        val discId: Long? = null,
        val origin: LaunchOrigin = LaunchOrigin.INTERNAL
    )

    private val _pendingLaunch = MutableStateFlow<PendingLaunch?>(null)
    val pendingLaunch: StateFlow<PendingLaunch?> = _pendingLaunch.asStateFlow()

    fun initiateGameLaunch(
        gameId: Long,
        channelName: String? = null,
        discId: Long? = null,
        origin: LaunchOrigin = LaunchOrigin.INTERNAL
    ) {
        _pendingLaunch.value = PendingLaunch(gameId, channelName, discId, origin)
    }

    fun consumePendingLaunch(): PendingLaunch? {
        val launch = _pendingLaunch.value
        _pendingLaunch.value = null
        return launch
    }
}

internal fun rommAvatarUrl(prefs: UserPreferences): String? {
    if (prefs.rommAvatarPath.isNullOrBlank()) return null
    val baseUrl = prefs.rommBaseUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
    val userId = prefs.rommUserId ?: return null
    val revision = prefs.rommProfileUpdatedAt?.let { "?ts=${URLEncoder.encode(it, Charsets.UTF_8.name())}" }.orEmpty()
    return "$baseUrl/api/users/$userId/avatar$revision"
}
