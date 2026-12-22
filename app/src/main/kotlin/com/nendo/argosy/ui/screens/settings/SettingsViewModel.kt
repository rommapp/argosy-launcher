package com.nendo.argosy.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.ui.common.GradientColorExtractor
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.common.toHomeGameUi
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.buttonGlyphs
import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.ui.screens.home.toCompanionDetail
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.cache.ImageCacheProgress
import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.RetroArchConfigParser
import com.nendo.argosy.data.repository.CoreOptionsRepository
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.repository.EmulatorConfigRepository
import com.nendo.argosy.data.repository.LibretroSettingsRepository
import com.nendo.argosy.data.repository.PlatformRepository
import android.net.Uri
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.HomeBackgroundMode
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.github.UpdateRepository
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinSignInCallbacks
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.data.permissions.PermissionGrant
import com.nendo.argosy.data.social.SocialAuthManager
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.social.discord.DiscordPresenceManager
import com.nendo.argosy.domain.usecase.game.ConfigureEmulatorUseCase
import com.nendo.argosy.domain.usecase.sync.SyncLibraryUseCase
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.ui.ModalResetSignal
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.HapticPattern
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.preferences.SettingsExportResult
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.settings.components.ScopedMapping
import com.nendo.argosy.ui.screens.settings.delegates.AccountsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.AmbientAudioSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.BiosSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.EmulatorSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.JellyfinPasswordSignInRequest
import com.nendo.argosy.ui.screens.settings.delegates.PermissionsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.RASettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.ServerSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.SoundSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.SteamSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.StorageAttributionDelegate
import com.nendo.argosy.ui.screens.settings.delegates.StorageSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.SyncSettingsDelegate
import com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem
import com.nendo.argosy.ui.screens.settings.sections.createEmulatorsLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.emulatorsItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.platformDetailFocusIndexOf
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.components.connections.QuickConnectionsController
import com.nendo.argosy.ui.components.connections.QuickConnectionsInputHandler
import com.nendo.argosy.core.emulator.LibretroSettingDef
import com.nendo.argosy.util.LogLevel
import com.nendo.argosy.util.PlatformFilterLogic
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.nendo.argosy.ui.screens.common.ClientCertDelegate
import com.nendo.argosy.data.remote.ssl.ClientCertTarget

private const val AMBIENT_LIBRARY_WIDE = -1L

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext internal val context: Context,
    internal val preferencesRepository: UserPreferencesRepository,
    internal val displayPreferences: DisplayPreferencesRepository,
    internal val syncPreferences: SyncPreferencesRepository,
    internal val appPreferences: AppPreferencesRepository,
    internal val storagePreferences: StoragePreferencesRepository,
    internal val hapticManager: HapticFeedbackManager,
    internal val platformRepository: PlatformRepository,
    private val reorderPlatforms: com.nendo.argosy.domain.usecase.platform.ReorderPlatformsUseCase,
    internal val libretroSettingsRepo: LibretroSettingsRepository,
    internal val overlayLayoutRepository: GameOverlayLayoutRepository,
    internal val touchLayoutRepository: com.nendo.argosy.data.repository.TouchLayoutRepository,
    internal val launchArgsRepo: com.nendo.argosy.data.repository.LaunchArgsRepository,
    internal val keepAlivePolicy: com.nendo.argosy.data.emulator.background.KeepAlivePolicy,
    internal val installedAppResolver: com.nendo.argosy.data.platform.InstalledAppResolver,
    internal val iconPackRepository: com.nendo.argosy.data.iconpack.IconPackRepository,
    internal val emulatorConfigRepo: EmulatorConfigRepository,
    internal val emulatorDetector: EmulatorDetector,
    internal val customEmulatorRepository: com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository,
    internal val trustedDefinitionUpdater: com.nendo.argosy.data.emulator.definitions.TrustedDefinitionUpdater,
    internal val customEmulatorProfiles: com.nendo.argosy.ui.common.CustomEmulatorProfileCreator,
    internal val builtinCoreResolver: BuiltinCoreResolver,
    internal val romMRepository: RomMRepository,
    internal val notificationManager: NotificationManager,
    internal val settingsBackupRepository:
        com.nendo.argosy.data.preferences.SettingsBackupRepository,
    internal val gameRepository: GameRepository,
    private val extContentOrganizer: com.nendo.argosy.data.download.ExtContentOrganizer,
    private val androidGameScanner: com.nendo.argosy.data.scanner.AndroidGameScanner,
    internal val imageCacheManager: ImageCacheManager,
    internal val syncLibraryUseCase: SyncLibraryUseCase,
    internal val platformSyncQueue: com.nendo.argosy.data.sync.PlatformSyncQueue,
    internal val configureEmulatorUseCase: ConfigureEmulatorUseCase,
    internal val updateRepository: UpdateRepository,
    internal val appUpdateManager: com.nendo.argosy.data.update.AppUpdateManager,
    internal val soundManager: SoundFeedbackManager,
    internal val saveCacheDao: SaveCacheDao,
    internal val retroArchConfigParser: RetroArchConfigParser,
    internal val retroArchPathResolver: com.nendo.argosy.data.emulator.RetroArchPathResolver,
    internal val savePathAuthority: com.nendo.argosy.data.emulator.savepath.SavePathAuthority,
    val displayDelegate: DisplaySettingsDelegate,
    val controlsDelegate: ControlsSettingsDelegate,
    val installerDelegate: com.nendo.argosy.ui.screens.settings.delegates.ManagedInstallerSettingsDelegate,
    val argosyKeyboardDelegate: com.nendo.argosy.ui.screens.settings.delegates.ArgosyKeyboardSettingsDelegate,
    val dsScreenLayoutDelegate: com.nendo.argosy.ui.screens.settings.delegates.DsScreenLayoutSettingsDelegate,
    val performanceProfilesDelegate: com.nendo.argosy.ui.screens.settings.delegates.PerformanceProfilesSettingsDelegate,
    val soundsDelegate: SoundSettingsDelegate,
    val ambientAudioDelegate: AmbientAudioSettingsDelegate,
    val emulatorDelegate: EmulatorSettingsDelegate,
    val serverDelegate: ServerSettingsDelegate,
    val accountsDelegate: AccountsSettingsDelegate,
    val storageDelegate: StorageSettingsDelegate,
    val attributionDelegate: StorageAttributionDelegate,
    val storagePlatformGamesDelegate: com.nendo.argosy.ui.screens.settings.delegates.StoragePlatformGamesDelegate,
    val storageCachesDelegate: com.nendo.argosy.ui.screens.settings.delegates.StorageCachesDelegate,
    val playTimeDelegate: com.nendo.argosy.ui.screens.settings.delegates.PlayTimeSettingsDelegate,
    val syncDelegate: SyncSettingsDelegate,
    val steamDelegate: SteamSettingsDelegate,
    val jellyfinDelegate: com.nendo.argosy.ui.screens.settings.delegates.JellyfinSettingsDelegate,
    val navidromeDelegate: com.nendo.argosy.ui.screens.settings.delegates.NavidromeSettingsDelegate,
    val raDelegate: RASettingsDelegate,
    val metadataProvidersDelegate: com.nendo.argosy.ui.screens.settings.delegates.MetadataProvidersSettingsDelegate,
    val missingRomsDelegate: com.nendo.argosy.ui.screens.settings.delegates.MissingRomsSettingsDelegate,
    val clientCertDelegate: ClientCertDelegate,
    val permissionsDelegate: PermissionsSettingsDelegate,
    val biosDelegate: BiosSettingsDelegate,
    val driversDelegate: com.nendo.argosy.ui.screens.settings.delegates.DriversSettingsDelegate,
    val emulatorOptionsDelegate: com.nendo.argosy.ui.screens.settings.delegates.EmulatorOptionsDelegate,
    val aboutTools: com.nendo.argosy.ui.screens.settings.delegates.AboutToolsDelegate,
    val virtualControllers: com.nendo.argosy.ui.screens.settings.delegates.VirtualControllersDelegate,
    internal val modalResetSignal: ModalResetSignal,
    internal val gradientColorExtractor: GradientColorExtractor,
    internal val coreManager: LibretroCoreManager,
    internal val inputConfigRepository: com.nendo.argosy.data.repository.InputConfigRepository,
    private val connectedControllerTracker: com.nendo.argosy.core.input.ConnectedControllerTracker,
    internal val frameRegistry: com.nendo.argosy.libretro.frame.FrameRegistry,
    internal val displayAffinityHelper: com.nendo.argosy.util.DisplayAffinityHelper,
    internal val lidSleepGuard: com.nendo.argosy.hardware.LidSleepGuard,
    internal val emulatorLaunchTargetResolver: com.nendo.argosy.ui.screens.common.EmulatorLaunchTargetResolver,
    internal val appsRepository: com.nendo.argosy.data.repository.AppsRepository,
    internal val socialRepository: SocialRepository,
    internal val discordPresenceManager: DiscordPresenceManager,
    internal val coreOptionsRepo: CoreOptionsRepository,
    internal val vulkanDriverRepository: com.nendo.argosy.data.emulator.VulkanDriverRepository,
    private val playStatsRepo: com.nendo.argosy.data.repository.PlayStatsRepository,
    internal val biosRepository: com.nendo.argosy.data.repository.BiosRepository,
    private val savePathValidator: com.nendo.argosy.data.emulator.SavePathValidator,
    internal val jellyfinConnectionManager: JellyfinConnectionManager,
    internal val streamingConfigStore: com.nendo.argosy.data.streaming.StreamingConfigStore,
    private val downloadFileStatusRepository: com.nendo.argosy.data.repository.DownloadFileStatusRepository,
    activeControllerProfiles: com.nendo.argosy.data.preferences.ActiveControllerProfiles,
    radioController: com.nendo.argosy.hardware.RadioController,
    private val homeEditorRequest: com.nendo.argosy.ui.home.grid.HomeEditorRequest
) : ViewModel() {

    private var jellyfinSignInJob: Job? = null
    internal var launchTargetsJob: Job? = null
    private val ambientCovers = java.util.concurrent.ConcurrentHashMap<Long, List<String>>()

    suspend fun ambientShowcaseCovers(platformId: Long?): List<String> {
        val key = platformId ?: AMBIENT_LIBRARY_WIDE
        return ambientCovers[key] ?: gameRepository.showcaseCovers(platformId, oneEntryPerGroup = true)
            .also { ambientCovers[key] = it }
    }

    /**
     * The most recently played game, drawn the way home presents a focused game, so the
     * presentation settings can be judged against a real game.
     */
    suspend fun presentationSample(): com.nendo.argosy.ui.dualscreen.CompanionDetail? {
        val game = gameRepository.getRecentlyPlayed(limit = 1).firstOrNull() ?: return null
        val platformName = platformRepository.getById(game.platformId)?.getDisplayName()
        return game.toHomeGameUi(
            downloadFileStatusRepository,
            gameRepository.getArt(game.id),
            gameRepository.getScreenshots(game.id).firstOrNull()?.sourceUrl,
            platformDisplayName = platformName
        ).toCompanionDetail()
    }

    internal val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val controllerSeats = com.nendo.argosy.ui.screens.settings.components.ControllerSeatController(
        repository = inputConfigRepository,
        scope = viewModelScope
    )

    val buttonCheck = com.nendo.argosy.ui.screens.setup.components.ButtonCheckController(
        profiles = activeControllerProfiles,
        scope = viewModelScope,
        showsBack = false
    )

    val networkConnections = QuickConnectionsController(
        radioController = radioController,
        scope = viewModelScope
    )

    val networkConnectionsInput = QuickConnectionsInputHandler(networkConnections) {
        _uiState.value.controls.menuWrapMode
    }

    val valueEdit = ValueEditState()

    internal val _openUrlEvent = MutableSharedFlow<String>()
    val openUrlEvent: SharedFlow<String> = _openUrlEvent.asSharedFlow()

    internal val _requestStoragePermissionEvent = MutableSharedFlow<Unit>()
    val requestStoragePermissionEvent: SharedFlow<Unit> = _requestStoragePermissionEvent.asSharedFlow()

    internal val _grantPermissionEvent = MutableSharedFlow<ArgosyPermission>()
    val grantPermissionEvent: SharedFlow<ArgosyPermission> = _grantPermissionEvent.asSharedFlow()

    internal val _requestBlePermissionEvent = MutableSharedFlow<Unit>()
    val requestBlePermissionEvent: SharedFlow<Unit> = _requestBlePermissionEvent.asSharedFlow()

    internal val _requestScreenCapturePermissionEvent = MutableSharedFlow<Unit>()
    val requestScreenCapturePermissionEvent: SharedFlow<Unit> = _requestScreenCapturePermissionEvent.asSharedFlow()

    internal val _navigationEvents = MutableSharedFlow<NavigationEvent>(extraBufferCapacity = 4)
    val navigationEvents: SharedFlow<NavigationEvent> = _navigationEvents.asSharedFlow()

    data class NavigationEvent(val route: String)

    val imageCacheProgress: StateFlow<ImageCacheProgress> = imageCacheManager.progress

    val openBackgroundPickerEvent: SharedFlow<Unit> = displayDelegate.openBackgroundPickerEvent
    val openCustomSoundPickerEvent: SharedFlow<SoundType> = soundsDelegate.openCustomSoundPickerEvent
    val openBgmPlaylistManagerEvent: SharedFlow<Unit> = ambientAudioDelegate.openPlaylistManagerEvent
    val openBgmAddMusicBrowserEvent: SharedFlow<Unit> = ambientAudioDelegate.openAddMusicBrowserEvent
    val openMusicBrowserBgmEvent: SharedFlow<Unit> = ambientAudioDelegate.openMusicBrowserEvent
    val openMusicLocationPickerEvent: SharedFlow<Unit> = ambientAudioDelegate.openMusicLocationPickerEvent
    val openMediaLocationPickerEvent: SharedFlow<Unit> = jellyfinDelegate.openMediaLocationPickerEvent
    val jellyfinQuickConnectRequestEvent: SharedFlow<String> = jellyfinDelegate.quickConnectRequestEvent
    val jellyfinPasswordSignInRequestEvent: SharedFlow<JellyfinPasswordSignInRequest> =
        jellyfinDelegate.passwordSignInRequestEvent
    val openMusicBrowserSfxEvent: SharedFlow<SoundType> = soundsDelegate.openMusicBrowserSfxEvent
    val launchPlatformFolderPicker: SharedFlow<Long> = storageDelegate.launchPlatformFolderPicker
    val launchPeanutsBuildFolderPicker: SharedFlow<Unit> = storageDelegate.launchPeanutsBuildFolderPicker
    val launchSavePathPicker: SharedFlow<Unit> = emulatorDelegate.launchSavePathPicker
    val builtinNavigationEvent = emulatorDelegate.builtinNavigationEvent

    private val _avatarEditorEvent = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
    val avatarEditorEvent: kotlinx.coroutines.flow.SharedFlow<Unit> = _avatarEditorEvent
    val launchPlatformSavePathPicker: SharedFlow<Long> = storageDelegate.launchSavePathPicker
    val resetPlatformSavePathEvent: SharedFlow<Long> = storageDelegate.resetSavePathEvent
    val launchPlatformStatePathPicker: SharedFlow<Long> = storageDelegate.launchStatePathPicker
    private val _launchBuiltinSavePathPicker = MutableSharedFlow<Unit>()
    val launchBuiltinSavePathPicker: SharedFlow<Unit> = _launchBuiltinSavePathPicker
    private val _launchBuiltinStatePathPicker = MutableSharedFlow<Unit>()
    val launchBuiltinStatePathPicker: SharedFlow<Unit> = _launchBuiltinStatePathPicker
    private val _launchPlatformBuiltinSavePathPicker = MutableSharedFlow<Long>()
    val launchPlatformBuiltinSavePathPicker: SharedFlow<Long> = _launchPlatformBuiltinSavePathPicker
    private val _launchPlatformBuiltinStatePathPicker = MutableSharedFlow<Long>()
    val launchPlatformBuiltinStatePathPicker: SharedFlow<Long> = _launchPlatformBuiltinStatePathPicker
    private val _launchEmulatorSavePathPicker = MutableSharedFlow<EmulatorSavePathTarget>()
    val launchEmulatorSavePathPicker: SharedFlow<EmulatorSavePathTarget> = _launchEmulatorSavePathPicker

    fun openBuiltinSavePathBrowser() { viewModelScope.launch { _launchBuiltinSavePathPicker.emit(Unit) } }
    fun openBuiltinStatePathBrowser() { viewModelScope.launch { _launchBuiltinStatePathPicker.emit(Unit) } }
    fun openPlatformBuiltinSavePathBrowser(platformId: Long) { viewModelScope.launch { _launchPlatformBuiltinSavePathPicker.emit(platformId) } }
    fun openPlatformBuiltinStatePathBrowser(platformId: Long) { viewModelScope.launch { _launchPlatformBuiltinStatePathPicker.emit(platformId) } }
    val resetPlatformStatePathEvent: SharedFlow<Long> = storageDelegate.resetStatePathEvent
    val openImageCachePickerEvent: SharedFlow<Unit> = syncDelegate.openImageCachePickerEvent
    val hardResetCompletedEvent: SharedFlow<Unit> = storageDelegate.hardResetCompletedEvent
    val launchBiosFolderPicker: SharedFlow<Unit> = biosDelegate.launchFolderPicker
    val launchGpuDriverFilePicker: SharedFlow<Unit> = biosDelegate.launchGpuDriverFilePicker

    internal val _openFontPickerEvent = MutableSharedFlow<FontSlot>()
    val openFontPickerEvent: SharedFlow<FontSlot> = _openFontPickerEvent.asSharedFlow()

    internal val _openLogFolderPickerEvent = MutableSharedFlow<Unit>()
    val openLogFolderPickerEvent: SharedFlow<Unit> = _openLogFolderPickerEvent.asSharedFlow()

    internal val _openSettingsBackupPickerEvent = MutableSharedFlow<Unit>()
    val openSettingsBackupPickerEvent: SharedFlow<Unit> =
        _openSettingsBackupPickerEvent.asSharedFlow()

    internal val _openCertificatePickerEvent = MutableSharedFlow<Unit>()
    val openCertificatePickerEvent: SharedFlow<Unit> =
        _openCertificatePickerEvent.asSharedFlow()

    internal val _openCustomFramePickerEvent = MutableSharedFlow<Unit>()
    val openCustomFramePickerEvent: SharedFlow<Unit> =
        _openCustomFramePickerEvent.asSharedFlow()

    internal val _openDeviceSettingsEvent = MutableSharedFlow<Unit>()
    val openDeviceSettingsEvent: SharedFlow<Unit> = _openDeviceSettingsEvent.asSharedFlow()

    private val _openHomeEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openHomeEvent: SharedFlow<Unit> = _openHomeEvent.asSharedFlow()

    /**
     * Leaves Settings for Home with the custom grid's edit mode open at All pages.
     */
    fun openHomeEditor() {
        homeEditorRequest.request(com.nendo.argosy.ui.components.EditorLevel.ALL)
        _openHomeEvent.tryEmit(Unit)
    }

    init {
        aboutTools.bind(viewModelScope)
        virtualControllers.bind(viewModelScope)
        routeObserveDelegateStates(this)
        routeObserveDelegateEvents(this)
        routeObserveModalResetSignal(this)
        routeObserveConnectionState(this)
        observeSocialConnectionState()
        reofferPurgeAfterSync()
        observeAvatarPreferences()
        routeObservePlatformLibretroSettings(this)
        routeObservePlatforms(this)
        syncDelegate.observeSaveSync(viewModelScope)
        routeObserveControllerOrder(this)
        routeObserveAppUpdate(this)
        loadSettings()
        driversDelegate.loadGpuInfo()
        raDelegate.initialize(viewModelScope)
        metadataProvidersDelegate.initialize(viewModelScope)
        missingRomsDelegate.initialize(viewModelScope)
        displayDelegate.loadPreviewGame(viewModelScope)
        displayDelegate.observeScreenCapturePermission(viewModelScope)
        displayDelegate.observeDisplayRole(viewModelScope)
        permissionsDelegate.observeLockScreenArt(viewModelScope)
        permissionsDelegate.observePrivilegedAccess(viewModelScope)
        routeStartControllerDetectionPolling(this)
        controlsDelegate.observeActiveControllerProfile(viewModelScope)
        controlsDelegate.observeNavAvailability(viewModelScope)
        installerDelegate.observeJobs(viewModelScope)
        argosyKeyboardDelegate.observeSize(viewModelScope)
        dsScreenLayoutDelegate.observe(viewModelScope)
        performanceProfilesDelegate.start(viewModelScope)
        viewModelScope.launch {
            appsRepository.packageChanges.collect { packageName ->
                if (com.nendo.argosy.data.launcher.SteamLaunchers.getByPackage(packageName) != null &&
                    uiState.value.currentSection == SettingsSection.STEAM_SETTINGS
                ) {
                    refreshSteamLauncherAvailability()
                }
            }
        }
    }

    fun cyclePlatformContext(direction: Int) = routeCyclePlatformContext(this, direction)

    fun stepControllerType(port: Int, delta: Int) = routeStepControllerType(this, port, delta)

    fun selectControllerType(port: Int, index: Int) = routeSelectControllerType(this, port, index)

    internal fun loadSettings() = routeLoadSettings(this)

    fun refreshEmulators() {
        loadSettings()
    }

    fun checkStoragePermission() = storageDelegate.checkAllFilesAccess()
    fun requestStoragePermission() = storageDelegate.requestAllFilesAccess(viewModelScope)

    fun reloadDrivers(force: Boolean = false) = driversDelegate.loadDrivers(viewModelScope, force)
    fun downloadDriverArtifact(artifact: com.nendo.argosy.ui.screens.settings.DriverArtifactUi) =
        driversDelegate.downloadArtifact(viewModelScope, artifact)
    fun openDriverPicker(index: Int) = driversDelegate.openPicker(index)
    fun dismissDriverPicker() = driversDelegate.dismissPicker()
    fun moveDriverPickerFocus(delta: Int) = driversDelegate.movePickerReleaseFocus(delta)
    fun downloadSelectedDriverRelease() = driversDelegate.downloadFocusedPickerRelease(viewModelScope)
    fun dismissDriverDownload() = driversDelegate.dismissActiveDownload()

    fun requestAccountSwitch(accountId: Long) = accountsDelegate.requestSwitch(accountId)
    fun requestAccountRemoval(accountId: Long) =
        accountsDelegate.requestRemoval(viewModelScope, accountId)
    fun cancelAccountRemoval() = accountsDelegate.cancelRemoval()
    fun confirmAccountRemoval(policy: com.nendo.argosy.data.sync.UnflushedQueuePolicy) =
        accountsDelegate.confirmRemoval(viewModelScope, policy)
    fun startAddAccount() = accountsDelegate.requestAddAccount()
    fun retryAddAccountPairing() = accountsDelegate.startPairing(viewModelScope)
    fun cancelAddAccount() = accountsDelegate.cancelPairing()
    fun confirmAccountExitPrompt() = accountsDelegate.confirmExitPrompt(viewModelScope)
    fun cancelAccountExitPrompt() = accountsDelegate.cancelExitPrompt()
    fun retryInterruptedAccountSwitch() = accountsDelegate.retryInterruptedSwitch(viewModelScope)
    fun dismissAccountNotice() = accountsDelegate.dismissNotice()

    fun setAccountRowAction(account: AccountUi, action: AccountRowAction) {
        val index = _uiState.value.accounts.actionsFor(account).indexOf(action)
        if (index >= 0) accountsDelegate.setRowActionIndex(index)
    }

    fun moveAccountRowAction(direction: Int): Boolean {
        val state = _uiState.value
        val item = com.nendo.argosy.ui.screens.settings.sections
            .accountsItemAtFocusIndex(state.focusedIndex, state.accounts)
        val account = (item as? com.nendo.argosy.ui.screens.settings.sections.AccountsItem.Account)
            ?.account ?: return false
        return accountsDelegate.moveRowActionFocus(
            direction,
            state.accounts.actionsFor(account).size
        )
    }

    fun showEmulatorPicker(config: PlatformEmulatorConfig) = routeShowEmulatorPicker(this, config)

    fun dismissEmulatorPicker() = emulatorDelegate.dismissEmulatorPicker()

    fun handleVariantPickerItemTap(index: Int) = routeHandleVariantPickerItemTap(this, index)

    fun moveVariantPickerFocus(delta: Int) = emulatorDelegate.moveVariantPickerFocus(delta)
    fun selectVariant() = emulatorDelegate.selectVariant()
    fun confirmVariantSelection() = emulatorDelegate.selectVariant()
    fun dismissVariantPicker() = emulatorDelegate.dismissVariantPicker()
    fun navigateToBuiltinVideo() = emulatorDelegate.navigateToBuiltinVideo(viewModelScope)
    fun navigateToBuiltinControls() = emulatorDelegate.navigateToBuiltinControls(viewModelScope)
    fun navigateToBuiltinSaves() = emulatorDelegate.navigateToBuiltinSaves(viewModelScope)
    fun navigateToCoreManagement() = emulatorDelegate.navigateToCoreManagement(viewModelScope)
    fun navigateToCoreOptions() = emulatorDelegate.navigateToCoreOptions(viewModelScope)
    fun navigateToCoreOptionsForPlatform() {
        val s = _uiState.value
        val currentSlug = s.emulators.platforms.getOrNull(s.platformDetail.platformIndex)?.platform?.slug
        val targetIndex = s.builtinVideo.availablePlatforms
            .indexOfFirst { it.platformSlug == currentSlug }
            .takeIf { it >= 0 } ?: s.coreOptions.platformContextIndex
        _uiState.update {
            it.copy(
                coreOptions = it.coreOptions.copy(
                    platformContextIndex = targetIndex,
                    selectedCoreIndex = 0
                )
            )
        }
        emulatorDelegate.navigateToCoreOptions(viewModelScope)
    }
    fun openPlatformDetailById(platformId: Long) {
        viewModelScope.launch {
            val platforms = kotlinx.coroutines.withTimeoutOrNull(5000) {
                uiState.map { it.emulators.platforms }.first { it.isNotEmpty() }
            } ?: return@launch
            val index = platforms.indexOfFirst { it.platform.id == platformId }
            if (index < 0) {
                startAtSection(SettingsSection.PLATFORMS)
                return@launch
            }
            _uiState.update {
                it.copy(platformDetail = it.platformDetail.copy(platformIndex = index))
            }
            startAtSection(SettingsSection.PLATFORM_DETAIL)
            loadPlatformDetailStats(index)
        }
    }

    fun navigateToPlatformDetail(platformIndex: Int, focusRowKey: String? = null) {
        _uiState.update {
            it.copy(platformDetail = it.platformDetail.copy(platformIndex = platformIndex))
        }
        routePushSection(this, SettingsSection.PLATFORM_DETAIL)
        val stats = loadPlatformDetailStats(platformIndex) ?: return
        if (focusRowKey == null) return
        viewModelScope.launch {
            stats.join()
            val state = _uiState.value
            if (state.currentSection != SettingsSection.PLATFORM_DETAIL) return@launch
            if (state.platformDetail.platformIndex != platformIndex) return@launch
            val index = platformDetailFocusIndexOf(focusRowKey, state)
            if (index >= 0) setFocusIndex(index)
        }
    }

    fun cyclePlatformDetail(direction: Int) {
        val platforms = _uiState.value.emulators.platforms
        if (platforms.isEmpty()) return
        val currentIndex = _uiState.value.platformDetail.platformIndex
        val newIndex = (currentIndex + direction).coerceIn(0, platforms.size - 1)
        if (newIndex == currentIndex) return
        _uiState.update { it.copy(
            focusedIndex = 0,
            platformDetail = it.platformDetail.copy(platformIndex = newIndex)
        ) }
        loadPlatformDetailStats(newIndex)
    }

    internal fun loadPlatformDetailStats(platformIndex: Int): Job? {
        val config = _uiState.value.emulators.platforms.getOrNull(platformIndex) ?: return null
        return viewModelScope.launch {
            val platformId = config.platform.id
            val platformSlug = config.platform.slug
            val downloaded = gameRepository.countDownloadedByPlatform(platformId)
            val removable = gameRepository.countRemovableFilesForPlatform(platformId)
            val favorites = gameRepository.countFavoritesByPlatform(platformId)
            val totalPlayTimeMs = playStatsRepo.getTotalActivePlayMsByPlatform(platformSlug)
            val allBiosStatus = biosRepository.getStatusByPlatform()
            val biosStatus = allBiosStatus.find { it.platformSlug == platformSlug }
            val packagePathAccess = if (config.effectiveEmulatorId == EmulatorRegistry.BUILTIN_ID) {
                com.nendo.argosy.data.emulator.PackageDataAccess.DIRECT
            } else {
                config.effectiveEmulatorPackage?.let { pkg ->
                    val emulatorId = config.effectiveEmulatorId ?: return@let null
                    savePathValidator.packageDataAccess(emulatorId, pkg, platformSlug)
                }
            }

            val globalDefaults = syncPreferences.getGlobalDownloadDefaults()
            val overrides = syncPreferences.getDownloadPlatformOverrides(platformSlug)

            _uiState.update { it.copy(
                platformDetail = it.platformDetail.copy(
                    totalGames = config.platform.gameCount,
                    downloadedGames = downloaded,
                    removableFiles = removable,
                    favorites = favorites,
                    totalPlayTimeMs = totalPlayTimeMs,
                    packagePathAccess = packagePathAccess,
                    biosTotal = biosStatus?.totalFiles ?: 0,
                    biosDownloaded = biosStatus?.downloadedFiles ?: 0,
                    hasBiosRequirements = (biosStatus?.totalFiles ?: 0) > 0,
                    downloadOverrides = overrides,
                    globalDownloadDefaults = globalDefaults
                )
            ) }
        }
    }

    val librarySyncProgress get() = romMRepository.syncProgress

    fun liftFocusedPlatform(): Boolean {
        val state = _uiState.value
        val focused = emulatorsItemAtFocusIndex(
            state.focusedIndex,
            createEmulatorsLayoutInfo(state.emulators.platforms)
        ) as? EmulatorsItem.PlatformItem ?: return false
        return emulatorDelegate.liftPlatform(focused.config.platform.id)
    }

    fun liftPlatformAt(platformId: Long): Boolean {
        if (!emulatorDelegate.liftPlatform(platformId)) return false
        focusPlatform(platformId)
        return true
    }

    fun moveHeldPlatform(delta: Int): Boolean {
        if (!emulatorDelegate.moveHeldPlatform(delta)) return false
        emulatorDelegate.state.value.heldPlatformId?.let(::focusPlatform)
        return true
    }

    fun moveHeldPlatformTo(platformId: Long) {
        if (!emulatorDelegate.moveHeldPlatformTo(platformId)) return
        emulatorDelegate.state.value.heldPlatformId?.let(::focusPlatform)
    }

    fun dropPlatform() {
        val order = emulatorDelegate.dropPlatform() ?: return
        viewModelScope.launch { reorderPlatforms(order) }
    }

    fun cancelPlatformLift() {
        emulatorDelegate.cancelPlatformLift()?.let(::focusPlatform)
    }

    private fun focusPlatform(platformId: Long) {
        val focusIndex = createEmulatorsLayoutInfo(emulatorDelegate.state.value.platforms).layout
            .focusableItems(Unit)
            .indexOfFirst { it is EmulatorsItem.PlatformItem && it.config.platform.id == platformId }
        if (focusIndex >= 0) setFocusIndex(focusIndex)
    }

    fun clearPlatformArtCache(platformSlug: String) {
        viewModelScope.launch {
            val reclaimed = imageCacheManager.clearPlatformCache(platformSlug)
            notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_artwork_cache_title),
                subtitle = if (reclaimed > 0) {
                    NotificationText.Res(
                        R.string.settings_shell_vm_artwork_cleared_template,
                        listOf(com.nendo.argosy.util.formatBytes(reclaimed))
                    )
                } else {
                    NotificationText.Res(R.string.settings_shell_vm_artwork_nothing_cached)
                },
                type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
        }
    }

    fun scanFilesForPlatform(platformId: Long) {
        val platformIndex = _uiState.value.platformDetail.platformIndex
        val config = _uiState.value.emulators.platforms.getOrNull(platformIndex)
        val platformName = config?.platform?.name ?: context.getString(R.string.settings_shell_vm_platform_fallback)
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(isScanning = true)) }
        viewModelScope.launch {
            val invalidated = gameRepository.validateLocalFilesForPlatform(platformId)
            val discovered = gameRepository.discoverLocalFilesForPlatform(platformId)
            _uiState.update { it.copy(platformDetail = it.platformDetail.copy(isScanning = false)) }
            loadPlatformDetailStats(platformIndex)

            val parts = mutableListOf<String>()
            if (discovered > 0) {
                parts.add(
                    context.resources.getQuantityString(
                        R.plurals.settings_shell_vm_scan_found_template,
                        discovered,
                        discovered
                    )
                )
            }
            if (invalidated > 0) {
                parts.add(
                    context.resources.getQuantityString(
                        R.plurals.settings_shell_vm_scan_removed_template,
                        invalidated,
                        invalidated
                    )
                )
            }
            if (parts.isEmpty()) parts.add(context.getString(R.string.settings_shell_vm_scan_no_changes))

            notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_scan_complete_title),
                subtitle = NotificationText.Res(
                    R.string.settings_shell_vm_scan_complete_subtitle_template,
                    listOf(platformName, parts.joinToString(", "))
                ),
                type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
        }
    }

    fun scanInstalledAndroidGames() {
        val platformIndex = _uiState.value.platformDetail.platformIndex
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(isScanning = true)) }
        viewModelScope.launch {
            val result = runCatching { androidGameScanner.scanInstalledGames() }
                .getOrDefault(com.nendo.argosy.data.scanner.AndroidScanResult())
            _uiState.update { it.copy(platformDetail = it.platformDetail.copy(isScanning = false)) }
            loadPlatformDetailStats(platformIndex)

            val parts = buildList {
                if (result.added > 0) {
                    add(
                        context.resources.getQuantityString(
                            R.plurals.settings_shell_vm_android_added_template,
                            result.added,
                            result.added
                        )
                    )
                }
                if (result.enriched > 0) {
                    add(context.getString(R.string.settings_shell_vm_android_updated_template, result.enriched))
                }
            }
            notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_scan_complete_title2),
                subtitle = if (parts.isNotEmpty()) {
                    NotificationText.Res(
                        R.string.settings_shell_vm_android_scan_result_template,
                        listOf(parts.joinToString(", "))
                    )
                } else {
                    NotificationText.Res(R.string.settings_shell_vm_android_scan_nothing_new)
                },
                type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
        }
    }

    fun navigateToBuiltinVideoForPlatform(platformIndex: Int) {
        if (!selectBuiltinPlatformContext(platformIndex)) return
        emulatorDelegate.navigateToBuiltinVideo(viewModelScope)
    }

    fun navigateToBuiltinControlsForPlatform(platformIndex: Int) {
        if (!selectBuiltinPlatformContext(platformIndex)) return
        emulatorDelegate.navigateToBuiltinControls(viewModelScope)
    }

    fun navigateToBuiltinSavesForPlatform(platformIndex: Int) {
        if (!selectBuiltinPlatformContext(platformIndex)) return
        emulatorDelegate.navigateToBuiltinSaves(viewModelScope)
    }

    fun navigateToEmulatorOptionsForPlatform(platformIndex: Int) {
        val config = _uiState.value.emulators.platforms.getOrNull(platformIndex) ?: return
        emulatorOptionsDelegate.open(
            viewModelScope,
            emulatorId = config.effectiveEmulatorId,
            packageName = config.effectiveEmulatorPackage,
            emulatorName = config.effectiveEmulatorName
        )
        routePushSection(this, SettingsSection.EMULATOR_OPTIONS)
    }

    fun toggleEmulatorOptionsOtherKeys(fileId: String) = emulatorOptionsDelegate.toggleOtherKeys(fileId)

    fun retryEmulatorOptions() = emulatorOptionsDelegate.retry(viewModelScope)

    fun adjustEmulatorOption(optionId: String, direction: Int) =
        emulatorOptionsDelegate.adjust(viewModelScope, optionId, direction)

    fun toggleEmulatorOption(optionId: String) = emulatorOptionsDelegate.toggle(viewModelScope, optionId)

    fun selectEmulatorOptionValue(optionId: String, token: String) =
        emulatorOptionsDelegate.select(viewModelScope, optionId, token)

    fun confirmEmulatorOptionEdit() = emulatorOptionsDelegate.confirmPendingEdit(viewModelScope)

    fun cancelEmulatorOptionEdit() = emulatorOptionsDelegate.cancelPendingEdit()

    fun undoEmulatorOption(optionId: String) = emulatorOptionsDelegate.undo(viewModelScope, optionId)

    private fun selectBuiltinPlatformContext(platformIndex: Int): Boolean {
        val config = _uiState.value.emulators.platforms.getOrNull(platformIndex) ?: return false
        val ctxIndex = _uiState.value.builtinVideo.availablePlatforms
            .indexOfFirst { it.platformId == config.platform.id }
        if (ctxIndex >= 0) {
            _uiState.update {
                it.copy(builtinVideo = it.builtinVideo.copy(platformContextIndex = ctxIndex + 1))
            }
        }
        return true
    }

    fun getInstalledCoreIds(): Set<String> =
        coreManager.getInstalledCores().map { it.coreId }.toSet()

    fun downloadCore(coreId: String) = routeDownloadCore(this, coreId)
    fun downloadCoreWithNotification(coreId: String) = routeDownloadCoreWithNotification(this, coreId)
    fun deleteCore(coreId: String) = routeDeleteCore(this, coreId)

    fun requestDeleteCore(coreId: String) = _uiState.update {
        it.copy(coreOptions = it.coreOptions.copy(pendingDeleteCoreId = coreId))
    }

    fun cancelDeleteCore() = _uiState.update {
        it.copy(coreOptions = it.coreOptions.copy(pendingDeleteCoreId = null))
    }

    fun confirmDeleteCore() {
        val coreId = _uiState.value.coreOptions.pendingDeleteCoreId ?: return
        cancelDeleteCore()
        deleteCore(coreId)
    }

    fun setBuiltinArchitecture(value: String) = routeSetBuiltinArchitecture(this, value)
    fun setBuiltinShader(value: String) = routeSetBuiltinShader(this, value)
    fun setBuiltinFramesEnabled(enabled: Boolean) = routeSetBuiltinFramesEnabled(this, enabled)
    fun setBuiltinLibretroEnabled(enabled: Boolean) = routeSetBuiltinLibretroEnabled(this, enabled)
    fun setIngameMenuTwoColumn(enabled: Boolean) = routeSetIngameMenuTwoColumn(this, enabled)
    fun editOverlay(transform: (GameOverlayLayout) -> GameOverlayLayout) = routeEditOverlay(this, transform)
    fun navigateToGameOverlay() = routeNavigateToGameOverlay(this)
    fun focusOverlayEditor(focus: com.nendo.argosy.ui.common.OverlayPageFocus) = routeFocusOverlayEditor(this, focus)
    fun runOverlayCommand(command: com.nendo.argosy.ui.common.OverlayPageCommand?) {
        routeRunOverlayCommand(this, command)
    }
    fun tapOverlayMap(place: com.nendo.argosy.ui.common.OverlayPlace) = routeOverlayMapTap(this, place)
    fun setBuiltinFilter(value: String) = routeSetBuiltinFilter(this, value)
    fun setBuiltinAspectRatio(value: String) = routeSetBuiltinAspectRatio(this, value)
    fun setBuiltinPortraitPosition(value: String) = routeSetBuiltinPortraitPosition(this, value)
    fun setBuiltinSkipDuplicateFrames(enabled: Boolean) = routeSetBuiltinSkipDuplicateFrames(this, enabled)
    fun setBuiltinLowLatencyAudio(enabled: Boolean) = routeSetBuiltinLowLatencyAudio(this, enabled)
    fun setBuiltinVSync(enabled: Boolean) = routeSetBuiltinVSync(this, enabled)
    fun setBuiltinFastForwardEnabled(enabled: Boolean) = routeSetBuiltinFastForwardEnabled(this, enabled)
    fun setBuiltinRewindEnabled(enabled: Boolean) = routeSetBuiltinRewindEnabled(this, enabled)
    fun setBuiltinAutoSaveState(enabled: Boolean) = routeSetBuiltinAutoSaveState(this, enabled)
    fun setBuiltinAutoRestoreState(enabled: Boolean) = routeSetBuiltinAutoRestoreState(this, enabled)
    fun setBuiltinPreferNewerServerSave(enabled: Boolean) = routeSetBuiltinPreferNewerServerSave(this, enabled)
    fun setBuiltinHwCoreSaveStates(enabled: Boolean) = routeSetBuiltinHwCoreSaveStates(this, enabled)
    fun setBuiltinDefaultToHardcore(mode: String) = routeSetBuiltinDefaultToHardcore(this, mode)
    fun cycleRADefaultMode(direction: Int) {
        val options = listOf("ask", "casual", "hardcore")
        val current = _uiState.value.retroAchievements.defaultToHardcore
        val currentIndex = options.indexOf(current).coerceAtLeast(0)
        val nextIndex = (currentIndex + direction + options.size) % options.size
        setBuiltinDefaultToHardcore(options[nextIndex])
    }
    fun setBuiltinSavePath(path: String) = routeSetBuiltinSavePath(this, path)
    fun resetBuiltinSavePath() = routeResetBuiltinSavePath(this)
    fun setBuiltinStatePath(path: String) = routeSetBuiltinStatePath(this, path)
    fun resetBuiltinStatePath() = routeResetBuiltinStatePath(this)
    fun setPlatformBuiltinSavePath(platformId: Long, path: String) = routeSetPlatformBuiltinSavePath(this, platformId, path)
    fun resetPlatformBuiltinSavePath(platformId: Long) = routeResetPlatformBuiltinSavePath(this, platformId)
    fun setPlatformBuiltinStatePath(platformId: Long, path: String) = routeSetPlatformBuiltinStatePath(this, platformId, path)
    fun resetPlatformBuiltinStatePath(platformId: Long) = routeResetPlatformBuiltinStatePath(this, platformId)

    fun openLaunchArgsModal(platformId: Long) = routeOpenLaunchArgsModal(this, platformId)
    fun closeLaunchArgsModal() = routeCloseLaunchArgsModal(this)
    fun moveLaunchArgsFocus(delta: Int) = routeMoveLaunchArgsFocus(this, delta)
    fun cycleLaunchArgsMethod() = routeCycleLaunchArgsMethod(this)
    fun cycleLaunchArgsDataBinding(direction: Int = 1) = routeCycleLaunchArgsDataBinding(this, direction)
    fun cycleLaunchArgsExtraBinding(direction: Int = 1) = routeCycleLaunchArgsExtraBinding(this, direction)
    fun cycleLaunchArgsClipDataBinding(direction: Int = 1) = routeCycleLaunchArgsClipDataBinding(this, direction)
    fun toggleLaunchArgsFlag(flagBit: Int) = routeToggleLaunchArgsFlag(this, flagBit)
    fun cycleLaunchArgsMimeType(direction: Int = 1) = routeCycleLaunchArgsMimeType(this, direction)
    fun resetLaunchArgsFocused() = routeResetLaunchArgsFocused(this)
    fun resetAllLaunchArgs() = routeResetAllLaunchArgs(this)
    fun openLaunchArgsCustomExtras() = routeOpenLaunchArgsCustomExtras(this)
    fun closeLaunchArgsCustomExtras() = routeCloseLaunchArgsCustomExtras(this)
    fun saveLaunchArgsCustomExtras(raw: String) = routeSaveLaunchArgsCustomExtras(this, raw)

    fun openAppPickerModal(platformId: Long) = routeOpenAppPickerModal(this, platformId)
    fun closeAppPickerModal() = routeCloseAppPickerModal(this)
    fun moveAppPickerFocus(delta: Int) = routeMoveAppPickerFocus(this, delta)
    fun toggleAppPickerCreateProfile() = routeToggleAppPickerCreateProfile(this)
    fun confirmAppPickerSelection() = routeConfirmAppPickerSelection(this)
    fun reloadCustomEmulators() = routeReloadCustomEmulators(this)
    fun setBuiltinRumbleEnabled(enabled: Boolean) = routeSetBuiltinRumbleEnabled(this, enabled)
    fun setBuiltinMotionEnabled(enabled: Boolean) = routeSetBuiltinMotionEnabled(this, enabled)
    fun setBuiltinGyroAimInvertX(enabled: Boolean) = routeSetBuiltinGyroAimInvertX(this, enabled)
    fun setBuiltinGyroAimInvertY(enabled: Boolean) = routeSetBuiltinGyroAimInvertY(this, enabled)
    fun stepBuiltinGyroAimSensitivity(direction: Int) = routeStepBuiltinGyroAimSensitivity(this, direction)
    fun setBuiltinLimitHotkeysToPlayer1(enabled: Boolean) = routeSetBuiltinLimitHotkeysToPlayer1(this, enabled)
    fun setBuiltinConfirmReturnHome(enabled: Boolean) = routeSetBuiltinConfirmReturnHome(this, enabled)
    fun setSpeedrunStartOnReset(enabled: Boolean) = routeSetSpeedrunStartOnReset(this, enabled)
    fun setSpeedrunPanelSide(side: String) = routeSetSpeedrunPanelSide(this, side)
    fun adjustSpeedrunPanelWidth(delta: Int) = routeAdjustSpeedrunPanelWidth(this, delta)
    fun setBuiltinFastForwardMode(mode: com.nendo.argosy.data.local.entity.FastForwardMode) = routeSetBuiltinFastForwardMode(this, mode)
    fun setBuiltinFastForwardPreservePitch(enabled: Boolean) = routeSetBuiltinFastForwardPreservePitch(this, enabled)
    fun setBuiltinSelectAsBack(mode: com.nendo.argosy.data.local.entity.SelectAsBackMode) = routeSetBuiltinSelectAsBack(this, mode)
    fun setBuiltinAnalogAsDpad(enabled: Boolean) = routeSetBuiltinAnalogAsDpad(this, enabled)
    fun setBuiltinDpadAsAnalog(enabled: Boolean) = routeSetBuiltinDpadAsAnalog(this, enabled)
    fun showControllerOrderModal() = routeShowControllerOrderModal(this)
    fun hideControllerOrderModal() = routeHideControllerOrderModal(this)
    fun showInputMappingModal() = routeShowInputMappingModal(this)
    fun hideInputMappingModal() = routeHideInputMappingModal(this)
    fun setTouchEnabled(enabled: Boolean) = routeSetTouchEnabled(this, enabled)
    fun setTouchOpacityLandscape(value: Float) = routeSetTouchOpacityLandscape(this, value)
    fun setTouchOpacityPortrait(value: Float) = routeSetTouchOpacityPortrait(this, value)
    fun setTouchSizeScale(value: Float) = routeSetTouchSizeScale(this, value)
    fun setTouchHaptic(enabled: Boolean) = routeSetTouchHaptic(this, enabled)
    fun setTouchFadeOnIdle(enabled: Boolean) = routeSetTouchFadeOnIdle(this, enabled)
    fun setTouchSwapHanded(enabled: Boolean) = routeSetTouchSwapHanded(this, enabled)
    fun setTouchLockOrientation(enabled: Boolean) = routeSetTouchLockOrientation(this, enabled)
    fun setTouchMirror180(enabled: Boolean) = routeSetTouchMirror180(this, enabled)
    fun setTouchColouredFaceButtons(enabled: Boolean) = routeSetTouchColouredFaceButtons(this, enabled)
    fun setTouchGenesis6Button(enabled: Boolean) = routeSetTouchGenesis6Button(this, enabled)
    fun showTouchLayoutEditor() = routeShowTouchLayoutEditor(this)
    fun hideTouchLayoutEditor() = routeHideTouchLayoutEditor(this)
    val connectedControllers: StateFlow<List<com.nendo.argosy.data.repository.ControllerInfo>> =
        inputConfigRepository.observeConnectedControllers()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val activeController: StateFlow<com.nendo.argosy.core.input.ActiveController?> =
        connectedControllerTracker.activeController
    fun holdActiveController(held: Boolean) = connectedControllerTracker.holdActiveController(held)

    internal fun buttonGlyphs(): ButtonGlyphs =
        preferencesRepository.latest?.buttonGlyphs(connectedControllerTracker.activePad.value) ?: ButtonGlyphs()

    suspend fun getControllerMapping(
        controller: com.nendo.argosy.data.repository.ControllerInfo,
        platformId: String? = null
    ): ScopedMapping {
        val device = android.view.InputDevice.getDevice(controller.deviceId)
            ?: return ScopedMapping()
        return ScopedMapping(
            mapping = inputConfigRepository.getOrCreateExtendedMappingForDevice(device, platformId),
            inherited = inputConfigRepository.getInheritedExtendedMappingForDevice(device, platformId)
        )
    }

    suspend fun saveControllerMapping(
        controller: com.nendo.argosy.data.repository.ControllerInfo,
        mapping: Map<com.nendo.argosy.data.repository.InputSource, Int>,
        presetName: String?,
        isAutoDetected: Boolean,
        platformId: String? = null
    ) {
        val device = android.view.InputDevice.getDevice(controller.deviceId) ?: return
        inputConfigRepository.saveExtendedMapping(device, mapping, presetName, isAutoDetected, platformId)
    }

    suspend fun applyControllerPreset(controller: com.nendo.argosy.data.repository.ControllerInfo, presetName: String) {
        val device = android.view.InputDevice.getDevice(controller.deviceId) ?: return
        inputConfigRepository.applyPreset(device, presetName)
    }

    fun showHotkeysModal() = routeShowHotkeysModal(this)
    fun hideHotkeysModal() = routeHideHotkeysModal(this)
    fun observeHotkeys() = inputConfigRepository.observeHotkeys()

    suspend fun saveHotkey(
        action: com.nendo.argosy.data.local.entity.HotkeyAction,
        keyCodes: List<Int>,
        scopeType: com.nendo.argosy.data.local.entity.HotkeyScopeType,
        scopeKey: String?
    ) {
        inputConfigRepository.setHotkey(action, keyCodes, scopeType = scopeType, scopeKey = scopeKey)
    }

    suspend fun clearHotkey(
        action: com.nendo.argosy.data.local.entity.HotkeyAction,
        scopeType: com.nendo.argosy.data.local.entity.HotkeyScopeType,
        scopeKey: String?
    ) {
        inputConfigRepository.clearScopedHotkey(action, scopeType, scopeKey)
    }

    suspend fun setHotkeyHoldMs(
        action: com.nendo.argosy.data.local.entity.HotkeyAction,
        holdMs: Long,
        scopeType: com.nendo.argosy.data.local.entity.HotkeyScopeType,
        scopeKey: String?
    ) {
        inputConfigRepository.setHotkeyHoldMs(action, holdMs, scopeType = scopeType, scopeKey = scopeKey)
    }

    suspend fun saveCoreControlHotkey(
        coreId: String,
        retropadId: Int,
        mode: com.nendo.argosy.data.local.entity.CoreInputMode,
        keyCodes: List<Int>
    ) {
        inputConfigRepository.setCoreControlHotkey(
            id = null,
            keyCodes = keyCodes,
            retropadId = retropadId,
            mode = mode,
            coreId = coreId
        )
    }

    suspend fun deleteCoreBind(id: Long) {
        inputConfigRepository.deleteHotkeyById(id)
    }

    fun setBuiltinBlackFrameInsertion(enabled: Boolean) = routeSetBuiltinBlackFrameInsertion(this, enabled)
    fun setBuiltinBlurredFill(enabled: Boolean) = routeSetBuiltinBlurredFill(this, enabled)
    fun cycleBuiltinShader(direction: Int) = routeCycleBuiltinShader(this, direction)

    internal val _shaderRegistry by lazy {
        com.nendo.argosy.libretro.shader.ShaderRegistry(context)
    }
    internal val _shaderDownloader by lazy {
        com.nendo.argosy.libretro.shader.ShaderDownloader(_shaderRegistry.getCatalogDir())
    }

    fun getFrameRegistry(): com.nendo.argosy.libretro.frame.FrameRegistry = frameRegistry

    val shaderChainManager by lazy { routeInitShaderChainManager(this) }

    fun getShaderRegistry(): com.nendo.argosy.libretro.shader.ShaderRegistry = _shaderRegistry
    fun openShaderChainConfig() = routeOpenShaderChainConfig(this)
    fun openFrameConfig() = routeOpenFrameConfig(this)
    fun downloadAndSelectFrame(frameId: String) = routeDownloadAndSelectFrame(this, frameId)

    fun requestCustomFramePicker() {
        viewModelScope.launch { _openCustomFramePickerEvent.emit(Unit) }
    }

    fun importCustomFrame(path: String) = routeImportCustomFrame(this, path)
    fun requestCustomFrameRemoval(frameId: String) = routeRequestCustomFrameRemoval(this, frameId)
    fun confirmCustomFrameRemoval() = routeConfirmCustomFrameRemoval(this)
    fun cancelCustomFrameRemoval() = routeCancelCustomFrameRemoval(this)

    fun cycleBuiltinFilter(direction: Int) = routeCycleBuiltinFilter(this, direction)
    fun cycleBuiltinAspectRatio(direction: Int) = routeCycleBuiltinAspectRatio(this, direction)
    fun cycleBuiltinPortraitPosition(direction: Int) = routeCycleBuiltinPortraitPosition(this, direction)
    fun cycleBuiltinFastForwardSpeed(direction: Int) = routeCycleBuiltinFastForwardSpeed(this, direction)
    fun cycleBuiltinAudioVolume(direction: Int) = routeCycleBuiltinAudioVolume(this, direction)
    fun cycleBuiltinAudioLatency(direction: Int) = routeCycleBuiltinAudioLatency(this, direction)
    fun cycleBuiltinRotation(direction: Int) = routeCycleBuiltinRotation(this, direction)
    fun cycleBuiltinOverscanCrop(direction: Int) = routeCycleBuiltinOverscanCrop(this, direction)
    fun cycleBuiltinRewindSpeed(direction: Int) = routeCycleBuiltinRewindSpeed(this, direction)
    fun cycleBuiltinRewindBufferDuration(direction: Int) = routeCycleBuiltinRewindBufferDuration(this, direction)
    fun cycleGraphicsBackend(direction: Int) = routeCycleGraphicsBackend(this, direction)
    fun selectGraphicsBackend(index: Int) = routeSelectGraphicsBackend(this, index)
    fun resetGraphicsBackend() = routeResetGraphicsBackend(this)
    fun cycleGpuDriver(direction: Int) = routeCycleGpuDriver(this, direction)
    fun setGpuDriver(token: String) = routeSetGpuDriver(this, token)
    fun resetGpuDriver() = routeResetGpuDriver(this)
    fun installVulkanDriver(fileName: String) = routeInstallVulkanDriver(this, fileName)
    fun updatePlatformLibretroSetting(setting: LibretroSettingDef, value: String?) = routeUpdatePlatformLibretroSetting(this, setting, value)
    fun resetAllPlatformLibretroSettings() = routeResetAllPlatformLibretroSettings(this)
    fun updatePlatformControlSetting(field: String, value: Boolean?) = routeUpdatePlatformControlSetting(this, field, value)
    fun resetAllPlatformControlSettings() = routeResetAllPlatformControlSettings(this)
    fun loadCoreManagementState(preserveFocus: Boolean = false) = routeLoadCoreManagementState(this, preserveFocus)
    fun moveCoreManagementPlatformFocus(delta: Int): Boolean = routeMoveCoreManagementPlatformFocus(this, delta)
    fun moveCoreManagementCoreFocus(delta: Int): Boolean = routeMoveCoreManagementCoreFocus(this, delta)
    fun confirmCoreManagement() = routeCoreManagementConfirm(this)
    fun selectCoreAt(rowIndex: Int, coreIndex: Int) = routeSelectCoreAt(this, rowIndex, coreIndex)
    fun updateAllCores() = routeTapUpdateAllCores(this)

    fun loadCoreOptionsState() = routeLoadCoreOptionsState(this)
    fun cycleCoreOptionsPlatformContext(direction: Int) = routeCycleCoreOptionsPlatformContext(this, direction)
    fun cycleCoreSelector(direction: Int) = routeCycleCoreSelector(this, direction)
    fun cycleCoreOptionValue(optionKey: String, direction: Int) = routeCycleCoreOptionValue(this, optionKey, direction)
    fun resetCoreOption(optionKey: String) = routeResetCoreOption(this, optionKey)
    fun resetAllCoreOptions() = routeResetAllCoreOptions(this)

    fun movePlatformSubFocus(delta: Int, maxIndex: Int): Boolean =
        emulatorDelegate.movePlatformSubFocus(delta, maxIndex)
    fun resetPlatformSubFocus() = emulatorDelegate.resetPlatformSubFocus()
    fun cycleCoreForPlatform(config: PlatformEmulatorConfig, direction: Int) =
        emulatorDelegate.cycleCoreForPlatform(viewModelScope, config, direction) { loadSettings() }
    fun changeExtensionForPlatform(config: PlatformEmulatorConfig, extension: String) =
        emulatorDelegate.changeExtensionForPlatform(viewModelScope, config.platform.id, extension) { loadSettings() }
    fun toggleLegacyMode(config: PlatformEmulatorConfig) =
        emulatorDelegate.toggleLegacyMode(viewModelScope, config) { loadSettings() }
    fun cycleDisplayTarget(config: PlatformEmulatorConfig, direction: Int) =
        emulatorDelegate.cycleDisplayTarget(viewModelScope, config, direction) { loadSettings() }

    fun cycleExtensionForPlatform(config: PlatformEmulatorConfig, direction: Int) =
        routeCycleExtensionForPlatform(this, config, direction)

    fun moveEmulatorPickerFocus(delta: Int) = emulatorDelegate.moveEmulatorPickerFocus(delta)

    fun confirmEmulatorPickerSelection() = routeConfirmEmulatorPickerSelection(this)
    fun handleEmulatorPickerItemTap(index: Int) = routeHandleEmulatorPickerItemTap(this, index)

    fun setEmulatorSavePath(emulatorId: String, path: String) {
        val info = emulatorDelegate.state.value.savePathModalInfo?.takeIf { it.emulatorId == emulatorId }
        if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
            info?.platformId?.let { routeSetPlatformSavePath(this, it, path) }
            return
        }
        emulatorDelegate.setEmulatorSavePath(
            scope = viewModelScope,
            emulatorId = emulatorId,
            path = path,
            platformSlug = info?.platformSlug,
            emulatorPackage = info?.emulatorPackage
        ) { loadSettings() }
    }
    fun resetEmulatorSavePath(emulatorId: String) {
        val info = emulatorDelegate.state.value.savePathModalInfo?.takeIf { it.emulatorId == emulatorId }
        if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
            info?.platformId?.let { routeResetPlatformSavePath(this, it) }
            return
        }
        emulatorDelegate.resetEmulatorSavePath(
            scope = viewModelScope,
            emulatorId = emulatorId,
            platformSlug = info?.platformSlug,
            emulatorPackage = info?.emulatorPackage
        ) { loadSettings() }
    }

    fun showSavePathModal(config: PlatformEmulatorConfig) = routeShowSavePathModal(this, config)

    fun dismissSavePathModal() = emulatorDelegate.dismissSavePathModal()
    fun toggleSavesBesideRom() = emulatorDelegate.toggleSavesBesideRom(viewModelScope)
    fun moveSavePathModalFocus(delta: Int) = emulatorDelegate.moveSavePathModalFocus(delta)
    fun moveSavePathModalButtonFocus(delta: Int) = emulatorDelegate.moveSavePathModalButtonFocus(delta)

    fun confirmSavePathModalSelection() = routeConfirmSavePathModalSelection(this)

    fun openMemcardPicker(config: PlatformEmulatorConfig) {
        val emulatorId = config.effectiveEmulatorId ?: return
        emulatorDelegate.showMemcardPicker(
            scope = viewModelScope,
            emulatorId = emulatorId,
            emulatorName = config.effectiveEmulatorName ?: emulatorId,
            emulatorPackage = config.effectiveEmulatorPackage,
            platformName = config.platform.name
        )
    }
    fun dismissMemcardPicker() = emulatorDelegate.dismissMemcardPicker()
    fun moveMemcardPickerFocus(delta: Int) = emulatorDelegate.moveMemcardPickerFocus(delta)
    fun confirmMemcardSelection(cardPath: String) =
        emulatorDelegate.confirmMemcardSelection(viewModelScope, cardPath) { loadSettings() }
    fun handleMemcardPickerItemTap(index: Int) {
        val info = uiState.value.emulators.memcardPickerInfo ?: return
        val card = info.cards.getOrNull(index) ?: return
        confirmMemcardSelection(card.path)
    }
    fun resetMemcardSelection(emulatorId: String) =
        emulatorDelegate.clearMemcardSelection(viewModelScope, emulatorId) { loadSettings() }
    fun forceCheckEmulatorUpdates() = routeForceCheckEmulatorUpdates(this)
    fun updateEmulatorList() = routeUpdateEmulatorList(this)
    fun setCloseEmulatorOnSessionEnd(enabled: Boolean) = routeSetCloseEmulatorOnSessionEnd(this, enabled)
    fun triggerEmulatorUpdate(emulatorId: String) = emulatorDelegate.triggerUpdateForEmulator(emulatorId, viewModelScope)
    fun selectUpdateModalVariant() = emulatorDelegate.selectUpdateModalVariant()
    fun moveUpdateModalFocus(delta: Int) = emulatorDelegate.moveUpdateModalFocus(delta)
    fun dismissUpdateModal() = emulatorDelegate.dismissUpdateModal()
    fun handlePlatformItemTap(index: Int) = routeHandlePlatformItemTap(this, index)

    fun navigateToSection(section: SettingsSection) = routeNavigateToSection(this, section)

    fun openSettingsSearch() = routeOpenSettingsSearch(this)
    fun updateSettingsSearchQuery(query: String) = routeUpdateSettingsSearchQuery(this, query)
    fun closeSettingsSearchKeyboard() = routeCloseSettingsSearchKeyboard(this)
    fun clearSettingsSearch() = routeClearSettingsSearch(this)
    fun openSettingsSearchResult(index: Int) = routeOpenSettingsSearchResult(this, index)

    fun setFocusIndex(index: Int) { _uiState.update { it.copy(focusedIndex = index) } }

    fun touchFocusRow(index: Int) = routeTouchFocus(this, index)

    fun selectRailEntry(entry: SettingsRailEntry) = routeRailTap(this, entry)

    fun focusRail() = routeRailFocus(this)

    fun focusRows() {
        routeRailEnterRows(this)
    }

    fun settleRail() = routeRailSettle(this)

    fun enterTouchMode() {
        _uiState.update { if (it.isTouchMode) it else it.copy(isTouchMode = true) }
    }

    fun exitTouchMode() {
        _uiState.update { if (it.isTouchMode) it.copy(isTouchMode = false) else it }
    }

    fun requestEnumPicker(key: String) {
        _uiState.update { it.copy(enumPickerKey = key, enumPickerToken = it.enumPickerToken + 1) }
    }

    fun requestFocusedEnumPicker() = requestEnumPicker(FOCUSED_ROW_ENUM_PICKER_KEY)

    fun moveFocusWrapped(delta: Int, maxIndex: Int): Boolean {
        var moved = false
        _uiState.update {
            val newIndex = com.nendo.argosy.ui.input.InputDispatcher.computeWrappedIndex(
                it.focusedIndex, delta, maxIndex, it.controls.menuWrapMode
            )
            moved = newIndex != it.focusedIndex
            it.copy(focusedIndex = newIndex)
        }
        return moved
    }

    fun refreshSteamSettings() = steamDelegate.loadSteamSettings(context, viewModelScope)

    fun refreshSteamLauncherAvailability() = viewModelScope.launch {
        steamDelegate.refreshLauncherAvailability(context)
    }

    fun confirmLauncherAction() = routeConfirmLauncherAction(this)


    // Steam integration (new flow)
    fun connectToSteam() = steamDelegate.connectToSteam(context, viewModelScope)
    fun startSteamQrAuth() = steamDelegate.startQrAuth()
    fun cancelSteamQrAuth() = steamDelegate.cancelQrAuth()
    fun syncSteamLibrary() = steamDelegate.syncLibrary(context, viewModelScope)
    fun forceSyncSteamLibrary() = steamDelegate.forceSyncLibraryWithOverwrite(context, viewModelScope)
    fun disconnectSteam() = steamDelegate.disconnectSteam(context, viewModelScope)
    fun resetSteamLibrary() = steamDelegate.resetLibrary(viewModelScope)
    fun showAddSteamGameDialog(launcherPackage: String? = null) =
        steamDelegate.showAddSteamGameDialog(launcherPackage)
    fun openGameNativeSyncDirPicker(folder: com.nendo.argosy.data.launcher.GameNativeSyncFolder) =
        steamDelegate.openStoreSyncDirPicker(viewModelScope, folder)
    fun setGameNativeSyncDir(folder: com.nendo.argosy.data.launcher.GameNativeSyncFolder, path: String) =
        steamDelegate.setStoreSyncDir(viewModelScope, folder, path)
    fun clearGameNativeSyncDir(folder: com.nendo.argosy.data.launcher.GameNativeSyncFolder) =
        steamDelegate.clearStoreSyncDir(viewModelScope, folder)
    fun rescanGameNativeStores() = steamDelegate.rescanStoreSync(viewModelScope)
    fun moveGameNativeActionFocus(delta: Int): Boolean {
        val moved = steamDelegate.moveGameNativeActionFocus(delta)
        if (!moved && _uiState.value.steam.gameNativeSyncDirs.isNotEmpty()) {
            hapticManager.vibrate(HapticPattern.BOUNDARY_HIT)
        }
        return moved
    }
    fun openGameNativeFoldersModal() = steamDelegate.openGameNativeFoldersModal()
    fun dismissGameNativeFoldersModal() = steamDelegate.dismissGameNativeFoldersModal()
    fun moveGameNativeFoldersFocus(delta: Int) = steamDelegate.moveGameNativeFoldersFocus(delta)
    fun moveGameNativeFoldersActionFocus(delta: Int) {
        val folder = com.nendo.argosy.data.launcher.GameNativeSyncFolder.entries
            .getOrNull(_uiState.value.steam.gameNativeFoldersFocusIndex)
        val hasSecondAction = folder != null && _uiState.value.steam.gameNativeSyncDirs[folder] != null
        if (!steamDelegate.moveGameNativeFoldersActionFocus(delta) && hasSecondAction) {
            hapticManager.vibrate(HapticPattern.BOUNDARY_HIT)
        }
    }
    fun confirmGameNativeFoldersRow() = steamDelegate.confirmGameNativeFoldersRow(viewModelScope)
    val openGameNativeSyncDirPickerEvent get() = steamDelegate.openStoreSyncDirPicker
    fun dismissAddSteamGameDialog() = steamDelegate.dismissAddSteamGameDialog()
    fun setAddGameAppId(appId: String) = steamDelegate.setAddGameAppId(appId)
    fun confirmAddSteamGame() = steamDelegate.confirmAddSteamGame(context, viewModelScope)

    fun installSteamLauncher(emulatorId: String) = steamDelegate.installSteamLauncher(emulatorId, viewModelScope)
    fun refreshSteamMetadata() = steamDelegate.refreshMetadata(viewModelScope)
    fun moveSteamVariantFocus(delta: Int) = steamDelegate.moveVariantFocus(delta)
    fun confirmSteamVariantSelection() = steamDelegate.confirmVariant()
    fun dismissSteamVariantPicker() = steamDelegate.dismissVariantPicker()
    fun handleSteamVariantItemTap(index: Int) = steamDelegate.selectVariantAt(index)
    fun checkRommConnection() = serverDelegate.checkRommConnection(viewModelScope)

    fun navigateBack(): Boolean = routeNavigateBack(this)

    fun moveFocus(delta: Int) = routeMoveFocus(this, delta)

    fun moveColorFocus(delta: Int) = routeMoveColorFocus(this, delta)

    fun selectFocusedColor() = displayDelegate.selectFocusedColor(viewModelScope)
    fun setThemeMode(mode: com.nendo.argosy.data.preferences.ThemeMode) = displayDelegate.setThemeMode(viewModelScope, mode)

    fun setPrimaryColor(color: Int?) = displayDelegate.setPrimaryColor(viewModelScope, color)
    fun adjustHue(delta: Float) = displayDelegate.adjustHue(viewModelScope, delta)
    fun resetToDefaultColor() = displayDelegate.resetToDefaultColor(viewModelScope)
    fun adjustSurfaceTintBleed(delta: Int) = displayDelegate.adjustSurfaceTintBleed(viewModelScope, delta)
    fun cycleSurfaceTintBleed() = displayDelegate.cycleSurfaceTintBleed(viewModelScope)
    fun setSurfaceMaterial(material: com.nendo.argosy.data.preferences.SurfaceMaterial) =
        displayDelegate.setSurfaceMaterial(viewModelScope, material)
    fun adjustSurfaceMaterialStrength(delta: Int) = displayDelegate.adjustSurfaceMaterialStrength(viewModelScope, delta)
    fun setBackdropEnabled(enabled: Boolean) = displayDelegate.setBackdropEnabled(viewModelScope, enabled)
    fun setBackdropPreset(preset: com.nendo.argosy.data.preferences.BackdropPreset) = displayDelegate.setBackdropPreset(viewModelScope, preset)
    fun cycleBackdropPreset(direction: Int = 1) = displayDelegate.cycleBackdropPreset(viewModelScope, direction)
    fun adjustBackdropCellSize(delta: Int) = displayDelegate.adjustBackdropCellSize(viewModelScope, delta)
    fun cycleBackdropCellSize() = displayDelegate.cycleBackdropCellSize(viewModelScope)
    fun adjustBackdropScatter(delta: Int) = displayDelegate.adjustBackdropScatter(viewModelScope, delta)
    fun cycleBackdropScatter() = displayDelegate.cycleBackdropScatter(viewModelScope)
    fun adjustBackdropScaleJitter(delta: Int) = displayDelegate.adjustBackdropScaleJitter(viewModelScope, delta)
    fun cycleBackdropScaleJitter() = displayDelegate.cycleBackdropScaleJitter(viewModelScope)
    fun adjustBackdropStrength(delta: Int) = displayDelegate.adjustBackdropStrength(viewModelScope, delta)
    fun cycleBackdropStrength() = displayDelegate.cycleBackdropStrength(viewModelScope)
    fun setBackdropEdgeStyle(style: com.nendo.argosy.data.preferences.BackdropEdgeStyle) = displayDelegate.setBackdropEdgeStyle(viewModelScope, style)
    fun cycleBackdropEdgeStyle(direction: Int = 1) = displayDelegate.cycleBackdropEdgeStyle(viewModelScope, direction)
    fun setBackdropVertexIcons(icons: com.nendo.argosy.data.preferences.BackdropVertexIcon) = displayDelegate.setBackdropVertexIcons(viewModelScope, icons)
    fun setBackdropMotion(motion: com.nendo.argosy.data.preferences.BackdropMotion) = displayDelegate.setBackdropMotion(viewModelScope, motion)
    fun adjustBackdropMotionSpeed(delta: Int) = displayDelegate.adjustBackdropMotionSpeed(viewModelScope, delta)
    fun cycleBackdropMotionSpeed() = displayDelegate.cycleBackdropMotionSpeed(viewModelScope)
    fun setBackdropDriftAngle(angle: Float) = displayDelegate.setBackdropDriftAngle(viewModelScope, angle)
    fun adjustBackdropDriftAngle(deltaDegrees: Float) = displayDelegate.adjustBackdropDriftAngle(viewModelScope, deltaDegrees)
    fun reshuffleBackdropSeed() = displayDelegate.reshuffleBackdropSeed(viewModelScope)
    fun adjustFontScale(slot: FontSlot, delta: Int) = displayDelegate.adjustFontScale(viewModelScope, slot, delta)
    fun cycleFontScale(slot: FontSlot) = displayDelegate.cycleFontScale(viewModelScope, slot)
    fun setGridDensity(density: GridDensity) = displayDelegate.setGridDensity(viewModelScope, density)

    fun setLibraryLayout(layout: com.nendo.argosy.data.preferences.LibraryLayout) =
        displayDelegate.setLibraryLayout(viewModelScope, layout)

    fun setLibraryBoxArt3d(enabled: Boolean) = displayDelegate.setLibraryBoxArt3d(viewModelScope, enabled)

    fun setHomeBoxArt3d(enabled: Boolean) =
        setHomeLayout(uiState.value.display.homeLayout.copy(boxArt3d = enabled))

    fun setUiScaleStep(step: com.nendo.argosy.data.preferences.UiScaleStep) =
        displayDelegate.setUiScaleStep(viewModelScope, step)
    fun cycleUiScaleStep(direction: Int = 1) =
        displayDelegate.cycleUiScaleStep(viewModelScope, direction)

    fun setReduceAnimations(enabled: Boolean) = displayDelegate.setReduceAnimations(viewModelScope, enabled)

    fun adjustGripReservePercent(delta: Int) = routeAdjustGripReservePercent(this, delta)

    fun adjustHomeArtBlur(delta: Int) = routeAdjustHomeArtBlur(this, delta)
    fun adjustBackgroundSaturation(delta: Int) = routeAdjustBackgroundSaturation(this, delta)
    fun adjustBackgroundOpacity(delta: Int) = routeAdjustBackgroundOpacity(this, delta)
    fun cycleBackgroundSaturation() = routeCycleBackgroundSaturation(this)
    fun cycleBackgroundOpacity() = routeCycleBackgroundOpacity(this)

    fun setUseGameBackground(use: Boolean) = displayDelegate.setUseGameBackground(viewModelScope, use)
    fun setHomeBackgroundMode(mode: HomeBackgroundMode) = displayDelegate.setHomeBackgroundMode(viewModelScope, mode)
    fun setHomeLayout(settings: com.nendo.argosy.domain.model.HomeLayoutSettings) =
        displayDelegate.setHomeLayout(viewModelScope, settings)
    fun adjustHomeLayoutField(field: com.nendo.argosy.ui.components.HomeLayoutSettingField, direction: Int) =
        routeAdjustHomeLayoutField(this, field, direction)
    fun setPresentationStyle(style: com.nendo.argosy.domain.model.PresentationStyle) =
        displayDelegate.setPresentationStyle(viewModelScope, style)
    fun adjustPresentationBackgroundBlur(delta: Int) = routeAdjustPresentationBackgroundBlur(this, delta)
    fun setHideSystemNavigationBar(hide: Boolean) =
        displayDelegate.setHideSystemNavigationBar(viewModelScope, hide)
    fun setHideSystemStatusBar(hide: Boolean) = displayDelegate.setHideSystemStatusBar(viewModelScope, hide)
    fun setScreenOrientation(mode: com.nendo.argosy.data.preferences.ScreenOrientationMode) =
        displayDelegate.setScreenOrientation(viewModelScope, mode)
    fun cycleScreenOrientation(direction: Int = 1) =
        displayDelegate.cycleScreenOrientation(viewModelScope, direction)
    fun setFilePicker(mode: com.nendo.argosy.data.preferences.FilePickerMode) =
        displayDelegate.setFilePicker(viewModelScope, mode)
    fun cycleFilePicker(direction: Int = 1) =
        displayDelegate.cycleFilePicker(viewModelScope, direction)
    fun setQuickPanelInEmulators(enabled: Boolean) {
        permissionsDelegate.refreshPermissions()
        displayDelegate.setQuickPanelInEmulators(
            viewModelScope,
            enabled,
            permissionsDelegate.isAccessibilityEnabled()
        )
    }
    fun dismissAccessibilityPrompt() = displayDelegate.dismissAccessibilityPrompt()
    fun openAccessibilitySettingsFromPrompt() {
        displayDelegate.dismissAccessibilityPrompt()
        permissionsDelegate.openAccessibilitySettings()
    }
    fun setLockScreenArt(enabled: Boolean) = displayDelegate.setLockScreenArt(viewModelScope, enabled)
    fun setLockScreenStyle(style: com.nendo.argosy.data.preferences.LockScreenStyle) =
        displayDelegate.setLockScreenStyle(viewModelScope, style)
    fun cycleLockScreenStyle(direction: Int = 1) =
        displayDelegate.cycleLockScreenStyle(viewModelScope, direction)
    fun setPreLaunchRecaps(enabled: Boolean) = displayDelegate.setPreLaunchRecaps(viewModelScope, enabled)
    fun setMonthlyRecap(enabled: Boolean) = displayDelegate.setMonthlyRecap(viewModelScope, enabled)
    fun setNotificationsEnabled(enabled: Boolean) =
        displayDelegate.setNotificationsEnabled(viewModelScope, enabled)
    fun setNotifyDownloadsFinished(enabled: Boolean) =
        displayDelegate.setNotifyDownloadsFinished(viewModelScope, enabled)
    fun setNotifyBattery(enabled: Boolean) =
        displayDelegate.setNotifyBattery(viewModelScope, enabled)
    fun setNotifyCharging(enabled: Boolean) =
        displayDelegate.setNotifyCharging(viewModelScope, enabled)
    fun setNotifyControllers(enabled: Boolean) =
        displayDelegate.setNotifyControllers(viewModelScope, enabled)
    fun setNoticeCorner(corner: com.nendo.argosy.data.preferences.NoticeCorner) =
        displayDelegate.setNoticeCorner(viewModelScope, corner)
    fun cycleNoticeCorner(direction: Int = 1) =
        displayDelegate.cycleNoticeCorner(viewModelScope, direction)
    fun setHomeAppAvailable(available: Boolean) =
        displayDelegate.setHomeAppAvailable(viewModelScope, available)
    fun refreshDefaultHome() = displayDelegate.refreshDefaultHome(viewModelScope)
    fun refreshArgosyKeyboard() = argosyKeyboardDelegate.refreshStatus(viewModelScope)
    fun activateArgosyKeyboard() = argosyKeyboardDelegate.activate(viewModelScope)
    fun setSystemKeyboardSize(size: com.nendo.argosy.data.preferences.SystemKeyboardSize) =
        argosyKeyboardDelegate.setSize(viewModelScope, size)
    fun cycleSystemKeyboardSize(direction: Int = 1) =
        argosyKeyboardDelegate.cycleSize(viewModelScope, direction)
    fun selectDsScreenLayout(
        orientation: com.nendo.argosy.data.preferences.DsScreenOrientation,
        layout: com.nendo.argosy.data.preferences.DsScreenLayout
    ) = dsScreenLayoutDelegate.select(viewModelScope, orientation, layout)
    fun cycleDsScreenLayout(orientation: com.nendo.argosy.data.preferences.DsScreenOrientation, direction: Int) =
        dsScreenLayoutDelegate.cycle(viewModelScope, orientation, direction)
    fun setIconPack(packageName: String?) = displayDelegate.setIconPack(viewModelScope, packageName)
    fun cycleIconPack(direction: Int) = displayDelegate.cycleIconPack(viewModelScope, direction)

    fun showGripControllerModal() = displayDelegate.showGripControllerModal()

    fun hideGripControllerModal() = displayDelegate.hideGripControllerModal()

    fun setGripReserveMode(mode: com.nendo.argosy.data.preferences.GripReserveMode) =
        displayDelegate.setGripReserveMode(viewModelScope, mode)

    fun addGripAutoController(controllerId: String, controllerName: String) =
        displayDelegate.addGripAutoController(viewModelScope, controllerId, controllerName)

    fun removeGripAutoController(controllerId: String) =
        displayDelegate.removeGripAutoController(viewModelScope, controllerId)
    fun setCustomBackgroundPath(path: String?) = displayDelegate.setCustomBackgroundPath(viewModelScope, path)
    fun openBackgroundPicker() = displayDelegate.openBackgroundPicker(viewModelScope)

    fun navigateToBoxArt() = routeNavigateToBoxArt(this)
    fun navigateToControllerGrip() = routeNavigateToControllerGrip(this)
    fun navigateToGameButtons() = routeNavigateToGameButtons(this)
    fun navigateToControls() = routeNavigateToControls(this)
    fun setControlsGuideView(view: com.nendo.argosy.data.model.GameButtonView) =
        controlsDelegate.setControlsGuideView(view)

    fun navigateToHomeScreen() = routeNavigateToHomeScreen(this)
    fun navigateToAmbientLed() = routeNavigateToAmbientLed(this)
    fun navigateToScreens() = routeNavigateToScreens(this)
    fun navigateToPresentation() = routeNavigateToPresentation(this)
    fun focusScreen(index: Int) = routeFocusScreen(this, index)
    fun openScreenRoleModal() = routeOpenScreenRoleModal(this)
    fun closeScreenRoleModal() = routeCloseScreenRoleModal(this)
    fun focusScreenRole(index: Int) = routeFocusScreenRole(this, index)
    fun moveScreenRoleFocus(delta: Int) = routeMoveScreenRoleFocus(this, delta)
    fun assignScreenRole(role: com.nendo.argosy.domain.model.ScreenRole) =
        routeAssignScreenRole(this, role)
    fun navigateToThemeSounds() = routeNavigateToThemeSounds(this)
    fun navigateToThemeMusic() = routeNavigateToThemeMusic(this)
    fun navigateToThemeFonts() = routeNavigateToThemeFonts(this)
    fun navigateToThemeBackdrop() = routeNavigateToThemeBackdrop(this)
    fun navigateToStorageGames() = routeNavigateToStorageGames(this)
    fun navigateToStorageMedia() = routeNavigateToStorageMedia(this)
    fun navigateToStorageCaches() = routeNavigateToStorageCaches(this)
    fun navigateToPlayTimePlatforms() = routePushSection(this, SettingsSection.PLAY_TIME_PLATFORMS)
    fun navigateToPlayTimeDevices() = routePushSection(this, SettingsSection.PLAY_TIME_DEVICES)
    fun navigateToPlayTimeGames() = routePushSection(this, SettingsSection.PLAY_TIME_GAMES)

    fun openLastMonthRecap() = playTimeDelegate.openLastMonthRecap()

    fun uploadPlaySessionsNow() = playTimeDelegate.uploadNow(viewModelScope)
    fun refreshPlaySessionsFromRomm() = playTimeDelegate.refreshFromRomm(viewModelScope)
    fun setPlayTimeScrub(scrub: PlayTimeScrub, index: Int) = playTimeDelegate.setScrub(scrub, index)
    fun setPlayTimeEngagedFigure(figure: PlayTimeFigure?) = playTimeDelegate.setEngagedFigure(figure)
    fun setPlayTimeTab(tab: PlayTimeTab) = playTimeDelegate.setTab(tab)

    fun scrubPlayTime(scrub: PlayTimeScrub, direction: Int, step: Int = 1) {
        val playTime = _uiState.value.playTime
        playTimeDelegate.scrub(
            scrub = scrub,
            direction = direction,
            size = com.nendo.argosy.ui.screens.settings.sections.playTimeScrubSize(scrub, playTime),
            initial = com.nendo.argosy.ui.screens.settings.sections.playTimeScrubInitial(scrub, playTime),
            step = step
        )
    }

    fun openPlayTimeGame(gameId: Long) {
        viewModelScope.launch {
            _navigationEvents.emit(
                NavigationEvent(com.nendo.argosy.ui.navigation.Screen.GameDetail.createRoute(gameId))
            )
        }
    }

    fun requestPlayTimeGameDelete(gameId: Long) = playTimeDelegate.requestDeleteConfirm(gameId)
    fun dismissPlayTimeGameDelete() = playTimeDelegate.dismissDeleteConfirm()
    fun confirmPlayTimeGameDelete() = playTimeDelegate.confirmDelete(viewModelScope)

    fun togglePlayTimeGamesSortMode() = playTimeDelegate.setGamesSortMode(
        when (_uiState.value.playTime.gamesSortMode) {
            PlayTimeGamesSortMode.HOURS -> PlayTimeGamesSortMode.SESSIONS
            PlayTimeGamesSortMode.SESSIONS -> PlayTimeGamesSortMode.RECENT
            PlayTimeGamesSortMode.RECENT -> PlayTimeGamesSortMode.HOURS
        }
    )

    fun navigateToSaveSyncScreen() {
        viewModelScope.launch {
            _navigationEvents.emit(
                NavigationEvent(com.nendo.argosy.ui.navigation.Screen.SaveSync.route)
            )
        }
    }

    /**
     * Deep links (drawer, notifications) land mid-tree with no parent screen behind them, so
     * Back has to leave settings rather than surface a screen the user never opened.
     */
    fun startAtSection(section: SettingsSection) = routeStartAtSection(this, section)
    fun refreshStorageAttribution(deep: Boolean = false) = attributionDelegate.refresh(force = true, deep = deep)

    fun toggleStateCache() = syncDelegate.toggleStateCache(viewModelScope)
    fun requestClearStateCache() = syncDelegate.requestClearStateCache(viewModelScope)
    fun cancelClearStateCache() = syncDelegate.cancelClearStateCache()
    fun confirmClearStateCache() = syncDelegate.confirmClearStateCache(viewModelScope)

    fun requestCachesClear(target: CachesClearTarget) {
        val driverBusy = _uiState.value.drivers.activeDownload
            ?.let { it.error == null && !it.isComplete } == true
        storageCachesDelegate.requestClear(target, driverDownloadActive = driverBusy)
    }

    fun cancelCachesClear() = storageCachesDelegate.cancelClear()

    fun confirmCachesClear() = storageCachesDelegate.confirmClear(viewModelScope) { target ->
        if (target == CachesClearTarget.SHADERS_CATALOG) {
            getShaderRegistry().invalidateInstalledCache()
        }
    }

    fun toggleGamesSortMode() = attributionDelegate.setGamesSortMode(
        when (_uiState.value.attribution.gamesSortMode) {
            StorageGamesSortMode.PLATFORM -> StorageGamesSortMode.SIZE
            StorageGamesSortMode.SIZE -> StorageGamesSortMode.PLATFORM
        }
    )

    fun openStoragePlatformGames(platformId: Long) {
        val name = _uiState.value.attribution.snapshot?.gamesPerPlatform
            ?.firstOrNull { it.platformId == platformId }?.name ?: ""
        routePushSection(this, SettingsSection.STORAGE_PLATFORM_GAMES)
        storagePlatformGamesDelegate.open(platformId, name, viewModelScope)
    }

    fun openStorageLocalOnlyGames() {
        routePushSection(this, SettingsSection.STORAGE_PLATFORM_GAMES)
        storagePlatformGamesDelegate.openLocalOnly(viewModelScope)
    }

    fun setStorageLocationFilter(filter: StorageLocationFilter) {
        storagePlatformGamesDelegate.setLocationFilter(filter)
        setFocusIndex(0)
    }

    fun cycleStorageLocationFilter(delta: Int) {
        storagePlatformGamesDelegate.cycleLocationFilter(delta)
        setFocusIndex(0)
    }

    fun cycleStoragePlatformGamesSort() {
        storagePlatformGamesDelegate.cycleSort()
        setFocusIndex(0)
    }

    fun resetStoragePlatformHighlightedCategory() =
        storagePlatformGamesDelegate.setHighlightedCategory(0)

    fun setStoragePlatformHighlightedCategory(index: Int) =
        storagePlatformGamesDelegate.setHighlightedCategory(index)

    fun setStoragePlatformFocusZone(zone: StoragePlatformFocusZone) =
        storagePlatformGamesDelegate.setFocusZone(zone)

    fun onStoragePlatformGameTap(gameIndex: Int) {
        setFocusIndex(gameIndex)
        storagePlatformGamesDelegate.setFocusZone(StoragePlatformFocusZone.DETAIL)
    }

    fun onStoragePlatformDetailTap(stopIndex: Int) {
        storagePlatformGamesDelegate.setFocusZone(StoragePlatformFocusZone.DETAIL)
        storagePlatformGamesDelegate.setHighlightedCategory(stopIndex)
    }

    fun requestStoragePlatformCategoryDelete(
        gameId: Long,
        bucket: com.nendo.argosy.domain.usecase.storage.GameStorageBucket
    ) = storagePlatformGamesDelegate.requestCategoryDeleteConfirm(gameId, bucket)

    fun dismissStoragePlatformCategoryDelete() =
        storagePlatformGamesDelegate.dismissCategoryDeleteConfirm()

    fun confirmStoragePlatformCategoryDelete(
        gameId: Long,
        bucket: com.nendo.argosy.domain.usecase.storage.GameStorageBucket
    ) = storagePlatformGamesDelegate.deleteCategory(gameId, bucket, viewModelScope) {
        backToStorageGamesFromPlatform()
    }

    fun requestStoragePlatformGameDelete(gameId: Long) =
        storagePlatformGamesDelegate.requestDeleteConfirm(gameId)

    fun dismissStoragePlatformGameDelete() = storagePlatformGamesDelegate.dismissDeleteConfirm()

    fun dismissStoragePlatformRemoveOriginal() = storagePlatformGamesDelegate.dismissRemoveOriginalConfirm()

    fun switchStoragePlatformToDeleteGame(gameId: Long) = storagePlatformGamesDelegate.switchToDeleteGame(gameId)

    fun confirmStoragePlatformRemoveOriginal(gameId: Long) =
        storagePlatformGamesDelegate.confirmRemoveOriginal(gameId, viewModelScope) {
            backToStorageGamesFromPlatform()
        }

    fun confirmStoragePlatformGameDelete(gameId: Long, withSoundtrack: Boolean) =
        storagePlatformGamesDelegate.confirmDeleteGame(gameId, withSoundtrack, viewModelScope) {
            backToStorageGamesFromPlatform()
        }

    private fun backToStorageGamesFromPlatform() {
        routePopSection(this)
    }

    fun openFontPicker(slot: FontSlot) {
        viewModelScope.launch { _openFontPickerEvent.emit(slot) }
    }

    fun importFont(slot: FontSlot, uri: Uri) = routeImportFont(this, slot, uri)
    fun revertFont(slot: FontSlot) = routeRevertFont(this, slot)

    internal fun updateFontNameState(slot: FontSlot, name: String?) {
        val display = _uiState.value.display
        displayDelegate.updateState(when (slot) {
            FontSlot.DISPLAY -> display.copy(displayFontName = name)
            FontSlot.BODY -> display.copy(bodyFontName = name)
        })
    }

    fun setBoxArtShape(shape: com.nendo.argosy.data.preferences.BoxArtShape) =
        displayDelegate.setBoxArtShape(viewModelScope, shape)
    fun cycleBoxArtCornerRadius(direction: Int = 1) = displayDelegate.cycleBoxArtCornerRadius(viewModelScope, direction)
    fun setBoxArtBorderThickness(thickness: com.nendo.argosy.data.preferences.BoxArtBorderThickness) =
        displayDelegate.setBoxArtBorderThickness(viewModelScope, thickness)
    fun setBoxArtBorderStyle(style: com.nendo.argosy.data.preferences.BoxArtBorderStyle) =
        displayDelegate.setBoxArtBorderStyle(viewModelScope, style)
    fun cycleGlassBorderTint(direction: Int = 1) = displayDelegate.cycleGlassBorderTint(viewModelScope, direction)

    fun setGradientPreset(preset: com.nendo.argosy.data.cache.GradientPreset) = routeSetGradientPreset(this, preset)
    fun toggleGradientAdvancedMode() = routeToggleGradientAdvancedMode(this)

    fun cycleBoxArtGlowStrength(direction: Int = 1) = displayDelegate.cycleBoxArtGlowStrength(viewModelScope, direction)
    fun setBoxArtOuterEffect(effect: com.nendo.argosy.data.preferences.BoxArtOuterEffect) =
        displayDelegate.setBoxArtOuterEffect(viewModelScope, effect)
    fun setBoxArtOuterEffectThickness(thickness: com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness) =
        displayDelegate.setBoxArtOuterEffectThickness(viewModelScope, thickness)
    fun setGlowColorMode(mode: com.nendo.argosy.data.preferences.GlowColorMode) {
        displayDelegate.setGlowColorMode(viewModelScope, mode)
        extractGradientForPreview()
    }
    fun cycleSystemIconPosition(direction: Int = 1) = displayDelegate.cycleSystemIconPosition(viewModelScope, direction)
    fun setSystemIconPadding(padding: com.nendo.argosy.data.preferences.SystemIconPadding) =
        displayDelegate.setSystemIconPadding(viewModelScope, padding)
    fun setPlatformIndicatorStyle(style: com.nendo.argosy.data.preferences.PlatformIndicatorStyle) =
        displayDelegate.setPlatformIndicatorStyle(viewModelScope, style)
    fun setPlatformIndicatorContent(content: com.nendo.argosy.data.preferences.PlatformIndicatorContent) =
        displayDelegate.setPlatformIndicatorContent(viewModelScope, content)
    fun cycleBoxArtInnerEffect(direction: Int = 1) = displayDelegate.cycleBoxArtInnerEffect(viewModelScope, direction)
    fun setBoxArtInnerEffectThickness(thickness: com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness) =
        displayDelegate.setBoxArtInnerEffectThickness(viewModelScope, thickness)
    fun setLibraryDefaultSortIndex(index: Int) = displayDelegate.setLibraryDefaultSortIndex(viewModelScope, index)
    fun cycleLibraryDefaultSort(direction: Int) = displayDelegate.cycleLibraryDefaultSort(viewModelScope, direction)
    fun setSortInstalledFirst(enabled: Boolean) = displayDelegate.setSortInstalledFirst(viewModelScope, enabled)
    fun setSortFavoritesFirst(enabled: Boolean) = displayDelegate.setSortFavoritesFirst(viewModelScope, enabled)
    fun setLibraryDefaultSource(source: String) = displayDelegate.setLibraryDefaultSource(viewModelScope, source)
    fun setLibraryDefaultPlatform(platformId: Long?) =
        displayDelegate.setLibraryDefaultPlatform(viewModelScope, platformId)
    fun cycleLibraryDefaultPlatform(direction: Int, tokens: List<Long?>) =
        displayDelegate.cycleLibraryDefaultPlatform(viewModelScope, direction, tokens)
    fun toggleLibraryDefaultRegion(region: String) =
        displayDelegate.toggleLibraryDefaultRegion(viewModelScope, region)
    fun setLibraryDefaultPlayers(bucket: com.nendo.argosy.domain.model.PlayerCountBucket?) =
        displayDelegate.setLibraryDefaultPlayers(viewModelScope, bucket)
    fun cycleLibraryDefaultPlayers(direction: Int) =
        displayDelegate.cycleLibraryDefaultPlayers(viewModelScope, direction)
    fun navigateToLibraryView() = routeNavigateToLibraryView(this)
    fun setVideoWallpaperEnabled(enabled: Boolean) = displayDelegate.setVideoWallpaperEnabled(viewModelScope, enabled)
    fun cycleVideoWallpaperDelay(direction: Int = 1) = displayDelegate.cycleVideoWallpaperDelay(viewModelScope, direction)
    fun setVideoWallpaperMuted(muted: Boolean) = displayDelegate.setVideoWallpaperMuted(viewModelScope, muted)
    fun setVideoWallpaperStyle(style: VideoWallpaperStyle) = displayDelegate.setVideoWallpaperStyle(viewModelScope, style)
    fun setVideoWallpaperDim(dim: VideoWallpaperDim) = displayDelegate.setVideoWallpaperDim(viewModelScope, dim)
    fun setAmbientLedEnabled(enabled: Boolean) = displayDelegate.setAmbientLedEnabled(viewModelScope, enabled)
    fun setAmbientLedBrightness(brightness: Int) = displayDelegate.setAmbientLedBrightness(viewModelScope, brightness)
    fun stepAmbientLedBrightness(direction: Int) = displayDelegate.stepAmbientLedBrightness(viewModelScope, direction)
    fun setAmbientLedAudioBrightness(enabled: Boolean) = displayDelegate.setAmbientLedAudioBrightness(viewModelScope, enabled)
    fun setAmbientLedAudioColors(enabled: Boolean) = displayDelegate.setAmbientLedAudioColors(viewModelScope, enabled)
    fun cycleAmbientLedColorMode(direction: Int = 1) = displayDelegate.cycleAmbientLedColorMode(viewModelScope, direction)
    fun setAmbientLedCoverArtEnabled(enabled: Boolean) = displayDelegate.setAmbientLedCoverArtEnabled(viewModelScope, enabled)
    fun setAmbientLedCustomColor(enabled: Boolean) = displayDelegate.setAmbientLedCustomColor(viewModelScope, enabled)
    fun setAmbientLedCustomColorHue(hue: Int) = displayDelegate.setAmbientLedCustomColorHue(viewModelScope, hue)
    fun adjustAmbientLedCustomColorHue(delta: Int) = displayDelegate.adjustAmbientLedCustomColorHue(viewModelScope, delta)
    fun cycleAmbientLedTransitionMs(direction: Int) = displayDelegate.cycleAmbientLedTransitionMs(viewModelScope, direction)
    fun cycleAmbientLedTransitionMsWrap() = displayDelegate.cycleAmbientLedTransitionMsWrap(viewModelScope)
    fun setAmbientLedTransitionMs(ms: Int) = displayDelegate.setAmbientLedTransitionMs(viewModelScope, ms)
    fun setAmbientLedScreenEnabled(enabled: Boolean) = displayDelegate.setAmbientLedScreenEnabled(viewModelScope, enabled)
    fun setAmbientLedAchievementFlash(enabled: Boolean) = displayDelegate.setAmbientLedAchievementFlash(viewModelScope, enabled)
    fun setInstalledOnlyHome(enabled: Boolean) = displayDelegate.setInstalledOnlyHome(viewModelScope, enabled)
    fun cycleRecentNewGamesLimit(direction: Int = 1) = displayDelegate.cycleRecentNewGamesLimit(viewModelScope, direction)
    fun setNewBadgePlacement(placement: NewBadgePlacement) = displayDelegate.setNewBadgePlacement(viewModelScope, placement)

    fun setShowStatusClock(show: Boolean) = displayDelegate.setShowStatusClock(viewModelScope, show)

    fun setShowStatusBattery(show: Boolean) = displayDelegate.setShowStatusBattery(viewModelScope, show)

    fun setShowStatusNetwork(show: Boolean) = displayDelegate.setShowStatusNetwork(viewModelScope, show)

    fun setCompactStatusBar(compact: Boolean) = displayDelegate.setCompactStatusBar(viewModelScope, compact)

    fun loadPreviewGames() = routeLoadPreviewGames(this)
    fun cyclePrevPreviewGame() = routeCyclePrevPreviewGame(this)
    fun cycleNextPreviewGame() = routeCycleNextPreviewGame(this)
    fun extractGradientForPreview() = routeExtractGradientForPreview(this)

    fun cycleGradientSampleGrid(direction: Int) = routeCycleGradientSampleGrid(this, direction)
    fun cycleGradientRadius(direction: Int) = routeCycleGradientRadius(this, direction)
    fun cycleGradientMinSaturation(direction: Int) = routeCycleGradientMinSaturation(this, direction)
    fun cycleGradientMinValue(direction: Int) = routeCycleGradientMinValue(this, direction)
    fun cycleGradientHueDistance(direction: Int) = routeCycleGradientHueDistance(this, direction)
    fun cycleGradientSaturationBump(direction: Int) = routeCycleGradientSaturationBump(this, direction)
    fun cycleGradientValueClamp(direction: Int) = routeCycleGradientValueClamp(this, direction)

    fun setHapticEnabled(enabled: Boolean) = controlsDelegate.setHapticEnabled(viewModelScope, enabled)

    fun cycleVibrationStrength() =
        controlsDelegate.adjustVibrationStrength(viewModelScope, ControlsPreferences.HAPTIC_STRENGTH_STEP)

    fun adjustVibrationStrength(delta: Float) = routeAdjustVibrationStrength(this, delta)

    fun setSoundEnabled(enabled: Boolean) = soundsDelegate.setSoundEnabled(viewModelScope, enabled)

    fun setBetaUpdatesEnabled(enabled: Boolean) = routeSetBetaUpdatesEnabled(this, enabled)
    fun setDebugUpdateChecksEnabled(enabled: Boolean) = routeSetDebugUpdateChecksEnabled(this, enabled)
    fun setAppLanguage(tag: String) = routeSetAppLanguage(this, tag)
    fun cycleAppLanguage(direction: Int = 1) = routeCycleAppLanguage(this, direction)

    fun setDualScreenEnabled(enabled: Boolean) = routeSetDualScreenEnabled(this, enabled)
    fun setLidSleepEnabled(enabled: Boolean) = displayDelegate.setLidSleepEnabled(viewModelScope, enabled)

    fun setDualScreenMatchSize(enabled: Boolean) = displayDelegate.setDualScreenMatchSize(viewModelScope, enabled)


    fun cycleDisplayRoleOverride(direction: Int = 1) = routeCycleDisplayRoleOverride(this, direction)

    fun setDisplayRoleOverride(value: com.nendo.argosy.data.preferences.DisplayRoleOverride) =
        routeSetDisplayRoleOverride(this, value)

    fun cycleGamesLaunchTarget(direction: Int = 1) = routeCycleLaunchTarget(this, LaunchTargetKind.GAMES, direction)

    fun cycleAppsLaunchTarget(direction: Int = 1) = routeCycleLaunchTarget(this, LaunchTargetKind.APPS, direction)

    fun selectGamesLaunchTarget(index: Int) = routeSelectLaunchTarget(this, LaunchTargetKind.GAMES, index)

    fun selectAppsLaunchTarget(index: Int) = routeSelectLaunchTarget(this, LaunchTargetKind.APPS, index)

    fun cycleNavigationMenu(direction: Int = 1) = routeCycleNavigationMenu(this, direction)

    fun selectNavigationMenu(index: Int) = routeSelectNavigationMenu(this, index)

    fun cycleDockPin(direction: Int = 1) = routeCycleDockPin(this, direction)

    fun selectDockPin(index: Int) = routeSelectDockPin(this, index)

    fun navigateToLaunchTargets() = routeNavigateToLaunchTargets(this)

    fun reloadLaunchTargetEntries() = routeLoadLaunchTargetEntries(this)

    fun openLaunchTargetPicker(): Boolean = routeOpenLaunchTargetPicker(this)

    fun openLaunchTargetPickerAt(focusIndex: Int) {
        setFocusIndex(focusIndex)
        routeOpenLaunchTargetPicker(this)
    }

    fun closeLaunchTargetPicker() = routeCloseLaunchTargetPicker(this)

    fun pickLaunchTarget(index: Int) = routePickLaunchTarget(this, index)

    fun resetLaunchTarget(key: String) = routeResetLaunchTarget(this, key)

    fun setSoundVolume(volume: Int) = soundsDelegate.setSoundVolume(viewModelScope, volume)

    fun adjustSoundVolume(delta: Int) = routeAdjustSoundVolume(this, delta)
    fun cycleSoundVolume() = routeCycleSoundVolume(this)

    fun showSoundPicker(type: SoundType) = soundsDelegate.showSoundPicker(type)
    fun dismissSoundPicker() = soundsDelegate.dismissSoundPicker()
    fun moveSoundPickerFocus(delta: Int) = soundsDelegate.moveSoundPickerFocus(delta)
    fun resetSoundToDefault(type: SoundType) = soundsDelegate.resetSoundToDefault(viewModelScope, type)
    fun confirmSoundPickerSelection() = soundsDelegate.confirmSoundPickerSelection(viewModelScope)
    fun confirmSoundPickerSelectionAt(index: Int) = soundsDelegate.confirmSoundPickerSelectionAt(viewModelScope, index)
    fun setCustomSoundFile(type: SoundType, filePath: String, fromRomm: Boolean = false) =
        soundsDelegate.setCustomSoundFile(viewModelScope, type, filePath, fromRomm)
    fun setAmbientAudioEnabled(enabled: Boolean) = ambientAudioDelegate.setEnabled(viewModelScope, enabled)
    fun setAmbientAudioVolume(volume: Int) = ambientAudioDelegate.setVolume(viewModelScope, volume)

    fun adjustAmbientAudioVolume(delta: Int) = routeAdjustAmbientAudioVolume(this, delta)
    fun cycleAmbientAudioVolume() = routeCycleAmbientAudioVolume(this)
    fun adjustAmbientAudioGameVolume(delta: Int) = routeAdjustAmbientAudioGameVolume(this, delta)

    fun setAmbientAudioShuffle(shuffle: Boolean) = ambientAudioDelegate.setShuffle(viewModelScope, shuffle)
    fun setGameDetailThemeEnabled(enabled: Boolean) = ambientAudioDelegate.setGameDetailTheme(viewModelScope, enabled)
    fun addBgmPlaylistEntry(path: String) = ambientAudioDelegate.addPlaylistEntry(viewModelScope, path)
    fun openBgmPlaylistManager() = ambientAudioDelegate.openPlaylistManager(viewModelScope)
    fun openBgmAddMusicBrowser() = ambientAudioDelegate.openAddMusicBrowser(viewModelScope)
    fun openMusicBrowserBgm() = ambientAudioDelegate.openMusicBrowser(viewModelScope)
    fun openMusicLocationPicker() = ambientAudioDelegate.openMusicLocationPicker(viewModelScope)
    fun onMusicLocationSelected(path: String) = ambientAudioDelegate.onMusicLocationSelected(viewModelScope, path)
    fun resetMusicLocation() = ambientAudioDelegate.resetMusicLocation(viewModelScope)
    fun confirmMusicRelocation() = ambientAudioDelegate.confirmMusicRelocation(viewModelScope)
    fun skipMusicRelocation() = ambientAudioDelegate.skipMusicRelocation(viewModelScope)
    fun cancelMusicRelocation() = ambientAudioDelegate.cancelMusicRelocation()
    fun setSwapAB(enabled: Boolean) = controlsDelegate.setSwapAB(viewModelScope, enabled)
    fun setSwapXY(enabled: Boolean) = controlsDelegate.setSwapXY(viewModelScope, enabled)
    fun setControllerLayout(layout: String) = controlsDelegate.setControllerLayout(viewModelScope, layout)
    fun setButtonIcons(icons: String) = controlsDelegate.setButtonIcons(viewModelScope, icons)
    fun refreshDetectedLayout() = controlsDelegate.refreshDetectedLayout()
    fun setSwapStartSelect(enabled: Boolean) = controlsDelegate.setSwapStartSelect(viewModelScope, enabled)
    fun forgetActiveController() = controlsDelegate.forgetActiveController(viewModelScope)
    fun setQuickNavigation(enabled: Boolean) = controlsDelegate.setQuickNavigation(viewModelScope, enabled)
    fun setNavBarAutoHide(enabled: Boolean) = controlsDelegate.setNavBarAutoHide(viewModelScope, enabled)
    fun setIgnoreControllerTouchpad(enabled: Boolean) =
        controlsDelegate.setIgnoreControllerTouchpad(viewModelScope, enabled)
    fun setSelectLCombo(value: String) = controlsDelegate.setSelectLCombo(viewModelScope, value)
    fun setSelectRCombo(value: String) = controlsDelegate.setSelectRCombo(viewModelScope, value)
    fun setMenuWrapMode(mode: com.nendo.argosy.data.preferences.MenuWrapMode) = controlsDelegate.setMenuWrapMode(viewModelScope, mode)
    fun setSelectSwapMode(mode: com.nendo.argosy.data.preferences.SelectSwapMode) = controlsDelegate.setSelectSwapMode(viewModelScope, mode)
    fun setGameButtonsGesture(gesture: com.nendo.argosy.data.model.GameButtonGesture) =
        controlsDelegate.setGameButtonsGesture(gesture)
    fun openGameButtonsPicker(slot: com.nendo.argosy.data.model.GameButtonSlot) =
        controlsDelegate.openGameButtonsPicker(slot)
    fun closeGameButtonsPicker() = controlsDelegate.closeGameButtonsPicker()
    fun moveGameButtonsPickerFocus(delta: Int) = controlsDelegate.moveGameButtonsPickerFocus(delta)
    fun pickGameButtonAction(action: com.nendo.argosy.data.model.GameButtonAction): Boolean =
        controlsDelegate.pickGameButtonAction(viewModelScope, action)
    fun confirmGameButtonsPicker(): Boolean = controlsDelegate.confirmGameButtonsPicker(viewModelScope)
    fun startShortcutCapture(shortcut: com.nendo.argosy.ui.input.UiShortcut) = controlsDelegate.startShortcutCapture(shortcut)
    fun cancelShortcutCapture() = controlsDelegate.cancelShortcutCapture()
    fun openButtonCheck() {
        buttonCheck.reset()
        controlsDelegate.setButtonCheckOpen(true)
    }

    fun closeButtonCheck() = controlsDelegate.setButtonCheckOpen(false)

    fun showNavRingModal() = controlsDelegate.showNavRingModal()
    fun backNavRing() = controlsDelegate.backNavRing()
    fun focusNavRing(index: Int) = controlsDelegate.focusNavRing(index)
    fun moveNavRingFocus(delta: Int) = controlsDelegate.moveNavRingFocus(delta)
    fun confirmNavRing() = controlsDelegate.confirmNavRing(viewModelScope)
    fun toggleNavRing(token: String) = controlsDelegate.toggleNavRing(viewModelScope, token)
    fun toggleNavRingLift() = controlsDelegate.toggleNavRingLift(viewModelScope)
    fun liftNavRing() = controlsDelegate.liftNavRing()
    fun liftNavRingAt(token: String) = controlsDelegate.liftNavRingAt(token)
    fun moveNavRingTo(token: String, index: Int) = controlsDelegate.moveNavRingTo(token, index)
    fun dropNavRing() = controlsDelegate.dropNavRing(viewModelScope)
    fun showDrawerPagesModal() = controlsDelegate.showDrawerPagesModal()
    fun dismissDrawerPagesModal() = controlsDelegate.dismissDrawerPagesModal()
    fun focusDrawerPage(index: Int) = controlsDelegate.focusDrawerPage(index)
    fun moveDrawerPagesFocus(delta: Int) = controlsDelegate.moveDrawerPagesFocus(delta)
    fun confirmDrawerPage(): Boolean? = controlsDelegate.confirmDrawerPage(viewModelScope)
    fun toggleDrawerPage(pageToken: String): Boolean? = controlsDelegate.toggleDrawerPage(viewModelScope, pageToken)
    fun assignShortcutKey(shortcut: com.nendo.argosy.ui.input.UiShortcut, keyCode: Int) =
        controlsDelegate.assignShortcutKey(viewModelScope, shortcut, keyCode)
    fun clearShortcutKey(shortcut: com.nendo.argosy.ui.input.UiShortcut) =
        controlsDelegate.clearShortcutKey(viewModelScope, shortcut)
    fun setSystemHotkeysEnabled(enabled: Boolean) =
        controlsDelegate.setSystemHotkeysEnabled(viewModelScope, enabled)
    fun setHomeButtonInGames(enabled: Boolean) =
        controlsDelegate.setHomeButtonInGames(viewModelScope, enabled)
    fun startSystemComboCapture(action: com.nendo.argosy.hardware.SystemHotkeyAction) =
        controlsDelegate.startSystemComboCapture(action)
    fun cancelSystemComboCapture() = controlsDelegate.cancelSystemComboCapture()
    fun assignSystemCombo(action: com.nendo.argosy.hardware.SystemHotkeyAction, keyCodes: List<Int>) =
        controlsDelegate.assignSystemCombo(viewModelScope, action, keyCodes)
    fun resetSystemCombo(action: com.nendo.argosy.hardware.SystemHotkeyAction) =
        controlsDelegate.resetSystemCombo(viewModelScope, action)
    fun refreshUsageStatsPermission() = controlsDelegate.refreshUsageStatsPermission()
    fun openUsageStatsSettings() = controlsDelegate.openUsageStatsSettings()
    fun openManagedInstallers() = installerDelegate.openScreen(viewModelScope)
    fun reconcileManagedInstall() = installerDelegate.reconcilePendingInstall()
    fun installManagedInstaller(rowId: Long) = installerDelegate.install(viewModelScope, rowId)
    fun openInstallerAddModal() = installerDelegate.openAddModal()
    fun dismissInstallerAddModal() = installerDelegate.dismissAddModal()
    fun updateInstallerAddText(text: String) = installerDelegate.updateAddText(text)
    fun submitInstallerAdd() = installerDelegate.submitAdd(viewModelScope)
    fun moveInstallerAddRow(row: com.nendo.argosy.ui.components.TextEntryRow) =
        installerDelegate.moveAddRow(row)
    fun moveInstallerAddButton(delta: Int) = installerDelegate.moveAddButton(delta)
    fun confirmInstallerAdd() = installerDelegate.confirmAdd(viewModelScope)
    fun toggleInstallerPrereleases(rowId: Long) =
        installerDelegate.toggleIncludePrereleases(viewModelScope, rowId)
    fun requestInstallerRemove(rowId: Long) = installerDelegate.requestRemove(rowId)
    fun dismissInstallerRemove() = installerDelegate.dismissRemove()
    fun confirmInstallerRemove() = installerDelegate.confirmRemove(viewModelScope)
    fun moveInstallerVariantFocus(delta: Int) = installerDelegate.moveVariantFocus(delta)
    fun dismissInstallerVariantPicker() = installerDelegate.dismissVariantPicker()
    fun confirmInstallerVariant() = installerDelegate.confirmVariant(viewModelScope)
    fun selectInstallerVariantAt(index: Int) =
        installerDelegate.selectVariantAt(viewModelScope, index)
    fun openInstallerImeSettings() = installerDelegate.openImeSettings()
    fun showInstallerImePicker() = installerDelegate.showImePicker()

    fun setPerformanceTuning(enabled: Boolean) =
        performanceProfilesDelegate.setTuningEnabled(viewModelScope, enabled)
    fun cyclePerformanceDefault(direction: Int) =
        performanceProfilesDelegate.cycleDefault(viewModelScope, direction)
    fun selectPerformanceDefault(index: Int) =
        performanceProfilesDelegate.selectDefault(viewModelScope, index)
    fun selectPlatformPerformanceProfile(platformSlug: String, index: Int) =
        performanceProfilesDelegate.selectPlatformProfile(viewModelScope, platformSlug, index)
    fun cyclePlatformPerformanceProfile(platformSlug: String, direction: Int) {
        val state = performanceProfilesDelegate.state.value
        val choices = state.tierChoices
        val current = choices.indexOf(state.platformProfileIds[platformSlug]).coerceAtLeast(0)
        selectPlatformPerformanceProfile(platformSlug, (current + direction).mod(choices.size))
    }
    fun openPerformanceProfileOptions(profileId: String) = performanceProfilesDelegate.openOptions(profileId)
    fun closePerformanceProfileOptions() = performanceProfilesDelegate.closeOptions()
    fun movePerformanceProfileOptionsFocus(delta: Int) = performanceProfilesDelegate.moveOptionsFocus(delta)
    fun selectPerformanceProfileOption() = performanceProfilesDelegate.selectOption(viewModelScope)
    fun selectPerformanceProfileOptionAt(index: Int) =
        performanceProfilesDelegate.selectOption(viewModelScope, index)
    fun updatePerformanceProfileRenameText(text: String) = performanceProfilesDelegate.updateRenameText(text)
    fun movePerformanceProfileRenameRow(row: com.nendo.argosy.ui.components.TextEntryRow) =
        performanceProfilesDelegate.moveRenameRow(row)
    fun movePerformanceProfileRenameButton(delta: Int) = performanceProfilesDelegate.moveRenameButton(delta)
    fun confirmPerformanceProfileRename() = performanceProfilesDelegate.confirmRename(viewModelScope)
    fun submitPerformanceProfileRename() = performanceProfilesDelegate.submitRename(viewModelScope)
    fun dismissPerformanceProfileRename() = performanceProfilesDelegate.dismissRename()
    fun confirmPerformanceProfileDelete() = performanceProfilesDelegate.confirmDelete(viewModelScope)
    fun dismissPerformanceProfileDelete() = performanceProfilesDelegate.dismissDelete()
    fun stepPerformanceLimit(row: Int, delta: Int): Boolean =
        performanceProfilesDelegate.stepLimit(viewModelScope, row, delta)
    fun setPerformanceLimitIndex(row: Int, index: Int) =
        performanceProfilesDelegate.setLimitIndex(viewModelScope, row, index)
    fun savePerformanceProfileEdits() = performanceProfilesDelegate.saveEditor(viewModelScope)
    fun requestPerformanceProfileDiscard() = performanceProfilesDelegate.requestDiscard()
    fun keepEditingPerformanceProfile() = performanceProfilesDelegate.keepEditing()

    fun discardPerformanceProfileEdits() {
        viewModelScope.launch {
            performanceProfilesDelegate.discardEdits()
            if (_uiState.value.currentSection == SettingsSection.PERFORMANCE_PROFILE_EDITOR) routePopSection(this@SettingsViewModel)
        }
    }

    fun createPerformanceProfile() {
        viewModelScope.launch {
            val profileId = performanceProfilesDelegate.createProfile() ?: return@launch
            enterPerformanceProfileEditor(profileId)
        }
    }

    fun openPerformanceProfileEditor(profileId: String) {
        viewModelScope.launch { enterPerformanceProfileEditor(profileId) }
    }

    private suspend fun enterPerformanceProfileEditor(profileId: String) {
        if (!performanceProfilesDelegate.openEditor(profileId)) return
        if (_uiState.value.currentSection != SettingsSection.PERFORMANCE_PROFILES) {
            performanceProfilesDelegate.closeEditor(viewModelScope)
            return
        }
        routePushSection(this, SettingsSection.PERFORMANCE_PROFILE_EDITOR)
    }
    fun openAccessibilitySettings() = permissionsDelegate.openAccessibilitySettings()

    fun actOnPermission(permission: ArgosyPermission) = permissionsDelegate.act(permission)

    fun dismissPermissionSyncWarning() = permissionsDelegate.dismissSaveSyncWarning()

    fun confirmPermissionSyncWarning() {
        val permission = permissionsDelegate.takeSaveSyncWarning() ?: return
        syncDelegate.turnSaveSyncOff(viewModelScope)
        permissionsDelegate.grant(permission)
    }

    fun permissionGrantFor(permission: ArgosyPermission): PermissionGrant = permissionsDelegate.grantFor(permission)

    fun grantPermissionOnRoot(permission: ArgosyPermission) = permissionsDelegate.grantOnRoot(permission)

    fun enablePrivilegedAccess() = permissionsDelegate.enablePrivilegedAccess()

    fun requestScreenCapturePermission() = routeRequestScreenCapturePermission(this)
    fun refreshPermissions() = permissionsDelegate.refreshPermissions()

    fun showSyncFiltersModal() = routeShowSyncFiltersModal(this)
    fun dismissSyncFiltersModal() = routeDismissSyncFiltersModal(this)

    fun moveSyncFiltersModalFocus(delta: Int) = syncDelegate.moveSyncFiltersModalFocus(delta)
    fun confirmSyncFiltersModalSelection() = syncDelegate.confirmSyncFiltersModalSelection(viewModelScope)

    fun showPlatformFiltersModal() = routeShowPlatformFiltersModal(this)
    fun dismissPlatformFiltersModal() = routeDismissPlatformFiltersModal(this)

    fun platformFiltersUp() = syncDelegate.platformFiltersUp()
    fun platformFiltersDown() = syncDelegate.platformFiltersDown()
    fun platformFiltersLeft() = syncDelegate.platformFiltersLeft()
    fun platformFiltersRight() = syncDelegate.platformFiltersRight()
    fun platformFiltersConfirm() = syncDelegate.platformFiltersConfirm(viewModelScope)
    fun platformFiltersBack() = syncDelegate.platformFiltersBack()
    fun openPlatformSearch() = syncDelegate.openPlatformSearch()
    fun closePlatformSearch() = syncDelegate.closePlatformSearch()
    fun openPlatformSortMenu() = syncDelegate.openPlatformSortMenu()
    fun closePlatformSortMenu() = syncDelegate.closePlatformSortMenu()
    fun togglePlatformSyncEnabled(platformId: Long) = syncDelegate.togglePlatformSyncEnabled(viewModelScope, platformId)

    fun setPlatformFilterSortMode(mode: PlatformFilterLogic.SortMode) = syncDelegate.setPlatformFilterSortMode(mode)
    fun setPlatformFilterSearchQuery(query: String) = syncDelegate.setPlatformFilterSearchQuery(query)
    fun cyclePlatformFilterMode() = syncDelegate.cyclePlatformFilterMode()

    fun showRegionPicker() = routeShowRegionPicker(this)
    fun dismissRegionPicker() = routeDismissRegionPicker(this)

    fun moveRegionPickerFocus(delta: Int) = syncDelegate.moveRegionPickerFocus(delta)
    fun confirmRegionPickerSelection() = syncDelegate.confirmRegionPickerSelection(viewModelScope)
    fun toggleRegion(region: String) = syncDelegate.toggleRegion(viewModelScope, region)

    fun showRegionPriority() = routeShowRegionPriority(this)
    fun backRegionPriority() = routeBackRegionPriority(this)
    fun dismissRegionPriority() = syncDelegate.dismissRegionPriority()
    fun focusRegionPriority(index: Int) = syncDelegate.focusRegionPriority(index)
    fun moveRegionPriorityFocus(delta: Int) = syncDelegate.moveRegionPriorityFocus(delta)
    fun liftRegionPriority() = syncDelegate.liftRegionPriority()
    fun liftRegionPriorityAt(region: String) = syncDelegate.liftRegionPriorityAt(region)
    fun moveRegionPriorityTo(region: String, index: Int) = syncDelegate.moveRegionPriorityTo(region, index)
    fun dropRegionPriority() = syncDelegate.dropRegionPriority(viewModelScope)
    fun toggleRegionMode() = syncDelegate.toggleRegionMode(viewModelScope)
    fun setExcludeBeta(exclude: Boolean) = syncDelegate.setExcludeBeta(viewModelScope, exclude)
    fun setExcludePrototype(exclude: Boolean) = syncDelegate.setExcludePrototype(viewModelScope, exclude)
    fun setExcludeDemo(exclude: Boolean) = syncDelegate.setExcludeDemo(viewModelScope, exclude)
    fun setExcludeHack(exclude: Boolean) = syncDelegate.setExcludeHack(viewModelScope, exclude)
    fun setExcludeUnofficial(exclude: Boolean) =
        syncDelegate.setExcludeUnofficial(viewModelScope, exclude)
    fun setDeleteOrphans(delete: Boolean) = syncDelegate.setDeleteOrphans(viewModelScope, delete)

    fun toggleSyncScreenshots() = routeToggleSyncScreenshots(this)
    fun toggleUploadScreenshots() = routeToggleUploadScreenshots(this)
    fun setNotOnDeviceAction(action: com.nendo.argosy.data.preferences.NotOnDeviceAction) =
        routeSetNotOnDeviceAction(this, action)
    fun toggleBoxArtCache() = routeToggleBoxArtCache(this)
    fun setDownloadCategoryDefault(categoryKey: String, include: Boolean) =
        syncDelegate.setDownloadCategoryDefault(viewModelScope, categoryKey, include)

    fun openPlatformDownloadDefaults(platformSlug: String) {
        _uiState.update {
            it.copy(platformDetail = it.platformDetail.copy(
                showDownloadDefaults = true,
                downloadDefaultsFocusIndex = 0,
                downloadDefaultsSlug = platformSlug
            ))
        }
    }

    fun dismissPlatformDownloadDefaults() {
        _uiState.update {
            it.copy(platformDetail = it.platformDetail.copy(showDownloadDefaults = false))
        }
    }

    fun movePlatformDownloadDefaultsFocus(delta: Int) {
        _uiState.update { st ->
            val maxIndex = com.nendo.argosy.data.preferences.DownloadDefaults.CONFIGURABLE_KEYS.size
            val newIndex = com.nendo.argosy.ui.input.InputDispatcher.computeWrappedIndex(
                st.platformDetail.downloadDefaultsFocusIndex, delta, maxIndex, st.controls.menuWrapMode
            )
            st.copy(platformDetail = st.platformDetail.copy(downloadDefaultsFocusIndex = newIndex))
        }
    }

    fun setPlatformDownloadDefault(categoryKey: String, include: Boolean) {
        val slug = _uiState.value.platformDetail.downloadDefaultsSlug ?: return
        _uiState.update { st ->
            val overrides = st.platformDetail.downloadOverrides + (categoryKey to include)
            st.copy(platformDetail = st.platformDetail.copy(downloadOverrides = overrides))
        }
        viewModelScope.launch {
            syncPreferences.setDownloadCategoryPlatformOverride(slug, categoryKey, include)
        }
    }

    fun setFocusedPlatformDownloadDefault(include: Boolean) {
        val keys = com.nendo.argosy.data.preferences.DownloadDefaults.CONFIGURABLE_KEYS
        val key = keys.getOrNull(_uiState.value.platformDetail.downloadDefaultsFocusIndex) ?: return
        setPlatformDownloadDefault(key, include)
    }

    fun activatePlatformDownloadDefaultsRow() {
        val detail = _uiState.value.platformDetail
        val keys = com.nendo.argosy.data.preferences.DownloadDefaults.CONFIGURABLE_KEYS
        val idx = detail.downloadDefaultsFocusIndex
        if (idx < keys.size) {
            val key = keys[idx]
            val effective = detail.downloadOverrides[key]
                ?: detail.globalDownloadDefaults[key]
                ?: (com.nendo.argosy.data.preferences.DownloadDefaults.FACTORY[key] ?: false)
            setPlatformDownloadDefault(key, !effective)
        } else {
            resetPlatformDownloadDefaults()
        }
    }

    fun resetPlatformDownloadDefaults() {
        val detail = _uiState.value.platformDetail
        val slug = detail.downloadDefaultsSlug ?: return
        val keys = detail.downloadOverrides.keys.toList()
        _uiState.update { st ->
            st.copy(platformDetail = st.platformDetail.copy(downloadOverrides = emptyMap()))
        }
        viewModelScope.launch {
            keys.forEach { syncPreferences.setDownloadCategoryPlatformOverride(slug, it, null) }
        }
    }

    fun enableSaveSync() = syncDelegate.enableSaveSync(viewModelScope)
    fun toggleSaveSync() = syncDelegate.toggleSaveSync(viewModelScope)
    fun toggleSecureSaves() = syncDelegate.toggleSecureSaves(viewModelScope)
    fun confirmDisableSecureSaves() = syncDelegate.confirmDisableSecureSaves(viewModelScope)
    fun cancelDisableSecureSaves() = syncDelegate.cancelDisableSecureSaves()
    fun cycleSaveCacheLimit(direction: Int = 1) = syncDelegate.cycleSaveCacheLimit(viewModelScope, direction)
    fun setSaveCacheLimit(limit: Int) = syncDelegate.setSaveCacheLimit(viewModelScope, limit)

    fun onStoragePermissionResult(granted: Boolean) = routeOnStoragePermissionResult(this, granted)

    fun runSaveSyncNow() = syncDelegate.runSaveSyncNow(viewModelScope)

    fun requestResetSaveCache() = syncDelegate.requestResetSaveCache(viewModelScope)
    fun confirmResetSaveCache() = syncDelegate.confirmResetSaveCache(viewModelScope)
    fun cancelResetSaveCache() = syncDelegate.cancelResetSaveCache()

    fun requestClearPathCache() = syncDelegate.requestClearPathCache(viewModelScope)
    fun confirmClearPathCache() = syncDelegate.confirmClearPathCache(viewModelScope)
    fun cancelClearPathCache() = syncDelegate.cancelClearPathCache()

    fun requestSyncSaves() = syncDelegate.requestSyncSaves()
    fun confirmSyncSaves() = syncDelegate.confirmSyncSaves(viewModelScope)
    fun cancelSyncSaves() {
        purgeAfterSync = null
        syncDelegate.cancelSyncSaves()
    }

    private var purgeAfterSync: Long? = null

    fun syncBeforePurge() {
        purgeAfterSync = uiState.value.storage.showPurgePlatformConfirm
        storageDelegate.cancelPurgePlatform()
        syncDelegate.requestSyncSaves()
    }

    private fun reofferPurgeAfterSync() {
        viewModelScope.launch {
            var sawSync = false
            uiState.map { it.syncSettings.isSyncing }.distinctUntilChanged().collect { syncing ->
                if (syncing) {
                    sawSync = true
                } else if (sawSync) {
                    sawSync = false
                    purgeAfterSync?.let { platformId ->
                        purgeAfterSync = null
                        requestPurgePlatform(platformId)
                    }
                }
            }
        }
    }
    fun moveSyncConfirmFocus(delta: Int) = syncDelegate.moveSyncConfirmFocus(delta)

    fun openImageCachePicker() = syncDelegate.openImageCachePicker(viewModelScope)
    fun moveImageCacheActionFocus(delta: Int) = syncDelegate.moveImageCacheActionFocus(delta)
    fun setImageCachePath(path: String) = syncDelegate.onImageCachePathSelected(viewModelScope, path)
    fun resetImageCacheToDefault() = syncDelegate.resetImageCacheToDefault(viewModelScope)

    fun validateImageCache() = routeValidateImageCache(this)
    fun validateDownloads() = routeValidateDownloads(this)

    fun toggleWeeklyIntegrityCheck(enabled: Boolean) =
        storageDelegate.toggleWeeklyIntegrityCheck(viewModelScope, enabled)

    fun cycleMaxConcurrentDownloads() = storageDelegate.cycleMaxConcurrentDownloads(viewModelScope)

    fun adjustMaxConcurrentDownloads(delta: Int) = routeAdjustMaxConcurrentDownloads(this, delta)

    fun cycleInstantDownloadThreshold(direction: Int = 1) = storageDelegate.cycleInstantDownloadThreshold(viewModelScope, direction)

    fun toggleAllowRemoteInstalls() = storageDelegate.toggleAllowRemoteInstalls(viewModelScope)

    fun toggleAutoStartDownloads() = storageDelegate.toggleAutoStartDownloads(viewModelScope)

    fun toggleStageDownloadsInternally() = storageDelegate.toggleStageDownloadsInternally(viewModelScope)
    fun toggleFolderNameFromRom() = storageDelegate.toggleFolderNameFromRom(viewModelScope)
    fun togglePlatformFoldersFromServer() = storageDelegate.togglePlatformFoldersFromServer(viewModelScope)
    fun confirmPlatformFolderNames() = storageDelegate.confirmPlatformFolderNames(viewModelScope)
    fun cancelPlatformFolderNames() = storageDelegate.cancelPlatformFolderNames()

    fun toggleScreenDimmer() = storageDelegate.toggleScreenDimmer(viewModelScope)
    fun cycleScreenDimmerTimeout() = storageDelegate.cycleScreenDimmerTimeout(viewModelScope)

    fun adjustScreenDimmerTimeout(delta: Int) = routeAdjustScreenDimmerTimeout(this, delta)

    fun cycleScreenDimmerLevel() = storageDelegate.cycleScreenDimmerLevel(viewModelScope)

    fun adjustScreenDimmerLevel(delta: Int) = routeAdjustScreenDimmerLevel(this, delta)

    fun openFolderPicker() = storageDelegate.openFolderPicker()
    fun clearFolderPickerFlag() = storageDelegate.clearFolderPickerFlag()
    fun setStoragePath(uriString: String) = storageDelegate.setStoragePath(viewModelScope, uriString)
    fun confirmMigration() = storageDelegate.confirmMigration(viewModelScope)
    fun cancelMigration() = storageDelegate.cancelMigration()
    fun skipMigration() = storageDelegate.skipMigration(viewModelScope)
    fun confirmBuiltinPathMigration() = routeConfirmBuiltinPathMigration(this)
    fun cancelBuiltinPathMigration() = routeCancelBuiltinPathMigration(this)
    fun skipBuiltinPathMigration() = routeSkipBuiltinPathMigration(this)
    fun togglePlatformSync(platformId: Long, enabled: Boolean) {
        storageDelegate.togglePlatformSync(viewModelScope, platformId, enabled)
        _uiState.update { state ->
            state.copy(
                emulators = state.emulators.copy(
                    platforms = state.emulators.platforms.map { cfg ->
                        if (cfg.platform.id == platformId) {
                            cfg.copy(platform = cfg.platform.copy(syncEnabled = enabled))
                        } else {
                            cfg
                        }
                    }
                )
            )
        }
    }

    fun togglePlatformDecompressNsw(platformId: Long, enabled: Boolean) {
        storageDelegate.togglePlatformDecompressNsw(viewModelScope, platformId, enabled)
    }

    fun togglePlatformCombineContent(platformId: Long, enabled: Boolean) {
        storageDelegate.togglePlatformCombineContent(viewModelScope, platformId, enabled)
        if (!enabled) offerCombineRestore(platformId)
        _uiState.update { state ->
            state.copy(
                emulators = state.emulators.copy(
                    platforms = state.emulators.platforms.map { cfg ->
                        if (cfg.platform.id == platformId) {
                            cfg.copy(platform = cfg.platform.copy(combineContent = enabled))
                        } else {
                            cfg
                        }
                    }
                )
            )
        }
    }

    fun togglePlatformSkipFullSync(platformId: Long, skip: Boolean) {
        storageDelegate.togglePlatformSkipFullSync(viewModelScope, platformId, skip)
        _uiState.update { state ->
            state.copy(
                emulators = state.emulators.copy(
                    platforms = state.emulators.platforms.map { cfg ->
                        if (cfg.platform.id == platformId) {
                            cfg.copy(platform = cfg.platform.copy(skipFullSync = skip))
                        } else {
                            cfg
                        }
                    }
                )
            )
        }
    }

    /**
     * Turning Combine Content off stops enforcing the flat layout but never moves anything on its
     * own, so the games it is still holding flat are offered back to their own folders here. Games
     * with no updates or DLC of their own have nothing to gain from a folder and are not counted.
     */
    private fun offerCombineRestore(platformId: Long) {
        viewModelScope.launch {
            val platformDir = gameRepository.getDownloadDirForPlatformId(platformId) ?: return@launch
            val holding = extContentOrganizer.gamesHoldingCombinedLayout(platformId, platformDir)
            if (holding.isEmpty()) return@launch
            _uiState.update {
                it.copy(platformDetail = it.platformDetail.copy(combineRestoreCount = holding.size))
            }
        }
    }

    fun dismissCombineRestore() {
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(combineRestoreCount = 0)) }
    }

    fun confirmCombineRestore(platformId: Long) {
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(combineRestoreCount = 0)) }
        viewModelScope.launch {
            val platformDir = gameRepository.getDownloadDirForPlatformId(platformId) ?: return@launch
            val holding = extContentOrganizer.gamesHoldingCombinedLayout(platformId, platformDir)
            val restored = holding.count { extContentOrganizer.restoreFromCombinedLayout(it, platformDir) > 0 }
            notificationManager.show(
                title = NotificationText.Res(
                    if (restored > 0) {
                        R.string.settings_shell_vm_folders_restored_title
                    } else {
                        R.string.settings_shell_vm_nothing_moved_title
                    }
                ),
                subtitle = if (restored > 0) {
                    NotificationText.Plural(
                        R.plurals.settings_shell_vm_games_moved_back, restored, listOf(restored)
                    )
                } else {
                    NotificationText.Res(R.string.settings_shell_vm_no_games_moved_back)
                },
                type = if (restored > 0) {
                    com.nendo.argosy.core.notification.NotificationType.SUCCESS
                } else {
                    com.nendo.argosy.core.notification.NotificationType.WARNING
                },
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
        }
    }

    fun focusIndexForPlatform(platformId: Long?): Int {
        val focusable = com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem
            .buildItems(_uiState.value.emulators.platforms)
            .filter { it.isFocusable }
        return focusable.indexOfFirst {
            it is com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem.PlatformItem &&
                it.config.platform.id == platformId
        }.coerceAtLeast(0)
    }

    fun platformArrayIndexAtFocus(focusedIndex: Int): Int? {
        val item = com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem
            .buildItems(_uiState.value.emulators.platforms)
            .filter { it.isFocusable }
            .getOrNull(focusedIndex)
        return (item as? com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem.PlatformItem)?.index
    }
    fun enablePlatformAndReload(platformId: Long) {
        storageDelegate.togglePlatformSync(viewModelScope, platformId, true)
        viewModelScope.launch {
            kotlinx.coroutines.delay(100)
            loadSettings()
        }
    }
    fun openPlatformFolderPicker(platformId: Long) = storageDelegate.openPlatformFolderPicker(viewModelScope, platformId)
    fun openPeanutsBuildFolderPicker() = storageDelegate.openPeanutsBuildFolderPicker(viewModelScope)
    fun setPeanutsBuildPath(path: String) = storageDelegate.setPeanutsBuildPath(viewModelScope, path)
    fun clearPeanutsBuildPath() = storageDelegate.setPeanutsBuildPath(viewModelScope, null)
    fun setPlatformPath(platformId: Long, path: String) =
        storageDelegate.setPlatformPath(viewModelScope, platformId, path)
    fun resetPlatformToGlobal(platformId: Long) = storageDelegate.resetPlatformToGlobal(viewModelScope, platformId)
    fun syncPlatform(platformId: Long, platformName: String) = storageDelegate.syncPlatform(viewModelScope, platformId, platformName)
    fun openPlatformSavePathPicker(platformId: Long) = storageDelegate.emitSavePathPicker(viewModelScope, platformId)

    fun setPlatformSavePath(platformId: Long, basePath: String) = routeSetPlatformSavePath(this, platformId, basePath)
    fun resetPlatformSavePath(platformId: Long) = routeResetPlatformSavePath(this, platformId)
    fun setPlatformStatePath(platformId: Long, basePath: String) = routeSetPlatformStatePath(this, platformId, basePath)
    fun resetPlatformStatePath(platformId: Long) = routeResetPlatformStatePath(this, platformId)

    fun togglePlatformsExpanded() = storageDelegate.togglePlatformsExpanded()

    fun jumpToNextSection(sections: List<com.nendo.argosy.ui.components.ListSection>): Boolean =
        routeJumpToNextSection(this, sections)
    fun jumpToPrevSection(sections: List<com.nendo.argosy.ui.components.ListSection>): Boolean =
        routeJumpToPrevSection(this, sections)

    fun requestPurgePlatform(platformId: Long) = storageDelegate.requestPurgePlatform(viewModelScope, platformId)
    fun confirmPurgePlatform() = storageDelegate.confirmPurgePlatform(viewModelScope)
    fun cancelPurgePlatform() = storageDelegate.cancelPurgePlatform()
    fun requestPurgeAll() = storageDelegate.requestPurgeAll(viewModelScope)
    fun confirmPurgeAll() = storageDelegate.confirmPurgeAll(viewModelScope)
    fun cancelPurgeAll() = storageDelegate.cancelPurgeAll()
    fun requestHardReset() = storageDelegate.requestHardReset(viewModelScope)
    fun cancelHardReset() = storageDelegate.cancelHardReset()
    fun hardResetHoldStarted() = hapticManager.vibrate(HapticPattern.SELECTION)
    fun confirmHardReset() {
        hapticManager.vibrate(HapticPattern.ERROR)
        storageDelegate.confirmHardReset(viewModelScope)
    }
    fun confirmPlatformMigration() = storageDelegate.confirmPlatformMigration(viewModelScope)
    fun cancelPlatformMigration() = storageDelegate.cancelPlatformMigration()
    fun skipPlatformMigration() = storageDelegate.skipPlatformMigration(viewModelScope)
    fun openPlatformSettingsModal(platformId: Long) = storageDelegate.openPlatformSettingsModal(platformId)
    fun closePlatformSettingsModal() = storageDelegate.closePlatformSettingsModal()
    fun movePlatformSettingsFocus(delta: Int) = storageDelegate.movePlatformSettingsFocus(delta)
    fun movePlatformSettingsButtonFocus(delta: Int) = storageDelegate.movePlatformSettingsButtonFocus(delta)
    fun selectPlatformSettingsOption() = storageDelegate.selectPlatformSettingsOption(viewModelScope)

    fun openLogFolderPicker() = routeOpenLogFolderPicker(this)
    fun setFileLoggingPath(path: String) = routeSetFileLoggingPath(this, path)
    fun toggleFileLogging(enabled: Boolean) = routeToggleFileLogging(this, enabled)
    fun setFileLogLevel(level: LogLevel) = routeSetFileLogLevel(this, level)    fun setSaveDebugLoggingEnabled(enabled: Boolean) = routeSetSaveDebugLoggingEnabled(this, enabled)

    fun setPlatformEmulator(platformId: Long, platformSlug: String, emulator: InstalledEmulator?) =
        routeSetPlatformEmulator(this, platformId, platformSlug, emulator)

    fun setRomStoragePath(path: String) = storageDelegate.setRomStoragePath(viewModelScope, path)

    fun syncRomm() = routeSyncRomm(this)

    fun checkForUpdates() = routeCheckForUpdates(this)

    fun runSetupAgain() {
        aboutTools.prepareSetupRerun()
        _navigationEvents.tryEmit(NavigationEvent(com.nendo.argosy.ui.navigation.Screen.FirstRun.route))
    }
    fun runUpdateAction(action: AboutUpdateAction) = routeUpdateAction(this, action)
    fun moveUpdateActionFocus(delta: Int) = routeMoveUpdateActionFocus(this, delta)
    fun openChangelog() = routeOpenChangelog(this)
    fun closeChangelog() = routeCloseChangelog(this)
    fun loadChangelogPage() = routeLoadChangelogPage(this)

    fun exportSettings() = routeExportSettings(this)
    fun requestImportSettings() = routeRequestImportSettings(this)
    fun confirmImportSettings() = routeConfirmImportSettings(this)
    fun cancelImportSettings() = routeCancelImportSettings(this)
    fun importSettingsFrom(path: String) = routeImportSettingsFrom(this, path)

    fun applyRootScript(script: com.nendo.argosy.data.model.RootScript) {
        if (_uiState.value.rootScriptDialog is RootScriptDialogState.Running) return
        if (script.asksForBackup) {
            backUpBeforeRootScript(script)
            return
        }
        runRootScript(script)
    }

    private fun backUpBeforeRootScript(script: com.nendo.argosy.data.model.RootScript) {
        if (_uiState.value.rootScriptDialog != null) return
        _uiState.update { it.copy(rootScriptDialog = RootScriptDialogState.Running(script)) }
        viewModelScope.launch {
            when (val result = settingsBackupRepository.exportToFile()) {
                is SettingsExportResult.Success -> _uiState.update {
                    it.copy(rootScriptDialog = RootScriptDialogState.ConfirmBackup(script, result.path))
                }
                is SettingsExportResult.Error -> {
                    _uiState.update { it.copy(rootScriptDialog = null) }
                    notificationManager.showError(NotificationText.Raw(result.message))
                }
            }
        }
    }

    fun confirmRootScriptBackup() {
        val dialog = _uiState.value.rootScriptDialog as? RootScriptDialogState.ConfirmBackup ?: return
        runRootScript(dialog.script)
    }

    private fun runRootScript(script: com.nendo.argosy.data.model.RootScript) {
        _uiState.update { it.copy(rootScriptDialog = RootScriptDialogState.Running(script)) }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { finishRootScript(script) }
    }

    private fun finishRootScript(script: com.nendo.argosy.data.model.RootScript) {
        val runner = com.nendo.argosy.util.RootScriptRunner
        val result = if (runner.canRunDirectly) runner.run(context, script) else runner.write(context, script)
        _uiState.update { it.copy(rootScriptDialog = RootScriptDialogState.Finished(result)) }
    }

    fun moveRootScriptFocus(direction: Int) {
        _uiState.update { state ->
            val moved = when (val dialog = state.rootScriptDialog) {
                is RootScriptDialogState.ConfirmBackup ->
                    dialog.copy(focusIndex = (dialog.focusIndex + direction).coerceIn(
                        RootScriptDialogState.ConfirmBackup.CANCEL_FOCUS,
                        RootScriptDialogState.ConfirmBackup.CONTINUE_FOCUS
                    ))
                is RootScriptDialogState.Finished ->
                    if (dialog.offersReboot) dialog.copy(focusIndex = (dialog.focusIndex + direction).coerceIn(0, 1)) else dialog
                else -> dialog
            }
            state.copy(rootScriptDialog = moved)
        }
    }

    fun rebootAfterRootScript() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { com.nendo.argosy.util.RootScriptRunner.reboot() }
    }

    /**
     * Relaunches the app through a fresh task so the process is replaced rather than resumed. As a
     * home launcher Argosy is otherwise awkward to restart by hand.
     */
    fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            ?: return
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    fun dismissRootScriptDialog() {
        if (_uiState.value.rootScriptDialog is RootScriptDialogState.Running) return
        _uiState.update { it.copy(rootScriptDialog = null) }
    }

    fun startRommConfig() = routeStartRommConfig(this)
    fun cancelRommConfig() = routeCancelRommConfig(this)

    fun setRommConfigUrl(url: String) = serverDelegate.setRommConfigUrl(url)
    fun setRommAddressText(row: Int, text: String) = serverDelegate.setAddressText(row, text)
    fun openRommAddressMenu(row: Int) = serverDelegate.openAddressMenu(row)
    fun moveRommAddressMenuFocus(delta: Int) = serverDelegate.moveAddressMenuFocus(delta)
    fun closeRommAddressMenu() = serverDelegate.closeAddressMenu()
    fun selectRommAddressAction(index: Int? = null) = serverDelegate.selectAddressAction(viewModelScope, index)
    fun addRommAddress() = serverDelegate.addAddress()
    fun closeRommAddressEditor() = serverDelegate.closeAddressEditor()
    fun moveRommAddressEditorRow(row: TextEntryRow) = serverDelegate.moveAddressEditorRow(row)
    fun moveRommAddressEditorButton(delta: Int) = serverDelegate.moveAddressEditorButton(delta)
    fun confirmRommAddressEditor() = serverDelegate.confirmAddressEditor(viewModelScope)
    fun saveRommAddress(row: Int) = serverDelegate.saveAddress(viewModelScope, row)
    fun moveRommAddressVerifyFocus(delta: Int) = serverDelegate.moveAddressVerifyFocus(delta)
    fun keepUnverifiedRommAddress() = serverDelegate.keepUnverifiedAddress(viewModelScope)
    fun cancelUnverifiedRommAddress() = serverDelegate.cancelUnverifiedAddress()
    fun commitRommUrl() = serverDelegate.commitRommUrl(viewModelScope)
    fun setRommConfigPairingCode(code: String) = serverDelegate.setRommConfigPairingCode(code)
    fun setRommAuthMethod(method: RomMAuthMethod) = serverDelegate.setRommAuthMethod(method)
    fun requestCertificatePicker() {
        viewModelScope.launch { _openCertificatePickerEvent.emit(Unit) }
    }

    fun importCertificate(path: String) = serverDelegate.importCertificate(viewModelScope, path)

    val openClientCertPickerEvent: SharedFlow<Unit> = clientCertDelegate.openFilePickerEvent
    fun openClientCertManager(target: ClientCertTarget) =
        clientCertDelegate.openManager(target)
    fun closeClientCertManager() = clientCertDelegate.closeManager()
    fun moveClientCertManagerFocus(delta: Int) = clientCertDelegate.moveManagerFocus(delta)
    fun selectClientCertAction(index: Int? = null) = clientCertDelegate.selectManagerAction(viewModelScope, index)
    fun onClientCertFilePicked(path: String) = clientCertDelegate.onFilePicked(path)
    fun setClientCertPassword(draft: String) = clientCertDelegate.setPasswordDraft(draft)
    fun moveClientCertPasswordRow(row: TextEntryRow) = clientCertDelegate.movePasswordRow(row)
    fun moveClientCertPasswordButton(delta: Int) = clientCertDelegate.movePasswordButton(delta)
    fun confirmClientCertPassword() = clientCertDelegate.confirmPasswordEntry(viewModelScope)
    fun submitClientCertPassword() = clientCertDelegate.submitPassword(viewModelScope)
    fun closeClientCertPassword() = clientCertDelegate.closePasswordEntry()
    fun setFocusedClientCertToggle(enabled: Boolean) =
        clientCertDelegate.setFocusedToggle(viewModelScope, enabled)
    fun confirmClientCertRemoval() = clientCertDelegate.confirmRemoval(viewModelScope)
    fun cancelClientCertRemoval() = clientCertDelegate.cancelRemoval()

    fun clearRommFocusField() = serverDelegate.clearRommFocusField()

    fun requestRommSignOut() =
        serverDelegate.requestRommSignOut(viewModelScope) { syncDelegate.pendingUploadCount() }
    fun cancelRommSignOut() = serverDelegate.cancelRommSignOut()
    fun confirmRommSignOut() = serverDelegate.confirmRommSignOut(viewModelScope) { loadSettings() }
    fun dismissRommSignOutBlocked() = serverDelegate.dismissRommSignOutBlocked()
    fun forceRommSignOut() =
        serverDelegate.confirmRommSignOut(viewModelScope, discardUnflushed = true) { loadSettings() }

    fun connectToRomm() = routeConnectToRomm(this)
    fun showRALoginForm() = routeShowRALoginForm(this)
    fun hideRALoginForm() = routeHideRALoginForm(this)

    fun setRALoginUsername(username: String) = raDelegate.setLoginUsername(username)
    fun setRALoginPassword(password: String) = raDelegate.setLoginPassword(password)
    fun clearRAFocusField() = raDelegate.clearFocusField()

    fun loginToRA() = routeLoginToRA(this)
    fun logoutFromRA() = routeLogoutFromRA(this)
    fun pushRACredentialsToRetroArch() = raDelegate.pushToRetroArch(viewModelScope) { count ->
        when {
            count > 0 -> notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_pushed_to_retroarch_title),
                subtitle = NotificationText.Plural(
                    R.plurals.settings_shell_vm_retroarch_configs_updated, count, listOf(count)
                ),
                type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
            count == 0 -> notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_retroarch_not_found_title),
                subtitle = NotificationText.Res(R.string.settings_shell_vm_retroarch_not_found_subtitle),
                type = com.nendo.argosy.core.notification.NotificationType.ERROR,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
            else -> notificationManager.show(
                title = NotificationText.Res(R.string.settings_shell_vm_not_signed_in_title),
                subtitle = NotificationText.Res(R.string.settings_shell_vm_not_signed_in_subtitle),
                type = com.nendo.argosy.core.notification.NotificationType.ERROR,
                duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
            )
        }
    }
    fun openRAWebApiKeyEditor() = raDelegate.openWebApiKeyEditor()
    fun closeRAWebApiKeyEditor() = raDelegate.closeWebApiKeyEditor()
    fun setRAWebApiKeyDraft(text: String) = raDelegate.setWebApiKeyDraft(text)
    fun moveRAWebApiKeyRow(row: TextEntryRow) = raDelegate.moveWebApiKeyRow(row)
    fun moveRAWebApiKeyButton(delta: Int) = raDelegate.moveWebApiKeyButton(delta)
    fun confirmRAWebApiKeyEditor() =
        raDelegate.confirmWebApiKeyEditor(viewModelScope, ::notifyRAWebApiKeySaved, ::notifyRAWebApiKeyCleared)
    fun runRAWebApiKeyAction(action: RAWebApiKeyAction) =
        raDelegate.runWebApiKeyAction(viewModelScope, action, ::notifyRAWebApiKeySaved, ::notifyRAWebApiKeyCleared)

    private fun notifyRAWebApiKeySaved() {
        notificationManager.show(
            title = NotificationText.Res(R.string.settings_ra_web_api_key_saved_title),
            subtitle = NotificationText.Res(R.string.settings_ra_web_api_key_saved_subtitle),
            type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
            duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
        )
    }

    private fun notifyRAWebApiKeyCleared() {
        notificationManager.show(
            title = NotificationText.Res(R.string.settings_ra_web_api_key_cleared_title),
            subtitle = NotificationText.Res(R.string.settings_ra_web_api_key_cleared_subtitle),
            type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
            duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
        )
    }

    fun setRAProxyEnabled(enabled: Boolean) = routeSetRAProxyEnabled(this, enabled)
    fun setRAProxyAddress(address: String) = raDelegate.setProxyAddress(viewModelScope, address)

    fun openIgdbEditor(field: IgdbCredentialField) = metadataProvidersDelegate.openEditor(field)
    fun closeIgdbEditor() = metadataProvidersDelegate.closeEditor()
    fun setIgdbDraft(text: String) = metadataProvidersDelegate.setDraft(text)
    fun moveIgdbEditorRow(row: TextEntryRow) = metadataProvidersDelegate.moveEditorRow(row)
    fun moveIgdbEditorButton(delta: Int) = metadataProvidersDelegate.moveEditorButton(delta)
    fun confirmIgdbEditor() = metadataProvidersDelegate.confirmEditor(viewModelScope)
    fun runIgdbEditorAction(action: IgdbEditorAction) = metadataProvidersDelegate.runEditorAction(viewModelScope, action)
    fun verifyIgdbCredentials() = metadataProvidersDelegate.verifyStored(viewModelScope)
    fun setHasheousEnabled(enabled: Boolean) = metadataProvidersDelegate.setHasheousEnabled(viewModelScope, enabled)
    fun setLibretroThumbnailsEnabled(enabled: Boolean) =
        metadataProvidersDelegate.setLibretroThumbnailsEnabled(viewModelScope, enabled)
    fun refreshLocalMetadata() = metadataProvidersDelegate.refresh()
    fun openScanChooser() = metadataProvidersDelegate.openScanChooser()
    fun closeScanChooser() = metadataProvidersDelegate.closeScanChooser()
    fun moveScanChooser(delta: Int) = metadataProvidersDelegate.moveScanChooser(delta)
    fun confirmScanChooser() = metadataProvidersDelegate.confirmScanChooser()
    fun chooseScanMode(mode: com.nendo.argosy.data.metadata.LocalRescanMode) =
        metadataProvidersDelegate.chooseScanMode(mode)

    fun findAllMissingRoms() = missingRomsDelegate.findAll()
    fun requestDeleteAllMissingRoms() = missingRomsDelegate.requestDeleteAll()
    fun openMissingRomActions(gameId: Long) = missingRomsDelegate.openActions(gameId)
    fun closeMissingRomActions() = missingRomsDelegate.closeActions()
    fun moveMissingRomActions(delta: Int) = missingRomsDelegate.moveActions(delta)
    fun confirmMissingRomActions() = missingRomsDelegate.confirmActions()
    fun runMissingRomAction(action: com.nendo.argosy.ui.screens.settings.MissingRomAction) =
        missingRomsDelegate.runAction(action)
    fun confirmDeleteMissingRoms() = missingRomsDelegate.confirmDelete(viewModelScope)
    fun dismissDeleteMissingRoms() = missingRomsDelegate.dismissDelete()
    fun moveMissingRomChoice(delta: Int) = missingRomsDelegate.moveChoice(delta)
    fun confirmMissingRomChoice() = missingRomsDelegate.confirmChoice()
    fun pickMissingRomChoice(index: Int) = missingRomsDelegate.pickChoice(index)
    fun skipMissingRomChoice() = missingRomsDelegate.skipChoice()

    fun handleConfirm(): InputResult = routeConfirm(this)

    fun downloadAllBios() = biosDelegate.downloadAllBios(viewModelScope)
    fun distributeAllBios() = biosDelegate.distributeAllBios(viewModelScope)

    fun installBiosForPlatform(platformSlug: String, emulatorId: String?) =
        biosDelegate.installBiosForPlatform(viewModelScope, platformSlug, emulatorId)
    fun findLocalBios() = biosDelegate.findLocalBios(viewModelScope)

    fun openBiosFolderPicker() = biosDelegate.openFolderPicker(viewModelScope)
    fun toggleBiosPlatformExpanded(index: Int) = biosDelegate.togglePlatformExpanded(index)
    fun downloadBiosForPlatform(platformSlug: String) =
        biosDelegate.downloadBiosForPlatform(platformSlug, viewModelScope) {
            loadPlatformDetailStats(_uiState.value.platformDetail.platformIndex)
        }
    fun downloadSingleBios(rommId: Long) = biosDelegate.downloadSingleBios(rommId, viewModelScope)
    fun requestPruneBios(firmware: BiosFirmwareItem) = biosDelegate.requestPruneBios(firmware)
    fun dismissPruneBios() = biosDelegate.dismissPruneBios()
    fun confirmPruneBios() = biosDelegate.confirmPruneBios(viewModelScope)
    fun onBiosFolderSelected(path: String) = biosDelegate.onBiosFolderSelected(path, viewModelScope)

    private var pendingBiosCopyPlatformSlug: String? = null
    val hasPendingBiosCopy: Boolean get() = pendingBiosCopyPlatformSlug != null

    internal var shaderChainPersistJob: kotlinx.coroutines.Job? = null

    fun requestRemoveLocalFiles() {
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(showRemoveConfirm = true)) }
    }

    fun dismissRemoveConfirm() {
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(showRemoveConfirm = false)) }
    }

    fun confirmRemoveLocalFiles(platformId: Long) {
        _uiState.update { it.copy(platformDetail = it.platformDetail.copy(showRemoveConfirm = false)) }
        val platformIndex = _uiState.value.platformDetail.platformIndex
        val config = _uiState.value.emulators.platforms.getOrNull(platformIndex) ?: return
        viewModelScope.launch {
            val deleted = gameRepository.deleteLocalFilesForPlatform(platformId)
            if (deleted > 0) {
                notificationManager.show(
                    title = NotificationText.Res(R.string.settings_shell_vm_files_removed_title),
                    subtitle = NotificationText.Plural(
                        R.plurals.settings_shell_vm_files_removed_subtitle,
                        deleted,
                        listOf(deleted, config.platform.name)
                    ),
                    type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                    duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
                )
            }
            loadPlatformDetailStats(platformIndex)
        }
    }

    fun resetPlatformRomPath(platformId: Long) =
        storageDelegate.resetPlatformToGlobal(viewModelScope, platformId)

    fun launchSavePathPicker(platformId: Long) {
        storageDelegate.emitSavePathPicker(viewModelScope, platformId)
    }

    fun launchSavePathPicker(target: EmulatorSavePathTarget) {
        viewModelScope.launch { _launchEmulatorSavePathPicker.emit(target) }
    }

    fun setEmulatorTargetSavePath(target: EmulatorSavePathTarget, basePath: String) =
        routeSetEmulatorTargetSavePath(this, target, basePath)

    fun resetEmulatorTargetSavePath(target: EmulatorSavePathTarget) =
        routeResetEmulatorTargetSavePath(this, target)

    fun launchStatePathPicker(platformId: Long) {
        storageDelegate.emitStatePathPicker(viewModelScope, platformId)
    }

    fun launchBiosCopyPicker(platformSlug: String) {
        pendingBiosCopyPlatformSlug = platformSlug
        _uiState.update { it.copy(launchFolderPicker = true) }
    }

    fun onBiosCopyFolderSelected(path: String) {
        val slug = pendingBiosCopyPlatformSlug ?: return
        pendingBiosCopyPlatformSlug = null
        viewModelScope.launch {
            val copied = biosRepository.copyBiosForPlatformTo(slug, path)
            if (copied > 0) {
                notificationManager.show(
                    title = NotificationText.Res(R.string.settings_shell_vm_bios_copied_title),
                    subtitle = NotificationText.Plural(
                        R.plurals.settings_shell_vm_bios_copied_subtitle, copied, listOf(copied)
                    ),
                    type = com.nendo.argosy.core.notification.NotificationType.SUCCESS,
                    duration = com.nendo.argosy.core.notification.NotificationDuration.MEDIUM
                )
            }
        }
    }

    val launchEmulatorBiosFolderPicker: SharedFlow<EmulatorBiosFolderPick> = biosDelegate.launchEmulatorFolderPicker

    fun openEmulatorBiosFolderPicker(config: PlatformEmulatorConfig) {
        val emulatorId = config.biosEmulatorId ?: return
        val folder = config.biosFolder ?: return
        biosDelegate.openEmulatorFolderPicker(
            viewModelScope,
            EmulatorBiosFolderPick(emulatorId, config.biosEmulatorName ?: emulatorId, folder.path)
        )
    }

    fun setEmulatorBiosFolder(emulatorId: String, path: String?) =
        biosDelegate.setEmulatorFolder(viewModelScope, emulatorId, path) { loadSettings() }

    fun resetEmulatorBiosFolder(config: PlatformEmulatorConfig) {
        val emulatorId = config.biosEmulatorId ?: return
        if (config.biosFolder?.source != com.nendo.argosy.data.emulator.BiosFolderSource.CUSTOM) return
        setEmulatorBiosFolder(emulatorId, null)
    }

    fun openEmulatorBiosFolderEditor(config: PlatformEmulatorConfig) {
        val emulatorId = config.biosEmulatorId ?: return
        val folder = config.biosFolder ?: return
        biosDelegate.openEmulatorFolderEditor(emulatorId, config.biosEmulatorName ?: emulatorId, folder.path)
    }

    fun closeEmulatorBiosFolderEditor() = biosDelegate.closeEmulatorFolderEditor()
    fun setEmulatorBiosFolderText(text: String) = biosDelegate.setEmulatorFolderEditorText(text)
    fun moveEmulatorBiosFolderEditorRow(row: TextEntryRow) = biosDelegate.moveEmulatorFolderEditorRow(row)
    fun moveEmulatorBiosFolderEditorButton(delta: Int) = biosDelegate.moveEmulatorFolderEditorButton(delta)
    fun confirmEmulatorBiosFolderEditor() = biosDelegate.confirmEmulatorFolderEditor(viewModelScope) { loadSettings() }
    fun submitEmulatorBiosFolderEditor() = biosDelegate.submitEmulatorFolderEditor(viewModelScope) { loadSettings() }

    fun resetBiosToDefault() = biosDelegate.resetBiosToDefault(viewModelScope)
    fun moveBiosActionFocus(delta: Int) = biosDelegate.moveActionFocus(delta)

    fun moveBiosPathActionFocus(delta: Int): Boolean = routeMoveBiosPathActionFocus(this, delta)

    fun resetBiosPathActionFocus() = biosDelegate.resetBiosPathActionFocus()

    fun moveBiosPlatformSubFocus(delta: Int): Boolean = routeMoveBiosPlatformSubFocus(this, delta)

    fun resetBiosPlatformSubFocus() = biosDelegate.resetPlatformSubFocus()
    fun dismissDistributeResultModal() = biosDelegate.dismissDistributeResultModal()

    fun dismissDownloadFailureModal() = biosDelegate.dismissDownloadFailureModal()
    fun installGpuDriver() = biosDelegate.installGpuDriver(viewModelScope)
    fun openGpuDriverFilePicker() = biosDelegate.openGpuDriverFilePicker(viewModelScope)
    fun installGpuDriverFromFile(filePath: String) = biosDelegate.installGpuDriverFromFile(filePath, viewModelScope)
    fun dismissGpuDriverPrompt() = biosDelegate.dismissGpuDriverPrompt()
    fun moveGpuDriverPromptFocus(delta: Int) = biosDelegate.moveGpuDriverPromptFocus(delta)

    override fun onCleared() {
        super.onCleared()
        shaderChainManager.destroy()
    }

    fun createInputHandler(onBack: () -> Unit): InputHandler =
        SettingsInputHandler(this, onBack)

    // --- Social ---

    private fun observeSocialConnectionState() {
        socialRepository.connectionState.onEach { state ->
            when (state) {
                is SocialConnectionState.Disconnected -> {
                    val sync = syncPreferences.preferences.first()
                    if (sync.socialSessionToken != null) {
                        _uiState.update { it.copy(social = it.social.copy(
                            authStatus = SocialAuthStatus.CONNECTING
                        )) }
                    } else {
                        _uiState.update { it.copy(social = SocialState(
                            authStatus = SocialAuthStatus.NOT_LINKED
                        )) }
                    }
                }
                is SocialConnectionState.Connecting -> {
                    _uiState.update { it.copy(social = it.social.copy(
                        authStatus = SocialAuthStatus.CONNECTING
                    )) }
                }
                is SocialConnectionState.Connected -> {
                    val sync = syncPreferences.preferences.first()
                    _uiState.update { it.copy(social = SocialState(
                        authStatus = SocialAuthStatus.CONNECTED,
                        username = state.user.username,
                        displayName = state.user.displayName,
                        avatarColor = state.user.avatarColor,
                        avatarDoodle = sync.socialAvatarDoodle,
                        avatarUseDoodle = sync.socialAvatarUseDoodle,
                        onlineStatusEnabled = sync.socialOnlineStatusEnabled,
                        showNowPlaying = sync.socialShowNowPlaying,
                        notifyFriendOnline = sync.socialNotifyFriendOnline,
                        notifyFriendPlaying = sync.socialNotifyFriendPlaying,
                        suppressNotificationsInGame = sync.socialSuppressNotificationsInGame,
                        discordLinked = socialRepository.discordLinked.value,
                        discordUsername = socialRepository.discordUsername.value,
                        discordRichPresenceEnabled = sync.discordRichPresenceEnabled,
                        discordPresenceState = discordPresenceManager.state.value,
                        quayPassEnabled = sync.quayPassEnabled
                    )) }
                }
                is SocialConnectionState.AwaitingAuth -> {
                    _uiState.update { it.copy(social = it.social.copy(
                        authStatus = SocialAuthStatus.AWAITING_AUTH,
                        qrUrl = state.qrUrl,
                        loginCode = state.loginCode
                    )) }
                }
                is SocialConnectionState.Failed -> {
                    _uiState.update { it.copy(social = it.social.copy(
                        authStatus = SocialAuthStatus.ERROR,
                        errorMessage = state.reason
                    )) }
                }
            }
        }.launchIn(viewModelScope)

        socialRepository.discordLinked.onEach { linked ->
            _uiState.update { it.copy(social = it.social.copy(
                discordLinked = linked,
                discordUsername = socialRepository.discordUsername.value
            )) }
        }.launchIn(viewModelScope)

        discordPresenceManager.state.onEach { presenceState ->
            _uiState.update { it.copy(social = it.social.copy(
                discordPresenceState = presenceState
            )) }
        }.launchIn(viewModelScope)

        syncPreferences.preferences
            .map { it.quayPassEnabled }
            .distinctUntilChanged()
            .onEach { enabled ->
                _uiState.update { it.copy(social = it.social.copy(
                    quayPassEnabled = enabled
                )) }
            }
            .launchIn(viewModelScope)
    }

    internal fun handleSocialConfirm(state: SettingsUiState): InputResult {
        return when (state.social.authStatus) {
            SocialAuthStatus.NOT_LINKED -> {
                startSocialAuth()
                InputResult.HANDLED
            }
            SocialAuthStatus.AWAITING_AUTH -> {
                cancelSocialAuth()
                InputResult.HANDLED
            }
            SocialAuthStatus.CONNECTED -> {
                val layoutState = com.nendo.argosy.ui.screens.settings.sections.SocialLayoutState(
                    isConnected = true,
                    hasAvatarDoodle = state.social.avatarDoodle != null
                )
                when (com.nendo.argosy.ui.screens.settings.sections.socialItemAtFocusIndex(state.focusedIndex, layoutState)) {
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.EditAvatar -> {
                        openAvatarEditor()
                        InputResult.HANDLED
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.UseDoodleAvatar -> {
                        setSocialAvatarUseDoodle(!state.social.avatarUseDoodle)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.OnlineStatus -> {
                        setSocialOnlineStatus(!state.social.onlineStatusEnabled)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.ShowNowPlaying -> {
                        if (state.social.onlineStatusEnabled) setSocialShowNowPlaying(!state.social.showNowPlaying)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.NotifyFriendOnline -> {
                        if (state.social.onlineStatusEnabled) setSocialNotifyFriendOnline(!state.social.notifyFriendOnline)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.NotifyFriendPlaying -> {
                        if (state.social.onlineStatusEnabled) setSocialNotifyFriendPlaying(!state.social.notifyFriendPlaying)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.SuppressInGame -> {
                        if (state.social.onlineStatusEnabled) setSocialSuppressNotificationsInGame(!state.social.suppressNotificationsInGame)
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.QuayPassEnabled -> {
                        if (state.social.quayPassEnabled) setQuayPassEnabled(false)
                        else requestEnableQuayPass()
                        InputResult.handled(SoundType.TOGGLE)
                    }
                    is com.nendo.argosy.ui.screens.settings.sections.SocialItem.Unlink -> {
                        logoutSocial()
                        InputResult.HANDLED
                    }
                    else -> InputResult.HANDLED
                }
            }
            else -> InputResult.UNHANDLED
        }
    }

    fun startSocialAuth() {
        viewModelScope.launch {
            _uiState.update { it.copy(social = it.social.copy(
                authStatus = SocialAuthStatus.CONNECTING
            )) }

            val result = socialRepository.startAuth()

            when (result) {
                is SocialAuthManager.AuthResult.Success -> {
                    _uiState.update { it.copy(social = SocialState(
                        authStatus = SocialAuthStatus.CONNECTED,
                        username = result.user.username,
                        displayName = result.user.displayName,
                        avatarColor = result.user.avatarColor,
                        onlineStatusEnabled = true,
                        showNowPlaying = true,
                        discordRichPresenceEnabled = true
                    )) }
                }
                is SocialAuthManager.AuthResult.Error -> {
                    _uiState.update { it.copy(social = it.social.copy(
                        authStatus = SocialAuthStatus.ERROR,
                        errorMessage = result.message
                    )) }
                }
            }
        }

        viewModelScope.launch {
            socialRepository.authState.collect { state ->
                when (state) {
                    is SocialAuthManager.AuthState.AwaitingLogin -> {
                        _uiState.update { it.copy(social = it.social.copy(
                            authStatus = SocialAuthStatus.AWAITING_AUTH,
                            qrUrl = state.qrUrl,
                            loginCode = state.loginCode
                        )) }
                    }
                    else -> {}
                }
            }
        }
    }

    fun cancelSocialAuth() {
        socialRepository.cancelAuth()
        _uiState.update { it.copy(social = SocialState(
            authStatus = SocialAuthStatus.NOT_LINKED
        )) }
    }

    fun logoutSocial() {
        viewModelScope.launch {
            socialRepository.logout()
            _uiState.update { it.copy(social = SocialState(
                authStatus = SocialAuthStatus.NOT_LINKED
            )) }
        }
    }

    private fun observeAvatarPreferences() {
        viewModelScope.launch {
            syncPreferences.preferences.collect { sync ->
                _uiState.update {
                    if (it.social.avatarDoodle == sync.socialAvatarDoodle &&
                        it.social.avatarUseDoodle == sync.socialAvatarUseDoodle
                    ) it
                    else it.copy(social = it.social.copy(
                        avatarDoodle = sync.socialAvatarDoodle,
                        avatarUseDoodle = sync.socialAvatarUseDoodle
                    ))
                }
            }
        }
    }

    fun setSocialAvatarUseDoodle(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialAvatarUseDoodle(enabled)
            _uiState.update { it.copy(social = it.social.copy(avatarUseDoodle = enabled)) }
        }
    }

    fun openAvatarEditor() {
        viewModelScope.launch { _avatarEditorEvent.emit(Unit) }
    }

    fun setSocialOnlineStatus(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialOnlineStatusEnabled(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                onlineStatusEnabled = enabled
            )) }
        }
    }

    fun startJellyfinConfig() = jellyfinDelegate.startServerConfig(::resetFocusIndex)
    fun setJellyfinConfigUrl(url: String) = jellyfinDelegate.setConfigUrl(url)
    fun setJellyfinConfigFocusField(field: Int?) = jellyfinDelegate.setConfigFocusField(field)
    fun clearJellyfinConfigFocusField() = jellyfinDelegate.clearConfigFocusField()
    fun commitJellyfinConfig() = jellyfinDelegate.commitServerConfig(
        viewModelScope,
        ::resetFocusIndex,
        ::refreshJellyfinConnection
    )
    fun cancelJellyfinConfig() = jellyfinDelegate.cancelServerConfig(::resetFocusIndex)

    private fun resetFocusIndex() {
        _uiState.update { it.copy(focusedIndex = 0) }
    }

    fun startNavidromeConfig() = navidromeDelegate.startServerConfig(::resetFocusIndex)
    fun setNavidromeConfigUrl(url: String) = navidromeDelegate.setConfigUrl(url)
    fun setNavidromeConfigFocusField(field: Int?) = navidromeDelegate.setConfigFocusField(field)
    fun clearNavidromeConfigFocusField() = navidromeDelegate.clearConfigFocusField()
    fun commitNavidromeConfig() = navidromeDelegate.commitServerConfig(viewModelScope, ::resetFocusIndex)
    fun cancelNavidromeConfig() = navidromeDelegate.cancelServerConfig(::resetFocusIndex)
    fun showNavidromeLoginForm() = navidromeDelegate.showLoginForm(::resetFocusIndex)
    fun hideNavidromeLoginForm() = navidromeDelegate.hideLoginForm(::resetFocusIndex)
    fun setNavidromeLoginUsername(username: String) = navidromeDelegate.setLoginUsername(username)
    fun setNavidromeLoginPassword(password: String) = navidromeDelegate.setLoginPassword(password)
    fun setNavidromeLoginFocusField(field: Int?) = navidromeDelegate.setLoginFocusField(field)
    fun clearNavidromeLoginFocusField() = navidromeDelegate.clearLoginFocusField()
    fun submitNavidromeSignIn() = navidromeDelegate.submitSignIn(viewModelScope, ::resetFocusIndex)
    fun checkNavidromeConnection() = navidromeDelegate.checkConnection(viewModelScope)
    fun requestNavidromeSignOut() = navidromeDelegate.requestSignOut()
    fun cancelNavidromeSignOut() = navidromeDelegate.cancelSignOut()
    fun confirmNavidromeSignOut() = navidromeDelegate.confirmSignOut(viewModelScope)

    /**
     * Reconnects to the stored server so the section knows what it is dealing with before the user
     * asks to sign in - which sign-in paths the server offers is a live answer, not an assumption.
     */
    internal fun refreshJellyfinConnection() {
        viewModelScope.launch { jellyfinConnectionManager.initialize() }
    }

    fun requestJellyfinSignIn() = jellyfinDelegate.requestSignIn(viewModelScope, ::resetFocusIndex)
    fun requestJellyfinSignOut() = jellyfinDelegate.requestSignOut()
    fun cancelJellyfinSignOut() = jellyfinDelegate.cancelSignOut()
    fun confirmJellyfinSignOut() {
        cancelJellyfinSignIn()
        jellyfinDelegate.confirmSignOut(viewModelScope) { jellyfinConnectionManager.signOut() }
    }

    fun showJellyfinLoginForm() = jellyfinDelegate.showLoginForm(::resetFocusIndex)
    fun hideJellyfinLoginForm() = jellyfinDelegate.hideLoginForm(::resetFocusIndex)
    fun setJellyfinLoginUsername(username: String) = jellyfinDelegate.setLoginUsername(username)
    fun setJellyfinLoginPassword(password: String) = jellyfinDelegate.setLoginPassword(password)
    fun setJellyfinLoginFocusField(field: Int?) = jellyfinDelegate.setLoginFocusField(field)
    fun clearJellyfinLoginFocusField() = jellyfinDelegate.clearLoginFocusField()
    fun submitJellyfinPasswordSignIn() = jellyfinDelegate.submitPasswordSignIn(viewModelScope)

    /**
     * Runs the Quick Connect exchange the section asked for and reports each step back to the
     * delegate. The connection layer persists the credentials it wins through
     * [com.nendo.argosy.data.preferences.UserPreferencesRepository.setJellyfinCredentials], so this
     * carries presentation only.
     */
    internal fun startJellyfinQuickConnect(serverUrl: String) {
        jellyfinSignInJob?.cancel()
        jellyfinSignInJob = viewModelScope.launch {
            jellyfinConnectionManager.signInWithQuickConnect(serverUrl, jellyfinSignInCallbacks())
        }
    }

    internal fun startJellyfinPasswordSignIn(request: JellyfinPasswordSignInRequest) {
        jellyfinSignInJob?.cancel()
        jellyfinSignInJob = viewModelScope.launch {
            jellyfinConnectionManager.signInWithPassword(
                request.serverUrl,
                request.username,
                request.password,
                jellyfinSignInCallbacks()
            )
        }
    }

    fun cancelJellyfinSignIn() {
        jellyfinSignInJob?.cancel()
        jellyfinSignInJob = null
        jellyfinConnectionManager.clearQuickConnectState()
        jellyfinDelegate.cancelSignIn()
    }

    private fun jellyfinSignInCallbacks() = JellyfinSignInCallbacks(
        onCodeIssued = { code -> jellyfinDelegate.onQuickConnectStarted(code) },
        onSignedIn = { userName -> jellyfinDelegate.onSignedIn(userName) },
        onFailed = { reason -> jellyfinDelegate.onSignInFailed(reason, ::resetFocusIndex) }
    )

    fun cycleJellyfinDownloadQuality(direction: Int) =
        jellyfinDelegate.cycleDownloadQuality(viewModelScope, direction)
    fun setJellyfinDownloadQuality(quality: com.nendo.argosy.data.preferences.MediaDownloadQuality) =
        jellyfinDelegate.setDownloadQuality(viewModelScope, quality)
    fun setJellyfinStreamingQuality(quality: com.nendo.argosy.data.preferences.MediaStreamingQuality) =
        jellyfinDelegate.setStreamingQuality(viewModelScope, quality)
    fun cycleJellyfinAudioLanguage(direction: Int) =
        jellyfinDelegate.cycleAudioLanguage(viewModelScope, direction)
    fun setJellyfinAudioLanguage(language: com.nendo.argosy.data.preferences.MediaAudioLanguage) =
        jellyfinDelegate.setAudioLanguage(viewModelScope, language)
    fun cycleJellyfinSubtitleMode(direction: Int) =
        jellyfinDelegate.cycleSubtitleMode(viewModelScope, direction)
    fun setJellyfinSubtitleMode(mode: com.nendo.argosy.data.preferences.MediaSubtitleMode) =
        jellyfinDelegate.setSubtitleMode(viewModelScope, mode)
    fun cycleJellyfinSubtitleLanguage(direction: Int) =
        jellyfinDelegate.cycleSubtitleLanguage(viewModelScope, direction)
    fun setJellyfinSubtitleLanguage(language: com.nendo.argosy.data.preferences.MediaSubtitleLanguage) =
        jellyfinDelegate.setSubtitleLanguage(viewModelScope, language)
    fun setJellyfinBurnInImageSubtitles(enabled: Boolean) =
        jellyfinDelegate.setBurnInImageSubtitles(viewModelScope, enabled)
    fun setJellyfinConfirmPlayerExit(enabled: Boolean) =
        jellyfinDelegate.setConfirmPlayerExit(viewModelScope, enabled)
    fun setJellyfinSharePresence(enabled: Boolean) =
        jellyfinDelegate.setSharePresence(viewModelScope, enabled)

    val mediaSyncProgress get() = jellyfinDelegate.librarySyncProgress
    fun syncJellyfinLibrary() = jellyfinDelegate.syncLibrary(viewModelScope)

    fun openMediaLocationPicker() = jellyfinDelegate.openMediaLocationPicker(viewModelScope)
    fun onMediaLocationSelected(path: String) =
        jellyfinDelegate.onMediaLocationSelected(viewModelScope, path)
    fun confirmMediaRelocation() = jellyfinDelegate.confirmMediaRelocation(viewModelScope)
    fun skipMediaRelocation() = jellyfinDelegate.skipMediaRelocation(viewModelScope)
    fun cancelMediaRelocation() = jellyfinDelegate.cancelMediaRelocation()

    fun setSocialShowNowPlaying(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialShowNowPlaying(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                showNowPlaying = enabled
            )) }
        }
    }

    fun setSocialNotifyFriendOnline(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialNotifyFriendOnline(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                notifyFriendOnline = enabled
            )) }
        }
    }

    fun setSocialNotifyFriendPlaying(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialNotifyFriendPlaying(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                notifyFriendPlaying = enabled
            )) }
        }
    }

    fun setSocialSuppressNotificationsInGame(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setSocialSuppressNotificationsInGame(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                suppressNotificationsInGame = enabled
            )) }
        }
    }

    fun setQuayPassEnabled(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setQuayPassEnabled(enabled)
        }
    }

    /**
     * Begins enabling QuayPass: requests BLE runtime permissions first (the
     * service cannot scan/advertise without them on Android 12+).
     */
    fun requestEnableQuayPass() {
        viewModelScope.launch { _requestBlePermissionEvent.emit(Unit) }
    }

    fun onBlePermissionResult(granted: Boolean) {
        if (granted) {
            viewModelScope.launch { syncPreferences.setQuayPassEnabled(true) }
        }
    }

    fun setDiscordRichPresence(enabled: Boolean) {
        viewModelScope.launch {
            syncPreferences.setDiscordRichPresenceEnabled(enabled)
            _uiState.update { it.copy(social = it.social.copy(
                discordRichPresenceEnabled = enabled
            )) }
        }
    }
}
