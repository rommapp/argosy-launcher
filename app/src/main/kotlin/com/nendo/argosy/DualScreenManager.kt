package com.nendo.argosy

import android.app.KeyguardManager
import android.hardware.display.DisplayManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.emulator.BackgroundGrace
import com.nendo.argosy.data.emulator.DiscOption
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.hardware.CompanionGuardService
import com.nendo.argosy.util.DisplayRoleResolver
import com.nendo.argosy.util.Logger
import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.data.remote.ra.RAConsoleIds
import com.nendo.argosy.ui.common.displayTitleId
import com.nendo.argosy.ui.common.reportTitleIdRecheck
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.data.social.ReviewWriteEvent
import com.nendo.argosy.ui.input.InputDedupBuffer
import com.nendo.argosy.ui.input.InputSignature
import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.hardware.FocusAccessibilityService
import com.nendo.argosy.hardware.FocusDirectorActivity
import com.nendo.argosy.hardware.SecondaryHomeActivity
import com.nendo.argosy.hardware.withLiveQuickActionState
import com.nendo.argosy.ui.dualscreen.CompanionDetail
import com.nendo.argosy.ui.dualscreen.withGridEditor
import com.nendo.argosy.util.DisplayAffinityHelper
import com.nendo.argosy.util.SecondaryDisplayType
import kotlinx.coroutines.CoroutineScope
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "DualScreenManager"

class DualScreenManager(
    context: Context,
    private var scope: CoroutineScope,
    internal val gameDao: GameDao,
    internal val gameRepository: com.nendo.argosy.data.repository.GameRepository,
    internal val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    internal val prefetchGameSaveDataUseCase:
        com.nendo.argosy.domain.usecase.sync.PrefetchGameSaveDataUseCase,
    internal val platformRepository: PlatformRepository,
    internal val collectionRepository: CollectionRepository,
    internal val socialRepository: com.nendo.argosy.data.social.SocialRepository,
    internal val downloadQueueDao: DownloadQueueDao,
    internal val downloadQueueRepository: com.nendo.argosy.data.repository.DownloadQueueRepository,
    internal val gameFileDao: GameFileDao,
    internal val downloadManager: DownloadManager,
    private val gameActionsDelegate: GameActionsDelegate,
    private val platformSyncQueue: com.nendo.argosy.data.sync.PlatformSyncQueue,
    private val sessionEndCoordinator: com.nendo.argosy.ui.screens.common.SessionEndCoordinator,
    private val saveCacheManager: SaveCacheManager,
    private val gameAchievements: com.nendo.argosy.data.repository.GameAchievements,
    internal val raTileContentRepository: com.nendo.argosy.data.repository.RaTileContentRepository,
    private val achievementUpdateBus: com.nendo.argosy.core.event.AchievementUpdateBus,
    internal val displayAffinityHelper: DisplayAffinityHelper,
    internal val sessionStateStore: SessionStateStore,
    internal val preferencesRepository: UserPreferencesRepository,
    internal val imageCacheManager: com.nendo.argosy.data.cache.ImageCacheManager,
    internal val romMRepository: com.nendo.argosy.data.remote.romm.RomMRepository,
    private val gameDocumentLoader: com.nendo.argosy.data.repository.GameDocumentLoader,
    private val documentHighlightStore: com.nendo.argosy.data.repository.DocumentHighlightStore,
    internal val resolveGameEmulatorContext:
        com.nendo.argosy.domain.usecase.emulator.ResolveGameEmulatorContextUseCase,
    internal val hapticManager: com.nendo.argosy.ui.input.HapticFeedbackManager,
    internal val soundManager: com.nendo.argosy.ui.input.SoundFeedbackManager,
    internal val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val displayPreferencesRepository: com.nendo.argosy.data.preferences.DisplayPreferencesRepository,
    private val appPreferencesRepository: com.nendo.argosy.data.preferences.AppPreferencesRepository,
    private val sessionPreferencesRepository: com.nendo.argosy.data.preferences.SessionPreferencesRepository,
    internal val homeTileRepository: com.nendo.argosy.data.repository.HomeTileRepository,
    internal val homeTilePromptQueue: com.nendo.argosy.data.repository.HomeTilePromptQueue,
    internal val appsRepository: com.nendo.argosy.data.repository.AppsRepository,
    private val appShortcutActions: com.nendo.argosy.ui.screens.common.AppShortcutActions,
    val notificationManager: com.nendo.argosy.core.notification.NotificationManager,
    private val titleIdDownloadObserver: com.nendo.argosy.data.emulator.TitleIdDownloadObserver,
    internal val homeGridPageRepository: com.nendo.argosy.data.repository.HomeGridPageRepository,
    internal val pageChooserEntrySource: com.nendo.argosy.ui.home.grid.PageChooserEntrySource,
    internal val ambientAudioManager: com.nendo.argosy.ui.audio.AmbientAudioManager,
    internal val emulatorConfigDao: com.nendo.argosy.data.local.dao.EmulatorConfigDao,
    internal val configureEmulatorUseCase: com.nendo.argosy.domain.usecase.game.ConfigureEmulatorUseCase,
    internal val builtinCoreResolver: com.nendo.argosy.data.emulator.BuiltinCoreResolver,
    internal val saveHandlerRegistry: com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry,
    internal val steamRepository: com.nendo.argosy.data.repository.SteamRepository,
    internal val playSessionTracker: com.nendo.argosy.data.emulator.PlaySessionTracker,
    internal val permissionHelper: com.nendo.argosy.util.PermissionHelper,
    private val slotRegistry: com.nendo.argosy.libretro.slot.SlotRegistry,
    internal val repairImageCacheUseCase: com.nendo.argosy.domain.usecase.cache.RepairImageCacheUseCase? = null,
    internal val downloadFileStatusRepository: com.nendo.argosy.data.repository.DownloadFileStatusRepository,
    internal val gradientExtractionDelegate: com.nendo.argosy.ui.screens.common.GradientExtractionDelegate,
    private val filePickerFlow: com.nendo.argosy.domain.usecase.download.FilePickerFlowUseCase,
    private val gameThemeAudioCoordinator: com.nendo.argosy.ui.audio.GameThemeAudioCoordinator,
    internal val getPinnedCollectionsUseCase: com.nendo.argosy.domain.usecase.collection.GetPinnedCollectionsUseCase? = null,
    internal val getGamesForPinnedCollectionUseCase: com.nendo.argosy.domain.usecase.collection.GetGamesForPinnedCollectionUseCase? = null,
    internal val advanceCollectionFocusUseCase:
        com.nendo.argosy.domain.usecase.collection.AdvanceCollectionFocusUseCase,
    internal val prepareCollectionQueueUseCase:
        com.nendo.argosy.domain.usecase.collection.PrepareCollectionQueueUseCase,
    internal val mediaRepository: com.nendo.argosy.data.repository.MediaRepository,
    internal val getRelatedMediaUseCase:
        com.nendo.argosy.domain.usecase.media.GetRelatedMediaUseCase,
    internal val resolveMediaPlayTargetUseCase:
        com.nendo.argosy.domain.usecase.media.ResolveMediaPlayTargetUseCase,
    private val mediaPlaybackTracker: com.nendo.argosy.data.media.MediaPlaybackTracker,
    private val launchProgressTracker: com.nendo.argosy.data.emulator.LaunchProgressTracker,
    internal val mediaAvailabilityVerifier:
        com.nendo.argosy.data.media.MediaAvailabilityVerifier? = null,
    internal val mediaDownloadDelegate:
        com.nendo.argosy.ui.screens.media.delegates.MediaDownloadDelegate? = null,
    internal val mediaSeriesDelegate:
        com.nendo.argosy.ui.screens.media.delegates.MediaSeriesDelegate? = null,
    internal val mediaSiblingsDelegate:
        com.nendo.argosy.ui.screens.media.delegates.MediaSiblingsDelegate? = null,
    internal val runningGames: com.nendo.argosy.data.emulator.background.RunningGames? = null,
    internal val setupStateRepository: com.nendo.argosy.data.setup.SetupStateRepository? = null,
    initialRolesSwapped: Boolean = false,
    private val gameWindowMover: com.nendo.argosy.hardware.GameWindowMover =
        com.nendo.argosy.hardware.ThorGameWindowMover(context),
    private val attachedScreens: () -> List<com.nendo.argosy.util.AttachedScreen> = {
        com.nendo.argosy.util.ScreenCatalog(context.applicationContext).attachedScreens()
    }
) {

    private val appContext: Context = context.applicationContext
    internal val isKeyguardShowing: Boolean
        get() = appContext.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private val activityIndependentScope =
        com.nendo.argosy.util.SafeCoroutineScope(Dispatchers.Main, "DualScreenState")

    private var activityContext: Context = context

    private val gameActivityStarter =
        com.nendo.argosy.ui.screens.common.GameActivityStarter(appContext) { activityContext }

    /**
     * Starts a resolved game request from the activity this manager is bound to.
     */
    fun startGame(request: com.nendo.argosy.ui.screens.common.GameLaunchRequest): Result<Unit> =
        gameActivityStarter.start(request)

    private val dockCoordinator = com.nendo.argosy.ui.dualscreen.DockReorderCoordinator(
        activityIndependentScope, appPreferencesRepository, appsRepository,
        onSaveError = {
            notificationManager.showError(
                com.nendo.argosy.core.notification.NotificationText.Res(R.string.dock_reorder_save_failed)
            )
        }
    )
    val dockReorder: StateFlow<com.nendo.argosy.ui.components.DockReorderSession?> get() = dockCoordinator.session
    val homeAppsFlow: StateFlow<List<String>> get() = dockCoordinator.apps

    private val _isRolesSwapped = MutableStateFlow(initialRolesSwapped)
    val isRolesSwapped: StateFlow<Boolean> = _isRolesSwapped

    @androidx.annotation.VisibleForTesting
    internal fun setRolesSwapped(value: Boolean) {
        _isRolesSwapped.value = value
    }

    private val _hasPresentationScreen = MutableStateFlow(false)
    val hasPresentationScreen: StateFlow<Boolean> = _hasPresentationScreen

    private val screenEventTick = MutableStateFlow(0)

    private val appliedLayoutTick = MutableStateFlow(0)

    /**
     * True while a lit external display mirrors the built-in panel: one is attached, dual screen
     * is off and DeX is not running. Launcher surfaces skip the panel's camera cutout inset then
     * and draw to its edge, the frame the external display shows.
     */
    val panelMirroredToExternal: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(
            displayPreferencesRepository.preferences
                .map { it.dualScreenEnabled }
                .distinctUntilChanged(),
            screenEventTick
        ) { dualScreenEnabled, _ ->
            !dualScreenEnabled &&
                !displayAffinityHelper.isDesktopMode &&
                displayAffinityHelper.hasLitExternalDisplay
        }.stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    private val _controlHints =
        MutableStateFlow<List<com.nendo.argosy.ui.dualscreen.CompanionHint>>(emptyList())

    /**
     * What the buttons do on the screen being driven, for the screen describing it. Published by
     * whichever surface holds the guide bar, so a screen with no presentation slot of its own
     * still has its hints rendered.
     */
    val controlHints: StateFlow<List<com.nendo.argosy.ui.dualscreen.CompanionHint>> = _controlHints

    fun publishControlHints(hints: List<com.nendo.argosy.ui.dualscreen.CompanionHint>) {
        if (_controlHints.value != hints) _controlHints.value = hints
    }

    private val _mutedNotificationKeys = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Notification keys the launcher's current screen already reports, so the presentation screen
     * stays quiet about them too.
     */
    val mutedNotificationKeys: StateFlow<Set<String>> = _mutedNotificationKeys

    fun setMutedNotificationKeys(keys: Set<String>) {
        _mutedNotificationKeys.value = keys
    }


    private fun applyScreenLayout(
        primaryDisplayId: Int,
        presentationDisplayId: Int?,
        appTargetDisplayId: Int?,
        hasPresentation: Boolean
    ) {
        displayAffinityHelper.appTargetDisplayId = appTargetDisplayId
        displayAffinityHelper.roleDisplayIds = presentationDisplayId?.let {
            primaryDisplayId to it
        }
        _hasPresentationScreen.value = hasPresentation
        setPrimaryDisplayId(primaryDisplayId)
        appliedLayoutTick.update { it + 1 }
    }

    private val _unconfiguredScreenSet = MutableStateFlow<String?>(null)
    val unconfiguredScreenSet: StateFlow<String?> = _unconfiguredScreenSet

    fun clearUnconfiguredScreenSet() {
        _unconfiguredScreenSet.value = null
    }

    private val _screenNumbers = MutableStateFlow<Map<Int, Int>>(emptyMap())

    /**
     * Display id to the number the screen map draws for it, while the map is open. Every rendered
     * surface reads its own display's entry and labels itself, so a number never travels through
     * the presentation slot and never competes with the content a screen is already showing.
     * Empty means the map is closed.
     */
    val screenNumbers: StateFlow<Map<Int, Int>> = _screenNumbers

    private val displayBadges by lazy {
        com.nendo.argosy.hardware.DisplayBadgeOverlay(appContext)
    }

    fun showScreenNumbers(
        size: com.nendo.argosy.hardware.DisplayBadgeSize =
            com.nendo.argosy.hardware.DisplayBadgeSize.LARGE,
        inContentDisplayId: Int? = null
    ) {
        val screens = attachedScreens()
        val numbers = screens.associate { it.displayId to it.number }
        _screenNumbers.value = numbers
        val overlayNumbers = if (displayAffinityHelper.hasSecondaryDisplay || displayAffinityHelper.isDesktopMode) {
            numbers
        } else {
            screens.filter { it.builtIn }.associate { it.displayId to it.number }
        }
        displayBadges.show(overlayNumbers.filterKeys { it != inContentDisplayId }, size)
    }

    fun hideScreenNumbers() {
        _screenNumbers.value = emptyMap()
        displayBadges.hide()
    }

    private val _homeVideoGameId = MutableStateFlow<Long?>(null)

    /**
     * The game whose preview clip Home is playing as its takeover, or null. The showcase does not
     * play its own clip for that game while this names it.
     */
    val homeVideoGameId: StateFlow<Long?> = _homeVideoGameId

    fun setHomeVideoGameId(gameId: Long?) {
        _homeVideoGameId.value = gameId
    }

    private val _focusPickerOpen = MutableStateFlow(false)
    val focusPickerOpen: StateFlow<Boolean> = _focusPickerOpen

    private val _focusPickerIndex = MutableStateFlow(0)
    val focusPickerIndex: StateFlow<Int> = _focusPickerIndex

    fun openFocusPicker() {
        if (_focusPickerOpen.value) return
        _focusPickerIndex.value = 0
        _focusPickerOpen.value = true
        showScreenNumbers(com.nendo.argosy.hardware.DisplayBadgeSize.SMALL)
    }

    fun closeFocusPicker() {
        if (!_focusPickerOpen.value) return
        _focusPickerOpen.value = false
        hideScreenNumbers()
    }

    fun moveFocusPicker(delta: Int) {
        val count = focusableDisplays().size
        if (count == 0) return
        _focusPickerIndex.value = (_focusPickerIndex.value + delta).mod(count)
    }

    fun confirmFocusPicker() {
        val displays = focusableDisplays()
        val target = displays.getOrNull(_focusPickerIndex.value) ?: return
        focusDisplay(target.displayId)
        closeFocusPicker()
    }

    class ResolvedScreenLayout(
        val attached: List<com.nendo.argosy.util.AttachedScreen>,
        val setKey: String,
        val stored: com.nendo.argosy.domain.model.ScreenLayouts,
        val known: com.nendo.argosy.domain.model.ScreenLayout?,
        val layout: com.nendo.argosy.domain.model.ScreenLayout
    )

    suspend fun resolveScreenLayout(): ResolvedScreenLayout? {
        val attached = attachedScreens()
        if (attached.isEmpty()) return null
        val keys = attached.map { it.key }
        val setKey = com.nendo.argosy.domain.model.ScreenLayouts.setKeyOf(keys)
        val stored = displayPreferencesRepository.preferences.first().screenLayouts
        val known = stored.layoutFor(setKey)?.takeIf { stored -> attached.any { it.key == stored.primaryKey } }
        val layout = known ?: com.nendo.argosy.domain.model.ScreenLayout.defaultFor(
            attached.map {
                com.nendo.argosy.domain.model.ScreenSpec(
                    key = it.key,
                    widthPx = it.widthPx,
                    heightPx = it.heightPx,
                    builtIn = it.builtIn
                )
            },
            invertInternalOrder = com.nendo.argosy.util.DisplayAffinityHelper.hasInvertedInternalOrder()
        )
        return ResolvedScreenLayout(attached, setKey, stored, known, layout)
    }

    fun applyStoredScreenLayout(promptWhenUnknown: Boolean = false) {
        if (displayAffinityHelper.isDockedDark || displayAffinityHelper.isDesktopMode) return
        scope.launch {
            val resolved = resolveScreenLayout() ?: return@launch
            val attached = resolved.attached
            val setKey = resolved.setKey
            val known = resolved.known
            val layout = resolved.layout
            val primary = attached.find { it.key == layout.primaryKey } ?: return@launch
            displayAffinityHelper.offDisplayIds = attached
                .filter { layout.roleFor(it.key) == com.nendo.argosy.domain.model.ScreenRole.OFF }
                .map { it.displayId }
                .toSet()
            applyScreenLayout(
                primaryDisplayId = primary.displayId,
                presentationDisplayId = attached.find { it.key == layout.presentationKey }?.displayId,
                appTargetDisplayId = attached.find { it.key == layout.appTargetKey }?.displayId,
                hasPresentation = !layout.isSingleDisplay
            )
            val prompts = promptWhenUnknown && !isWizardActive.value && known == null && attached.size > 1
            if (prompts) displayPreferencesRepository.setScreenLayouts(resolved.stored.with(setKey, layout))
            _unconfiguredScreenSet.value = setKey.takeIf { prompts }
            ensureAppScreenLaunched()
        }
    }

    /**
     * Moves the PRIMARY role onto [displayId]. A layout that already matches the live arrangement
     * changes nothing and takes nobody's focus. While a session runs the role moves only when the
     * game can follow it to its new display, and the game keeps the pad. A move the game cannot
     * follow waits in the stored layout for [rederiveRolesFromLayout] at session end.
     */
    fun setPrimaryDisplayId(displayId: Int) {
        applyLayoutRoles(DisplayAffinityHelper.rolesSwappedForPrimary(displayId))
    }

    /**
     * Sets the live arrangement from the stored layout of the attached screen set, the only source
     * of the swapped flag outside an explicit swap or Control Screen choice. Built-in screens off
     * beside an external display always resolve unswapped, session or not. Any other arrangement
     * waits while a session is active; every session end calls this again.
     */
    fun rederiveRolesFromLayout() {
        if (displayAffinityHelper.isDesktopMode) return
        if (displayAffinityHelper.isDockedDark) {
            if (_isRolesSwapped.value) commitRoleSwap(false)
            return
        }
        activityIndependentScope.launch {
            if (sessionStateStore.hasActiveSession()) return@launch
            val resolved = resolveScreenLayout() ?: return@launch
            val swapped = DisplayAffinityHelper.rolesSwappedFor(resolved.layout, resolved.attached)
                ?: return@launch
            applyLayoutRoles(swapped)
        }
    }

    private fun applyLayoutRoles(swapped: Boolean) {
        recordOverrideFollowingLayout(swapped)
        if (swapped == _isRolesSwapped.value) return
        if (sessionStateStore.hasActiveSession()) {
            moveGameWithRoles(swapped) { commitRoleSwap(swapped) }
            return
        }
        commitRoleSwap(swapped)
        if (swapped) refocusMain()
    }

    private fun recordOverrideFollowingLayout(swapped: Boolean) {
        val stored = DisplayRoleOverride.fromString(sessionStateStore.getDisplayRoleOverride())
        val next = stored.followingLayout(swapped)
        if (next != stored) mirrorOverrideTo(next)
    }

    private val _localeChangeToken = MutableStateFlow(0)

    /**
     * Bumped whenever the launcher's display language changes; ArgosyActivity and
     * SecondaryHomeActivity recreate themselves on each new value.
     */
    val localeChangeToken: StateFlow<Int> = _localeChangeToken

    fun notifyLocaleChanged() {
        _localeChangeToken.value += 1
    }

    private val _pendingDeepLink = MutableStateFlow<android.net.Uri?>(null)
    val pendingDeepLink: StateFlow<android.net.Uri?> = _pendingDeepLink

    fun publishDeepLink(uri: android.net.Uri) {
        _pendingDeepLink.value = uri
    }

    fun consumeDeepLink(uri: android.net.Uri): Boolean = _pendingDeepLink.compareAndSet(uri, null)

    /**
     * The display the viewer is driving right now, or null on a single-screen device.
     *
     * Exactly one screen is interactive at a time and carries Home, Library and Media; the other
     * describes whatever that screen has focused. A role swap is the only thing that moves them,
     * so a surface asks which display holds its role rather than naming a display id, and keeps
     * landing correctly after a swap.
     */
    fun interactiveDisplayId(): Int? =
        displayAffinityHelper.getRoleDisplayIds(_isRolesSwapped.value)?.first

    /**
     * The display describing what the interactive one has focused, or null on a single screen.
     */
    fun showcaseDisplayId(): Int? =
        displayAffinityHelper.getRoleDisplayIds(_isRolesSwapped.value)?.second

    /**
     * The role [displayId] holds in the live arrangement, or null for a display holding none.
     */
    fun liveRoleOf(displayId: Int): com.nendo.argosy.domain.model.ScreenRole? = when (displayId) {
        in displayAffinityHelper.offDisplayIds -> com.nendo.argosy.domain.model.ScreenRole.OFF
        displayAffinityHelper.appTargetDisplayId -> com.nendo.argosy.domain.model.ScreenRole.APP_TARGET
        interactiveDisplayId() -> com.nendo.argosy.domain.model.ScreenRole.PRIMARY
        showcaseDisplayId() -> com.nendo.argosy.domain.model.ScreenRole.PRESENTATION
        else -> null
    }

    /**
     * Pixel area of the interactive display, then of the showcase display. Each is null while its
     * display is not attached, and both are null when one display holds both roles.
     */
    fun roleDisplayAreas(): Pair<Long?, Long?> {
        val roles = displayAffinityHelper.getRoleDisplayIds(_isRolesSwapped.value)
        if (roles == null || roles.first == roles.second) return null to null
        val screens = attachedScreens()
        val areaOf = { displayId: Int ->
            screens.firstOrNull { it.displayId == displayId }?.let { it.widthPx.toLong() * it.heightPx }
        }
        return areaOf(roles.first) to areaOf(roles.second)
    }

    private val _isDualScreenDevice = MutableStateFlow(displayAffinityHelper.hasSecondaryDisplay)
    val isDualScreenDevice: StateFlow<Boolean> = _isDualScreenDevice

    fun setDualScreenDevice(value: Boolean) {
        _isDualScreenDevice.value = value
    }

    fun applyDualScreenEnabled(enabled: Boolean, isToggle: Boolean) {
        setSecondaryHomeComponentEnabled(enabled && displayAffinityHelper.secondaryDisplayUsable)
        if (!isToggle) return
        if (enabled) {
            clearForeignAppOnSecondary("dual screen enabled")
            reprobeSecondaryDisplay()
            ensureCompanionLaunched()
        } else {
            teardownCompanion()
        }
    }

    /**
     * Clears a recorded companion-initialization failure so the next launch attempt re-probes the
     * display. Called when the display topology changes or the user re-enables dual screen.
     */
    fun reprobeSecondaryDisplay() {
        companionLaunchAttempts = 0
        displayAffinityHelper.secondaryDisplayUsable = true
        sessionStateStore.setSecondaryDisplayUsable(true)
        setSecondaryHomeComponentEnabled(
            sessionStateStore.isDualScreenEnabled() || displayAffinityHelper.isDockedDark
        )
        _isDualScreenDevice.value = displayAffinityHelper.hasSecondaryDisplay
    }

    /**
     * Safety net for a companion that cannot initialize on the secondary display: releases the
     * display back to the OS, drops the launcher to single-screen, and stops the relaunch loop.
     * [persistent] records the refusal across restarts, for a display that structurally rejects
     * the companion rather than a transient launch failure.
     */
    fun companionTargetVanished(): Boolean {
        val target = displayAffinityHelper.lastCompanionTargetDisplayId ?: return false
        return !displayAffinityHelper.isPhysicalDisplay(target)
    }

    fun fallbackToSingleScreen(persistent: Boolean) {
        if (!displayAffinityHelper.secondaryDisplayUsable) return
        Log.w(TAG, "Companion could not initialize on the secondary display, falling back to single screen (persistent=$persistent)")
        displayAffinityHelper.secondaryDisplayUsable = false
        if (persistent) sessionStateStore.setSecondaryDisplayUsable(false)
        companionLaunchAttempts = 0
        cleanupSwappedState()
        teardownCompanion()
        setSecondaryHomeComponentEnabled(false)
        _isDualScreenDevice.value = false
    }

    /**
     * Applies a Samsung DeX switch already recorded on [displayAffinityHelper]. Entering DeX takes
     * every dual-screen surface down; leaving it re-probes the displays and restores the stored
     * layout and the companion as the dual-screen setting has them.
     */
    fun onDesktopModeChanged() {
        val active = displayAffinityHelper.isDesktopMode
        Log.i(TAG, "Samsung DeX ${if (active) "active" else "inactive"}")
        screenEventTick.update { it + 1 }
        if (active) {
            teardownCompanion()
            setSecondaryHomeComponentEnabled(false)
            clearUnconfiguredScreenSet()
            _hasPresentationScreen.value = false
            _isDualScreenDevice.value = false
            return
        }
        reprobeSecondaryDisplay()
        applyStoredScreenLayout()
        ensureCompanionLaunched()
    }

    private fun setSecondaryHomeComponentEnabled(enabled: Boolean) {
        com.nendo.argosy.util.SecondaryHomeComponent.setEnabled(
            appContext,
            enabled && !displayAffinityHelper.isDesktopMode
        )
    }

    /** Live in-memory session check; unlike SessionStateStore.hasActiveSession this flips false the moment session teardown begins, not after save sync completes. */
    fun hasLiveSession(): Boolean = playSessionTracker.activeSession.value?.isStream == false

    fun teardownCompanion() {
        stopStartupGuard()
        companionLaunchJob?.cancel()
        companionLaunchJob = null
        companionWatchdogJob?.cancel()
        _isCompanionActive.value = false
        CompanionGuardService.stop(appContext)
        eachCompanion { it.finishCompanion() }
    }

    /**
     * Dedups raw Android input events seen across all dispatch paths (primary activity,
     * companion activity, libretro activity, and forwarded keys). The first path to
     * [claimInput] wins; parallel deliveries of the same physical event get dropped.
     */
    private val inputDedup = InputDedupBuffer()

    fun claimInput(event: android.view.KeyEvent): Boolean =
        inputDedup.claim(InputSignature.of(event)).also {
            if (it) notifyUserActivity("key=${event.keyCode} action=${event.action} device=${event.deviceId}")
        }

    fun claimInput(event: android.view.MotionEvent): Boolean =
        inputDedup.claim(InputSignature.of(event)).also {
            if (it && isMeaningfulMotion(event)) {
                notifyUserActivity("motion action=${event.actionMasked} device=${event.deviceId} source=${event.source}")
            }
        }

    private val lastMotionAxes = HashMap<Int, FloatArray>()

    /**
     * Whether a generic motion event represents a person moving something, as opposed to a
     * connected pad streaming analog readings that have not changed. An idle stick with electrical
     * drift emits a steady stream of joystick MOVE events; counting those as user activity resets
     * the playback dim ramp forever. A joystick event counts only when at least one axis moved past
     * [MOTION_ACTIVITY_AXIS_THRESHOLD] since the previous event from the same device; every
     * non-joystick source counts unconditionally.
     */
    private fun isMeaningfulMotion(event: android.view.MotionEvent): Boolean {
        if (!event.isFromSource(android.view.InputDevice.SOURCE_CLASS_JOYSTICK)) return true
        val axes = FloatArray(MOTION_ACTIVITY_AXES.size) { event.getAxisValue(MOTION_ACTIVITY_AXES[it]) }
        val previous = lastMotionAxes.put(event.deviceId, axes) ?: return false
        for (i in axes.indices) {
            if (kotlin.math.abs(axes[i] - previous[i]) >= MOTION_ACTIVITY_AXIS_THRESHOLD) return true
        }
        return false
    }

    private val _userActive = MutableStateFlow(false)

    /**
     * Whether the person is currently using the device, from either screen's point of view.
     *
     * Android only credits user activity to the display an event landed on, so a pad press driving
     * the companion leaves the other screen idling towards its dim. Both windows hold themselves
     * awake while this is raised, which makes one input count for both.
     *
     * It falls again after the system's own screen-off timeout, so the setting the user chose still
     * decides when the screens go dark; this only decides what counts as having used them.
     */
    val userActive: StateFlow<Boolean> = _userActive

    private var userIdleJob: Job? = null

    private val _lastUserActivityAtMs = MutableStateFlow(android.os.SystemClock.elapsedRealtime())

    /**
     * When the person last did something, as [android.os.SystemClock.elapsedRealtime], raised by
     * [notifyUserActivity]. This is the one idle clock: anything that dims or sleeps a screen on
     * inactivity derives from it, so input on either display resets both.
     */
    val lastUserActivityAtMs: StateFlow<Long> = _lastUserActivityAtMs

    /**
     * The timers behind idleness and the playback dim run on this scope rather than on [scope],
     * which is rebound to each new primary activity and cancelled when the old one is destroyed. A
     * ramp riding [scope] dies silently when that happens - cancelled mid-delay with no value
     * emitted, which froze the dim at its partial stage and never reached dark. This scope lives as
     * long as the manager, so the only ways a ramp ends are the explicit ones, and every one of
     * those publishes a level.
     */
    private val idleTimerScope =
        com.nendo.argosy.util.SafeCoroutineScope(Dispatchers.Main, "MediaDimRamp")

    /**
     * The single notion of "the person did something", raised by every claimed key event, by
     * touch on any of the app's windows, and by claimed joystick motion whose axes actually moved
     * (see [isMeaningfulMotion]). It holds both screens awake and, during a playback, restores the
     * dimmed screen to full brightness and restarts its dim ramp. [source] names the trigger for
     * the diagnostic log.
     */
    fun notifyUserActivity(source: String) {
        _lastUserActivityAtMs.value = android.os.SystemClock.elapsedRealtime()
        Logger.debug(MEDIA_DIM_LOG_TAG, "userActivity source=$source")
        _userActive.value = true
        userIdleJob?.cancel()
        userIdleJob = idleTimerScope.launch {
            delay(screenOffTimeoutMs())
            _userActive.value = false
        }
        restartMediaDimRamp("userActivity:$source")
    }

    private val _mediaDimBrightness = MutableStateFlow<Float?>(null)

    /**
     * The window-brightness override for screens not showing a live playback, or null for no
     * override. It ramps with inactivity while a playback is open - full, then
     * [MEDIA_DIM_PARTIAL_BRIGHTNESS], then dark - and snaps back to null on any input and when the
     * playback ends. Windows apply it only when the player's display - its report, or the
     * relocation target while the report is cleared - is a different one, so the screen showing
     * the video never dims.
     */
    val mediaDimBrightness: StateFlow<Float?> = _mediaDimBrightness

    private val _mediaDimCoverAlpha = MutableStateFlow(0f)

    /**
     * Opacity of the black cover the dimmed window draws over its content, 0..1. A window
     * brightness of zero is the panel's minimum backlight, not off, so the ramp fades this in
     * across the second leg - from the partial stage to the off threshold - reaching fully opaque
     * exactly when the brightness floor lands. A wake releases the brightness override at once but
     * fades this cover out over [MEDIA_DIM_WAKE_FADE_MS] rather than snapping it, because the
     * backlight's climb back to the user's level is the display controller's own ramp and cannot
     * be hurried; the cover leaving in step with the light returning reads as one wake instead of
     * black vanishing over a still-dim screen.
     */
    val mediaDimCoverAlpha: StateFlow<Float> = _mediaDimCoverAlpha

    private var mediaDimJob: Job? = null

    /**
     * Arms the ramp from CURRENT state - a live playback plus the time since the last user input -
     * rather than from a playback transition. StateFlow conflates, so an open edge following a
     * close can be collapsed away during a fast item switch; arming from state means a missed or
     * late edge can delay the ramp but never leave it dormant. When the accumulated idle time has
     * already earned a stage, that stage is published immediately instead of restarting the ramp
     * from zero.
     */
    private fun restartMediaDimRamp(reason: String) {
        mediaDimJob?.cancel()
        mediaDimJob = null
        if (mediaPlaybackTracker.activePlayback.value == null) {
            if (_mediaDimBrightness.value != null) {
                Logger.debug(MEDIA_DIM_LOG_TAG, "cleared, no playback (reason=$reason)")
            }
            _mediaDimBrightness.value = null
            _mediaDimCoverAlpha.value = 0f
            return
        }
        val idleMs = android.os.SystemClock.elapsedRealtime() - _lastUserActivityAtMs.value
        Logger.debug(MEDIA_DIM_LOG_TAG, "armed reason=$reason idleMs=$idleMs")
        mediaDimJob = idleTimerScope.launch {
            val untilPartial = MEDIA_DIM_PARTIAL_DELAY_MS - idleMs
            if (untilPartial > 0) {
                _mediaDimBrightness.value = null
                fadeOutMediaDimCoverOnWake()
                val remainingToPartial = MEDIA_DIM_PARTIAL_DELAY_MS -
                    (android.os.SystemClock.elapsedRealtime() - _lastUserActivityAtMs.value)
                if (remainingToPartial > 0) delay(remainingToPartial)
            }
            _mediaDimBrightness.value = MEDIA_DIM_PARTIAL_BRIGHTNESS
            Logger.debug(MEDIA_DIM_LOG_TAG, "stage partial brightness=$MEDIA_DIM_PARTIAL_BRIGHTNESS")
            val untilOff = MEDIA_DIM_OFF_DELAY_MS - maxOf(idleMs, MEDIA_DIM_PARTIAL_DELAY_MS)
            if (untilOff > 0) {
                Logger.debug(MEDIA_DIM_LOG_TAG, "cover fade start durationMs=$untilOff")
                val fadeStart = android.os.SystemClock.elapsedRealtime()
                val startAlpha = _mediaDimCoverAlpha.value
                while (true) {
                    val elapsed = android.os.SystemClock.elapsedRealtime() - fadeStart
                    if (elapsed >= untilOff) break
                    _mediaDimCoverAlpha.value =
                        startAlpha + (1f - startAlpha) * (elapsed.toFloat() / untilOff)
                    delay(MEDIA_DIM_COVER_STEP_MS)
                }
            }
            _mediaDimCoverAlpha.value = 1f
            _mediaDimBrightness.value = MEDIA_DIM_OFF_BRIGHTNESS
            Logger.debug(MEDIA_DIM_LOG_TAG, "stage off brightness=$MEDIA_DIM_OFF_BRIGHTNESS cover=1")
        }
    }

    /**
     * Fades the black cover out from its current opacity on wake instead of dropping it, so the
     * cover leaves at roughly the pace the backlight returns. The duration scales with the
     * starting opacity, keeping the fade rate constant when a wake lands mid-fade and the new ramp
     * job resumes from a partial alpha. Runs inside [mediaDimJob]; further activity restarts it
     * from the current alpha and a playback close cancels it and zeroes the cover.
     */
    private suspend fun fadeOutMediaDimCoverOnWake() {
        val startAlpha = _mediaDimCoverAlpha.value
        if (startAlpha <= 0f) return
        val durationMs = (MEDIA_DIM_WAKE_FADE_MS * startAlpha).toLong().coerceAtLeast(1L)
        Logger.debug(
            MEDIA_DIM_LOG_TAG,
            "wake cover fade start alpha=$startAlpha durationMs=$durationMs"
        )
        val fadeStart = android.os.SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - fadeStart
            if (elapsed >= durationMs) break
            _mediaDimCoverAlpha.value = startAlpha * (1f - elapsed.toFloat() / durationMs)
            delay(MEDIA_DIM_WAKE_FADE_STEP_MS)
        }
        _mediaDimCoverAlpha.value = 0f
        Logger.debug(MEDIA_DIM_LOG_TAG, "wake cover fade done")
    }

    private fun stopMediaDimRamp(reason: String) {
        mediaDimJob?.cancel()
        mediaDimJob = null
        _mediaDimBrightness.value = null
        _mediaDimCoverAlpha.value = 0f
        Logger.debug(MEDIA_DIM_LOG_TAG, "stopped reason=$reason")
    }

    /**
     * Drives the ramp from the playback flow's current value on the manager-lifetime timer scope.
     * The activity-bound [scope] that hosts [observeMedia] dies with its activity and is only
     * rebound on the next primary-activity create; the dim must survive that, so it observes here
     * instead. Every emission of a live playback re-arms; re-arming is idempotent because the
     * stages are computed from the last-activity timestamp, not from the moment of arming.
     */
    private fun observeMediaDim() {
        idleTimerScope.launch {
            mediaPlaybackTracker.activePlayback.collect { playback ->
                if (playback != null) {
                    restartMediaDimRamp("playback:${playback.itemId}")
                } else {
                    stopMediaDimRamp("playbackClosed")
                }
            }
        }
    }

    private fun screenOffTimeoutMs(): Long {
        val configured = android.provider.Settings.System.getInt(
            appContext.contentResolver,
            android.provider.Settings.System.SCREEN_OFF_TIMEOUT,
            DEFAULT_SCREEN_OFF_TIMEOUT_MS.toInt()
        ).toLong()
        return configured.coerceIn(MIN_SCREEN_OFF_TIMEOUT_MS, MAX_SCREEN_OFF_TIMEOUT_MS)
    }

    fun claimInput(signature: InputSignature): Boolean = inputDedup.claim(signature)

    fun rebind(activity: android.app.Activity, newScope: CoroutineScope) {
        activityContext = activity
        scope = newScope
        companionWatchdogJob?.cancel()
        companionLaunchJob?.cancel()
        observePreferences()
        observeActiveAccount()
        observeMedia()
        observeAchievementUnlocks()
        observeLaunchLive()
    }
    interface CompanionHost {
        fun onForegroundChanged(isForeground: Boolean)
        fun onSessionStarted(gameId: Long, isHardcore: Boolean, channelName: String?)
        fun onSessionHardcoreChanged(isHardcore: Boolean, channelName: String?)
        fun onSessionEnded()
        fun onLibraryRefresh()
        fun onAccountSwitched()
        fun onOverlayRequested(eventName: String)
        fun onRoleSwapped(isSwapped: Boolean)
        fun onOverlayClosed()
        fun onBackgroundForward()
        /**
         * A key from the primary display. [action] and [repeatCount] come straight from the source
         * event because the companion cannot tell a tap from a hold without them, and a forwarded
         * down-only stream makes every press look instantaneous. [deviceId] is the source pad, whose
         * button swaps the companion reads the key through.
         */
        fun onForwardKey(
            keyCode: Int,
            action: Int,
            repeatCount: Int,
            deviceId: Int
        )
        fun refocusSelf()
        fun onDownloadCompleted(gameId: Long)
        fun finishCompanion()
    }

    interface SessionQuickActions {
        fun quickSave()
        fun loadState(slotNumber: Int, savedAtMillis: Long)
        fun screenshot()
        fun openCheats()
        fun openGameSettings()
        fun quit()
    }

    interface StreamDashboardActions {
        fun nextDisc()
    }

    var streamDashboardActions: StreamDashboardActions? = null

    var sessionQuickActions: SessionQuickActions? = null
        set(value) {
            field = value
            _swappedCompanionState.update { it.copy(quickActionsAvailable = value != null) }
            if (value == null) _sessionControls.value = com.nendo.argosy.ui.dualscreen.dashboard.SessionControls()
        }

    /**
     * Closes the running game from the dashboard: a built-in game saves and closes itself, whether
     * it runs in Argosy's process or in a game slot, and an external emulator is force-stopped
     * through root.
     */
    fun closeGame() {
        sessionQuickActions?.let {
            it.quit()
            return
        }
        if (_swappedCompanionState.value.externalEmulator) {
            closeExternalGame()
            return
        }
        val gameId = _swappedCompanionState.value.gameId
        val slot = slotRegistry.slots.value.values.firstOrNull { it.gameId == gameId }
        if (slot == null || !slotRegistry.requestClose(slot.slotIndex)) {
            Log.w(TAG, "Close game: no game slot holds game $gameId")
        }
    }

    /**
     * Returns to Argosy from the running game, the way Home does: the launcher covers the game's
     * display, or the main display when the game's is unknown. The launcher gaining focus then ends
     * the session, after the wait [SessionEndCoordinator.holdsWhileAway] sets.
     */
    fun returnToArgosy() {
        if (!_swappedIsGameActive.value) return
        coverForReturn(gameDisplayForReturn())
    }

    private fun gameDisplayForReturn(): Int? {
        val gameDisplay = emulatorDisplayId ?: sessionStateStore.getEmulatorDisplayId()
            ?: return android.view.Display.DEFAULT_DISPLAY.also {
                Log.w(TAG, "Return to Argosy: the game's display is unknown, covering the main display")
            }
        val roles = displayAffinityHelper.getRoleDisplayIds(_isRolesSwapped.value)
        if (roles == null || (gameDisplay != roles.first && gameDisplay != roles.second)) {
            Log.w(TAG, "Return to Argosy: game display $gameDisplay holds no launcher role ($roles)")
            return null
        }
        return gameDisplay
    }

    private fun coverForReturn(gameDisplay: Int?) {
        if (gameDisplay == null) {
            notificationManager.showError(
                com.nendo.argosy.core.notification.NotificationText.Res(R.string.dual_dashboard_return_failed)
            )
            return
        }
        coverGameDisplay(gameDisplay)
    }

    private fun closeExternalGame() {
        val emulatorPackage = sessionStateStore.getEmulatorPackage()
        val gameDisplay = gameDisplayForReturn()
        activityIndependentScope.launch {
            if (emulatorPackage != null) {
                runCatching { sessionEndCoordinator.stopBackgroundEmulator(emulatorPackage) }
                    .onFailure { Log.w(TAG, "Close game: could not stop $emulatorPackage", it) }
            }
            withContext(Dispatchers.Main) {
                endSessionAfterEmulatorLeft()
                coverForReturn(gameDisplay)
            }
        }
    }

    private fun coverGameDisplay(gameDisplay: Int) {
        val launcher = if (gameDisplay == android.view.Display.DEFAULT_DISPLAY) {
            ArgosyActivity::class.java
        } else {
            SecondaryHomeActivity::class.java
        }
        Log.d(TAG, "Covering the external game on display $gameDisplay")
        activityContext.startActivity(
            Intent(activityContext, launcher).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            },
            displayAffinityHelper.getActivityOptions(forEmulator = false, overrideDisplayId = gameDisplay)
        )
    }

    private val _sessionControls = MutableStateFlow(com.nendo.argosy.ui.dualscreen.dashboard.SessionControls())
    val sessionControls: StateFlow<com.nendo.argosy.ui.dualscreen.dashboard.SessionControls> = _sessionControls

    fun updateSessionControls(controls: com.nendo.argosy.ui.dualscreen.dashboard.SessionControls) {
        _sessionControls.value = controls
    }

    private val dashboardScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)

    val dashboardReader = com.nendo.argosy.ui.screens.gamedetail.components.DocumentReaderController(
        scope = dashboardScope,
        loader = gameDocumentLoader,
        remote = com.nendo.argosy.ui.screens.gamedetail.components.RomMDocumentRemote(gameRepository, romMRepository),
        highlightStore = documentHighlightStore
    ).also { reader ->
        dashboardScope.launch {
            reader.state.map { it != null }.distinctUntilChanged().drop(1).collect { open ->
                if (!open) refreshDashboardDocumentProgress()
            }
        }
    }

    private suspend fun refreshDashboardDocumentProgress() {
        val state = _swappedCompanionState.value
        if (!state.isLoaded) return
        val romId = withContext(Dispatchers.IO) { gameDao.getById(state.gameId)?.rommId } ?: return
        suspend fun progressOf(document: com.nendo.argosy.ui.screens.gamedetail.GameDocument?) =
            document?.rommFileId?.let { romMRepository.getDocumentProgress(romId, it) }
        val manual = progressOf(state.manual)
        val walkthrough = progressOf(state.walkthrough)
        _swappedCompanionState.update { live ->
            if (live.gameId != state.gameId) return@update live
            live.copy(
                manualLastPage = manual?.lastPage,
                walkthroughProgress = walkthrough?.progress
            )
        }
    }

    fun openDashboardDocument(document: com.nendo.argosy.ui.screens.gamedetail.GameDocument) {
        val gameId = companionSessionGameId
        scope.launch {
            val romId = gameDao.getById(gameId)?.rommId
            dashboardReader.open(document, romId)
        }
    }

    fun updateCompanionSaveDirty(isDirty: Boolean) {
        _swappedCompanionState.update { it.copy(isDirty = isDirty) }
    }

    var sessionRefocus: (() -> Unit)? = null

    private val companionHosts =
        com.nendo.argosy.ui.dualscreen.DisplayHostRegistry<CompanionHost>()

    fun registerCompanionHost(displayId: Int, host: CompanionHost) {
        companionHosts.register(displayId, host)?.finishCompanion()
    }

    fun unregisterCompanionHost(displayId: Int, host: CompanionHost) {
        companionHosts.unregister(displayId, host)
    }

    /**
     * The companion surface that takes input: the one on the display holding the interactive role,
     * or the only companion there is.
     */
    val controlCompanion: CompanionHost?
        get() {
            val interactive = displayAffinityHelper
                .getRoleDisplayIds(_isRolesSwapped.value)
                ?.first
            companionHosts.hostFor(interactive)?.let { return it }
            return companionHosts.all().singleOrNull()
        }

    private fun eachCompanion(action: (CompanionHost) -> Unit) {
        companionHosts.all().forEach(action)
    }

    interface AppScreenHost {
        fun releaseAppScreen()
    }

    private val appScreenHosts =
        com.nendo.argosy.ui.dualscreen.DisplayHostRegistry<AppScreenHost>()

    fun registerAppScreenHost(displayId: Int, host: AppScreenHost) {
        appScreenHosts.register(displayId, host)
    }

    fun unregisterAppScreenHost(displayId: Int, host: AppScreenHost) {
        appScreenHosts.unregister(displayId, host)
    }

    fun holdsAppScreen(displayId: Int): Boolean =
        displayAffinityHelper.appScreenDisplayId(_isRolesSwapped.value) == displayId

    /**
     * The displays a viewer can hand input to, in screen-number order, each with the number the
     * badge draws for it.
     */
    fun focusableDisplays(): List<com.nendo.argosy.util.AttachedScreen> =
        attachedScreens().filter { displayAffinityHelper.usableDisplayId(it.displayId) != null }

    /**
     * Moves input focus to [displayId], through whichever surface of ours is rendered there.
     */
    fun focusDisplay(displayId: Int) {
        if (isKeyguardShowing) return
        if (displayAffinityHelper.usableDisplayId(displayId) == null) return
        FocusDirectorActivity.launchOnDisplay(activityContext, displayId)
    }

    fun releaseStaleAppScreens() {
        appScreenHosts.displayIds()
            .filterNot { holdsAppScreen(it) }
            .forEach { appScreenHosts.hostFor(it)?.releaseAppScreen() }
    }

    fun notifyLibraryRefresh() {
        eachCompanion { it.onLibraryRefresh() }
    }

    var onEmulatorDispatcherChanged: (() -> Unit)? = null
    var emulatorKeyDispatcher: ((android.view.KeyEvent) -> Boolean)? = null
        set(value) {
            field = value
            onEmulatorDispatcherChanged?.invoke()
        }
    var emulatorMotionDispatcher: ((android.view.MotionEvent) -> Boolean)? = null

    private val _emulatorDisplay = MutableStateFlow(
        if (sessionStateStore.hasActiveSession()) sessionStateStore.getEmulatorDisplayId() else null
    )

    /**
     * The display the running game occupies, mirrored to disk and restored from it when the manager
     * is built under a recorded session, so a launcher restarted beneath a game still knows where
     * that game is. Composition observes it here; everything else reads [emulatorDisplayId].
     */
    val emulatorDisplay: StateFlow<Int?> = _emulatorDisplay

    var emulatorDisplayId: Int?
        get() = _emulatorDisplay.value
        set(value) {
            _emulatorDisplay.value = value
            sessionStateStore.setEmulatorDisplayId(value)
        }

    val isExternalDisplay: Boolean
        get() = displayAffinityHelper.secondaryDisplayType == SecondaryDisplayType.EXTERNAL

    var onRoleSwapped: ((Boolean) -> Unit)? = null

    /**
     * What a press on the companion display feels and sounds like. That screen routes its own key
     * events rather than going through the dispatcher, so without this it is silent and still while
     * the main screen is not.
     */
    val inputFeedback = com.nendo.argosy.ui.input.InputFeedbackPlayer(hapticManager, soundManager)

    private val _companionDetails =
        MutableStateFlow<List<Pair<com.nendo.argosy.ui.dualscreen.SlotOwner, CompanionDetail>>>(emptyList())

    /**
     * Describes [owner]'s selection on the presentation screen, above every other owner's. Null
     * withdraws only [owner]'s description, uncovering the one beneath it.
     */
    fun setCompanionDetail(owner: com.nendo.argosy.ui.dualscreen.SlotOwner, detail: CompanionDetail?) {
        _companionDetails.update { entries ->
            entries.filterNot { it.first == owner } + listOfNotNull(detail?.let { owner to it })
        }
    }

    private val _isCompanionActive = MutableStateFlow(false)
    val isCompanionActive: StateFlow<Boolean> = _isCompanionActive

    private val _companionKeyFocus = MutableStateFlow(false)

    /**
     * Whether the companion is the top resumed activity, the one controller keys reach.
     */
    val companionKeyFocus: StateFlow<Boolean> = _companionKeyFocus

    fun onCompanionTopResumed(isTopResumed: Boolean) {
        _companionKeyFocus.value = isTopResumed
    }

    /**
     * Whether the companion window is the one hosting the launcher. What each activity renders and
     * where each activity sends its key events both read this, so a screen cannot end up drawing a
     * presentation slot while still handling input for a launcher it is not showing.
     */
    val companionHoldsPrimary: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(
            _isDualScreenDevice,
            _isCompanionActive,
            _isRolesSwapped
        ) { dualScreen, companionActive, swapped ->
            dualScreen && companionActive && !swapped
        }.stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    val presentationShowsHints: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(_hasPresentationScreen, _isCompanionActive) { presentation, companion ->
            presentation && companion
        }.stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    private val _presentationSlots =
        MutableStateFlow<List<Pair<com.nendo.argosy.ui.dualscreen.SlotOwner, com.nendo.argosy.ui.dualscreen.PresentationSlot>>>(
            emptyList()
        )

    private val _presentationStyle =
        MutableStateFlow(com.nendo.argosy.domain.model.PresentationStyle())
    val presentationStyle: StateFlow<com.nendo.argosy.domain.model.PresentationStyle> =
        _presentationStyle

    private val _presentationBackgroundBlur =
        MutableStateFlow(preferencesRepository.latest?.display?.presentationBackgroundBlur ?: 0)
    val presentationBackgroundBlur: StateFlow<Int> = _presentationBackgroundBlur

    private val _selectSwapMode =
        MutableStateFlow(com.nendo.argosy.data.preferences.SelectSwapMode.HOLD)
    val selectSwapMode: StateFlow<com.nendo.argosy.data.preferences.SelectSwapMode> =
        _selectSwapMode

    /**
     * What the presentation screen should show right now: the most recent published slot, or the
     * fallback once every publisher has released. Screens publish while they are on screen and
     * release when they leave, so the surface follows navigation without either side tracking it.
     */
    fun presentSlot(
        owner: com.nendo.argosy.ui.dualscreen.SlotOwner,
        slot: com.nendo.argosy.ui.dualscreen.PresentationSlot
    ) {
        _presentationSlots.update { entries ->
            entries.filterNot { it.first == owner } + (owner to slot)
        }
    }

    fun releaseSlot(owner: com.nendo.argosy.ui.dualscreen.SlotOwner) {
        _presentationSlots.update { entries -> entries.filterNot { it.first == owner } }
    }

    /**
     * Replaces [owner]'s published slot where it stands, leaving any slot presented after it on
     * top. Does nothing while [owner] has nothing published.
     */
    fun refreshSlot(
        owner: com.nendo.argosy.ui.dualscreen.SlotOwner,
        slot: com.nendo.argosy.ui.dualscreen.PresentationSlot
    ) {
        _presentationSlots.update { entries ->
            entries.map { entry -> if (entry.first == owner) owner to slot else entry }
        }
    }

    private val _presentationTap = MutableStateFlow<com.nendo.argosy.ui.dualscreen.PresentationTap?>(null)

    /**
     * The latest tap on an item of a published slot, held until the slot's owner consumes it. The
     * owner runs the tap on the control surface, and the launcher window is refocused so the pad
     * keeps driving it.
     */
    val presentationTap: StateFlow<com.nendo.argosy.ui.dualscreen.PresentationTap?> = _presentationTap

    fun tapPresentation(tap: com.nendo.argosy.ui.dualscreen.PresentationTap) {
        _presentationTap.value = tap
        refocusMain()
    }

    fun consumePresentationTap(tap: com.nendo.argosy.ui.dualscreen.PresentationTap): Boolean =
        _presentationTap.compareAndSet(tap, null)

    private val _primaryOnHome = MutableStateFlow(true)

    /**
     * Whether the primary display is showing home. Anything else there - Apps, Settings, a
     * destination reached from the drawer - owns the pad, and the companion is a passenger until it
     * comes back. The companion outlives the primary leaving and returning, so it cannot infer this
     * from its own lifecycle.
     */
    val primaryOnHome: StateFlow<Boolean> = _primaryOnHome

    fun setPrimaryOnHome(onHome: Boolean) {
        _primaryOnHome.value = onHome
    }

    private val _primaryRoute = MutableStateFlow<String?>(null)

    /**
     * The concrete route the hosting launcher is showing, so the launcher composed on the other
     * activity after a role swap opens on the same screen.
     */
    val primaryRoute: StateFlow<String?> = _primaryRoute

    fun setPrimaryRoute(route: String?) {
        _primaryRoute.value = route
    }

    /**
     * The Music browser position, handed to the browser the other activity composes after a role
     * swap so it opens where the previous one was left.
     */
    val musicBrowserCarrier = com.nendo.argosy.ui.screens.music.MusicBrowserCarrier()

    /**
     * What the player has open, mirrored here so the companion reads playback the same way it reads
     * every other cross-display fact. The player is still the only writer; this is the door the
     * companion comes through.
     */
    val mediaPlayback: StateFlow<com.nendo.argosy.data.media.ActiveMediaPlayback?> =
        mediaPlaybackTracker.activePlayback

    private val _mediaPanelItemId = MutableStateFlow<String?>(null)

    /**
     * The item the presentation screen's media panel describes: the open playback's item, held
     * for [MEDIA_PANEL_SWITCH_GRACE_MS] after the player closes it. The player closes the outgoing
     * episode before the next one opens, and the hold keeps the panel in place across that gap.
     */
    val mediaPanelItemId: StateFlow<String?> = _mediaPanelItemId

    private val _mediaPlayerDisplay = MutableStateFlow<Int?>(null)

    /**
     * The observable face of [mediaPlayerDisplayId], for the windows that dim themselves while a
     * playback runs on some other display: a relocation re-reports here and the dimming follows it.
     */
    val mediaPlayerDisplay: StateFlow<Int?> = _mediaPlayerDisplay

    /**
     * The display the player window currently occupies, reported by the player itself. Held here
     * rather than in the activity because the companion has to be able to send an episode to a
     * window living on another display.
     *
     * It is an observation, not an assignment, so it is cleared when the roles swap: the position
     * it records was chosen under the previous arrangement, and sending the next episode there
     * would place it by a rule that no longer applies.
     */
    var mediaPlayerDisplayId: Int?
        get() = _mediaPlayerDisplay.value
        set(value) {
            _mediaPlayerDisplay.value = value
        }

    /**
     * The player window's own key dispatch, registered while that window is alive so the companion
     * can hand over events Android delivered to it instead. A forwarded event runs the exact
     * dispatch a directly-delivered one runs - claim, mapping and routing included - so the two
     * paths cannot diverge. A separate pair from the emulator dispatchers because a game and a
     * playback can be live at once, one per display, and a shared field would let either
     * registration clobber the other. Cleared by the player on teardown and again here when the
     * playback ends, so a window that died uncleanly cannot leave a sink behind to swallow input.
     */
    @Volatile var mediaPlayerKeyDispatcher: ((android.view.KeyEvent) -> Boolean)? = null

    /**
     * The motion half of [mediaPlayerKeyDispatcher]: raw trigger-axis motion the companion window
     * receives goes through the player's own axis-to-key conversion rather than a second one.
     */
    @Volatile var mediaPlayerMotionDispatcher: ((android.view.MotionEvent) -> Boolean)? = null

    private val _mediaPlayerControlsLocked = MutableStateFlow(false)

    /**
     * Whether the viewer has locked the player's controls. The companion's key-yield gate reads
     * this and keeps the pad for itself while it holds, so the one gate that already decides who
     * owns the pad during playback is also the one that honours the lock - there is no second
     * routing path to disagree with it. Written only by the player window mirroring its own view
     * model, and cleared here when the playback ends so a window that died uncleanly cannot leave
     * the pad locked out of a player that no longer exists.
     */
    val mediaPlayerControlsLocked: StateFlow<Boolean> = _mediaPlayerControlsLocked

    /**
     * Engaging the lock also hands the pad to the companion window outright: forwarding stops at
     * the gate, but the player's window may still hold input focus - a touch on it takes focus -
     * and focus is what decides which window Android delivers keys to in the first place.
     */
    fun setMediaPlayerControlsLocked(locked: Boolean) {
        if (_mediaPlayerControlsLocked.value == locked) return
        _mediaPlayerControlsLocked.value = locked
        if (locked) controlCompanion?.refocusSelf()
    }

    private val _mediaInfoRequest = MutableStateFlow<String?>(null)

    /**
     * The media title whose information the viewer explicitly asked to see, or null when the media
     * panel should follow the playback as usual. Held here rather than in either home view model
     * because the panel that renders it lives on whichever display holds the interactive role, and
     * only DSM state reaches both.
     */
    val mediaInfoRequest: StateFlow<String?> = _mediaInfoRequest

    fun requestMediaInfo(itemId: String) {
        if (itemId.isBlank()) return
        _mediaInfoRequest.value = itemId
    }

    fun clearMediaInfoRequest() {
        _mediaInfoRequest.value = null
    }

    /**
     * Where the player should move now that a game has taken a screen, or null when there is nowhere
     * to move it to. Null is the single-screen answer and also the answer when the game and the
     * player are already on different displays.
     */
    /**
     * Where a film belongs when nothing has stated a position yet.
     *
     * The bigger panel wins, because watching is the one thing on this device that is better for
     * having more screen, and unlike Home or Library it is not something the viewer is driving from
     * moment to moment. A game already occupying that display is the only override, and then the
     * film takes the other screen rather than opening underneath the game.
     */
    fun mediaPlayerRelocationDisplayId(): Int? {
        displayAffinityHelper.desktopModeDisplayId?.let { return it }
        val emulator = emulatorDisplayId
        if (emulator != null) return displayAffinityHelper.getMediaPlayerDisplayId(emulator)
        return displayAffinityHelper.largestDisplayId() ?: interactiveDisplayId()
    }

    fun playMediaItem(itemId: String, startOver: Boolean = false) {
        if (itemId.isBlank()) return
        val target = mediaPlayerDisplayId ?: mediaPlayerRelocationDisplayId()
        val options = target?.let {
            displayAffinityHelper.getActivityOptions(forEmulator = false, overrideDisplayId = it)
        }
        val launchContext = target?.let { displayAffinityHelper.displayContext(it) } ?: appContext
        com.nendo.argosy.ui.screens.player.PlayerActivity.startOnDisplay(
            context = launchContext,
            args = com.nendo.argosy.ui.screens.player.PlayerArgs(
                itemId = itemId,
                startPositionMs = if (startOver) 0L else
                    com.nendo.argosy.ui.screens.player.PlayerActivity.RESOLVE_RESUME
            ),
            options = options
        )
        if (target != null) directMediaPlayerFocus(target)
    }

    private var mediaFocusJob: Job? = null

    /**
     * Makes the player's display the focused one shortly after a playback launch. Firmwares that
     * keep a per-display volume bind a playback's audio against the focused display, and a launch
     * that began as a touch on the other screen leaves focus there - the film then answers to that
     * screen's volume instead of its own. Skipped while a game is up or launching, because the
     * game owns focus and taking it would also take the pad.
     *
     * The translucent focus director is tried first because it feeds the player window no input;
     * the accessibility tap is the fallback for external displays, where the director launch is
     * denied and a synthetic touch is the only remaining way to move display focus.
     *
     * A locked player yields: the lock deliberately parks focus on the companion window so the pad
     * drives it, and reclaiming focus here would undo that routing.
     */
    fun directMediaPlayerFocus(displayId: Int) {
        if (!displayAffinityHelper.hasSecondaryDisplay) return
        if (sessionStateStore.hasActiveSession()) return
        if (_mediaPlayerControlsLocked.value) return
        mediaFocusJob?.cancel()
        mediaFocusJob = scope.launch {
            delay(MEDIA_FOCUS_DIRECT_DELAY_MS)
            if (isKeyguardShowing) return@launch
            if (sessionStateStore.hasActiveSession()) return@launch
            try {
                FocusDirectorActivity.launchOnDisplay(appContext, displayId)
            } catch (e: SecurityException) {
                val a11y = FocusAccessibilityService.instance
                if (a11y != null) {
                    a11y.tapOnDisplay(displayId)
                } else {
                    Log.w(TAG, "Media focus direct blocked on display $displayId (device restriction)")
                }
            }
        }
    }

    private var preferencesObserverJob: Job? = null
    private var accountObserverJob: Job? = null
    private var mediaObserverJob: Job? = null

    /**
     * Every achievement on record for the running game, refreshed from the database on each
     * unlock the bus reports. Both companion roles draw the same list; empty outside a session.
     * Declared ahead of [init] with the other observer jobs, because a property initialiser that
     * runs after the init block would reset the job handle the block just stored.
     */
    private val _companionAchievements = MutableStateFlow<List<AchievementUi>>(emptyList())
    val companionAchievements: StateFlow<List<AchievementUi>> = _companionAchievements
    private var companionSessionGameId = -1L
    private var achievementObserverJob: Job? = null

    private fun observeAchievementUnlocks() {
        achievementObserverJob?.cancel()
        achievementObserverJob = scope.launch {
            achievementUpdateBus.updates.collect { update ->
                if (update.gameId != companionSessionGameId) return@collect
                refreshCompanionAchievements(update.gameId)
                _swappedCompanionState.update {
                    it.copy(
                        achievementCount = update.totalCount,
                        earnedAchievementCount = update.earnedCount
                    )
                }
            }
        }
    }

    private suspend fun refreshCompanionAchievements(gameId: Long) {
        val loaded = withContext(Dispatchers.IO) {
            gameAchievements.cached(gameId)
        }
        if (companionSessionGameId == gameId) _companionAchievements.value = loaded
    }

    private fun clearCompanionAchievements() {
        companionSessionGameId = -1L
        _companionAchievements.value = emptyList()
    }

    private fun observePreferences() {
        preferencesObserverJob?.cancel()
        preferencesObserverJob = scope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                menuWrapMode = prefs.controls.menuWrapMode
                _presentationStyle.value = prefs.display.presentationStyle
                _presentationBackgroundBlur.value = prefs.display.presentationBackgroundBlur
                _selectSwapMode.value = prefs.controls.selectSwapMode
            }
        }
    }

    private var launchLiveObserverJob: Job? = null
    private var launchWasLive = false
    private val focusedLaunchers = HashMap<Int, java.lang.ref.WeakReference<android.app.Activity>>()

    private fun observeLaunchLive() {
        launchLiveObserverJob?.cancel()
        launchLiveObserverJob = scope.launch {
            launchProgressTracker.launchLive.collect { live ->
                val fell = launchWasLive && !live
                launchWasLive = live
                if (live) focusCheck?.cancel()
                if (!fell) return@collect
                yield()
                focusedLaunchers.values.mapNotNull { it.get() }
                    .filter { it.hasWindowFocus() }
                    .forEach(::onLauncherWindowFocused)
            }
        }
    }

    init {
        observePreferences()
        observeActiveAccount()
        observeMedia()
        observeMediaDim()
        observeAchievementUnlocks()
        observeLaunchLive()
    }

    private fun observeMedia() {
        mediaObserverJob?.cancel()
        mediaObserverJob = scope.launch {
            var wasOpen = false
            mediaPlaybackTracker.activePlayback.collectLatest { playback ->
                val isOpen = playback != null
                if (isOpen != wasOpen) {
                    wasOpen = isOpen
                    if (!isOpen) {
                        mediaFocusJob?.cancel()
                        mediaFocusJob = null
                        mediaPlayerDisplayId = null
                        mediaPlayerKeyDispatcher = null
                        mediaPlayerMotionDispatcher = null
                        _mediaPlayerControlsLocked.value = false
                    }
                }
                if (playback != null) {
                    _mediaPanelItemId.value = playback.itemId
                } else if (_mediaPanelItemId.value != null) {
                    delay(MEDIA_PANEL_SWITCH_GRACE_MS)
                    _mediaPanelItemId.value = null
                }
            }
        }
    }

    /**
     * Watches the stored RomM user id, which `RomMAccountRepository.activate` rewrites as the
     * identity half of an account switch.
     *
     * Nothing else moves the companion off the previous account: its home sections, games and
     * game-detail state are loaded with one-shot queries rather than DB flows, so recents,
     * last-played and the rest of the per-account overlay would keep rendering the outgoing
     * account's library until something pushed a refresh.
     */
    private fun observeActiveAccount() {
        accountObserverJob?.cancel()
        accountObserverJob = scope.launch {
            var lastUserId: Long? = null
            var seeded = false
            syncPreferencesRepository.preferences.collect { prefs ->
                val userId = prefs.rommUserId
                if (!seeded) {
                    seeded = true
                    lastUserId = userId
                    return@collect
                }
                if (userId == lastUserId) return@collect
                lastUserId = userId
                onActiveAccountChanged()
            }
        }
    }

    private fun onActiveAccountChanged() {
        Log.i(TAG, "Active RomM account changed, resetting companion-visible state")
        clearCompanionAchievements()
        eachCompanion { it.onAccountSwitched() }
    }

    @Volatile private var menuWrapMode: com.nendo.argosy.data.preferences.MenuWrapMode =
        com.nendo.argosy.data.preferences.MenuWrapMode.HARD_STOP

    private val _pendingOverlayEvent = MutableStateFlow<String?>(null)
    val pendingOverlayEvent: StateFlow<String?> = _pendingOverlayEvent

    private val _keyboardToggleEvent = MutableStateFlow(0L)
    val keyboardToggleEvent: StateFlow<Long> = _keyboardToggleEvent

    var onOverlayFocusChanged: ((Boolean) -> Unit)? = null
    var isOverlayFocused = false
        set(value) {
            field = value
            onOverlayFocusChanged?.invoke(isOverlayFocused)
        }

    private val _swappedIsGameActive = MutableStateFlow(false)
    val swappedIsGameActive: StateFlow<Boolean> = _swappedIsGameActive

    private val _swappedCompanionState = MutableStateFlow(
        com.nendo.argosy.hardware.CompanionInGameState()
    )
    val swappedCompanionState: StateFlow<com.nendo.argosy.hardware.CompanionInGameState> =
        _swappedCompanionState
    var swappedSessionTimer: com.nendo.argosy.hardware.CompanionSessionTimer? = null
        private set

    /**
     * Whether the Primary surface on [primaryDisplayId] should show the in-game dashboard in place
     * of Home. It does only while a game runs on the presentation screen, which leaves the
     * dashboard nowhere else to go; a game on the app screen leaves the presentation screen free
     * for it and Home stays on Primary.
     */
    fun primaryShowsDashboard(
        primaryDisplayId: Int?,
        gameDisplayId: Int? = emulatorDisplayId
    ): Boolean {
        if (!gameInFront.value) return false
        val gameDisplay = gameDisplayId ?: return false
        if (gameDisplay == primaryDisplayId) return false
        val showcase = showcaseDisplayId() ?: return true
        return gameDisplay == showcase
    }

    /**
     * The grid editor's controls as the editing Home publishes them, and the touches the screen
     * drawing them sends back. A touch other than a slider drag hands the pad back to the launcher.
     */
    val gridEditorChannel = com.nendo.argosy.ui.dualscreen.GridEditorChromeRelay(
        onSent = { command ->
            if (command !is com.nendo.argosy.ui.dualscreen.GridEditorCommand.Slide) refocusMain()
        }
    )

    /**
     * True while a session's game is in front. False while no game runs and while the session is on
     * hold with the player back in Argosy, where the companion shows the launcher, not the game.
     */
    val gameInFront: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(_swappedIsGameActive, playSessionTracker.gameAway) { active, away ->
            active && !away
        }.stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    val presentationSlot: StateFlow<com.nendo.argosy.ui.dualscreen.PresentationSlot> =
        kotlinx.coroutines.flow.combine(
            kotlinx.coroutines.flow.combine(
                _presentationSlots,
                _companionDetails,
                gameInFront,
                _swappedCompanionState,
                _companionAchievements
            ) { slots, details, gameActive, inGame, achievements ->
                val detail = details.lastOrNull()?.second
                when {
                    gameActive && inGame.isLoaded ->
                        com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame(inGame, achievements)
                    slots.isNotEmpty() -> slots.last().second
                    detail != null -> com.nendo.argosy.ui.dualscreen.PresentationSlot.Detail(detail)
                    else -> com.nendo.argosy.ui.dualscreen.PresentationSlot.Fallback
                }
            },
            _mediaPanelItemId
        ) { slot, mediaItemId ->
            if (
                mediaItemId != null &&
                slot !is com.nendo.argosy.ui.dualscreen.PresentationSlot.InGame &&
                slot !is com.nendo.argosy.ui.dualscreen.PresentationSlot.NavigationMenu
            ) {
                com.nendo.argosy.ui.dualscreen.PresentationSlot.MediaPlayback(mediaItemId)
            } else {
                slot
            }
        }
            .let { described ->
                kotlinx.coroutines.flow.combine(
                    described,
                    gridEditorChannel.chrome,
                    presentationShowsHints,
                    _isDualScreenDevice,
                    _swappedIsGameActive
                ) { slot, chrome, presentationUp, dualScreen, gameActive ->
                    slot.withGridEditor(chrome, presentationUp, dualScreen, gameActive)
                }
            }
            .stateIn(
                activityIndependentScope,
                kotlinx.coroutines.flow.SharingStarted.Eagerly,
                com.nendo.argosy.ui.dualscreen.PresentationSlot.Fallback
            )

    /**
     * Whether the presentation screen is drawing the grid editor's controls now. The one reader of
     * where those controls go: the edited screen leaves them off exactly while this holds, and draws
     * them itself on a single screen, with the second screen off or down, or while a game is live.
     */
    val gridEditorChromeOnPresentation: StateFlow<Boolean> =
        presentationSlot
            .map { it is com.nendo.argosy.ui.dualscreen.PresentationSlot.GridEditor }
            .distinctUntilChanged()
            .stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    /**
     * Whether the navigation menu draws on the presentation screen: the attached set's stored pin
     * resolves to the screen holding PRESENTATION now, the presentation surface is up and no
     * session is live. False keeps the menu on the control screen.
     */
    val navigationMenuOnPresentation: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(
            displayPreferencesRepository.preferences.map { it.screenLayouts }.distinctUntilChanged(),
            kotlinx.coroutines.flow.combine(_isRolesSwapped, appliedLayoutTick) { swapped, _ -> swapped },
            presentationShowsHints,
            _isDualScreenDevice,
            _swappedIsGameActive
        ) { layouts, swapped, presentationUp, dualScreen, gameActive ->
            if (!dualScreen || !presentationUp || gameActive) return@combine false
            val placement = presentationPlacement(layouts, swapped) ?: return@combine false
            val pin = placement.layout?.navigationMenuPin
                ?: com.nendo.argosy.domain.model.NavigationMenuPin.Control
            pin.drawsOnPresentation(placement.presentationScreenKey)
        }
            .distinctUntilChanged()
            .stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    val dockOnPresentation: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(
            displayPreferencesRepository.preferences.map { it.screenLayouts }.distinctUntilChanged(),
            kotlinx.coroutines.flow.combine(_isRolesSwapped, appliedLayoutTick) { swapped, _ -> swapped },
            presentationShowsHints,
            _isDualScreenDevice
        ) { layouts, swapped, presentationUp, dualScreen ->
            val placement = presentationPlacement(layouts, swapped)
            val pin = placement?.layout?.dockPin ?: com.nendo.argosy.domain.model.DockPin.CONTROL
            pin.drawsOnPresentation(dualScreen && presentationUp, placement?.presentationScreenKey)
        }
            .distinctUntilChanged()
            .stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    private class PresentationPlacement(
        val layout: com.nendo.argosy.domain.model.ScreenLayout?,
        val presentationScreenKey: String
    )

    private fun presentationPlacement(
        layouts: com.nendo.argosy.domain.model.ScreenLayouts,
        swapped: Boolean
    ): PresentationPlacement? {
        if (!displayAffinityHelper.hasSecondaryDisplay) return null
        val (primaryDisplayId, presentationDisplayId) =
            displayAffinityHelper.getRoleDisplayIds(swapped) ?: return null
        if (primaryDisplayId == presentationDisplayId) return null
        val attached = attachedScreens()
        val presentationKey = attached.find { it.displayId == presentationDisplayId }?.key ?: return null
        val setKey = com.nendo.argosy.domain.model.ScreenLayouts.setKeyOf(attached.map { it.key })
        return PresentationPlacement(layouts.layoutFor(setKey), presentationKey)
    }

    /**
     * A running built-in game whose core survives a display move. Called on the main thread around
     * a move the manager starts; the game reports arrival through [onGameMovedToDisplay].
     */
    interface LiveMoveHost {
        fun beforeDisplayMove()
        fun displayMoveAbandoned()
    }

    private class AbandonedMove(val from: Int, val target: Int, val commit: () -> Unit)

    private val _taskMoveCapable = MutableStateFlow(false)
    private val _liveMoveHost = MutableStateFlow<LiveMoveHost?>(null)
    private val _gameWindowDisplay = MutableStateFlow<Int?>(null)

    @Volatile
    private var gameMoveInProgress = false

    @Volatile
    private var abandonedMove: AbandonedMove? = null

    /**
     * True from the moment a role swap starts carrying the game to another display until the game
     * has focus there. Session teardown and focus restoring stand down while it holds.
     */
    val isMovingGame: Boolean
        get() = gameMoveInProgress

    fun registerLiveMoveHost(host: LiveMoveHost) {
        _liveMoveHost.value = host
    }

    fun unregisterLiveMoveHost(host: LiveMoveHost) {
        _liveMoveHost.compareAndSet(host, null)
    }

    /**
     * Records where the game's window now sits. A move that lands after [relocateGame] gave up on it
     * still commits its roles, since the game is on that display whether or not the wait saw it.
     */
    fun onGameMovedToDisplay(displayId: Int) {
        _gameWindowDisplay.value = displayId
        if (gameMoveInProgress) return
        val late = abandonedMove?.takeIf { it.target == displayId } ?: return
        abandonedMove = null
        if (emulatorDisplayId != late.from) return
        Log.i(TAG, "Game reached display $displayId after the move was abandoned, committing roles")
        emulatorDisplayId = displayId
        late.commit()
        focusGameDisplay(displayId)
    }

    /**
     * Whether a role swap right now carries the running game to the display its role lands on.
     */
    val liveSwapAvailable: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(
            _taskMoveCapable,
            _liveMoveHost,
            _swappedIsGameActive,
            _emulatorDisplay,
            _isRolesSwapped
        ) { capable, host, gameActive, gameDisplay, swapped ->
            capable && host != null && gameActive &&
                liveMoveTarget(gameDisplay, swapped, !swapped) != null
        }.stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    /**
     * Whether this device can carry a task to another display without relaunching it.
     */
    val taskMoveAvailable: StateFlow<Boolean> = _taskMoveCapable.asStateFlow()

    /**
     * The display a role swap would carry the running built-in game to right now; null when
     * [liveSwapAvailable] is false.
     */
    fun liveMoveTargetDisplayId(): Int? {
        if (!liveSwapAvailable.value) return null
        val swapped = _isRolesSwapped.value
        return liveMoveTarget(emulatorDisplayId, swapped, !swapped)
    }

    /**
     * Carries background task [taskId] to [displayId] as it is, for when it next comes forward.
     * False when the device has no task mover or the move was refused.
     */
    suspend fun moveTaskToDisplay(taskId: Int, displayId: Int): Boolean {
        if (!_taskMoveCapable.value) return false
        return gameWindowMover.moveTask(taskId, displayId)
    }

    private fun probeTaskMover() {
        if (_taskMoveCapable.value) return
        activityIndependentScope.launch { _taskMoveCapable.value = gameWindowMover.isAvailable() }
    }

    private fun liveMoveTarget(gameDisplay: Int?, swapped: Boolean, newSwapped: Boolean): Int? {
        if (gameDisplay == null || displayAffinityHelper.isDockedDark) return null
        val roles = displayAffinityHelper.getRoleDisplayIds(swapped) ?: return null
        val role = when (gameDisplay) {
            roles.first -> EmulatorDisplayTarget.PRIMARY
            roles.second -> EmulatorDisplayTarget.PRESENTATION
            else -> return null
        }
        return DisplayAffinityHelper.resolveDisplayTargetId(
            target = role,
            roleDisplayIds = displayAffinityHelper.getRoleDisplayIds(newSwapped),
            appScreenDisplayId = displayAffinityHelper.appScreenDisplayId(newSwapped)
        )?.takeIf { it != gameDisplay }?.let(displayAffinityHelper::usableDisplayId)
    }

    private fun moveGameWithRoles(newSwapped: Boolean, commit: () -> Unit) {
        if (gameMoveInProgress || !_taskMoveCapable.value) return
        val host = _liveMoveHost.value ?: return
        val from = emulatorDisplayId ?: return
        val target = liveMoveTarget(from, _isRolesSwapped.value, newSwapped) ?: return
        gameMoveInProgress = true
        abandonedMove = null
        activityIndependentScope.launch {
            try {
                if (!relocateGame(host, from, target)) {
                    abandonedMove = AbandonedMove(from, target, commit)
                    return@launch
                }
                commit()
                focusGameDisplay(target)
            } finally {
                gameMoveInProgress = false
            }
        }
    }

    private suspend fun relocateGame(host: LiveMoveHost, from: Int, target: Int): Boolean {
        host.beforeDisplayMove()
        _gameWindowDisplay.value = null
        emulatorDisplayId = target
        val requested = gameWindowMover.moveGame(target)
        val arrived = requested && withTimeoutOrNull(GAME_MOVE_CONFIRM_MS) {
            _gameWindowDisplay.first { it == target }
        } != null
        if (!arrived) {
            Log.w(TAG, "Game did not reach display $target (requested=$requested), keeping it on $from")
            emulatorDisplayId = from
            host.displayMoveAbandoned()
        }
        return arrived
    }

    private fun focusGameDisplay(displayId: Int) {
        if (isKeyguardShowing) return
        try {
            FocusDirectorActivity.launchOnDisplay(appContext, displayId)
        } catch (e: SecurityException) {
            val a11y = FocusAccessibilityService.instance
            if (a11y != null) {
                a11y.tapOnDisplay(displayId)
            } else {
                Log.w(TAG, "Game focus blocked on display $displayId (device restriction)")
            }
        }
    }

    private var companionWatchdogJob: Job? = null
    private var companionLaunchJob: Job? = null
    private var startupGuardJob: Job? = null
    private var companionPausedPending = false
    private var companionLaunchAttempts = 0

    private var screenDisplayIds: Set<Int> = emptySet()

    private fun refreshScreenDisplayIds() {
        screenDisplayIds = attachedScreens().mapTo(mutableSetOf()) { it.displayId }
    }

    private fun isScreenEvent(displayId: Int): Boolean {
        val previous = screenDisplayIds
        refreshScreenDisplayIds()
        return displayId in previous || displayId in screenDisplayIds
    }

    private val displayListener: DisplayManager.DisplayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {
            if (!isScreenEvent(displayId)) return
            screenEventTick.update { it + 1 }
            onScreenAdded(displayId)
        }

        override fun onDisplayRemoved(displayId: Int) {
            if (!isScreenEvent(displayId)) return
            screenEventTick.update { it + 1 }
            onScreenRemoved(displayId)
        }

        override fun onDisplayChanged(displayId: Int) {
            if (!isScreenEvent(displayId)) return
            screenEventTick.update { it + 1 }
            onScreenChanged(displayId)
        }
    }

    private fun onScreenAdded(displayId: Int) {
        if (!displayAffinityHelper.isPhysicalDisplay(displayId)) return
        if (displayAffinityHelper.isDesktopMode) return
        reprobeSecondaryDisplay()
        _isDualScreenDevice.value = true
        CompanionGuardService.start(appContext)
        ensureCompanionLaunched()
        applyStoredScreenLayout(promptWhenUnknown = true)
        scheduleDockedResync()
    }

    private fun onScreenRemoved(displayId: Int) {
        releaseForeignAppOnDisplayChange(displayId)
        dockedDark = displayAffinityHelper.isDockedDark
        companionLaunchJob?.cancel()
        companionLaunchJob = null
        _isCompanionActive.value = false
        CompanionGuardService.stop(appContext)
        reprobeSecondaryDisplay()
        _isDualScreenDevice.value = displayAffinityHelper.hasSecondaryDisplay
        cleanupSwappedState()
        if (displayAffinityHelper.hasSecondaryDisplay) {
            CompanionGuardService.start(appContext)
            ensureCompanionLaunched()
        }
        clearUnconfiguredScreenSet()
        applyStoredScreenLayout()
    }

    private fun onScreenChanged(displayId: Int) {
        releaseForeignAppOnDisplayChange(displayId)
        syncDockedState()
        if (displayId != android.view.Display.DEFAULT_DISPLAY &&
            !_isCompanionActive.value &&
            companionLaunchJob?.isActive != true &&
            displayAffinityHelper.isPhysicalDisplay(displayId) &&
            displayAffinityHelper.hasSecondaryDisplay
        ) {
            onScreenAdded(displayId)
        }
    }

    private var dockedDark = false

    private fun syncDockedState() {
        val docked = displayAffinityHelper.isDockedDark
        if (docked == dockedDark) return
        dockedDark = docked
        Log.i(TAG, "Built-in screens ${if (docked) "off beside an external display" else "back on"}")
        teardownCompanion()
        if (docked) {
            companionLaunchAttempts = 0
            displayAffinityHelper.secondaryDisplayUsable = true
            sessionStateStore.setSecondaryDisplayUsable(true)
            rederiveRolesFromLayout()
            _hasPresentationScreen.value = false
            setSecondaryHomeComponentEnabled(true)
            _isDualScreenDevice.value = true
            CompanionGuardService.start(appContext)
            ensureCompanionLaunched()
        } else {
            reprobeSecondaryDisplay()
            if (displayAffinityHelper.hasSecondaryDisplay) {
                CompanionGuardService.start(appContext)
                ensureCompanionLaunched()
            }
            applyStoredScreenLayout()
        }
    }

    private fun cleanupSwappedState() {
        if (!_isRolesSwapped.value) return

        val hadEmulatorOnSecondary = emulatorDisplayId != null &&
            emulatorDisplayId != android.view.Display.DEFAULT_DISPLAY

        emulatorDisplayId = null

        _mediaInfoRequest.value = null
        _swappedIsGameActive.value = false
        _swappedCompanionState.value = com.nendo.argosy.hardware.CompanionInGameState()
        swappedSessionTimer?.stop(appContext)
        swappedSessionTimer = null

        if (hadEmulatorOnSecondary && sessionStateStore.hasActiveSession()) {
            Log.d(TAG, "HDMI disconnected with active session on secondary display - ending session")
            playSessionTracker.endSessionInBackground()
            broadcastSessionCleared()
        }
        rederiveRolesFromLayout()

        Log.d(TAG, "HDMI disconnected: cleaned up swapped state")
    }

    private fun isEmulatorStillOnScreen(context: Context, launcherDisplay: Int): Boolean {
        val emulatorPackage = sessionStateStore.getEmulatorPackage() ?: return false
        if (emulatorPackage == com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE) {
            return isBuiltInGameAlive(context)
        }
        return permissionHelper.isPackageOnScreenOrRecent(context, emulatorPackage)
            ?: (expectedGameDisplay() != launcherDisplay)
    }

    private fun expectedGameDisplay(): Int =
        emulatorDisplayId
            ?: sessionStateStore.getEmulatorDisplayId()
            ?: displayAffinityHelper.getEmulatorDisplayId(_isRolesSwapped.value)

    private fun isBuiltInGameAlive(context: Context): Boolean {
        val activityManager = context.getSystemService(android.app.ActivityManager::class.java)
            ?: return true
        return com.nendo.argosy.hardware.builtInGameTask(activityManager) != null
    }

    /**
     * Whether the emulator has left the display a launcher surface just took focus on. Focus on the
     * game's own display ([onGameDisplay]) past [EMULATOR_SETTLE_MS] into the session answers yes.
     * A younger session first waits [EMULATOR_SETTLE_MS]. A remaining answer of "still there" is
     * asked again every [EMULATOR_SETTLE_MS], up to [EMULATOR_SETTLE_CHECKS] times, while
     * [launcherStillInFront] holds.
     */
    suspend fun emulatorLeftScreen(
        context: Context,
        launcherDisplay: Int,
        onGameDisplay: Boolean,
        launcherStillInFront: () -> Boolean
    ): Boolean {
        if (isSessionSettling()) {
            delay(EMULATOR_SETTLE_MS)
            if (!launcherStillInFront()) return false
        } else if (onGameDisplay) {
            return true
        }
        return awaitEmulatorLeft(
            stillOnScreen = { isEmulatorStillOnScreen(context, launcherDisplay) },
            launcherStillInFront = launcherStillInFront,
            checks = EMULATOR_SETTLE_CHECKS,
            intervalMs = EMULATOR_SETTLE_MS
        )
    }

    private suspend fun closeBackgroundedBuiltInGame(activity: android.app.Activity) {
        val builtIn = com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE
        if (sessionStateStore.getEmulatorPackage() != builtIn) return
        if (!sessionEndCoordinator.stopsAfterLeavingScreen(builtIn)) return
        if (isSessionSettling()) {
            delay(EMULATOR_SETTLE_MS)
            if (!activity.hasWindowFocus() || launchProgressTracker.launchLive.value) return
        }
        val activityManager = activity.getSystemService(android.app.ActivityManager::class.java) ?: return
        val gameTask = com.nendo.argosy.hardware.builtInGameAppTask(activityManager) ?: return
        Log.d(TAG, "Launcher focused while the built-in game is in the background, closing it")
        runCatching { gameTask.finishAndRemoveTask() }
    }

    private fun isSessionSettling(): Boolean {
        val startedAt = playSessionTracker.activeSession.value?.startTime ?: return false
        return java.time.Duration.between(startedAt, java.time.Instant.now()).toMillis() < EMULATOR_SETTLE_MS
    }

    /**
     * Ends the session whose emulator [emulatorLeftScreen] reported gone. On a dual-screen device it
     * also force-stops the emulator [EMULATOR_RELEASE_ATTEMPTS] times beside the save sync, ending
     * early if a new session starts, unless [SessionEndCoordinator.stopsAfterLeavingScreen] keeps it
     * running. Elsewhere [SessionEndCoordinator] stops it after the sync.
     */
    fun endSessionAfterEmulatorLeft() {
        val emulatorPackage = sessionStateStore.getEmulatorPackage()
        val endedSession = playSessionTracker.activeSession.value
        emulatorDisplayId = null
        sessionStateStore.clearSession()
        rederiveRolesFromLayout()
        sessionEndCoordinator.endClosedSession()
        if (_swappedIsGameActive.value) onSessionChanged(-1L) else broadcastSessionCleared()
        if (emulatorPackage == null || !_isDualScreenDevice.value) return
        if (emulatorPackage == com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE) return
        activityIndependentScope.launch {
            if (!sessionEndCoordinator.stopsAfterLeavingScreen(emulatorPackage)) return@launch
            releaseStoppedEmulator(
                emulatorPackage = emulatorPackage,
                endedSession = endedSession,
                activeSession = playSessionTracker.activeSession,
                persistedSessionActive = { sessionStateStore.hasActiveSession() },
                stop = { sessionEndCoordinator.stopBackgroundEmulator(it) },
                attempts = EMULATOR_RELEASE_ATTEMPTS,
                intervalMs = EMULATOR_RELEASE_INTERVAL_MS
            )
        }
    }

    private var focusCheck: kotlinx.coroutines.Job? = null

    /**
     * A launcher window gaining focus on the display its game ran on is the launcher's signal that
     * the game closed. The session ends once [emulatorLeftScreen] confirms it; a game on another
     * display keeps running. A built-in game left paused in the background is closed first when games
     * do not stay open, and its own teardown ends the session; one that stays open keeps running and
     * only its session ends. While a launch is live the focus gain is a launcher surface returning
     * before its game window exists, not the game closing; the check waits for the launch to clear.
     * A launch that goes live while the check is settling stops it the same way.
     */
    fun onLauncherWindowFocused(activity: android.app.Activity) {
        val ownDisplay = activity.window.decorView.display?.displayId ?: return
        focusedLaunchers[ownDisplay] = java.lang.ref.WeakReference(activity)
        if (launchProgressTracker.launchLive.value) return
        if (isMovingGame || focusCheck?.isActive == true) return
        val gameDisplay = emulatorDisplayId
        if (gameDisplay != null && gameDisplay != ownDisplay) return
        focusCheck = scope.launch {
            val live = playSessionTracker.activeSession.value
            if (live?.isStream == true) return@launch
            if (live == null && sessionPreferencesRepository.getPersistedSession()?.takeUnless { it.isStream } == null) return@launch
            closeBackgroundedBuiltInGame(activity)
            val left = emulatorLeftScreen(
                activity,
                launcherDisplay = ownDisplay,
                onGameDisplay = gameDisplay == ownDisplay
            ) { activity.hasWindowFocus() }
            if (!left) {
                return@launch
            }
            if (launchProgressTracker.launchLive.value) return@launch
            if (holdsSessionWhileAway()) {
                playSessionTracker.holdWhileAway(BackgroundGrace.RETURN_TO_LAUNCHER_MS) {
                    withContext(Dispatchers.Main) {
                        Log.d(TAG, "Launcher stayed in front, ending session")
                        endSessionAfterEmulatorLeft()
                    }
                }
                return@launch
            }
            Log.d(TAG, "Launcher focused on display $ownDisplay and the game is gone, ending session")
            endSessionAfterEmulatorLeft()
        }
    }

    private suspend fun holdsSessionWhileAway(): Boolean {
        val emulatorPackage = playSessionTracker.activeSession.value?.emulatorPackage ?: return false
        return sessionEndCoordinator.holdsWhileAway(emulatorPackage)
    }

    val homeAppsList: List<String>
        get() = homeAppsFlow.value

    fun beginDockReorder(packageName: String, controller: Boolean): Long? = dockCoordinator.begin(packageName, controller)
    fun targetDockReorder(token: Long, target: Int) = dockCoordinator.target(token, target)
    fun moveDockReorder(token: Long, delta: Int) = dockCoordinator.move(token, delta)
    fun cancelDockReorder(token: Long) = dockCoordinator.cancel(token)
    fun saveDockReorder(token: Long) = dockCoordinator.save(token)

    suspend fun installedAppLabels(): List<Pair<String, String>> {
        val prefs = appPreferencesRepository.preferences.first()
        return com.nendo.argosy.data.repository.AppListFilter.listedThenSystem(
            appsRepository.getInstalledApps(includeSystemApps = true),
            prefs.visibleSystemApps,
            prefs.appOrder
        ).map { it.packageName to it.label }
    }

    fun appLabel(packageName: String): String =
        appsRepository.getAppLabel(packageName) ?: packageName

    suspend fun isAppPinned(packageName: String): Boolean =
        appShortcutActions.isPinned(packageName)

    fun appMenuRowsFor(
        screens: List<com.nendo.argosy.util.AttachedScreen>
    ): List<com.nendo.argosy.ui.components.AppMenuRow> = buildList {
        if (screens.size > 1) {
            screens.forEach { screen ->
                add(
                    com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen(
                        screen.displayId,
                        screen.number,
                        screen.key
                    )
                )
            }
        }
        add(
            com.nendo.argosy.ui.components.AppMenuRow.Action(
                com.nendo.argosy.ui.components.AppContextMenuItem.TOGGLE_SECONDARY_HOME
            )
        )
        add(
            com.nendo.argosy.ui.components.AppMenuRow.Action(
                com.nendo.argosy.ui.components.AppContextMenuItem.UNINSTALL
            )
        )
    }

    fun runAppMenuRow(packageName: String, row: com.nendo.argosy.ui.components.AppMenuRow) {
        when (row) {
            is com.nendo.argosy.ui.components.AppMenuRow.OpenOnScreen ->
                launchCompanionApp(packageName, row.screenKey)
            is com.nendo.argosy.ui.components.AppMenuRow.Action -> when (row.item) {
                com.nendo.argosy.ui.components.AppContextMenuItem.TOGGLE_SECONDARY_HOME ->
                    activityIndependentScope.launch { appShortcutActions.togglePinned(packageName) }
                com.nendo.argosy.ui.components.AppContextMenuItem.UNINSTALL ->
                    activityContext.startActivity(appShortcutActions.uninstallIntent(packageName))
                else -> Unit
            }
        }
    }

    fun clearPendingOverlay() {
        _pendingOverlayEvent.value = null
    }


    // --- Public methods for companion -> DSM direction ---

    fun onCompanionResumed() {
        clearForeignAppOnSecondary("companionResumed")
        companionPausedPending = false
        companionLaunchAttempts = 0
        companionWatchdogJob?.cancel()
        _isCompanionActive.value = true
        if (!_isDualScreenDevice.value) _isDualScreenDevice.value = true
        resyncCompanionState()
    }

    /**
     * Marks the companion on [displayId] inactive and, when the stop is
     * [com.nendo.argosy.hardware.CompanionStopCause.FOREIGN_APP], records another app as holding
     * that display so the companion relaunch paths stand down until the companion resumes.
     */
    fun onCompanionStopped(displayId: Int, finishing: Boolean, recreating: Boolean) {
        _isCompanionActive.value = false
        companionPausedPending = false
        companionWatchdogJob?.cancel()
        val display = displayFor(displayId)
        val cause = com.nendo.argosy.hardware.ForeignAppPolicy.stopCause(
            displayId = displayId,
            finishing = finishing,
            recreating = recreating,
            displayPresent = display != null,
            displayOn = display?.state == android.view.Display.STATE_ON,
            deviceInteractive = isDeviceInteractive(),
            gameMoving = isMovingGame,
            sessionActive = hasLiveSession() || sessionStateStore.hasActiveSession(),
            gameBoundForThisDisplay = emulatorDisplayId == displayId
        )
        if (cause != com.nendo.argosy.hardware.CompanionStopCause.FOREIGN_APP) {
            Log.d(TAG, "Companion on display $displayId stopped, cause=$cause, foreign-app flag unchanged")
            return
        }
        Log.i(TAG, "Foreign-app flag set: companion on display $displayId stopped under another app")
        sessionStateStore.setForeignAppOnSecondary(true)
    }

    private fun clearForeignAppOnSecondary(reason: String) {
        if (!sessionStateStore.isForeignAppOnSecondary()) return
        Log.i(TAG, "Foreign-app flag cleared: $reason")
        sessionStateStore.setForeignAppOnSecondary(false)
    }

    private fun releaseForeignAppOnDisplayChange(displayId: Int) {
        val display = displayFor(displayId)
        val releases = com.nendo.argosy.hardware.ForeignAppPolicy.displayChangeReleases(
            displayId = displayId,
            displayPresent = display != null,
            displayOn = display?.state == android.view.Display.STATE_ON,
            deviceInteractive = isDeviceInteractive()
        )
        if (!releases) return
        clearForeignAppOnSecondary(
            if (display == null) "display $displayId removed" else "display $displayId off"
        )
    }

    private fun displayFor(displayId: Int): android.view.Display? =
        appContext.getSystemService(DisplayManager::class.java)?.getDisplay(displayId)

    private fun isDeviceInteractive(): Boolean =
        appContext.getSystemService(android.os.PowerManager::class.java)?.isInteractive ?: true


    fun onOpenOverlayFromCompanion(eventName: String) {
        isOverlayFocused = true
        _pendingOverlayEvent.value = eventName ?: OVERLAY_MENU
        refocusMain()
    }

    /**
     * Raises or lowers the system keyboard for the launcher window. The launcher is refocused
     * first so the keyboard attaches to whatever it has focused rather than to the companion,
     * which has nothing to type into; where the keyboard lives on screen is the device's choice.
     */
    fun toggleUpperKeyboard() {
        refocusMain()
        _keyboardToggleEvent.value = System.currentTimeMillis()
    }

    fun onRefocusUpper() {
        refocusMain()
    }

    fun onSessionChanged(gameId: Long, isHardcore: Boolean = false, channelName: String? = null) {
        if (gameId > 0) {
            _swappedIsGameActive.value = true
            swappedSessionTimer?.stop(appContext)
            swappedSessionTimer = com.nendo.argosy.hardware.CompanionSessionTimer().also { it.start(appContext) }
            companionSessionGameId = gameId
            activityIndependentScope.launch { refreshCompanionAchievements(gameId) }
            activityIndependentScope.launch(Dispatchers.IO) {
                val game = companionLookup(gameId) { gameDao.getById(gameId) }
                val art = companionLookup(gameId) { imageCacheManager.loadArt(gameId) }
                    ?: com.nendo.argosy.data.model.ResolvedGameArt()
                val platform = game?.let { companionLookup(gameId) { platformRepository.getById(it.platformId) } }
                val documents = game?.let {
                    companionLookup(gameId) {
                        com.nendo.argosy.ui.screens.gamedetail.components.gameDocuments(
                            game = it,
                            files = gameFileDao.getFilesForGame(gameId),
                            romMRepository = romMRepository
                        )
                    }
                }.orEmpty()
                _swappedCompanionState.update {
                    if (companionSessionGameId != gameId || !_swappedIsGameActive.value) return@update it
                    com.nendo.argosy.hardware.CompanionInGameState(
                        gameId = gameId,
                        title = game?.title.orEmpty(),
                        coverPath = art.coverPath,
                        platformName = platform?.getDisplayName() ?: game?.platformSlug.orEmpty(),
                        developer = game?.developer,
                        releaseYear = game?.releaseYear,
                        playTimeMinutes = game?.playTimeMinutes ?: 0,
                        playCount = game?.playCount ?: 0,
                        achievementCount = game?.achievementCount ?: 0,
                        earnedAchievementCount = game?.earnedAchievementCount ?: 0,
                        sessionStartTimeMillis = sessionStateStore.getSessionStartTimeMillis(),
                        channelName = sessionStateStore.getChannelName(),
                        isHardcore = sessionStateStore.isHardcore(),
                        isDirty = sessionStateStore.isSaveDirty(),
                        isLoaded = true,
                        externalEmulator = sessionStateStore.getEmulatorPackage()
                            ?.let { it != com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE } == true,
                        builtInGame = sessionStateStore.getEmulatorPackage() ==
                            com.nendo.argosy.data.emulator.EmulatorRegistry.BUILTIN_PACKAGE,
                        canForceClose = com.nendo.argosy.util.RootShell.isAvailable,
                        backgroundPath = art.backgroundPath,
                        manual = documents.firstOrNull {
                            it.category == com.nendo.argosy.data.model.VariantCategory.MANUAL.key
                        },
                        walkthrough = documents.firstOrNull {
                            it.category == com.nendo.argosy.data.model.VariantCategory.WALKTHROUGH.key
                        }
                    ).withLiveQuickActionState(quickActionsAvailable = sessionQuickActions != null)
                }
                refreshDashboardDocumentProgress()
            }
            eachCompanion { it.onSessionStarted(gameId, isHardcore, channelName) }
        } else {
            rederiveRolesFromLayout()
            if (!_swappedIsGameActive.value) return
            emulatorDisplayId = null
            _swappedIsGameActive.value = false
            _swappedCompanionState.value = com.nendo.argosy.hardware.CompanionInGameState()
            _sessionControls.value = com.nendo.argosy.ui.dualscreen.dashboard.SessionControls()
            dashboardReader.dismiss()
            clearCompanionAchievements()
            sessionStateStore.clearSession()
            swappedSessionTimer?.stop(appContext)
            swappedSessionTimer = null
            Handler(Looper.getMainLooper()).post {
                eachCompanion {
                    it.onSessionEnded()
                    it.onRoleSwapped(_isRolesSwapped.value)
                }
            }
        }
    }

    private suspend fun <T> companionLookup(gameId: Long, lookup: suspend () -> T): T? =
        runCatching { lookup() }
            .onFailure {
                if (it is kotlin.coroutines.cancellation.CancellationException) throw it
                Log.w(TAG, "Companion in-game lookup failed for game $gameId", it)
            }
            .getOrNull()

    /**
     * The hardcore claim of the running session changed after it started (RetroAchievements
     * confirmed or declined it). Only the mode and channel move; the session itself, its timer
     * and the companion screen stay where they are.
     */
    fun onSessionHardcoreChanged(isHardcore: Boolean, channelName: String?) {
        if (!_swappedIsGameActive.value) return
        _swappedCompanionState.update { it.copy(isHardcore = isHardcore, channelName = channelName) }
        eachCompanion { it.onSessionHardcoreChanged(isHardcore, channelName) }
    }

    fun onDownloadCompleted(gameId: Long) {
        eachCompanion { it.onDownloadCompleted(gameId) }
    }

    // --- Companion Sync ---

    fun resyncCompanionState() {
        broadcastForegroundState(true)
        controlCompanion?.onOverlayClosed()
    }

    fun broadcastForegroundState(isForeground: Boolean) {
        sessionStateStore.setArgosyForeground(isForeground)
        eachCompanion { it.onForegroundChanged(isForeground) }
        if (isForeground) {
            ensureAppScreenLaunched()
            if (!_isCompanionActive.value && displayAffinityHelper.hasSecondaryDisplay) {
                ensureCompanionLaunched()
            }
        }
    }

    /**
     * Whether setup is incomplete or its wizard is showing on the launcher, for surfaces on the
     * other screen that must stay out of its way.
     */
    val isWizardActive: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        setupStateRepository?.needsSetup ?: kotlinx.coroutines.flow.flowOf(false),
        _primaryRoute.map { it == com.nendo.argosy.ui.navigation.Screen.FirstRun.route }
    ) { incomplete, onWizard -> incomplete || onWizard }
        .distinctUntilChanged()
        .stateIn(activityIndependentScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, false)

    private var lastSwapTimeMs = 0L

    private fun swappedJustNow(): Boolean = System.currentTimeMillis() - lastSwapTimeMs < SWAP_DEBOUNCE_MS

    fun swapRoles() {
        if (swappedJustNow()) return
        lastSwapTimeMs = System.currentTimeMillis()

        val newSwapped = !_isRolesSwapped.value
        if (sessionStateStore.hasActiveSession()) {
            moveGameWithRoles(newSwapped) {
                mirrorOverrideTo(DisplayRoleOverride.matching(newSwapped))
                applyUserRoleChange(newSwapped)
            }
            return
        }
        mirrorOverrideTo(DisplayRoleOverride.matching(newSwapped))
        applyUserRoleChange(newSwapped)
    }

    private fun mirrorOverrideTo(override: DisplayRoleOverride) {
        if (sessionStateStore.getDisplayRoleOverride() == override.name) return
        sessionStateStore.setDisplayRoleOverride(override.name)
        activityIndependentScope.launch { displayPreferencesRepository.setDisplayRoleOverride(override) }
    }

    /**
     * Stores the override and writes the arrangement it resolves to into the stored layout. While a
     * game is running the live commit happens only when the game can follow its role to the new
     * display. Returns false, storing nothing, within half a second of the last swap.
     */
    fun applyDisplayRoleOverride(override: DisplayRoleOverride): Boolean {
        if (swappedJustNow()) return false
        sessionStateStore.setDisplayRoleOverride(override.name)
        activityIndependentScope.launch { displayPreferencesRepository.setDisplayRoleOverride(override) }
        val resolved = DisplayRoleResolver(displayAffinityHelper, sessionStateStore).isSwapped
        if (resolved == _isRolesSwapped.value) return true
        lastSwapTimeMs = System.currentTimeMillis()
        if (sessionStateStore.hasActiveSession()) {
            moveGameWithRoles(resolved) { applyUserRoleChange(resolved) }
        } else {
            applyUserRoleChange(resolved)
        }
        return true
    }

    private fun applyUserRoleChange(swapped: Boolean) {
        val nextPrimary = displayAffinityHelper.getRoleDisplayIds(swapped)?.first
        if (nextPrimary != null && displayAffinityHelper.usableDisplayId(nextPrimary) == null) {
            Log.i(TAG, "Role swap refused: display $nextPrimary is off in the screen layout")
            return
        }
        commitRoleSwap(swapped)
        activityIndependentScope.launch {
            withContext(Dispatchers.IO) { persistPrimaryRole(swapped) }
        }
    }

    private suspend fun persistPrimaryRole(swapped: Boolean) {
        if (displayAffinityHelper.isDockedDark || displayAffinityHelper.isDesktopMode) return
        val primaryDisplayId = displayAffinityHelper.getRoleDisplayIds(swapped)?.first ?: return
        val resolved = resolveScreenLayout() ?: return
        val primary = resolved.attached.find { it.displayId == primaryDisplayId } ?: return
        val next = resolved.layout.withRole(
            primary.key,
            com.nendo.argosy.domain.model.ScreenRole.PRIMARY
        )
        if (next.roles == resolved.layout.roles) return
        displayPreferencesRepository.setScreenLayouts(resolved.stored.with(resolved.setKey, next))
    }

    private fun commitRoleSwap(newSwapped: Boolean) {
        dockReorder.value?.let { cancelDockReorder(it.token) }
        _isRolesSwapped.value = newSwapped
        sessionStateStore.setRolesSwapped(newSwapped)
        mediaPlayerDisplayId = null
        _mediaInfoRequest.value = null
        onRoleSwapped?.invoke(newSwapped)
        eachCompanion { it.onRoleSwapped(newSwapped) }
        if (!newSwapped && !gameMoveInProgress) controlCompanion?.refocusSelf()
    }

    fun broadcastOpenOverlay(eventName: String) {
        controlCompanion?.onOverlayRequested(eventName)
    }

    fun restoreEmulatorFocus() {
        if (isKeyguardShowing) return
        val displayId = emulatorDisplayId ?: return
        if (!sessionStateStore.hasActiveSession()) return
        if (gameMoveInProgress) return
        scope.launch {
            delay(200)
            if (isKeyguardShowing || gameMoveInProgress) return@launch
            val a11y = FocusAccessibilityService.instance
            if (a11y != null) {
                Log.d(TAG, "Restoring emulator focus via accessibility tap on display $displayId")
                a11y.tapOnDisplay(displayId)
            } else {
                Log.d(TAG, "Restoring emulator focus via FocusDirector on display $displayId")
                try {
                    FocusDirectorActivity.launchOnDisplay(appContext, displayId)
                } catch (e: SecurityException) {
                    Log.w(TAG, "FocusDirector blocked on display $displayId (device restriction)")
                }
            }
        }
    }

    fun setEmulatorDisplay(displayId: Int?) {
        emulatorDisplayId = displayId
    }

    /** Fallback for launch paths that never assigned a display; the launch path's write wins. */
    fun assignEmulatorDisplayForSessionStart() {
        if (emulatorDisplayId != null) return
        emulatorDisplayId = displayAffinityHelper.getEmulatorDisplayId(_isRolesSwapped.value)
    }

    fun startStartupGuard() {
        startupGuardJob?.cancel()
        startupGuardJob = scope.launch {
            while (isActive) {
                delay(1500)
                if (!_isCompanionActive.value &&
                    displayAffinityHelper.hasSecondaryDisplay &&
                    !sessionStateStore.hasActiveSession()
                ) {
                    ensureCompanionLaunched()
                }
            }
        }
    }

    fun stopStartupGuard() {
        startupGuardJob?.cancel()
        startupGuardJob = null
    }

    fun ensureCompanionLaunched(allowDuringSession: Boolean = false) {
        if (isKeyguardShowing) return
        Log.d(
            TAG,
            "ensureCompanionLaunched: secondary=${displayAffinityHelper.hasSecondaryDisplay} " +
                "(enabled=${displayAffinityHelper.dualScreenEnabled} usable=${displayAffinityHelper.secondaryDisplayUsable} " +
                "physical=${displayAffinityHelper.hasPhysicalSecondaryDisplay} docked=${displayAffinityHelper.isDockedDark}) " +
                "companionActive=${_isCompanionActive.value} session=${sessionStateStore.hasActiveSession()} " +
                "foreground=${sessionStateStore.isArgosyForeground()}"
        )
        if (!displayAffinityHelper.hasSecondaryDisplay) return
        if (sessionStateStore.isDualScreenEnabled() || displayAffinityHelper.isDockedDark) {
            setSecondaryHomeComponentEnabled(true)
        }
        if (_isCompanionActive.value) return
        val sessionInTheWay = !allowDuringSession && sessionStateStore.hasActiveSession()
        if (sessionInTheWay && !sessionStateStore.isArgosyForeground()) return
        if (sessionStateStore.isForeignAppOnSecondary()) return

        CompanionGuardService.start(appContext)
        companionLaunchJob?.cancel()
        companionLaunchJob = scope.launch {
            delay(COMPANION_LAUNCH_WAIT_MS)
            if (sessionInTheWay) {
                withTimeoutOrNull(SESSION_CLOSE_WAIT_MS) {
                    while (sessionStateStore.hasActiveSession()) delay(SESSION_CLOSE_POLL_MS)
                }
            }
            if (_isCompanionActive.value) return@launch
            if (!allowDuringSession && sessionStateStore.hasActiveSession()) return@launch
            launchCompanionOnSecondaryDisplay()
        }
    }

    /**
     * Puts a surface on the display holding the app-target role, and does nothing when no display
     * holds it.
     */
    fun ensureAppScreenLaunched() {
        releaseStaleAppScreens()
        if (!sessionStateStore.isDualScreenEnabled()) return
        val displayId = displayAffinityHelper.appScreenDisplayId(_isRolesSwapped.value) ?: return
        if (appScreenHosts.hostFor(displayId) != null) return
        val options = displayAffinityHelper.getAppScreenLaunchOptions(_isRolesSwapped.value) ?: return
        val intent = Intent(activityContext, com.nendo.argosy.hardware.AppScreenActivity::class.java)
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        Log.d(TAG, "Launching app screen on display $displayId")
        activityContext.startActivity(intent, options)
    }

    fun launchCompanionApp(packageName: String, pinnedScreenKey: String? = null) {
        val intent = appsRepository.getLaunchIntent(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pinnedScreenKey != null) {
            activityIndependentScope.launch {
                appPreferencesRepository.setAppDisplayTarget(packageName, pinnedScreenKey)
            }
        }
        scope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            val options = displayAffinityHelper.getAppLaunchOptions(
                preferredScreenKey = pinnedScreenKey ?: prefs.app.appDisplayTargets[packageName],
                rolesSwapped = sessionStateStore.isRolesSwapped(),
                occupiedDisplayId = emulatorDisplayId,
                defaultTarget = prefs.display.appsDisplayTarget
            )
            if (options != null) activityContext.startActivity(intent, options)
            else activityContext.startActivity(intent)
        }
    }

    private fun launchCompanionOnSecondaryDisplay() {
        if (isKeyguardShowing) return
        val options = displayAffinityHelper.getCompanionLaunchOptions() ?: return
        val intent = Intent(activityContext, SecondaryHomeActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        Log.d(TAG, "Launching companion on secondary display")
        activityContext.startActivity(intent, options)
        companionLaunchAttempts++
        scope.launch {
            delay(300)
            refocusMain()
        }
        scope.launch {
            delay(COMPANION_LAUNCH_VERIFY_MS)
            if (isKeyguardShowing) return@launch
            if (_isCompanionActive.value) return@launch
            if (companionLaunchAttempts < MAX_COMPANION_LAUNCH_ATTEMPTS) return@launch
            if (sessionStateStore.isForeignAppOnSecondary()) return@launch
            fallbackToSingleScreen(persistent = false)
        }
    }

    companion object {
        private const val EMULATOR_SETTLE_MS = 2_000L
        private const val EMULATOR_SETTLE_CHECKS =
            (com.nendo.argosy.util.PermissionHelper.RECENT_USE_WINDOW_MS / EMULATOR_SETTLE_MS).toInt() + 2
        private const val EMULATOR_RELEASE_ATTEMPTS = 6
        private const val EMULATOR_RELEASE_INTERVAL_MS = 5_000L
        const val ACTION_WIZARD_STATE = "com.nendo.argosy.WIZARD_STATE"
        const val OVERLAY_MENU = "com.nendo.argosy.OVERLAY_MENU"
        const val OVERLAY_QUICK_MENU = "com.nendo.argosy.OVERLAY_QUICK_MENU"
        const val OVERLAY_QUICK_SETTINGS = "com.nendo.argosy.OVERLAY_QUICK_SETTINGS"
        private const val COMPANION_WATCHDOG_TIMEOUT_MS = 5000L
        private const val COMPANION_LAUNCH_WAIT_MS = 500L
        private const val SESSION_CLOSE_WAIT_MS = 60_000L
        private const val SESSION_CLOSE_POLL_MS = 500L
        private const val DOCKED_RESYNC_DELAY_MS = 2000L
        private const val COMPANION_LAUNCH_VERIFY_MS = 8000L
        private const val MAX_COMPANION_LAUNCH_ATTEMPTS = 3
        private const val SWAP_DEBOUNCE_MS = 500L
        private const val GAME_MOVE_CONFIRM_MS = 2_000L

        /**
         * How long a playback launch waits before directing focus to the player's display. Long
         * enough for a cold player window to be up and frontmost there, so the transient director
         * lands above it and hands focus down to it on finishing rather than to whatever was
         * behind.
         */
        private const val MEDIA_FOCUS_DIRECT_DELAY_MS = 600L
        private const val DEFAULT_SCREEN_OFF_TIMEOUT_MS = 60_000L
        private const val MIN_SCREEN_OFF_TIMEOUT_MS = 15_000L
        private const val MAX_SCREEN_OFF_TIMEOUT_MS = 30 * 60_000L

        /**
         * The dim ramp for the screen not showing a live playback: untouched for
         * [MEDIA_DIM_PARTIAL_DELAY_MS] it drops to [MEDIA_DIM_PARTIAL_BRIGHTNESS], still readable
         * at a glance but no longer competing with the film, and at [MEDIA_DIM_OFF_DELAY_MS] it
         * goes to [MEDIA_DIM_OFF_BRIGHTNESS]. A window-brightness zero is the panel's MINIMUM
         * backlight, not off (a couple of nits on measured hardware), so the windows applying the
         * off stage pair it with an opaque black cover; the display stays powered and wakes on any
         * input.
         */
        private const val MEDIA_DIM_PARTIAL_DELAY_MS = 30_000L
        private const val MEDIA_PANEL_SWITCH_GRACE_MS = 5_000L
        private const val MEDIA_DIM_OFF_DELAY_MS = 60_000L
        private const val MEDIA_DIM_PARTIAL_BRIGHTNESS = 0.4f
        private const val MEDIA_DIM_OFF_BRIGHTNESS = 0f
        private const val MEDIA_DIM_COVER_STEP_MS = 250L

        /**
         * How long the black cover takes to fade out on wake, from fully opaque. The backlight's
         * return is the display controller's own ramp - rate configs the platform neither exposes
         * nor lets a window influence - so this cannot be derived and is tuned by eye: short
         * enough to clear slightly ahead of a typical slow-ramp climb, so the cover never makes
         * the wake feel later than the light.
         */
        private const val MEDIA_DIM_WAKE_FADE_MS = 800L
        private const val MEDIA_DIM_WAKE_FADE_STEP_MS = 33L

        /**
         * Temporary diagnostic channel for the playback dim ramp; filter with
         * `adb logcat -s MediaDimRamp`. Remove once the ramp is confirmed stable on device.
         */
        const val MEDIA_DIM_LOG_TAG = "MediaDimRamp"

        private const val MOTION_ACTIVITY_AXIS_THRESHOLD = 0.05f
        private val MOTION_ACTIVITY_AXES = intArrayOf(
            android.view.MotionEvent.AXIS_X,
            android.view.MotionEvent.AXIS_Y,
            android.view.MotionEvent.AXIS_Z,
            android.view.MotionEvent.AXIS_RZ,
            android.view.MotionEvent.AXIS_HAT_X,
            android.view.MotionEvent.AXIS_HAT_Y,
            android.view.MotionEvent.AXIS_LTRIGGER,
            android.view.MotionEvent.AXIS_RTRIGGER,
            android.view.MotionEvent.AXIS_BRAKE,
            android.view.MotionEvent.AXIS_GAS
        )

        /**
         * How long a swap waits for the incoming screen to settle before revealing it anyway.
         *
         * A restore can defer indefinitely while its section list is still loading, so the wait is
         * bounded: a swap that feels late is a nuisance, a swap that never happens is a dead button.
         */
        private const val SWAP_PREPARE_TIMEOUT_MS = 400L
    }

    fun broadcastSessionCleared() {
        eachCompanion { it.onSessionEnded() }
    }

    // --- Registration ---

    private val blankPanelsSettingObserver: android.database.ContentObserver =
        object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                Log.d(TAG, "Blank-panels-on-video-output setting changed, docked=${displayAffinityHelper.isDockedDark}")
                scheduleDockedResync()
            }
        }

    private var dockedResyncJob: Job? = null

    private fun scheduleDockedResync() {
        syncDockedState()
        dockedResyncJob?.cancel()
        dockedResyncJob = scope.launch {
            delay(DOCKED_RESYNC_DELAY_MS)
            syncDockedState()
        }
    }

    private val unlockReceiver = CompanionUnlockReceiver { ensureCompanionLaunched() }

    fun registerReceivers() {
        androidx.core.content.ContextCompat.registerReceiver(
            appContext,
            unlockReceiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        refreshScreenDisplayIds()
        displayAffinityHelper.registerDisplayListener(displayListener)
        appContext.contentResolver.registerContentObserver(
            android.provider.Settings.System.getUriFor(
                com.nendo.argosy.util.DisplayAffinityHelper.BLANK_PANELS_ON_VIDEO_OUTPUT_SETTING
            ),
            false,
            blankPanelsSettingObserver
        )
        syncDockedState()
        probeTaskMover()
    }

    fun unregisterReceivers() {
        appContext.unregisterReceiver(unlockReceiver)
        preferencesObserverJob?.cancel()
        preferencesObserverJob = null
        companionLaunchJob?.cancel()
        companionLaunchJob = null
        dockedResyncJob?.cancel()
        displayAffinityHelper.unregisterDisplayListener(displayListener)
        appContext.contentResolver.unregisterContentObserver(blankPanelsSettingObserver)
    }

    fun refocusSession() {
        if (isKeyguardShowing || gameMoveInProgress) return
        if (!sessionStateStore.hasActiveSession()) return
        sessionRefocus?.invoke()
    }

    private fun refocusMain() {
        if (isKeyguardShowing || gameMoveInProgress) return
        if (emulatorDisplayId == android.view.Display.DEFAULT_DISPLAY &&
            sessionStateStore.hasActiveSession()
        ) return
        val interactive = interactiveDisplayId()
        if (mediaPlaybackTracker.activePlayback.value != null) {
            val target = mediaPlayerDisplayId ?: mediaPlayerRelocationDisplayId()
            if (target == null || interactive == null || target == interactive) {
                val options = target?.let {
                    displayAffinityHelper.getActivityOptions(forEmulator = false, overrideDisplayId = it)
                }
                val launchContext = target?.let { displayAffinityHelper.displayContext(it) } ?: appContext
                com.nendo.argosy.ui.screens.player.PlayerActivity.raise(launchContext, options)
                return
            }
        }
        if (companionHoldsPrimary.value) {
            controlCompanion?.let {
                it.refocusSelf()
                return
            }
        }
        activityContext.startActivity(
            Intent(activityContext, ArgosyActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            },
            displayAffinityHelper.getActivityOptions(
                forEmulator = false,
                overrideDisplayId = android.view.Display.DEFAULT_DISPLAY
            )
        )
    }
}

private class CompanionUnlockReceiver(
    private val onUnlock: () -> Unit
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_USER_PRESENT) onUnlock()
    }
}
