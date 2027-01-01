package com.nendo.argosy.libretro

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.KeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import com.nendo.argosy.ui.primitives.BusyIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.nendo.argosy.ui.input.toGamepadEvent
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.libretro.ui.RANoticeStack
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.InGameNoticeHost
import com.nendo.argosy.ui.notification.InGameNoticeOverlay
import com.nendo.argosy.ui.notification.NotificationSeverity
import com.nendo.argosy.ui.notification.asInGameNotice
import com.nendo.argosy.ui.notification.bandEdgeInsets
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.common.OverlayKind
import com.nendo.argosy.ui.common.OverlayRequest
import com.nendo.argosy.ui.common.applyScope
import com.nendo.argosy.ui.common.editIn
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.common.placeOverlays
import com.nendo.argosy.ui.components.launch.LaunchStatusLine
import com.nendo.argosy.ui.components.launch.LaunchStatusPhase
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.core.input.actionKey
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.isArgosyKeys
import com.nendo.argosy.core.input.isPhysicalGamepad
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.core.input.isRemappedPadKey
import com.nendo.argosy.core.input.VirtualPad
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.buttonGlyphs
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.R
import com.nendo.argosy.data.cheats.CheatsRepository
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LaunchOrigin
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.SystemHotkeyDetector
import com.nendo.argosy.data.local.dao.AchievementDao
import com.nendo.argosy.data.local.dao.CheatDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.platform.PlatformWeightRegistry
import com.nendo.argosy.data.preferences.EffectiveLibretroSettingsResolver
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.DsScreenLayoutPreferencesRepository
import com.nendo.argosy.data.preferences.DsScreenLayouts
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.ui.screens.settings.components.ScopedMapping
import com.nendo.argosy.ui.screens.settings.components.SeatHolder
import com.nendo.argosy.ui.screens.settings.components.seatsHeldBy
import com.nendo.argosy.data.repository.MappingPlatforms
import com.nendo.argosy.data.repository.RetroButton
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.netplay.CoreHashCache
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.game.toAchievementUi
import com.nendo.argosy.libretro.ui.InGameAchievements
import com.nendo.argosy.libretro.ui.cheats.CheatDisplayItem
import com.nendo.argosy.libretro.ui.cheats.CheatVariantInfo
import com.nendo.argosy.libretro.ui.cheats.CheatsScreen
import com.nendo.argosy.libretro.ui.cheats.CheatsTab
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.touch.OnScreenControlsHost
import com.nendo.argosy.libretro.touch.TouchControlActions
import com.nendo.argosy.libretro.touch.TouchControlsEditing
import com.nendo.argosy.libretro.touch.TouchControlsRotation
import com.nendo.argosy.libretro.touch.TouchControlsSession
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.libretro.ui.AutoRestorePrompt
import com.nendo.argosy.data.emulator.M3uManager
import com.nendo.argosy.libretro.ui.DiscMenu
import com.nendo.argosy.libretro.ui.InGameMenu
import com.nendo.argosy.libretro.ui.InGameMenuAction
import com.nendo.argosy.libretro.ui.menuPanelInputHandler
import com.nendo.argosy.libretro.ui.NetplayConnectionProgressOverlay
import com.nendo.argosy.libretro.ui.NetplayFriendPickerDialog
import com.nendo.argosy.libretro.ui.NetplayHostDisconnectPrompt
import com.nendo.argosy.libretro.ui.NetplayJoinRequestDialog
import com.nendo.argosy.libretro.ui.NetplayModePickerDialog
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.libretro.ui.NetplayQualityWarningPrompt
import com.nendo.argosy.libretro.ui.NetplayBorderHud
import com.nendo.argosy.libretro.ui.NetplayReconnectingOverlay
import com.nendo.argosy.libretro.ui.playerListPlace
import com.nendo.argosy.libretro.ui.InGameStateManager
import com.nendo.argosy.libretro.ui.QuickHistoryFocus
import com.nendo.argosy.libretro.ui.StateManagerViewMode
import com.nendo.argosy.libretro.ui.ControllerPortOption
import com.nendo.argosy.libretro.ui.InGameControlsAction
import com.nendo.argosy.libretro.ui.InGameControlsState
import com.nendo.argosy.libretro.ui.InGameModalCallbacks
import com.nendo.argosy.libretro.ui.InGameSettingsScreen
import com.nendo.argosy.libretro.ui.InGameShaderChainScreen
import com.nendo.argosy.libretro.ui.LibretroGamepadInputHandler
import com.nendo.argosy.libretro.ui.LibretroMenuInputHandler
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.JoyConStickKeys
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.screens.settings.libretro.InGameLibretroSettingsAccessor
import com.nendo.argosy.libretro.frame.FrameDownloader
import com.nendo.argosy.libretro.frame.FrameManager
import com.nendo.argosy.libretro.frame.FrameRegistry
import com.nendo.argosy.libretro.ui.InGameFrameScreen
import com.nendo.argosy.libretro.shader.ShaderChainConfig
import com.nendo.argosy.libretro.shader.ShaderChainManager
import com.nendo.argosy.libretro.shader.ShaderDownloader
import com.nendo.argosy.libretro.shader.ShaderPreviewRenderer
import com.nendo.argosy.libretro.shader.ShaderRegistry
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.ui.theme.GRIP_RESERVE_DEFAULT_PERCENT
import com.nendo.argosy.ui.theme.isGripAutoControllerConnected
import com.nendo.argosy.ui.theme.isGripReserveActive
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MAX_PERCENT
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MIN_PERCENT
import com.nendo.argosy.ui.theme.resolveGripReserveFraction
import com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.data.emulator.background.TaskSnapshots
import com.nendo.argosy.util.fixedRequest
import com.nendo.argosy.util.isTelevision
import com.nendo.argosy.util.hideSystemBars
import com.nendo.argosy.util.installImmersiveMode
import com.nendo.argosy.util.isOnMainDisplay
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.VulkanDriver
import com.nendo.argosy.libretro.coreoptions.CoreControlManifestRegistry
import com.nendo.argosy.libretro.coreoptions.CoreOptionManifestRegistry
import com.nendo.argosy.data.local.entity.CoreInputMode
import com.nendo.argosy.data.local.entity.CoreOptionOverrideEntity
import com.nendo.argosy.data.local.entity.GameCoreOptionOverrideEntity
import com.nendo.argosy.ui.screens.settings.CoreOptionViewItem
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.nendo.argosy.libretro.ui.GameArrivalController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
open class LibretroActivity : ComponentActivity() {

    private var languageTag: String = com.nendo.argosy.core.locale.LocaleHelper.SYSTEM_LANGUAGE_TAG

    override fun attachBaseContext(newBase: android.content.Context) {
        languageTag = com.nendo.argosy.data.preferences.SessionStateStore(newBase).getAppLanguage()
        super.attachBaseContext(
            com.nendo.argosy.core.locale.LocaleHelper.wrap(newBase, languageTag)
        )
    }

    override fun applyOverrideConfiguration(overrideConfiguration: android.content.res.Configuration?) {
        super.applyOverrideConfiguration(
            com.nendo.argosy.core.locale.LocaleHelper.overrideConfiguration(
                overrideConfiguration,
                languageTag
            )
        )
    }

    @Inject lateinit var triggerAxisKeyEmitter: com.nendo.argosy.ui.input.TriggerAxisKeyEmitter
    @Inject lateinit var playSessionTracker: PlaySessionTracker
    @Inject lateinit var keepAlivePolicy: com.nendo.argosy.data.emulator.background.KeepAlivePolicy
    @Inject lateinit var quickPanelOverlay: com.nendo.argosy.ui.quickpanel.QuickPanelOverlay
    @Inject lateinit var gameOverlayLayouts: com.nendo.argosy.data.repository.GameOverlayLayoutRepository
    @Inject lateinit var hardwareStatsReader: com.nendo.argosy.hardware.HardwareStatsReader
    @Inject lateinit var gameFrameProbe: com.nendo.argosy.hardware.overlay.GameFrameProbe
    @Inject lateinit var performanceProfileSession: com.nendo.argosy.hardware.PerformanceProfileSession
    @Inject lateinit var resumeOverlay: dagger.Lazy<com.nendo.argosy.ui.screens.running.ResumeOverlay>
    @Inject lateinit var vpadSessionPublisher: dagger.Lazy<com.nendo.argosy.hardware.pad.VpadSessionPublisher>
    @Inject lateinit var hapticManager: com.nendo.argosy.ui.input.HapticFeedbackManager
    @Inject lateinit var soundManager: com.nendo.argosy.ui.input.SoundFeedbackManager
    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var builtinPreferencesRepository: BuiltinEmulatorPreferencesRepository
    @Inject lateinit var displayPreferencesRepository: DisplayPreferencesRepository
    @Inject lateinit var dsScreenLayoutPreferences: DsScreenLayoutPreferencesRepository
    @Inject lateinit var syncPreferencesRepository: SyncPreferencesRepository
    @Inject lateinit var touchLayoutRepository: com.nendo.argosy.data.repository.TouchLayoutRepository
    @Inject lateinit var inputConfigRepository: InputConfigRepository
    @Inject lateinit var connectedControllerTracker: ConnectedControllerTracker
    @Inject lateinit var cheatDao: CheatDao
    @Inject lateinit var gameDao: GameDao
    @Inject lateinit var gameOverlayWriter: com.nendo.argosy.data.repository.GameUserOverlayWriter
    @Inject lateinit var achievementDao: AchievementDao
    @Inject lateinit var cheatsRepository: CheatsRepository
    @Inject lateinit var raRepository: RetroAchievementsRepository
    @Inject lateinit var verifyRAGameIdUseCase: com.nendo.argosy.domain.usecase.achievement.VerifyRAGameIdUseCase
    @Inject lateinit var achievementUpdateBus: AchievementUpdateBus
    @Inject lateinit var saveCacheManager: SaveCacheManager
    @Inject lateinit var saveScreenshotCapture: com.nendo.argosy.hardware.SaveScreenshotCapture
    @Inject lateinit var saveUnitResolver: com.nendo.argosy.data.sync.SaveUnitResolver
    @Inject lateinit var sigilSaveHandler: com.nendo.argosy.data.sync.platform.SigilSaveHandler
    @Inject lateinit var activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository
    @Inject lateinit var activeSaveDiskJudge: com.nendo.argosy.data.repository.ActiveSaveDiskJudge
    @Inject lateinit var ambientLedManager: AmbientLedManager
    @Inject lateinit var socialRepository: SocialRepository
    @Inject lateinit var argosSocialService: ArgosSocialService
    @Inject lateinit var coreHashCache: CoreHashCache
    @Inject lateinit var effectiveLibretroSettingsResolver: EffectiveLibretroSettingsResolver
    @Inject lateinit var platformLibretroSettingsDao: com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
    @Inject lateinit var frameRegistry: FrameRegistry
    @Inject lateinit var coreOptionsRepository: com.nendo.argosy.data.repository.CoreOptionsRepository
    @Inject lateinit var configureEmulatorUseCase: com.nendo.argosy.domain.usecase.game.ConfigureEmulatorUseCase
    @Inject lateinit var speedrunRepository: com.nendo.argosy.data.speedrun.SpeedrunRepository
    @Inject lateinit var stateOwnershipTracker: com.nendo.argosy.data.sync.StateOwnershipTracker
    @Inject lateinit var saveVersionKeys: com.nendo.argosy.data.sync.SaveVersionKeys
    @Inject lateinit var versionFiles: com.nendo.argosy.data.sync.VersionFileResolver
    @Inject lateinit var screenCatalog: com.nendo.argosy.util.ScreenCatalog
    @Inject lateinit var gameRepository: com.nendo.argosy.data.repository.GameRepository
    @Inject lateinit var romMRepository: com.nendo.argosy.data.remote.romm.RomMRepository
    @Inject lateinit var gameDocumentLoader: com.nendo.argosy.data.repository.GameDocumentLoader
    @Inject lateinit var documentHighlightStore: com.nendo.argosy.data.repository.DocumentHighlightStore
    @Inject lateinit var achievementCommentsFactory: com.nendo.argosy.ui.common.achievements.AchievementCommentsController.Factory
    private val achievementComments by lazy { achievementCommentsFactory.create(lifecycleScope) }
    private var keyboardMenuHandler: InputHandler? = null

    private val inGameDocuments by lazy {
        com.nendo.argosy.libretro.ui.InGameDocuments(
            scope = lifecycleScope,
            gameRepository = gameRepository,
            remote = (sessionLink as? com.nendo.argosy.libretro.slot.RemoteGameSessionLink)
                ?.let { com.nendo.argosy.libretro.slot.SlotDocumentRemote(it) }
                ?: com.nendo.argosy.ui.screens.gamedetail.components.RomMDocumentRemote(gameRepository, romMRepository),
            loader = gameDocumentLoader,
            highlightStore = documentHighlightStore
        )
    }
    private val slotTuningControls by lazy {
        (sessionLink as? com.nendo.argosy.libretro.slot.RemoteGameSessionLink)
            ?.let { com.nendo.argosy.libretro.slot.SlotTuningControls(it) }
    }
    private val slotBookControls by lazy {
        (sessionLink as? com.nendo.argosy.libretro.slot.RemoteGameSessionLink)
            ?.let { com.nendo.argosy.libretro.slot.SlotBookControls(it, lifecycleScope) }
    }
    private var readerKind by mutableStateOf<com.nendo.argosy.libretro.ui.InGameDocumentKind?>(null)

    private var gameReady = false
    @Volatile private var coreLoadedSuccessfully = false
    private var tuningSignalsJob: kotlinx.coroutines.Job? = null

    /**
     * Set when the core rejected the content, which the GL surface coming up does not tell us.
     * Every path that touches core memory has to stay off a core with no game in it: Beetle Saturn
     * aborts the process inside `retro_serialize_size` rather than reporting an error.
     */
    private var gameLoadFailed = false
    private val coreGate = CoreGate()
    private val coreDestroyed: Boolean
        get() = coreGate.isDestroyed
    private val autoSaveStateCaptured = java.util.concurrent.atomic.AtomicBoolean(false)
    private lateinit var retroView: GLRetroView
    private val portResolver = ControllerPortResolver()
    private lateinit var padSeats: PadSeatPublisher
    private val inputMapper = ControllerInputMapper()
    private lateinit var inputConfig: InputConfigCoordinator
    private val controllerSeats by lazy {
        com.nendo.argosy.ui.screens.settings.components.ControllerSeatController(
            repository = inputConfigRepository,
            scope = lifecycleScope,
            onSeatsChanged = { inputConfig.refreshControllerOrder() }
        )
    }
    private var seatPromptVisible by mutableStateOf(false)
    private var seatPromptClosing by mutableStateOf(false)
    private var seatPromptFrame by mutableStateOf<Bitmap?>(null)
    private var seatPromptAwaitingFrame by mutableStateOf(false)
    private var seatPromptAtLaunch = false
    private val seatLoss = com.nendo.argosy.core.input.SeatLossWatch()
    private var quickPanelOpen by mutableStateOf(false)
    private var resumeOverlayOpen by mutableStateOf(false)
    private lateinit var hotkeyDispatcher: LibretroHotkeyDispatcher
    private lateinit var motionProcessor: MotionEventProcessor
    private val triggerPositions by lazy {
        TriggerPositions(inputMapper, portResolver::getPort, ::triggerHold) { keyCode, position, port ->
            retroView.sendButtonPosition(keyCode, position, port)
        }
    }
    private var vibrator: Vibrator? = null
    private var rewindSetupJob: Job? = null
    private var rollingSaveJob: Job? = null
    private var saveWriteWatchJob: Job? = null
    private var saveWrittenAt by mutableStateOf(0L)
    private var lastSaveWrittenAtMs by mutableStateOf<Long?>(null)
    private var overlayLayout by mutableStateOf(
        com.nendo.argosy.data.model.ResolvedOverlayLayout(com.nendo.argosy.data.model.GameOverlayLayout())
    )
    private var overlayUniversal by mutableStateOf(com.nendo.argosy.data.model.GameOverlayLayout())
    private var overlayNoticeClearance by mutableStateOf<Map<NoticeCorner, androidx.compose.ui.unit.Dp>>(emptyMap())
    private var backHoldJob: Job? = null
    private var backHoldFired = false
    private var guideHoldJob: Job? = null
    private var guideHoldFired = false
    private lateinit var romPath: String

    private lateinit var saveStateManager: SaveStateManager
    private lateinit var videoSettings: VideoSettingsManager
    private lateinit var cheatManager: CheatSessionManager
    private lateinit var achievementBridge: LibretroAchievementBridge

    private var gameId: Long = -1L
    private var variantFileId: Long = -1L
    private var platformId: Long = -1L
    private var platformSlug: String = ""
    private val gyroAim by lazy { GyroAim(this, { retroView }) }
    private val microphonePermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        Log.i(TAG, "[Startup] Microphone permission answered | granted=$granted core=$resolvedCoreId")
    }

    private fun isMicrophoneGranted(): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun requestMicrophoneOnFirstUse(granted: Boolean) {
        if (granted || isGuestJoinedSession || !MicrophoneCores.usesHostMicrophone(resolvedCoreId)) return
        lifecycleScope.launch {
            val alreadyAsked = builtinPreferencesRepository.isBuiltinMicPermissionAsked().first()
            if (!MicrophoneCores.shouldRequest(resolvedCoreId, granted, alreadyAsked)) return@launch
            builtinPreferencesRepository.setBuiltinMicPermissionAsked()
            showNotice(NotificationSeverity.INFO, R.string.ingame_libretro_microphone_request_reason)
            microphonePermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun gyroAimWanted(): Boolean =
        videoSettings.currentMotionEnabled &&
            com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug) == "wii"

    private fun syncGyroAim() {
        if (!::retroView.isInitialized) return
        val wanted = gyroAimWanted()
        retroView.holdCoreMotionLevel = wanted
        if (wanted) gyroAim.start() else gyroAim.stop()
    }
    private var coreName: String? = null
    private var activeSaveChannel: String? = null
    private var menuVisible by mutableStateOf(false)
    private var menuSection by mutableStateOf<com.nendo.argosy.libretro.ui.InGameMenuSection?>(null)
    private var isClosing by mutableStateOf(false)
    private var achievementsFocusIndex by mutableStateOf(0)
    private var netplayFocusIndex by mutableStateOf(0)
    private var inGameAchievements by mutableStateOf<List<AchievementUi>>(emptyList())
    private var shaderChainEditorVisible by mutableStateOf(false)
    private var frameEditorVisible by mutableStateOf(false)
    private var frameAdjustMode by mutableStateOf(false)
    private var inGameShaderChainManager: ShaderChainManager? = null
    private var inGameFrameManager: FrameManager? = null
    private var capturedGameFrame: Bitmap? = null
    private var lastCheatsTab by mutableStateOf(CheatsTab.CHEATS)
    private val inGameNotices = InGameNoticeHost()
    private lateinit var controllerNotices: InGameControllerNotices
    private var controllerPauseHeld by mutableStateOf(false)
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val seatClaimedListener: (String, Int) -> Unit = { controllerId, port ->
        mainHandler.post {
            if (::controllerNotices.isInitialized) controllerNotices.onSeatClaimed(controllerId, port)
        }
    }
    private var gameName: String = ""
    private var canEnableBFI = false

    private var limitHotkeysToPlayer1 by mutableStateOf(true)
    private var confirmReturnHome = true
    private var selectAsBack by mutableStateOf(com.nendo.argosy.data.local.entity.SelectAsBackMode.AUTO)
    private val backAsSelect = BackAsSelectTranslator { selectAsBack }
    private var dualScreenMatchSize = false
    private var matchedScreens: MatchedScreens? = null
    private var firstFrameRendered = false
    private val arrival by lazy { GameArrivalController(this, lifecycleScope, gameRepository) }
    private var launchStatus by mutableStateOf<LaunchStatusPhase?>(LaunchStatusPhase.STARTING)
    private var framesSinceSample = 0
    private var measuredFps by mutableIntStateOf(0)
    private lateinit var audioController: LibretroAudioController
    private var glyphs by mutableStateOf(ButtonGlyphs())
    private var menuFocusIndex by mutableStateOf(0)
    private lateinit var menuInputHandler: LibretroMenuInputHandler
    private lateinit var gamepadInputBridge: LibretroGamepadInputHandler
    private lateinit var connectedControllers: StateFlow<List<com.nendo.argosy.data.repository.ControllerInfo>>
    private var activeMenuHandler: InputHandler? = null

    private var restoredSram: ByteArray? = null
    private var restoredRtc: ByteArray? = null
    private var sunLevel = SunLevel.MIN
    private var casualSaveInHardcore: Boolean = false
    private var hardcoreMode by mutableStateOf(false)
    private var hardcoreConfirmed by mutableStateOf(false)
    private var secureSavesEnabled = true

    /**
     * Preferences as they stood when the session started. Read once because onCreate blocks
     * the main thread on each read, and a mid-session change must not alter a running game.
     */
    private lateinit var launchPreferences: UserPreferences
    private var launchMode = LaunchMode.RESUME
    private var launchOrigin = LaunchOrigin.INTERNAL
    private var playSessionOpened = false
    private var ownLiveGame: LiveGame? = null
    private val slotIndex: Int by lazy { com.nendo.argosy.libretro.slot.GameSlots.activities.indexOf(javaClass) + 1 }
    private lateinit var sessionLink: com.nendo.argosy.libretro.slot.GameSessionLink
    private var keepsGameOpen = false
    private var statesSupported = true
    private val stateSupportChecked = kotlinx.coroutines.CompletableDeferred<Unit>()
    private var autoSaveEnabled = true
    private var hwCoreSaveStatesEnabled = false
    private var menuWrapMode = com.nendo.argosy.data.preferences.MenuWrapMode.HARD_STOP
    private var autoRestorePromptVisible by mutableStateOf(false)
    private var autoRestorePromptFocusIndex by mutableStateOf(0)
    private var returnPromptVisible by mutableStateOf(false)
    private var returnPromptFocusIndex by mutableStateOf(0)
    private var leavingForHome by mutableStateOf(false)

    private var stateManagerFocusIndex by mutableStateOf(0)
    private var stateManagerViewMode by mutableStateOf(StateManagerViewMode.SPLIT)
    private var stateManagerShowDelete by mutableStateOf(false)
    private var stateManagerDeleteTarget by mutableStateOf(-1)
    private var stateManagerSlots by mutableStateOf<List<SaveStateManager.SlotInfo>>(emptyList())
    private var stateManagerShowLoadConfirm by mutableStateOf(false)
    private var stateManagerLoadTarget by mutableStateOf(Int.MIN_VALUE)
    private var menuQuickHistoryFocus by mutableStateOf(QuickHistoryFocus.NONE)
    private var menuQuickHistoryIndex by mutableStateOf(0)
    private var menuQuickHistoryEntries by mutableStateOf<List<SaveStateManager.SlotInfo>>(emptyList())
    private var quickHistoryLoadJob: Job? = null
    private var menuDiscCount = 0
    private var discPaths: List<File> = emptyList()
    private var coreDiscCount = 0
    private val discCount: Int get() = if (discPaths.isNotEmpty()) discPaths.size else coreDiscCount
    private var discMenuVisible by mutableStateOf(false)
    private var discMenuFocusIndex by mutableStateOf(0)
    private var discMenuCurrentIndex by mutableStateOf(0)
    private var discMenuLabels by mutableStateOf<List<String>>(emptyList())
    private var pendingSaveScreenshot: Bitmap? = null

    private lateinit var netplay: LibretroNetplayCoordinator
    private val isGuestJoinedSession: Boolean
        get() = if (::netplay.isInitialized) netplay.isGuestJoinedSession else false
    private var corePath: String = ""
    private var resolvedCoreId: String? = null
    private var dualScreenOutput: DualScreenOutput? = null
    private var dsScreenLayouts = DsScreenLayouts()
    private var secondScreen: SecondScreenPresentation? = null

    private var isGamepadConnectedState by mutableStateOf(false)
    private var currentOrientationState by mutableStateOf(android.content.res.Configuration.ORIENTATION_LANDSCAPE)
    private var currentRotationState by mutableStateOf(0)
    private var touchSettingsState by mutableStateOf(com.nendo.argosy.data.preferences.BuiltinEmulatorSettings())
    private var screenOrientationMode = com.nendo.argosy.data.preferences.ScreenOrientationMode.AUTO
    private var portraitPositionState by mutableStateOf("Auto")
    private var gripReserveModeState by mutableStateOf(com.nendo.argosy.data.preferences.GripReserveMode.OFF)
    private var gripReservePercentState by mutableStateOf(GRIP_RESERVE_DEFAULT_PERCENT)
    private var gripAutoControllerConnectedState by mutableStateOf(false)
    private var gripAutoControllersState by mutableStateOf(
        com.nendo.argosy.domain.model.GripAutoControllers()
    )
    private var coreOptionOverrides by mutableStateOf<Map<String, String>>(emptyMap())
    private var gameCoreOptionOverrides by mutableStateOf<Map<String, String>>(emptyMap())
    private var perGameSettingsEnabled by mutableStateOf(false)
    private var perGameControlsEnabled by mutableStateOf(false)
    private var corePortDevices by mutableStateOf<List<List<com.swordfish.libretrodroid.Controller>>>(emptyList())
    private var gameControllerTypes by mutableStateOf<Map<Int, Int>>(emptyMap())
    private var platformControllerTypes by mutableStateOf<Map<Int, Int>>(emptyMap())
    private var storedGameControllerTypes: String? = null
    private var storedPlatformControllerTypes: String? = null
    private var appliedControllerTypes by mutableStateOf<Map<Int, Int>>(emptyMap())
    private var inputDeviceListener: android.hardware.input.InputManager.InputDeviceListener? = null
    private var splitColumn: android.widget.LinearLayout? = null
    private var splitRow: android.widget.LinearLayout? = null
    private var sidePanelContent by mutableStateOf<com.nendo.argosy.libretro.ui.SidePanelContent?>(null)
    private var sidePanelSideState by mutableStateOf("Right")
    private var speedrunPanelFractionState by mutableStateOf(SPEEDRUN_PANEL_FRACTION_DEFAULT)
    private val speedrunTimer = com.nendo.argosy.libretro.speedrun.SpeedrunTimerEngine()
    private var speedrunStartOnReset = true
    private val keyPressGate = KeyPressGate()
    private val joyConWaitGate = JoyConWaitGate(isMenuOpen = { isAnyMenuOpen }, openMenu = ::showMenu)
    private val joyConStickKeys = JoyConStickKeys(lifecycleScope) { event -> isAnyMenuOpen && dispatchKeyEvent(event) }
    private val actionKeyInput = ActionKeyInput(
        keyPressGate = keyPressGate,
        hotkeys = { if (::hotkeyDispatcher.isInitialized) hotkeyDispatcher else null },
        menuOpen = { isAnyMenuOpen },
        onGuide = { pressed -> onSystemGuideKey(pressed) }
    )
    private val padSessionReporter by lazy {
        PadSessionReporter(
            scope = lifecycleScope,
            link = { sessionLink },
            gameId = { gameId },
            platformSlug = { platformSlug },
            displayId = ::gameDisplayId,
            keysTaken = { isAnyMenuOpen }
        )
    }
    private val coreHeldKeys = mutableMapOf<Int, KeyEvent>()
    private val portSticks = PortSticks({ portResolver.peekPort(it) }, { source, x, y, port -> retroView.sendMotionEvent(source, x, y, port) })
    private val deferredCoreKeys = DeferredCoreKeys<KeyEvent>(
        scope = lifecycleScope,
        comboInFlight = { keyCode -> hotkeyDispatcher.isComboInFlight(keyCode) },
        forwardDown = { keyCode, down ->
            triggerPositions.refresh()
            if (!shouldFilterShoulderButton(keyCode, down.device) && retroView.onKeyDown(keyCode, down)) {
                coreHeldKeys[keyCode] = down
            }
        },
        forwardUp = { keyCode, up ->
            coreHeldKeys.remove(keyCode)
            if (!shouldFilterShoulderButton(keyCode, up.device)) retroView.onKeyUp(keyCode, up)
        },
    )
    private var speedrunPickerVisible by mutableStateOf(false)
    private var speedrunPickerFocusIndex by mutableStateOf(0)
    private var speedrunPickerCategories by mutableStateOf<List<com.nendo.argosy.data.local.entity.SpeedrunCategoryEntity>>(emptyList())
    private var touchEditMode by mutableStateOf(false)
    private val touchControlActions = TouchControlActions(::dispatchTouchKey, ::dispatchTouchHotkey) { source, x, y ->
        if (!coreDestroyed) retroView.sendMotionEvent(source, x, y)
    }
    private val touchControlsEditing by lazy {
        TouchControlsEditing(InputDispatcher(hapticManager, soundManager)) { touchEditMode = false }
    }
    private var baselineRotation by mutableStateOf(0)
    private var onSecondaryDisplayState by mutableStateOf(false)
    private var hostDisplayId = android.view.Display.INVALID_DISPLAY
    private var orientationEventListener: android.view.OrientationEventListener? = null
    private var dockDisplayListener: android.hardware.display.DisplayManager.DisplayListener? = null
    private var lastDockedOrientation: Int? = null

    private val isAnyMenuOpen: Boolean get() = touchEditMode || isMenuOpenOverEditor
    private val isMenuOpenOverEditor: Boolean
        get() = menuVisible || shaderChainEditorVisible || frameEditorVisible || autoRestorePromptVisible || discMenuVisible ||
            seatPromptVisible || returnPromptVisible || leavingForHome || quickPanelOpen || resumeOverlayOpen ||
            speedrunPickerVisible || readerKind != null || isClosing || netplay.isAnyDialogVisible

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val resumedCalls = com.nendo.argosy.libretro.slot.ResumedGameCalls(
            onGuideKey = ::onSystemGuideKey,
            onNotice = ::showLauncherNotice,
            onOverlay = ::onOverlayCombo
        )
        sessionLink = if (slotIndex > 0) {
            com.nendo.argosy.libretro.slot.RemoteGameSessionLink(
                this,
                slotIndex,
                onCloseRequested = ::saveAndCloseForHost,
                calls = resumedCalls
            ).also {
                it.carrySocial(argosSocialService, socialRepository)
                it.connect()
            }
        } else {
            com.nendo.argosy.libretro.slot.LocalGameSessionLink(
                playSessionTracker,
                performanceProfileSession,
                lifecycleScope,
                calls = resumedCalls,
                resumeOverlay = { resumeOverlay.get() },
                padSessions = { vpadSessionPublisher.get() }
            )
        }
        liveInstances.incrementAndGet()
        Log.d(TAG, "onCreate: savedInstanceState=${savedInstanceState != null}")
        allowContentIntoDisplayCutout()
        installImmersiveMode()
        currentOrientationState = resources.configuration.orientation
        currentRotationState = windowManager.defaultDisplay.rotation
        baselineRotation = currentRotationState
        hostDisplayId = currentDisplayId()
        onSecondaryDisplayState = onSecondaryDisplay()
        isGamepadConnectedState = com.nendo.argosy.core.input.ControllerDetector.isAnyGamepadConnected()
        registerGamepadDetection()
        registerOrientationListener()
        registerDockDisplayListener()

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isAnyMenuOpen) {
                    if (::gamepadInputBridge.isInitialized) gamepadInputBridge.dispatch(
                        com.nendo.argosy.ui.input.GamepadInput(com.nendo.argosy.ui.input.GamepadEvent.Back)
                    )
                } else {
                    showMenu()
                }
            }
        })

        com.nendo.argosy.DualScreenManagerHolder.instance?.let { dsm ->
            dsm.emulatorKeyDispatcher = { event -> dispatchKeyEvent(event) }
            dsm.emulatorMotionDispatcher = { event -> dispatchGenericMotionEvent(event) }
            dsm.sessionQuickActions = createSessionQuickActions()
            dsm.sessionRefocus = {
                @Suppress("DEPRECATION")
                val options = com.nendo.argosy.ui.screens.common.GameLaunchOptions
                    .forDisplay(windowManager.defaultDisplay.displayId)
                startActivity(
                    Intent(this, LibretroActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    ),
                    options
                )
            }
        }

        netplay = LibretroNetplayCoordinator(
            activity = this,
            gameDao = gameDao,
            coreHashCache = coreHashCache,
            socialRepository = socialRepository,
            argosSocialService = argosSocialService,
            preferencesRepository = preferencesRepository,
            syncPreferencesRepository = syncPreferencesRepository,
            scope = lifecycleScope,
            showNotice = { notice -> inGameNotices.show(notice) },
            onFastForwardRelease = { hotkeyDispatcher.releaseFastForward() },
            getRetroView = { retroView },
            getResolvedCoreId = { resolvedCoreId },
            getCorePath = { corePath },
            getRomPath = { romPath },
            getGameId = { gameId },
            getGameName = { gameName },
            getRaSessionManager = { achievementBridge.sessionManager }
        )

        window.decorView.holdDrawingUntil { gameReady || isFinishing }
        lifecycleScope.launch { startGame() }
    }

    private suspend fun startGame() {
        if (!parseIntentExtras() || !validateRomFile(File(romPath))) return
        val systemDir = intent.getStringExtra(EXTRA_SYSTEM_DIR)
            ?.let { File(it) }
            ?: AppPaths.libretroSystemDir(filesDir)
        systemDir.mkdirs()
        val savesDir: File
        val statesDir: File
        if (isGuestJoinedSession) {
            val (_, guestSaves, guestStates) = netplay.createScratchDir(cacheDir)
            savesDir = guestSaves
            statesDir = guestStates
        } else {
            val baseSavesDir = intent.getStringExtra(EXTRA_SAVES_DIR)?.let { File(it) }
                ?: AppPaths.libretroSavesDir(filesDir)
            val baseStatesDir = intent.getStringExtra(EXTRA_STATES_DIR)?.let { File(it) }
                ?: AppPaths.libretroStatesDir(filesDir)
            savesDir = variantIsolatedDir(baseSavesDir).apply { mkdirs() }
            statesDir = variantIsolatedDir(baseStatesDir).apply { mkdirs() }
        }

        val game = gameDao.getById(gameId)
        platformId = game?.platformId ?: -1L
        platformSlug = intent.getStringExtra(EXTRA_PLATFORM_SLUG)?.takeIf { it.isNotBlank() }
            ?: game?.platformSlug ?: ""
        inputMapper.platformSlug = platformSlug.takeIf { it.isNotEmpty() }
        ownLiveGame?.let { live ->
            (sessionLink as? com.nendo.argosy.libretro.slot.RemoteGameSessionLink)?.register(
                taskId = taskId,
                gameId = live.gameId,
                variantFileId = live.variantFileId,
                platformSlug = platformSlug,
                startedAtMillis = live.startedAtMillis,
                hardcore = live.hardcore
            )
        }
        activeSaveChannel = activeSaveRepository.getActiveChannel(saveVersionKeys.versionOfSession(gameId, variantFileId.takeIf { it >= 0 }))
        perGameSettingsEnabled = game?.perGameSettingsEnabled == true
        perGameControlsEnabled = game?.perGameControlsEnabled == true
        val globalSettings = builtinPreferencesRepository.getBuiltinEmulatorSettings().first()
        val settings = effectiveLibretroSettingsResolver.getEffectiveSettings(platformId, platformSlug, globalSettings)
        corePath = intent.getStringExtra(EXTRA_CORE_PATH)!!
        resolvedCoreId = resolveCoreIdFromPath(corePath)
        if (DsScreenLayoutOptions.appliesTo(resolvedCoreId)) dsScreenLayouts = dsScreenLayoutPreferences.layouts.first()

        initializeSaveState(savesDir, statesDir, game, activeSaveChannel)
        if (isFinishing) return
        if (hardcoreMode) {
            com.nendo.argosy.DualScreenManagerHolder.instance?.sessionQuickActions = null
        }
        touchSettingsState = globalSettings
        var lastLockOrientation = globalSettings.touchControlsLockOrientation
        var lastShow = globalSettings.showTouchControlsWhenNoGamepad
        lifecycleScope.launch {
            builtinPreferencesRepository.getBuiltinEmulatorSettings().collect {
                touchSettingsState = it
                gyroAim.configure(it.gyroAimInvertX, it.gyroAimInvertY, it.gyroAimSensitivity)
                if (it.touchControlsLockOrientation != lastLockOrientation) {
                    lastLockOrientation = it.touchControlsLockOrientation
                    applyOrientationLock(it.touchControlsLockOrientation)
                }
                if (it.showTouchControlsWhenNoGamepad != lastShow) {
                    lastShow = it.showTouchControlsWhenNoGamepad
                    splitColumn?.let { col -> applyPortraitSplit(col) }
                }
                speedrunStartOnReset = it.speedrunStartOnReset
                val newFraction = it.speedrunPanelWidthPercent / 100f
                if (newFraction != speedrunPanelFractionState) {
                    setSpeedrunPanelFraction(newFraction)
                }
                if (sidePanelSideState != it.speedrunPanelSide) {
                    sidePanelSideState = it.speedrunPanelSide
                    splitRow?.let { row -> applySidePanelSplit(row) }
                }
            }
        }
        applyOrientationLock(globalSettings.touchControlsLockOrientation)
        lifecycleScope.launch {
            displayPreferencesRepository.preferences
                .map { it.screenOrientation }
                .distinctUntilChanged()
                .collect { mode ->
                    screenOrientationMode = mode
                    applyOrientationLock(touchSettingsState.touchControlsLockOrientation)
                }
        }
        autoSaveEnabled = settings.autoSaveState && !isGuestJoinedSession
        hwCoreSaveStatesEnabled = settings.hwCoreSaveStatesEnabled
        initializeInputHandlers()
        initializeVideoSettings(globalSettings, settings)
        detectBFICapability()

        if (!isHwCore) {
            com.nendo.argosy.DualScreenManagerHolder.instance?.registerLiveMoveHost(liveMoveHost)
        }
        loadCoreOptionOverrides()
        loadControllerTypes()
        val microphoneGranted = isMicrophoneGranted()
        createRetroView(corePath, systemDir, savesDir, settings, restoredSram, microphoneGranted)
        requestMicrophoneOnFirstUse(microphoneGranted)
        achievementBridge = LibretroAchievementBridge(
            gameDao = gameDao,
            overlayWriter = gameOverlayWriter,
            achievementDao = achievementDao,
            raRepository = raRepository,
            verifyRAGameIdUseCase = verifyRAGameIdUseCase,
            achievementUpdateBus = achievementUpdateBus,
            ambientLedManager = ambientLedManager,
            socialRepository = socialRepository,
            scope = lifecycleScope,
            context = this
        )
        netplay.start()
        if (netplay.isCoreSupported()) {
            (sessionLink as? com.nendo.argosy.libretro.slot.RemoteGameSessionLink)?.requestFriends()
        }
        setupRetroViewListeners()
        audioController = LibretroAudioController(this, getRetroView = { retroView })
        configureRetroView(settings)
        audioController.requestAudioFocus()
        inputConfig = InputConfigCoordinator(
            inputConfigRepository = inputConfigRepository,
            portResolver = portResolver,
            inputMapper = inputMapper,
            platformSlug = platformSlug,
            coreId = resolvedCoreId,
            gameId = perGameMappingId,
            limitHotkeysToPlayer1 = limitHotkeysToPlayer1,
            controllerTypeForPort = { port -> appliedControllerTypes[port] ?: effectiveControllerType(port) },
            scope = lifecycleScope,
            onHotkeysResolved = { hotkeys ->
                if (::retroView.isInitialized) retroView.sunSensorEnabled = SunLevel.isBound(hotkeys)
            },
            onMappingsResolved = padSessionReporter::onMappings,
            onFiringCombos = padSessionReporter::onHotkeyCombos,
            onSeatsChosen = { if (::controllerNotices.isInitialized) controllerNotices.onSeatsChosen(it) },
            beforePortMove = ::releaseInputOf
        )
        JoyCons.onGameStarted()
        padSessionReporter.start()
        portResolver.setLaunchPad(
            controllerId = intent.getStringExtra(EXTRA_LAUNCH_CONTROLLER_ID),
            isDocked = isDockedDark()
        )
        padSeats = PadSeatPublisher(filesDir, portResolver, lifecycleScope)
        portResolver.addPortClaimedListener { _, _ -> padSeats.publish() }
        inputConfig.initialize(onControllerOrderLoaded = ::promptForSeatsIfNeeded)
        initializeControllerNotices()
        lifecycleScope.launch {
            quickPanelOverlay.isOpen.collect { open -> if (!open) quickPanelOpen = false }
        }

        if (settings.rumbleEnabled) {
            setupRumble()
        }
        if (videoSettings.rewindEnabled && !hardcoreMode) {
            setupRewind(settings)
        }

        initializeCheatManager()
        initializeHotkeyDispatcher()
        initializeSpeedrun()
        motionProcessor = MotionEventProcessor(
            inputMapper = inputMapper,
            portResolver = portResolver,
            videoSettings = videoSettings,
            getRetroView = { retroView },
            rightStickDeadzone = rightStickDeadzoneForPlatform(),
            admitsAnalogKey = keyPressGate::admitsAnalog,
            gyroAim = gyroAim
        )

        arrival.start(gameId, intent.getStringExtra(EXTRA_LAUNCH_BACKDROP))
        buildContentView()
        setUpSecondScreen()

        if (gameId != -1L) {
            openPlaySession(isNewGame = launchMode == LaunchMode.NEW_CASUAL || launchMode == LaunchMode.NEW_HARDCORE)
            cheatManager.loadCheats(hardcoreMode)
            achievementBridge.start(gameId, romPath, hardcoreMode, retroView)
            observeRaSessionMode()
            observeInGameAchievements()
            offerRaSignIn()
        }
        lifecycle.addObserver(retroView)
        gameReady = true
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) resumeGame()
    }

    private fun offerRaSignIn() {
        lifecycleScope.launch {
            if (raRepository.isLoggedIn()) return@launch
            val game = withContext(Dispatchers.IO) { gameDao.getById(gameId) } ?: return@launch
            if (game.achievementCount <= 0) return@launch
            if (!syncPreferencesRepository.claimRaSignInNotice()) return@launch
            showNotice(NotificationSeverity.INFO, R.string.ingame_ra_sign_in_notice)
        }
    }

    private fun initializeControllerNotices() {
        controllerNotices = InGameControllerNotices(
            host = controllerNoticeHost,
            informational = launchPreferences.app.notificationsEnabled && launchPreferences.app.notifyControllers
        )
        portResolver.addPortClaimedListener(seatClaimedListener)
        lifecycleScope.launch(Dispatchers.Main) {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                launch { connectedControllerTracker.controllerEvents.collect(controllerNotices::onEvent) }
                launch { connectedControllerTracker.controllers.collect { controllerNotices.onControllers(it) } }
                launch { seatLoss.run(VirtualPads.status, kotlinx.coroutines.flow.flowOf(true)) { openSeatScreenForLostPad() } }
            }
        }
    }

    private val controllerNoticeHost = object : InGameControllerHost {
        override val isNetplay: Boolean get() = netplay.inSession
        override val isMenuOpen: Boolean get() = isAnyMenuOpen
        override fun seatOf(controllerId: String): Int? = portResolver.seatOf(controllerId)
        override fun takeSeat(controllerId: String, port: Int) {
            portResolver.takeSeat(controllerId, port)
        }
        override fun holdPause(held: Boolean) {
            controllerPauseHeld = held
            if (held) pauseForMenu()
        }
        override fun openMenu() {
            showMenu()
        }
        override fun show(notice: InGameNotice, onDismissed: () -> Unit) {
            inGameNotices.show(notice, onDismissed)
        }
    }

    private fun padIntentOf(event: KeyEvent): PadIntent = when (menuInputHandler.mapKeyToEvent(event.keyCode, event.deviceId)) {
        com.nendo.argosy.ui.input.GamepadEvent.Confirm -> PadIntent.CONFIRM
        com.nendo.argosy.ui.input.GamepadEvent.Back -> PadIntent.BACK
        else -> PadIntent.OTHER
    }

    private fun consumedByControllerNotices(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        if (!::controllerNotices.isInitialized || !device.isPhysicalGamepad()) return false
        return controllerNotices.consumesKey(
            controllerId = controllerIdOf(device),
            name = JoyCons.nameOf(device).orEmpty(),
            keyCode = event.keyCode,
            isDown = event.action == KeyEvent.ACTION_DOWN,
            intent = padIntentOf(event)
        )
    }

    private fun showNotice(severity: NotificationSeverity, @StringRes title: Int, vararg args: Any) {
        inGameNotices.show(InGameNotice(severity = severity, title = NotificationText.Res(title, args.toList())))
    }

    private fun showLauncherNotice(notice: com.nendo.argosy.core.notification.ResolvedNotice) {
        runOnUiThread { inGameNotices.show(notice.asInGameNotice()) }
    }

    /**
     * The hardcore claim follows the server's answer, not the launch flag. hardcoreMode keeps the
     * launch-time restrictions in force either way; only what the session says about itself,
     * on this screen and everywhere the play session is consumed, waits for confirmation.
     */
    private fun observeRaSessionMode() {
        lifecycleScope.launch {
            achievementBridge.sessionMode.collect { mode ->
                val confirmed = mode == RASessionMode.HARDCORE
                if (confirmed == hardcoreConfirmed) return@collect
                hardcoreConfirmed = confirmed
                Log.d(TAG, "[Startup] gameId=$gameId, hardcore confirmed=$confirmed (requested=$hardcoreMode)")
                sessionLink.updateHardcore(gameId, variantFileId.takeIf { it >= 0 }, confirmed)
                val sramLoaded = ::retroView.isInitialized && !retroView.sramLoadFailed
                if (confirmed && casualSaveInHardcore && sramLoaded) {
                    showNotice(NotificationSeverity.INFO, R.string.ingame_libretro_casual_save_in_hardcore)
                }
            }
        }
    }

    private fun observeInGameAchievements() {
        lifecycleScope.launch {
            refreshInGameAchievements()
            achievementUpdateBus.updates.collect { update ->
                if (update.gameId == gameId) refreshInGameAchievements()
            }
        }
    }

    private suspend fun refreshInGameAchievements() {
        val loaded = withContext(Dispatchers.IO) {
            raRepository.getCachedAchievements(gameId).map { it.toAchievementUi() }
        }
        inGameAchievements = loaded
        if (achievementsFocusIndex >= loaded.size) {
            achievementsFocusIndex = (loaded.size - 1).coerceAtLeast(0)
        }
    }

    private suspend fun parseIntentExtras(): Boolean {
        romPath = intent.getStringExtra(EXTRA_ROM_PATH) ?: run { finish(); return false }
        intent.getStringExtra(EXTRA_CORE_PATH) ?: run { finish(); return false }
        gameName = intent.getStringExtra(EXTRA_GAME_NAME) ?: File(romPath).nameWithoutExtension
        gameId = intent.getLongExtra(EXTRA_GAME_ID, -1L)
        inGameDocuments.load(gameId)
        variantFileId = intent.getLongExtra(EXTRA_VARIANT_FILE_ID, -1L)
        if (gameId != -1L) {
            ownLiveGame = LiveGame(
                gameId = gameId,
                variantFileId = variantFileId.takeIf { it >= 0 },
                startedAtMillis = System.currentTimeMillis(),
                hardcore = false
            ).also { liveGame = it }
        }
        discPaths =intent.getStringExtra(EXTRA_DISC_M3U_PATH)
            ?.let { M3uManager.parseAllDiscs(File(it)) } ?: emptyList()
        coreName = intent.getStringExtra(EXTRA_CORE_NAME)
        launchMode = LaunchMode.fromString(intent.getStringExtra(LaunchMode.EXTRA_LAUNCH_MODE))
        launchOrigin = LaunchOrigin.fromString(intent.getStringExtra(LaunchOrigin.EXTRA_LAUNCH_ORIGIN))
        launchPreferences = preferencesRepository.preferences.first()
        secureSavesEnabled = launchPreferences.sync.secureSaves
        if (!secureSavesEnabled && launchMode.isHardcore) {
            launchMode = if (launchMode == LaunchMode.RESUME_HARDCORE) LaunchMode.RESUME else LaunchMode.NEW_CASUAL
        }
        hardcoreMode = launchMode.isHardcore

        if (netplay.parseJoinIntent(intent)) {
            launchMode = LaunchMode.NEW_CASUAL
            hardcoreMode = false
        }

        return true
    }

    private fun validateRomFile(romFile: File): Boolean {
        if (!romFile.exists()) {
            Log.e(TAG, "ROM file not found: $romPath")
            showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_rom_not_found)
            finish()
            return false
        }
        if (!romFile.canRead()) {
            Log.e(TAG, "ROM file not readable: $romPath")
            showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_rom_not_readable)
            finish()
            return false
        }
        Log.d(TAG, "ROM validated: exists=${romFile.exists()}, size=${romFile.length()}, path=$romPath")
        return true
    }

    private fun variantIsolatedDir(baseDir: File): File =
        com.nendo.argosy.data.emulator.VersionFolders.of(baseDir, variantFileId.takeIf { it >= 0 })

    /**
     * Stamps a live state file with the signed-in account as soon as the core writes it.
     *
     * The built-in core's state directory is device-global, so without this the next account to
     * end a session here discovers the file, finds no ownership record, and adopts and uploads it
     * as their own. Recording at session end would leave that window open across a crash.
     */
    private fun recordStateOwnership(slotNumber: Int, stateFile: File, channelName: String?) {
        if (gameId < 0) return
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            stateOwnershipTracker.record(
                statePath = stateFile.absolutePath,
                emulatorId = EmulatorRegistry.BUILTIN_ID,
                contentHash = null,
                slot = com.nendo.argosy.data.sync.LiveStateSlot(
                    gameId, saveVersionKeys.ofSession(gameId, variantFileId.takeIf { it >= 0 }), slotNumber, channelName, resolvedCoreId
                )
            )
        }
    }

    private fun publishSessionControls() {
        if (!::saveStateManager.isInitialized) return
        val dsm = com.nendo.argosy.DualScreenManagerHolder.instance ?: return
        val quickStates = saveStateManager.getQuickRingInfoList().map { slot ->
            com.nendo.argosy.ui.dualscreen.dashboard.DashboardQuickState(
                slotNumber = slot.slotNumber,
                savedAtMillis = slot.timestamp ?: 0L,
                screenshotPath = slot.screenshotFile?.absolutePath
            )
        }
        dsm.updateSessionControls(
            com.nendo.argosy.ui.dualscreen.dashboard.SessionControls(
                quickStates = quickStates,
                cheatsAvailable = !hardcoreMode && PlatformWeightRegistry.supportsCheats(platformSlug),
                settingsAvailable = true
            )
        )
    }

    private fun clearStateOwnership(stateFile: File) {
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            stateOwnershipTracker.clear(stateFile.absolutePath, EmulatorRegistry.BUILTIN_ID)
        }
    }

    private suspend fun initializeSaveState(
        savesDir: File,
        statesDir: File,
        game: com.nendo.argosy.data.local.entity.GameEntity?,
        channelName: String?
    ) {
        val version = saveVersionKeys.versionOfSession(gameId, variantFileId.takeIf { it >= 0 })
        val playedGame = if (variantFileId >= 0) versionFiles.resolve(version)?.game else game
        val sramPath = File(savesDir, "${File(romPath).nameWithoutExtension}.srm").absolutePath
        val primarySavePath = coreName?.let { layout ->
            withContext(Dispatchers.IO) {
                saveUnitResolver.expectedPrimaryPath(sramPath, layout, platformSlug, File(romPath).name, playedGame)
            }
        } ?: sramPath
        saveStateManager = SaveStateManager(
            savesDir = savesDir,
            statesDir = statesDir,
            romPath = romPath,
            version = version,
            activeSaveRepository = activeSaveRepository,
            saveCacheManager = saveCacheManager,
            diskJudge = activeSaveDiskJudge,
            secureSaves = secureSavesEnabled,
            ownerUserId = launchPreferences.sync.rommUserId,
            usesExternalMemcard = SaveStateManager.usesExternalMemcard(platformSlug),
            channelName = channelName,
            primarySavePath = primarySavePath,
            formRepair = if (isGuestJoinedSession) null else SaveStateManager.FormRepair(
                needed = { length ->
                    com.nendo.argosy.data.sync.platform.SigilSaveHandler.needsFormRepair(platformSlug, length)
                },
                repair = { file ->
                    sigilSaveHandler.repairForm(version, EmulatorRegistry.BUILTIN_ID, file) is
                        com.nendo.argosy.data.sync.platform.SigilRestore.Restored
                }
            ),
            onLiveStateWritten = { slot, file ->
                recordStateOwnership(slot, file, channelName)
                publishSessionControls()
            },
            onLiveStateRemoved = { _, file ->
                clearStateOwnership(file)
                publishSessionControls()
            }
        )
        lifecycleScope.launch(Dispatchers.IO) {
            saveStateManager.watchOwnedSaveNames(coreName?.let { layout -> saveUnitResolver.ownedNames(layout, playedGame) })
            saveStateManager.watchCoreSaveFiles(sigilSaveHandler.liveSaveFiles(version, EmulatorRegistry.BUILTIN_ID))
        }
        val restoreResult = coreGate.reserveOffMain {
            saveStateManager.adoptLegacySaveIfMissing()
            if (coreName == "genesis_plus_gx" && isSegaCd()) saveStateManager.adoptSharedSegaCdBramIfMissing()
            saveStateManager.withRtcFromDisk(saveStateManager.restoreSaveForLaunchMode(launchMode))
                .also { saveStateManager.initializeFromExistingSave(it.sramData) }
        }
        restoredSram = restoreResult.sramData
        restoredRtc = restoreResult.rtcData
        casualSaveInHardcore = restoreResult.casualSaveInHardcore
        if (restoreResult.switchToHardcore && secureSavesEnabled) {
            hardcoreMode = true
        }
        lifecycleScope.launch {
            launch { snapshotFlow { netplay.isSpectating }.collect(sessionLink::onSpectatingChanged) }
            snapshotFlow { hardcoreMode }.collect { publishSessionControls() }
        }
        lifecycleScope.launch {
            snapshotFlow { isAnyMenuOpen }.collect { open -> if (open) releaseCoreHeldKeys() }
        }
        lifecycleScope.launch {
            sessionLink.saveWrites.collect {
                val now = System.currentTimeMillis()
                lastSaveWrittenAtMs = now
                if (now - saveWrittenAt > SAVE_INDICATOR_MERGE_MS) saveWrittenAt = now
            }
        }
        lifecycleScope.launch {
            gameOverlayLayouts.resolved(gameId).collect { overlayLayout = it }
        }
        lifecycleScope.launch {
            gameOverlayLayouts.universal.collect { overlayUniversal = it }
        }
    }

    private val overlayLiveSource = com.nendo.argosy.ui.components.overlay.OverlayLiveSource {
        kotlinx.coroutines.flow.combine(
            sessionLink.playClockStart,
            snapshotFlow { lastSaveWrittenAtMs to measuredFps }
        ) { start, (lastSave, fps) ->
            com.nendo.argosy.ui.components.overlay.OverlayLiveInputs(
                sessionStartMs = start?.toEpochMilli(),
                lastSaveAtMs = lastSave,
                fps = fps.takeIf { it > 0 }
            )
        }
    }

    private fun initializeInputHandlers() {
        val inputPrefs = launchPreferences
        menuWrapMode = inputPrefs.controls.menuWrapMode
        lifecycleScope.launch {
            connectedControllerTracker.activePad.collect { pad ->
                glyphs = inputPrefs.buttonGlyphs(pad)
            }
        }
        connectedControllers = inputConfigRepository.observeConnectedControllers()
            .stateIn(lifecycleScope, SharingStarted.Eagerly, emptyList())
        menuInputHandler = LibretroMenuInputHandler(inputPrefs.controls.controllerProfiles)
        com.nendo.argosy.ui.input.applyFeedbackPreferences(inputPrefs, hapticManager, soundManager)
        gamepadInputBridge = LibretroGamepadInputHandler(
            menuInputHandler = menuInputHandler,
            dispatcher = InputDispatcher(hapticManager, soundManager),
            getActiveHandler = { keyboardMenuHandler ?: activeMenuHandler },
            touchEditorDispatcher = { touchControlsEditing.inputDispatcher.takeIf { touchEditMode } },
            isPromptOverEditor = { isMenuOpenOverEditor }
        )
    }

    private fun initializeVideoSettings(
        globalSettings: com.nendo.argosy.data.preferences.BuiltinEmulatorSettings,
        settings: com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
    ) {
        videoSettings = VideoSettingsManager(
            platformId = platformId,
            platformSlug = platformSlug,
            globalSettings = globalSettings,
            platformLibretroSettingsDao = platformLibretroSettingsDao,
            effectiveLibretroSettingsResolver = effectiveLibretroSettingsResolver,
            frameRegistry = frameRegistry,
            scope = lifecycleScope,
            shaderRegistryProvider = { ShaderRegistry(this) },
            getRetroView = { retroView },
            setAudioVolume = { audioController.setVolume(it) }
        )
        videoSettings.applySettings(settings)
        videoSettings.resolveCustomShader(settings)
        limitHotkeysToPlayer1 = settings.limitHotkeysToPlayer1
        confirmReturnHome = settings.confirmReturnHome
        selectAsBack = settings.selectAsBack
        dualScreenMatchSize = settings.dualScreenMatchSize
        videoSettings.onRewindToggled = { enabled ->
            if (enabled && !hardcoreMode) {
                setupRewind(settings)
            } else if (!enabled) {
                rewindSetupJob?.cancel()
                rewindSetupJob = null
                retroView.rewindEnabled = false
                retroView.destroyRewindBuffer()
            }
        }
        videoSettings.onRewindConfigChanged = {
            if (videoSettings.rewindEnabled && !hardcoreMode) {
                retroView.rewindEnabled = false
                retroView.destroyRewindBuffer()
                setupRewind(settings)
            }
        }
        portraitPositionState = settings.portraitPosition
        videoSettings.onPortraitPositionChanged = { value ->
            portraitPositionState = value
            splitColumn?.let { applyPortraitSplit(it) }
        }
        lifecycleScope.launch {
            snapshotFlow { netplay.inSession || sidePanelContent != null }
                .collect { videoSettings.framesSuppressed = it }
        }
        lifecycleScope.launch {
            displayPreferencesRepository.preferences
                .combine(connectedControllerTracker.connectedControllerIds) { prefs, connectedIds ->
                    prefs to isGripAutoControllerConnected(
                        autoEnabled = prefs.gripReserveMode == com.nendo.argosy.data.preferences.GripReserveMode.AUTO,
                        autoControllerIds = prefs.gripAutoControllers.controllerIds,
                        connectedControllerIds = connectedIds
                    )
                }
                .collect { (prefs, autoConnected) ->
                    gripAutoControllersState = prefs.gripAutoControllers
                    if (prefs.gripReserveMode == gripReserveModeState &&
                        prefs.gripReservePercent == gripReservePercentState &&
                        autoConnected == gripAutoControllerConnectedState
                    ) return@collect
                    gripReserveModeState = prefs.gripReserveMode
                    gripReservePercentState = prefs.gripReservePercent
                    gripAutoControllerConnectedState = autoConnected
                    splitColumn?.let { applyPortraitSplit(it) }
                }
        }
    }

    private fun isSegaCd(): Boolean =
        com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug) == "scd"

    private fun onSecondaryDisplay(): Boolean =
        currentDisplayId() != android.view.Display.DEFAULT_DISPLAY

    @Suppress("DEPRECATION")
    private fun currentDisplayId(): Int = windowManager.defaultDisplay.displayId

    private val liveMoveHost = object : com.nendo.argosy.DualScreenManager.LiveMoveHost {
        override fun beforeDisplayMove() = hideSecondScreen()

        override fun displayMoveAbandoned() = rebuildSecondScreen()
    }

    private fun rebuildSecondScreen() {
        if (!::retroView.isInitialized) return
        hideSecondScreen()
        setUpSecondScreen()
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
            showSecondScreen()
        }
    }

    private fun onMovedToDisplay(displayId: Int) {
        hostDisplayId = displayId
        baselineRotation = currentRotationState
        onSecondaryDisplayState = onSecondaryDisplay()
        applyOrientationLock(touchSettingsState.touchControlsLockOrientation)
        rebuildSecondScreen()
        com.nendo.argosy.DualScreenManagerHolder.instance?.onGameMovedToDisplay(displayId)
    }

    private fun detectBFICapability() {
        val displayManager = getSystemService(android.content.Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val display = displayManager.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        canEnableBFI = (display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f) >= 120f
    }

    private fun createRetroView(
        corePath: String,
        systemDir: File,
        savesDir: File,
        settings: com.nendo.argosy.data.preferences.BuiltinEmulatorSettings,
        existingSram: ByteArray?,
        microphoneGranted: Boolean
    ) {
        val effectiveShader = if (settings.shader == "Custom") videoSettings.resolvedCustomShader else settings.shaderConfig
        Log.d(TAG, "[Startup] Creating GLRetroView: core=$coreName, effectiveShader=${effectiveShader::class.simpleName}")
        retroView = GLRetroView(
            this,
            GLRetroViewData(this).apply {
                coreFilePath = corePath
                gameFilePath = romPath
                systemDirectory = systemDir.absolutePath
                savesDirectory = savesDir.absolutePath
                saveRAMState = existingSram
                rtcState = restoredRtc
                shader = effectiveShader
                immersiveMode = ImmersiveMode(
                    blurBrightness = ComponentDefaults.BlurredFill.brightness,
                    enabled = settings.blurredFill
                )
                skipDuplicateFrames = settings.skipDuplicateFrames &&
                    coreName != "dolphin" &&
                    DualScreenOutput.forCore(coreName) == null
                timingFollowsGeometry = coreName == "dolphin"
                preferLowLatencyAudio = settings.lowLatencyAudio
                audioLatencyMs = settings.audioLatencyMs
                forceSoftwareTiming = settings.forceSoftwareTiming
                enableMicrophone = microphoneGranted
                rumbleEventsEnabled = settings.rumbleEnabled
                motionSensorsEnabled = settings.motionEnabled
                coreAccelerometerScale = CoreSensorUnits.accelerometerScale(coreName)
                variables = launchCoreVariables()
                preferVulkan = intent.getBooleanExtra(EXTRA_PREFER_VULKAN, false)
                vulkanDriver = vulkanDriverFromIntent()
            }
        )
        retroView.illuminance = SunLevel.lux(sunLevel)
        if (coreVariablesFromIntent().any { it.key == DOLPHIN_WAIT_FOR_SHADERS && it.value == ENABLED_VALUE }) {
            launchStatus = LaunchStatusPhase.COMPILING_SHADERS
        }
    }

    private fun stepSunLevel(direction: Int) {
        sunLevel = SunLevel.step(sunLevel, direction)
        retroView.illuminance = SunLevel.lux(sunLevel)
        inGameNotices.show(
            InGameNotice(
                severity = NotificationSeverity.INFO,
                title = NotificationText.Res(R.string.ingame_libretro_sun_level, listOf(sunLevel, SunLevel.MAX)),
                key = SUN_LEVEL_NOTICE_KEY
            )
        )
    }

    private fun dsScreenOrientation() = DsScreenLayoutOptions.orientationOf(currentOrientationState)

    private fun dsScreenLayoutVariables(): Map<String, String> =
        DsScreenLayoutOptions.variablesFor(resolvedCoreId, dsScreenLayouts.layoutFor(dsScreenOrientation()))

    private fun launchCoreVariables(): Array<Variable> {
        val launched = coreVariablesFromIntent()
        if (splitOutputForCurrentDisplays() != null) return launched
        val layout = dsScreenLayoutVariables()
        if (layout.isEmpty()) return launched
        val kept = launched.filterNot { it.key in layout }
        return (kept + layout.map { (key, value) -> Variable(key, value) }).toTypedArray()
    }

    private fun applyDsScreenLayout() {
        if (dualScreenOutput != null || !::retroView.isInitialized) return
        dsScreenLayoutVariables().forEach { (key, value) -> retroView.updateVariables(Variable(key, value)) }
    }

    private fun stepDsScreenLayout() {
        if (!DsScreenLayoutOptions.appliesTo(resolvedCoreId) || dualScreenOutput != null) return
        val orientation = dsScreenOrientation()
        val next = dsScreenLayouts.layoutFor(orientation).step()
        dsScreenLayouts = dsScreenLayouts.with(orientation, next)
        applyDsScreenLayout()
        lifecycleScope.launch(Dispatchers.IO) { dsScreenLayoutPreferences.setLayout(orientation, next) }
        inGameNotices.show(
            InGameNotice(
                severity = NotificationSeverity.INFO,
                title = NotificationText.Res(R.string.ingame_libretro_ds_screen_layout, listOf(getString(next.labelRes))),
                key = DS_SCREEN_LAYOUT_NOTICE_KEY
            )
        )
    }

    private fun setupRetroViewListeners() {
        lifecycleScope.launch {
            retroView.getGLRetroErrors().collect { errorCode ->
                val errorRes = when (errorCode) {
                    LibretroDroid.ERROR_LOAD_LIBRARY -> R.string.ingame_libretro_core_error_load_library
                    LibretroDroid.ERROR_LOAD_GAME -> R.string.ingame_libretro_core_error_load_game
                    LibretroDroid.ERROR_GL_NOT_COMPATIBLE -> R.string.ingame_libretro_core_error_gl_incompatible
                    LibretroDroid.ERROR_SERIALIZATION -> R.string.ingame_libretro_core_error_serialization
                    LibretroDroid.ERROR_CHEAT -> R.string.ingame_libretro_core_error_cheat
                    else -> R.string.ingame_libretro_core_error_unknown
                }
                Log.e(TAG, "GLRetroView error: code=$errorCode, message=${getString(errorRes)}")
                Log.e(TAG, "Context: gameId=$gameId, core=$coreName, rom=$romPath")
                gameLoadFailed = true
                arrival.revealed = true
                launchStatus = null
                coreLoadedSuccessfully = false
                showNotice(NotificationSeverity.ERROR, errorRes)
                finish()
            }
        }

        startFpsSampling()
        lifecycleScope.launch {
            retroView.getGLRetroEvents().collect { event ->
                if (event is GLRetroView.GLRetroEvents.FrameRendered && fpsReadoutWanted) {
                    framesSinceSample++
                }
                when (event) {
                    is GLRetroView.GLRetroEvents.SurfaceCreated -> {
                        if (gameLoadFailed) return@collect
                        coreLoadedSuccessfully = true
                        Log.i(TAG, "[Startup] GL surface created - render pipeline ready")
                        watchTuningSignals()
                        videoSettings.applyFrame(videoSettings.currentFrame)
                        videoSettings.applyAspectRatio()
                        videoSettings.applyOverscanCrop()
                        videoSettings.applyRotation()
                    }
                    is GLRetroView.GLRetroEvents.FrameRendered -> {
                        if (!firstFrameRendered) {
                            firstFrameRendered = true
                            arrival.revealed = true
                            audioController.riseFromFirstFrame(lifecycleScope)
                            if (seatPromptVisible) retroView.pauseEmulation()
                            Log.i(TAG, "[Startup] First frame rendered - emulation running successfully")
                            Log.d(TAG, "[Startup] gameId=$gameId, core=$coreName, hardcore=$hardcoreMode")
                            checkStateSupport()
                            readCoreDiscCount()
                            enforceHardcoreCoreSettings()
                            cheatManager.applyAllEnabledCheats(hardcoreMode)
                            if (retroView.isCustomVulkanDriverRejected) {
                                showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_gpu_driver_rejected)
                            }
                            if (retroView.sramLoadFailed) {
                                Log.w(TAG, "[Startup] SRAM failed to load (size mismatch); booting with a fresh save")
                                lifecycleScope.launch {
                                    val coreHasSaveMemory = withContext(Dispatchers.IO) {
                                        withLiveCore { view -> view.serializeSRAM().isNotEmpty() } == true
                                    }
                                    if (coreHasSaveMemory) {
                                        showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_sram_load_failed_fresh_save)
                                    }
                                }
                                saveStateManager.holdWritesForRefusedSave()
                                lifecycleScope.launch(Dispatchers.IO) {
                                    val kept = saveStateManager.preserveUnloadedSave()
                                    Log.i(TAG, "[Startup] Kept the unloaded save as a rollback: $kept")
                                }
                            }
                            corePortDevices = readCorePortDevices()
                            applyControllerTypes()
                            try {
                                attemptAutoRestore()
                            } finally {
                                launchStatus = null
                            }
                            netplay.triggerPendingNetplayJoin()
                            startRollingSave()
                        }
                    }
                }
            }
        }
    }

    private fun configureRetroView(settings: com.nendo.argosy.data.preferences.BuiltinEmulatorSettings) {
        audioController.applyInitialAudioConfig(settings.fastForwardPreservePitch, settings.audioVolumeGain)
        retroView.filterMode = settings.filterMode
        retroView.blackFrameInsertion = settings.blackFrameInsertion
        retroView.portResolver = portResolver
        retroView.keyMapper = inputMapper
    }

    private fun initializeCheatManager() {
        cheatManager = CheatSessionManager(
            gameId = gameId,
            cheatDao = cheatDao,
            gameDao = gameDao,
            cheatsRepository = cheatsRepository,
            canSerialize = { canSerialize },
            isHardcore = { hardcoreMode },
            scope = lifecycleScope,
            withLiveCore = { block -> withLiveCore(block) != null }
        )
        netplay.attachCheatSessionManager(cheatManager)
    }

    private fun initializeHotkeyDispatcher() {
        hotkeyDispatcher = LibretroHotkeyDispatcher(
            hotkeyManager = inputConfig.hotkeyManager,
            videoSettings = videoSettings,
            getRetroView = { retroView },
            showNotice = { notice -> runOnUiThread { inGameNotices.show(notice) } },
            isHardcoreMode = { hardcoreMode },
            canSerialize = { canSerialize },
            isNetplayInSession = { netplay.inSession },
            getNetplayRole = { netplay.role },
            onShowMenu = ::showMenu,
            onQuickSuspend = { quitWithAutoSave {} },
            onCycleCoreOption = { key, direction, values -> cycleCoreOption(key, direction, values) },
            onSendCoreInput = ::sendCoreInput,
            onGameReset = { speedrunTimer.onGameReset(speedrunStartOnReset) },
            onSpeedrunSplit = { speedrunTimer.split() },
            onSpeedrunUndoSplit = { speedrunTimer.undoSplit() },
            onSpeedrunSkipSplit = { speedrunTimer.skipSplit() },
            onSpeedrunToggleTimer = { speedrunTimer.togglePause() },
            onSpeedrunResetTimer = { speedrunTimer.resetRun() },
            onStepSunLevel = ::stepSunLevel,
            onRecenterGyroAim = { gyroAim.recenter() },
            onNextScreenLayout = ::stepDsScreenLayout,
            quickSave = ::quickSaveOffMain,
            quickLoad = { onResult -> loadStateOffMain(saveStateManager::performQuickLoad, onResult) },
            onHotkeyFired = { deferredCoreKeys.clear() }
        )
    }

    private fun initializeSpeedrun() {
        speedrunTimer.onRunEnded = { runEnd ->
            val categoryId = runEnd.categoryId
            if (categoryId != null) {
                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                    speedrunRepository.recordAttempt(
                        categoryId = categoryId,
                        startedAt = runEnd.startedAtEpochMs,
                        completed = runEnd.completed,
                        finalTimeMs = runEnd.finalTimeMs,
                        splitTimesMs = runEnd.splitTimesMs
                    )
                    val refreshed = speedrunRepository.getComparison(
                        categoryId,
                        runEnd.splitTimesMs.size
                    )
                    speedrunTimer.updateComparison(
                        pbSplitTimesMs = refreshed.pbSplitTimesMs,
                        comparisonSplitTimesMs = refreshed.comparisonSplitTimesMs,
                        bestSegmentDurationsMs = refreshed.bestSegmentDurationsMs,
                        pbTimeMs = refreshed.pbTimeMs,
                        attemptCount = refreshed.attemptCount
                    )
                }
            }
        }
    }

    private fun requestSpeedrunArm() {
        lifecycleScope.launch {
            val categories = withContext(kotlinx.coroutines.Dispatchers.IO) {
                speedrunRepository.getCategoriesForGame(gameId)
            }
            if (categories.size <= 1) {
                hideMenu()
                armSpeedrunCategory(categories.firstOrNull()?.id)
            } else {
                speedrunPickerCategories = categories
                speedrunPickerFocusIndex = 0
                menuVisible = false
                speedrunPickerVisible = true
            }
        }
    }

    private fun armSpeedrunCategory(categoryId: Long?) {
        lifecycleScope.launch {
            val armData = withContext(kotlinx.coroutines.Dispatchers.IO) {
                val category = categoryId?.let { id ->
                    speedrunRepository.getCategoriesForGame(gameId).firstOrNull { it.id == id }
                } ?: speedrunRepository.createCategory(
                    gameId = gameId,
                    name = getString(R.string.ingame_libretro_speedrun_default_category_name),
                    segmentNames = (1..5).map { getString(R.string.ingame_libretro_speedrun_default_segment_name, it) }
                ).let { newId -> speedrunRepository.getCategoriesForGame(gameId).first { it.id == newId } }
                val segments = speedrunRepository.getSegmentNames(category.id)
                val comparison = speedrunRepository.getComparison(category.id, segments.size)
                Triple(category, segments, comparison)
            }
            speedrunTimer.arm(
                categoryId = armData.first.id,
                categoryName = armData.first.name,
                segments = armData.second,
                pbSplitTimesMs = armData.third.pbSplitTimesMs,
                comparisonSplitTimesMs = armData.third.comparisonSplitTimesMs,
                bestSegmentDurationsMs = armData.third.bestSegmentDurationsMs,
                pbTimeMs = armData.third.pbTimeMs,
                attemptCount = armData.third.attemptCount
            )
            setSidePanel(com.nendo.argosy.libretro.ui.SidePanelContent.SPEEDRUN)
        }
    }

    /**
     * Counts presented frames and republishes a rate once a second, so the per-frame work stays a
     * single increment and the arithmetic happens on the tick instead.
     */
    private fun startFpsSampling() {
        lifecycleScope.launch {
            var lastSampleMs = android.os.SystemClock.elapsedRealtime()
            while (true) {
                kotlinx.coroutines.delay(FPS_SAMPLE_INTERVAL_MS)
                val now = android.os.SystemClock.elapsedRealtime()
                val elapsed = (now - lastSampleMs).coerceAtLeast(1L)
                val counted = framesSinceSample
                framesSinceSample = 0
                lastSampleMs = now
                if (fpsReadoutWanted) {
                    measuredFps = (counted * 1000L / elapsed).toInt()
                }
            }
        }
    }

    private val fpsReadoutWanted: Boolean
        get() = overlayLayout.layout.let { it.enabled && it.showFps }

    @androidx.compose.runtime.Composable
    private fun GameOverlayLayer(modifier: Modifier) {
        val resolved = overlayLayout
        val sessionStart = sessionLink.playClockStart.collectAsState().value
        val pacing = androidx.compose.runtime.remember {
            gameFrameProbe.pacing(
                com.nendo.argosy.hardware.overlay.gameWindowMatcher(EmulatorRegistry.BUILTIN_PACKAGE)
            ).takeIf { gameFrameProbe.isAvailable }
        }
        val readings = com.nendo.argosy.ui.components.overlay.rememberGameOverlayReadings(
            layout = resolved.layout,
            sessionStartMs = sessionStart?.toEpochMilli(),
            lastSaveAtMs = lastSaveWrittenAtMs,
            counterFps = measuredFps.takeUnless { hotkeyDispatcher.isFastForwarding },
            hardwareReader = hardwareStatsReader,
            pacing = pacing
        )
        com.nendo.argosy.ui.components.overlay.GameOverlay(
            layout = resolved.layout,
            readings = readings,
            modifier = modifier,
            onPlacementChange = { group, placement ->
                lifecycleScope.launch {
                    gameOverlayLayouts.edit(gameId) { it.withPlacement(group, placement) }
                }
            },
            onNoticeClearance = { overlayNoticeClearance = it }
        )
    }

    private fun buildContentView() {
        val splitColumn = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(
                android.widget.Space(this@LibretroActivity),
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    0f
                )
            )
            addView(
                retroView,
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )
            addView(
                android.widget.Space(this@LibretroActivity),
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    0f
                )
            )
        }
        val splitRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            addView(
                android.widget.Space(this@LibretroActivity),
                android.widget.LinearLayout.LayoutParams(
                    0,
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0f
                )
            )
            addView(
                splitColumn,
                android.widget.LinearLayout.LayoutParams(
                    0,
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
            )
            addView(
                android.widget.Space(this@LibretroActivity),
                android.widget.LinearLayout.LayoutParams(
                    0,
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    0f
                )
            )
        }
        val container = FrameLayout(this).apply {
            addView(splitRow, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            addView(
                ComposeView(this@LibretroActivity).apply {
                    setContent { InGameOverlay() }
                },
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        setContentView(container)
        this.splitColumn = splitColumn
        this.splitRow = splitRow
        applyPortraitSplit(splitColumn)
        applySidePanelSplit(splitRow)

        container.post {
            videoSettings.setScreenSize(splitColumn.width, container.height)
            Log.d(TAG, "Game region size: ${splitColumn.width}x${container.height}, aspectRatioMode: ${videoSettings.aspectRatioMode}")
            if (coreLoadedSuccessfully) {
                videoSettings.applyAspectRatio()
                videoSettings.applyOverscanCrop()
                videoSettings.applyRotation()
            }
        }
    }

    private fun applyPortraitSplit(column: android.widget.LinearLayout) {
        val portrait = currentOrientationState == android.content.res.Configuration.ORIENTATION_PORTRAIT
        val overlayWouldShow = touchSettingsState.showTouchControlsWhenNoGamepad && !isGamepadConnectedState
        val position = when {
            !portrait -> "Center"
            portraitPositionState == "Top" -> "Top"
            portraitPositionState == "Center" -> "Center"
            portraitPositionState == "Bottom" -> "Bottom"
            else -> if (overlayWouldShow) "Top" else "Center"
        }
        val reserved = resolveGripReserveFraction(
            enabled = isGripReserveActive(
                mode = gripReserveModeState,
                autoControllerConnected = gripAutoControllerConnectedState
            ),
            percent = gripReservePercentState,
            screenWidthDp = resources.configuration.screenWidthDp,
            screenHeightDp = resources.configuration.screenHeightDp,
            isSecondaryDisplay = onSecondaryDisplay()
        )
        val (topWeight, gameWeight, bottomWeight) = portraitSplitWeights(position, reserved)
        val spacerTop = column.getChildAt(0)
        val spacerBottom = column.getChildAt(2)
        (spacerTop.layoutParams as android.widget.LinearLayout.LayoutParams).weight = topWeight
        (retroView.layoutParams as android.widget.LinearLayout.LayoutParams).weight = gameWeight
        (spacerBottom.layoutParams as android.widget.LinearLayout.LayoutParams).weight = bottomWeight
        spacerTop.layoutParams = spacerTop.layoutParams
        retroView.layoutParams = retroView.layoutParams
        spacerBottom.layoutParams = spacerBottom.layoutParams
        column.requestLayout()
    }

    private val isWideScreen: Boolean
        get() = com.nendo.argosy.ui.theme.aspectRatioClassOf(
            resources.configuration.screenWidthDp,
            resources.configuration.screenHeightDp
        ).isWide

    private fun sidePanelFits(content: com.nendo.argosy.libretro.ui.SidePanelContent?): Boolean {
        val landscape = currentOrientationState != android.content.res.Configuration.ORIENTATION_PORTRAIT
        return when (content) {
            null -> false
            com.nendo.argosy.libretro.ui.SidePanelContent.SPEEDRUN -> landscape && isGamepadConnectedState
            com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH -> landscape && isWideScreen
        }
    }

    private fun applySidePanelSplit(row: android.widget.LinearLayout) {
        val panelWeight = if (sidePanelFits(sidePanelContent)) {
            speedrunPanelFractionState.coerceIn(SPEEDRUN_PANEL_FRACTION_RANGE)
        } else 0f
        val (leftWeight, rightWeight) = if (sidePanelSideState == "Left") {
            panelWeight to 0f
        } else {
            0f to panelWeight
        }
        val spacerLeft = row.getChildAt(0)
        val gameArea = row.getChildAt(1)
        val spacerRight = row.getChildAt(2)
        (spacerLeft.layoutParams as android.widget.LinearLayout.LayoutParams).weight = leftWeight
        (gameArea.layoutParams as android.widget.LinearLayout.LayoutParams).weight = 1f - panelWeight
        (spacerRight.layoutParams as android.widget.LinearLayout.LayoutParams).weight = rightWeight
        spacerLeft.layoutParams = spacerLeft.layoutParams
        gameArea.layoutParams = gameArea.layoutParams
        spacerRight.layoutParams = spacerRight.layoutParams
        row.requestLayout()
        row.post {
            splitColumn?.let { videoSettings.setScreenSize(it.width, it.height) }
            if (coreLoadedSuccessfully) videoSettings.applyAspectRatio()
        }
    }

    private fun setSidePanel(content: com.nendo.argosy.libretro.ui.SidePanelContent?) {
        sidePanelContent = content
        splitRow?.let { applySidePanelSplit(it) }
    }

    private fun setSpeedrunPanelFraction(fraction: Float) {
        speedrunPanelFractionState = fraction.coerceIn(SPEEDRUN_PANEL_FRACTION_RANGE)
        splitRow?.let { applySidePanelSplit(it) }
    }

    private fun openReader(kind: com.nendo.argosy.libretro.ui.InGameDocumentKind) {
        menuVisible = false
        inGameDocuments.open(kind)
        readerKind = kind
    }

    private fun closeReader() {
        val kind = readerKind ?: return
        readerKind = null
        val keptBesideGame = kind == com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH &&
            sidePanelContent == com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH
        if (!keptBesideGame) inGameDocuments.reader(kind).dismiss()
        menuVisible = true
    }

    private fun toggleWalkthroughPanel() {
        if (sidePanelContent == com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH) {
            closeWalkthroughPanel()
        } else {
            inGameDocuments.open(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH)
            setSidePanel(com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH)
        }
    }

    private fun closeWalkthroughPanel() {
        if (sidePanelContent == com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH) setSidePanel(null)
        inGameDocuments.reader(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH).dismiss()
    }


    @androidx.compose.runtime.Composable
    private fun InGameOverlay() {
        ALauncherTheme(isSecondaryDisplay = onSecondaryDisplayState) {
            CompositionLocalProvider(
                LocalGamepadInputHandler provides gamepadInputBridge,
                com.nendo.argosy.ui.input.LocalHintTapDispatch provides remember(gamepadInputBridge) {
                    { button: com.nendo.argosy.ui.components.InputButton ->
                        button.toGamepadEvent()?.let {
                            gamepadInputBridge.dispatch(com.nendo.argosy.ui.input.GamepadInput(it))
                        }
                        Unit
                    }
                },
                com.nendo.argosy.ui.components.friends.LocalPersonAvatars provides
                    socialRepository.avatars.collectAsState().value,
                LocalButtonGlyphs provides glyphs
            ) {
                com.nendo.argosy.libretro.ui.GameArrival(
                    revealed = arrival.revealed && arrival.shown,
                    gameId = gameId.takeIf { it > 0 },
                    gameTitle = gameName.ifBlank { null },
                    coverPath = arrival.coverPath,
                    backdropPath = arrival.backdropPath,
                    contentReady = arrival.ready
                )
                OnScreenControlsHost(
                    session = TouchControlsSession(platformSlug, resolvedCoreId, hwCoreSaveStatesEnabled, isGamepadConnectedState),
                    rotation = TouchControlsRotation(currentOrientationState, currentRotationState, baselineRotation),
                    settings = touchSettingsState,
                    repository = touchLayoutRepository,
                    actions = touchControlActions,
                    editing = touchControlsEditing.takeIf { touchEditMode }
                )
                val speedrunState by speedrunTimer.state.collectAsState()
                val documents by inGameDocuments.available.collectAsState()
                val liveSwapAvailable by (
                    com.nendo.argosy.DualScreenManagerHolder.instance?.liveSwapAvailable
                        ?: androidx.compose.runtime.remember {
                            kotlinx.coroutines.flow.MutableStateFlow(false)
                        }
                    ).collectAsState()
                val panelAlignment = if (sidePanelSideState == "Left") Alignment.CenterStart else Alignment.CenterEnd
                val panelFraction = speedrunPanelFractionState.coerceIn(SPEEDRUN_PANEL_FRACTION_RANGE)
                val shownPanel = sidePanelContent?.takeIf { sidePanelFits(it) }
                if (shownPanel == com.nendo.argosy.libretro.ui.SidePanelContent.SPEEDRUN && speedrunState.armed) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        com.nendo.argosy.libretro.ui.SpeedrunPanel(
                            state = speedrunState,
                            modifier = Modifier
                                .align(panelAlignment)
                                .fillMaxWidth(panelFraction)
                        )
                    }
                }
                val walkthroughInMenu = menuVisible &&
                    menuSection == com.nendo.argosy.libretro.ui.InGameMenuSection.WALKTHROUGH
                if (shownPanel == com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH &&
                    readerKind != com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH &&
                    !walkthroughInMenu
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        com.nendo.argosy.ui.screens.gamedetail.components.DocumentReaderPane(
                            reader = inGameDocuments.reader(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH),
                            showsControllerHints = false,
                            onDismiss = ::closeWalkthroughPanel,
                            modifier = Modifier
                                .align(panelAlignment)
                                .fillMaxHeight()
                                .fillMaxWidth(panelFraction)
                        )
                    }
                }
                if (menuVisible) {
                    val underlay: (@androidx.compose.runtime.Composable () -> Unit)? = if (com.nendo.argosy.ui.common.overlayEditingHere()) {
                        { GameOverlayLayer(Modifier.fillMaxSize().safeDrawingPadding()) }
                    } else {
                        null
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.nendo.argosy.libretro.ui.LocalInGameMenuUnderlay provides underlay
                    ) {
                    activeMenuHandler = InGameMenu(
                        gameName = gameName,
                        coreName = resolvedCoreId?.let { id ->
                            LibretroCoreRegistry.getCoreById(id)?.displayName
                                ?: com.nendo.argosy.data.emulator.EmulatorRegistry
                                    .getCoresForPlatform(platformSlug).firstOrNull { it.id == id }?.displayName
                                ?: id
                        },
                        cheatsAvailable = !hardcoreMode && PlatformWeightRegistry.supportsCheats(platformSlug),
                        achievementsAvailable = inGameAchievements.isNotEmpty(),
                        statesSupported = statesSupported && !hardcoreMode,
                        focusedIndex = menuFocusIndex,
                        onFocusChange = { menuFocusIndex = it },
                        onAction = ::handleMenuAction,
                        isHardcoreMode = hardcoreMode,
                        hardcoreConfirmed = hardcoreConfirmed,
                        availableDiscs = menuDiscCount,
                        netplaySupported = netplay.isCoreSupported() && !hardcoreMode,
                        isInNetplaySession = netplay.inSession,
                        touchControlsVisible = touchSettingsState.showTouchControlsWhenNoGamepad && !isGamepadConnectedState,
                        speedrunAvailable = isGamepadConnectedState &&
                            currentOrientationState != android.content.res.Configuration.ORIENTATION_PORTRAIT,
                        speedrunArmed = speedrunState.armed,
                        hasQuickSave = saveStateManager.hasQuickSave,
                        quickHistoryFocus = menuQuickHistoryFocus,
                        quickHistoryIndex = menuQuickHistoryIndex,
                        quickHistoryEntries = menuQuickHistoryEntries,
                        onQuickHistoryFocusChange = ::setQuickHistoryFocus,
                        onQuickHistoryLoad = ::loadQuickHistorySlot,
                        twoColumnMenu = touchSettingsState.ingameMenuTwoColumn,
                        manualAvailable = com.nendo.argosy.libretro.ui.InGameDocumentKind.MANUAL in documents,
                        walkthroughAvailable = com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH in documents,
                        walkthroughPanelAvailable = !speedrunState.armed &&
                            sidePanelFits(com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH),
                        walkthroughPanelShown = sidePanelContent == com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH,
                        swapScreensAvailable = liveSwapAvailable,
                        openSection = menuSection,
                        onCloseSection = ::closeMenuSection,
                        sectionContent = { section -> menuSectionContent(section) }
                    )
                    }
                }
                readerKind?.let { kind ->
                    val reader = inGameDocuments.reader(kind)
                    activeMenuHandler = androidx.compose.runtime.remember(kind) {
                        reader.inputHandler(onDismiss = ::closeReader)
                    }
                    com.nendo.argosy.ui.screens.gamedetail.components.DocumentReaderPane(
                        reader = reader,
                        showsControllerHints = isGamepadConnectedState,
                        onDismiss = ::closeReader,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (discMenuVisible) {
                    activeMenuHandler = DiscMenu(
                        labels = discMenuLabels,
                        currentIndex = discMenuCurrentIndex,
                        focusedIndex = discMenuFocusIndex,
                        onFocusChange = { discMenuFocusIndex = it },
                        onSelect = { index ->
                            if (index != discMenuCurrentIndex) {
                                swapToDisc(index)
                                val discName = discMenuLabels.getOrNull(index)
                                    ?: getString(R.string.ingame_libretro_disc_swap_fallback_name, index + 1)
                                showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_disc_swap_inserted, discName)
                            }
                            discMenuVisible = false
                            hideMenu()
                        },
                        onDismiss = {
                            discMenuVisible = false
                            menuFocusIndex = 0
                            menuVisible = true
                        }
                    )
                }
                if (speedrunPickerVisible) {
                    activeMenuHandler = DiscMenu(
                        labels = speedrunPickerCategories.map { it.name },
                        currentIndex = -1,
                        focusedIndex = speedrunPickerFocusIndex,
                        onFocusChange = { speedrunPickerFocusIndex = it },
                        onSelect = { index ->
                            speedrunPickerVisible = false
                            speedrunPickerCategories.getOrNull(index)?.let { armSpeedrunCategory(it.id) }
                        },
                        onDismiss = { speedrunPickerVisible = false },
                        title = getString(R.string.ingame_libretro_speedrun_picker_title)
                    )
                }
                if (netplay.modePickerVisible) {
                    activeMenuHandler = NetplayModePickerDialog(
                        focusedIndex = netplay.modePickerFocus,
                        onFocusChange = { netplay.modePickerFocus = it },
                        size = netplay.sizeChoice,
                        onSizeChange = { netplay.sizeChoice = it },
                        onSelect = { mode ->
                            netplay.modePickerVisible = false
                            if (mode == NetplaySessionMode.INVITE_ONLY) netplay.handleInviteFriend() else netplay.handleOpenWithMode(mode)
                        },
                        onDismiss = { netplay.modePickerVisible = false }
                    )
                }
                if (netplay.friendPickerVisible) {
                    activeMenuHandler = NetplayFriendPickerDialog(
                        title = getString(netplay.friendPickerTitle),
                        friends = netplay.friendPickerEntries,
                        focusedIndex = netplay.friendPickerFocus,
                        onFocusChange = { netplay.friendPickerFocus = it },
                        onSelect = netplay::onFriendPicked,
                        onDismiss = { netplay.friendPickerVisible = false }
                    )
                }
                if (netplay.joinRequestVisible) {
                    activeMenuHandler = NetplayJoinRequestDialog(
                        username = netplay.joinRequestName,
                        focusedIndex = netplay.joinRequestFocus,
                        onFocusChange = { netplay.joinRequestFocus = it },
                        onAccept = netplay::handleJoinRequestAccept,
                        onDecline = netplay::handleJoinRequestDecline
                    )
                }
                if (netplay.disconnectPromptVisible) {
                    activeMenuHandler = NetplayHostDisconnectPrompt(
                        peerDisplayName = netplay.disconnectPromptPeer,
                        focusedIndex = netplay.disconnectPromptFocus,
                        onFocusChange = { netplay.disconnectPromptFocus = it },
                        onKeepOpen = netplay::handleKeepSession,
                        onCloseAndEnd = netplay::handleCloseAfterDisconnect
                    )
                }
                if (netplay.qualityWarningVisible) {
                    activeMenuHandler = NetplayQualityWarningPrompt(
                        rttMs = netplay.qualityWarningRttMs,
                        jitterMs = netplay.qualityWarningJitterMs,
                        ratingLabel = netplay.qualityWarningLabel,
                        focusedIndex = netplay.qualityWarningFocus,
                        onFocusChange = { netplay.qualityWarningFocus = it },
                        onAccept = netplay::handleQualityAccept,
                        onDecline = netplay::handleQualityDecline
                    )
                }
                netplay.progressState?.let { progress ->
                    activeMenuHandler = NetplayConnectionProgressOverlay(
                        state = progress,
                        onDismiss = { netplay.progressState = null }
                    )
                }
                if (netplay.reconnecting) {
                    NetplayReconnectingOverlay(lastRttMs = netplay.lastRttMs)
                }
                if (shaderChainEditorVisible) {
                    val manager = inGameShaderChainManager
                    if (manager != null) {
                        activeMenuHandler = InGameShaderChainScreen(
                            manager = manager,
                            onDismiss = ::closeInGameShaderChainEditor
                        )
                    }
                }
                if (frameEditorVisible) {
                    val manager = inGameFrameManager
                    if (manager != null) {
                        activeMenuHandler = InGameFrameScreen(
                            manager = manager,
                            isOffline = false,
                            adjustable = videoSettings.isFrameAdjustable(manager.selectedFrameId),
                            adjusting = frameAdjustMode,
                            onToggleAdjust = { frameAdjustMode = !frameAdjustMode },
                            onAdjust = { dx, dy, zoom ->
                                videoSettings.adjustFrame(manager.selectedFrameId, dx, dy, zoom)
                            },
                            onResetAdjust = { videoSettings.resetFrameAdjustment(manager.selectedFrameId) },
                            onConfirm = ::confirmInGameFrameEditor,
                            onDismiss = ::closeInGameFrameEditor
                        )
                    }
                }
                if (autoRestorePromptVisible) {
                    activeMenuHandler = AutoRestorePrompt(
                        focusedIndex = autoRestorePromptFocusIndex,
                        onFocusChange = { autoRestorePromptFocusIndex = it },
                        onRestore = { handleAutoRestoreResponse(true) },
                        onSkip = { handleAutoRestoreResponse(false) }
                    )
                }
                if (seatPromptVisible) {
                    activeMenuHandler = seatPromptInputHandler
                    com.nendo.argosy.ui.screens.settings.components.ControllerOrderModal(
                        controller = controllerSeats,
                        onDismiss = ::closeSeatPrompt,
                        onCancel = ::cancelSeatPrompt,
                        drawsOwnFooter = true,
                        overGame = true,
                        gameFrame = seatPromptFrame,
                        awaitingFrame = seatPromptAwaitingFrame,
                        closing = seatPromptClosing,
                        onClosed = ::hideSeatPrompt
                    )
                }
                if (returnPromptVisible) {
                    activeMenuHandler = returnPromptInputHandler
                }
                com.nendo.argosy.ui.primitives.ArgosyConfirmModal(
                    visible = returnPromptVisible,
                    title = stringResource(R.string.ingame_return_title),
                    message = stringResource(
                        when {
                            netplay.inSession -> R.string.ingame_return_message_netplay
                            keepsGameOpen -> R.string.ingame_return_message_keeps_open
                            else -> R.string.ingame_return_message_closes
                        }
                    ),
                    confirmLabel = stringResource(R.string.ingame_return_confirm),
                    onConfirm = ::returnToArgosy,
                    onDismiss = ::dismissReturnPrompt,
                    focusedIndex = returnPromptFocusIndex
                )
                if (!isAnyMenuOpen) {
                    activeMenuHandler = null
                }
                androidx.compose.runtime.LaunchedEffect(isAnyMenuOpen, controllerPauseHeld) {
                    if (!isAnyMenuOpen && !controllerPauseHeld && !netplay.inSession) {
                        retroView.suppressAutoResume = false
                        retroView.resumeEmulation()
                    }
                }

                var saveMarkShowing by androidx.compose.runtime.remember(saveWrittenAt) {
                    mutableStateOf(saveWrittenAt != 0L)
                }
                com.nendo.argosy.ui.common.OverlayPanelEffect(open = resumeOverlayOpen)
                val playerList = overlayLayout.layout.players
                val overlayPlacements = placeOverlays(
                    listOfNotNull(
                        OverlayRequest(OverlayKind.PLAYER_LIST, playerList.corner).takeIf { netplay.inSession },
                        OverlayRequest(OverlayKind.NOTICES, launchPreferences.app.noticeCorner),
                        OverlayRequest(OverlayKind.LAUNCH_STATUS, NoticeCorner.BOTTOM_START)
                            .takeIf { launchStatus != null },
                        OverlayRequest(OverlayKind.SAVE_WRITTEN, NoticeCorner.BOTTOM_START)
                            .takeIf { saveMarkShowing }
                    ),
                    com.nendo.argosy.ui.common.ChromeReserve(
                        gameOverlayDp = if (isAnyMenuOpen) emptyMap() else overlayNoticeClearance.mapValues { it.value.value }
                    )
                )
                Box(modifier = Modifier.fillMaxSize()) {
                    if (netplay.inSession && !menuVisible) {
                        val people = netplay.hudPeople()
                        NetplayBorderHud(
                            gameTitle = gameName,
                            sessionMode = netplay.hudSessionMode.takeIf { netplay.role == NetplayMenuRole.Host },
                            averagePingMs = netplay.hudAveragePingMs,
                            players = people.players,
                            spectators = people.spectators,
                            modifier = playerListPlace(overlayPlacements.getValue(OverlayKind.PLAYER_LIST), playerList.floating)
                        )
                    }
                    val noticePlacement = overlayPlacements.getValue(OverlayKind.NOTICES)
                    InGameNoticeOverlay(
                        host = inGameNotices,
                        corner = noticePlacement.corner,
                        isSecondaryDisplay = onSecondaryDisplayState,
                        modifier = Modifier
                            .align(noticePlacement.corner.overlayAlignment)
                            .padding(noticePlacement.bandEdgeInsets()),
                        achievementShowing = achievementBridge.currentUnlock != null || achievementBridge.connectionInfo != null
                    )
                    LaunchStatusLine(phase = launchStatus, placement = overlayPlacements[OverlayKind.LAUNCH_STATUS])
                    RANoticeStack(
                        connectionInfo = achievementBridge.connectionInfo,
                        onConnectionDismissed = achievementBridge::dismissConnectionInfo,
                        unlock = achievementBridge.currentUnlock,
                        onUnlockDismissed = achievementBridge::showNextUnlock,
                        isSecondaryDisplay = onSecondaryDisplayState,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(Dimens.spacingMd)
                    )
                    overlayPlacements[OverlayKind.SAVE_WRITTEN]?.let { placement ->
                        com.nendo.argosy.libretro.ui.SaveWrittenIndicator(
                            writtenAt = saveWrittenAt,
                            onHidden = { saveMarkShowing = false },
                            modifier = Modifier
                                .align(placement.corner.overlayAlignment)
                                .navigationBarsPadding()
                        )
                    }
                }

                if (!isAnyMenuOpen) {
                    GameOverlayLayer(Modifier.fillMaxSize().safeDrawingPadding())
                }

                com.nendo.argosy.ui.components.keyboard.ControllerKeyboardHost(
                    routeInput = { keyboardMenuHandler = it }
                )

                if (isClosing) {
                    ClosingSaveOverlay()
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ClosingSaveOverlay() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) { awaitPointerEvent().changes.forEach { it.consume() } }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                BusyIndicator()
                Text(
                    text = stringResource(R.string.ingame_libretro_closing_overlay_validating),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
            }
        }
    }

    private fun loadCoreOptionOverrides() {
        val coreId = resolvedCoreId ?: return
        if (CoreOptionManifestRegistry.getManifest(coreId) == null) return
        lifecycleScope.launch {
            val (global, perGame) = withContext(Dispatchers.IO) {
                val g = coreOptionsRepository.getOverridesForCore(coreId)
                    .associate { it.optionKey to it.value }
                val pg = if (gameId != -1L) {
                    coreOptionsRepository.getOverridesForGame(gameId, coreId)
                        .associate { it.optionKey to it.value }
                } else {
                    emptyMap()
                }
                g to pg
            }
            coreOptionOverrides = global
            gameCoreOptionOverrides = perGame
        }
    }

    private fun loadControllerTypes() {
        lifecycleScope.launch {
            val (game, platform) = withContext(Dispatchers.IO) {
                val g = if (gameId != -1L) {
                    configureEmulatorUseCase.getControllerTypesForGame(gameId)
                } else {
                    null
                }
                val p = if (platformId != -1L) {
                    configureEmulatorUseCase.getControllerTypesForPlatform(platformId)
                } else {
                    null
                }
                g to p
            }
            val coreId = resolvedCoreId ?: return@launch
            val legacyApplies = ControllerTypeSelection.legacyApplies(platformSlug)
            storedGameControllerTypes = game
            storedPlatformControllerTypes = platform
            gameControllerTypes = ControllerTypeSelection.decode(game, coreId, legacyApplies)
            platformControllerTypes = ControllerTypeSelection.decode(platform, coreId, legacyApplies)
            applyControllerTypes()
        }
    }

    private fun effectiveControllerType(port: Int): Int? =
        (if (perGameControlsEnabled && gameId != -1L) gameControllerTypes[port] else null)
            ?: platformControllerTypes[port]

    /**
     * Pushes the stored per-port device ids into the core, once per load. Never call this while the
     * session is running: `retro_set_controller_port_device` reconfigures emulated hardware, and on
     * a threaded core (Dolphin in dual-core mode) driving it from the GL thread hangs the session
     * with no recovery. Selections made in-game are stored and land on the next launch.
     */
    private fun applyControllerTypes() {
        if (!::retroView.isInitialized) return
        if (!firstFrameRendered) return
        if (appliedControllerTypes.isNotEmpty()) return
        if (corePortDevices.isEmpty()) corePortDevices = readCorePortDevices()
        val applied = mutableMapOf<Int, Int>()
        corePortDevices.indices.forEach { port ->
            val deviceId = effectiveControllerType(port) ?: return@forEach
            if (corePortDevices[port].none { it.id == deviceId }) {
                Log.w(TAG, "Stored controller type $deviceId is not advertised for port $port; ignoring")
                return@forEach
            }
            retroView.queueEvent { retroView.setControllerType(port, deviceId) }
            applied[port] = deviceId
            Log.d(TAG, "Controller type applied: port=$port, device=$deviceId")
        }
        appliedControllerTypes = applied
        if (applied.isNotEmpty() && ::inputConfig.isInitialized) {
            lifecycleScope.launch { inputConfig.refreshInputMappings() }
        }
    }

    private fun readCorePortDevices(): List<List<com.swordfish.libretrodroid.Controller>> =
        runCatching { retroView.getControllers().map { it.toList() } }
            .onFailure { Log.w(TAG, "Could not read controller info from core: ${it.message}") }
            .getOrDefault(emptyList())

    private fun buildControllerPortOptions(): List<ControllerPortOption> {
        val perGame = perGameControlsEnabled && gameId != -1L
        return corePortDevices.mapIndexedNotNull { port, devices ->
            if (devices.size < 2) return@mapIndexedNotNull null
            val stored = if (perGame) gameControllerTypes[port] else platformControllerTypes[port]
            val effective = effectiveControllerType(port)
            val deviceIds = devices.map { it.id }
            ControllerPortOption(
                port = port,
                options = devices.map { it.description ?: getString(R.string.ingame_libretro_controller_port_device_fallback, it.id) },
                selectedIndex = CorePortDeviceCatalog.selectedDeviceIndex(deviceIds, effective),
                autoIndex = CorePortDeviceCatalog.autoDeviceIndex(deviceIds),
                followsAuto = effective == null,
                isOverridden = stored != null,
                pendingRestart = effective != null && effective != appliedControllerTypes[port]
            )
        }
    }

    private fun setControllerType(port: Int, deviceId: Int) {
        val perGame = perGameControlsEnabled && gameId != -1L
        if (perGame) {
            gameControllerTypes = gameControllerTypes + (port to deviceId)
        } else {
            platformControllerTypes = platformControllerTypes + (port to deviceId)
        }
        persistControllerTypes(perGame)
    }

    private fun cycleControllerType(port: Int, direction: Int) {
        val devices = corePortDevices.getOrNull(port) ?: return
        if (devices.isEmpty()) return
        val currentIndex = CorePortDeviceCatalog.selectedDeviceIndex(devices.map { it.id }, effectiveControllerType(port))
        val next = devices[(currentIndex + direction).mod(devices.size)]
        setControllerType(port, next.id)
    }

    private fun selectControllerType(port: Int, optionIndex: Int) {
        val device = corePortDevices.getOrNull(port)?.getOrNull(optionIndex) ?: return
        setControllerType(port, device.id)
    }

    private fun resetControllerType(port: Int) {
        val perGame = perGameControlsEnabled && gameId != -1L
        if (perGame) {
            gameControllerTypes = gameControllerTypes - port
        } else {
            platformControllerTypes = platformControllerTypes - port
        }
        persistControllerTypes(perGame)
    }

    private fun persistControllerTypes(perGame: Boolean) {
        val coreId = resolvedCoreId ?: return
        val legacyApplies = ControllerTypeSelection.legacyApplies(platformSlug)
        val encodedGame = ControllerTypeSelection.update(storedGameControllerTypes, coreId, legacyApplies, gameControllerTypes)
        val encodedPlatform =
            ControllerTypeSelection.update(storedPlatformControllerTypes, coreId, legacyApplies, platformControllerTypes)
        if (perGame) storedGameControllerTypes = encodedGame else storedPlatformControllerTypes = encodedPlatform
        lifecycleScope.launch(Dispatchers.IO) {
            if (perGame) {
                configureEmulatorUseCase.setControllerTypesForGame(gameId, encodedGame)
            } else if (platformId != -1L) {
                configureEmulatorUseCase.setControllerTypesForPlatform(platformId, encodedPlatform)
            }
        }
    }

    private fun buildCoreOptionItems(): List<CoreOptionViewItem> {
        val coreId = resolvedCoreId ?: return emptyList()
        val manifest = CoreOptionManifestRegistry.getManifest(coreId) ?: return emptyList()
        val perGame = perGameSettingsEnabled && gameId != -1L
        val held = splitHeldCoreOptions()
        val rendererKey = (GraphicsBackendRegistry.forCore(coreId) as? GraphicsBackend.CoreOption)?.optionKey
        val launchedRenderer = rendererKey?.let { key -> coreVariablesFromIntent().firstOrNull { it.key == key }?.value }
        val argosyOwned = DsScreenLayoutOptions.hiddenKeys(coreId)
        return manifest.options.filter { def ->
            def.key !in argosyOwned &&
                def.appliesWith { key -> launchedRenderer.takeIf { key == rendererKey } }
        }.map { def ->
            val gameOverride = if (perGame) gameCoreOptionOverrides[def.key] else null
            val globalOverride = coreOptionOverrides[def.key]
            val heldValue = held[def.key]
            CoreOptionViewItem(
                key = def.key,
                displayName = def.displayName,
                description = def.description,
                values = def.values,
                currentValue = heldValue ?: (gameOverride ?: globalOverride)
                    ?.let { def.resolveStored(it) } ?: def.defaultValue,
                isOverridden = heldValue == null &&
                    (if (perGame) gameOverride != null else globalOverride != null),
                valueLabels = def.valueLabels,
                isHeldByDualScreen = heldValue != null
            )
        }
    }

    private fun splitHeldCoreOptions(): Map<String, String> = dualScreenOutput?.coreOptions.orEmpty()

    private fun heldCoreOptions(): Map<String, String> = dualScreenOutput?.coreOptions ?: dsScreenLayoutVariables()

    private fun cycleCoreOption(optionKey: String, direction: Int) =
        cycleCoreOption(optionKey, direction, emptyList())

    private fun cycleCoreOption(optionKey: String, direction: Int, explicitValues: List<String>) {
        if (optionKey in heldCoreOptions()) return
        val coreId = resolvedCoreId ?: return
        val def = CoreOptionManifestRegistry.getManifest(coreId)
            ?.options?.firstOrNull { it.key == optionKey } ?: return
        val rotation = explicitValues.filter { it in def.values }.takeIf { it.isNotEmpty() } ?: def.values
        if (rotation.isEmpty()) return
        val perGame = perGameSettingsEnabled && gameId != -1L
        val stored = (if (perGame) gameCoreOptionOverrides[optionKey] else null)
            ?: coreOptionOverrides[optionKey]
        val current = stored?.let { def.resolveStored(it) } ?: def.defaultValue
        val currentIndex = rotation.indexOf(current).coerceAtLeast(0)
        val newValue = rotation[(currentIndex + direction).mod(rotation.size)]
        if (hardcoreBlocks(optionKey, newValue)) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_core_option_blocked_hardcore)
            return
        }
        val inherited = (if (perGame) coreOptionOverrides[optionKey] else null)
            ?.let { def.resolveStored(it) } ?: def.defaultValue
        if (newValue == inherited) {
            resetCoreOption(optionKey)
            return
        }
        if (perGame) {
            gameCoreOptionOverrides = gameCoreOptionOverrides + (optionKey to newValue)
        } else {
            coreOptionOverrides = coreOptionOverrides + (optionKey to newValue)
        }
        if (::retroView.isInitialized) retroView.updateVariables(Variable(optionKey, newValue))
        lifecycleScope.launch(Dispatchers.IO) {
            if (perGame) {
                coreOptionsRepository.upsertForGame(
                    GameCoreOptionOverrideEntity(gameId, coreId, optionKey, newValue)
                )
            } else {
                coreOptionsRepository.upsert(CoreOptionOverrideEntity(coreId, optionKey, newValue))
            }
        }
    }

    private fun sendCoreInput(retropadId: Int, @Suppress("UNUSED_PARAMETER") mode: CoreInputMode) {
        if (!::retroView.isInitialized) return
        val keyCode = ControllerInputMapper.retroButtonToAndroidKeyCode(retropadId)
        retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, keyCode, 0)
        lifecycleScope.launch {
            delay(CORE_INPUT_PULSE_MS)
            retroView.sendKeyEvent(KeyEvent.ACTION_UP, keyCode, 0)
        }
    }

    private fun resetCoreOption(optionKey: String) {
        if (optionKey in heldCoreOptions()) return
        val coreId = resolvedCoreId ?: return
        val def = CoreOptionManifestRegistry.getManifest(coreId)
            ?.options?.firstOrNull { it.key == optionKey } ?: return
        val perGame = perGameSettingsEnabled && gameId != -1L
        val target = if (perGame) coreOptionOverrides[optionKey] ?: def.defaultValue else def.defaultValue
        if (hardcoreBlocks(optionKey, target)) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_core_option_blocked_hardcore)
            return
        }
        if (perGame) {
            gameCoreOptionOverrides = gameCoreOptionOverrides - optionKey
            val fallback = coreOptionOverrides[optionKey] ?: def.defaultValue
            if (::retroView.isInitialized) retroView.updateVariables(Variable(optionKey, fallback))
            lifecycleScope.launch(Dispatchers.IO) {
                coreOptionsRepository.deleteForGame(gameId, coreId, optionKey)
            }
        } else {
            coreOptionOverrides = coreOptionOverrides - optionKey
            if (::retroView.isInitialized) retroView.updateVariables(Variable(optionKey, def.defaultValue))
            lifecycleScope.launch(Dispatchers.IO) {
                coreOptionsRepository.delete(coreId, optionKey)
            }
        }
    }

    private fun applyPerGameSettingsToggle(enabled: Boolean) {
        if (gameId == -1L) return
        val coreId = resolvedCoreId
        val manifest = coreId?.let { CoreOptionManifestRegistry.getManifest(it) }
        val held = heldCoreOptions()
        val effective = manifest?.options?.map { def ->
            val gameOverride = if (enabled) gameCoreOptionOverrides[def.key] else null
            val stored = gameOverride ?: coreOptionOverrides[def.key]
            Variable(def.key, held[def.key] ?: stored?.let { def.resolveStored(it) } ?: def.defaultValue)
        }.orEmpty()
        if (effective.any { hardcoreBlocks(it.key, it.value) }) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_core_option_blocked_hardcore)
            return
        }
        perGameSettingsEnabled = enabled
        if (::retroView.isInitialized) {
            effective.forEach { retroView.updateVariables(it) }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            gameDao.setPerGameSettingsEnabled(gameId, enabled)
        }
    }

    private fun applyPerGameControlsToggle(enabled: Boolean) {
        if (gameId == -1L) return
        perGameControlsEnabled = enabled
        if (::inputConfig.isInitialized) {
            inputConfig.setGameId(perGameMappingId)
        }
        applyControllerTypes()
        lifecycleScope.launch(Dispatchers.IO) {
            gameDao.setPerGameControlsEnabled(gameId, enabled)
        }
    }

    @androidx.compose.runtime.Composable
    private fun menuSectionContent(section: com.nendo.argosy.libretro.ui.InGameMenuSection): InputHandler =
        when (section) {
            com.nendo.argosy.libretro.ui.InGameMenuSection.STATES -> buildStateManagerScreen()
            com.nendo.argosy.libretro.ui.InGameMenuSection.ACHIEVEMENTS -> InGameAchievements(
                gameName = gameName,
                achievements = inGameAchievements,
                focusedIndex = achievementsFocusIndex,
                onFocusChange = { achievementsFocusIndex = it },
                comments = achievementComments,
                onDismiss = ::closeMenuSection
            )
            com.nendo.argosy.libretro.ui.InGameMenuSection.CHEATS -> CheatsScreen(
                cheats = cheatManager.cheats.map { CheatDisplayItem(it.id, it.description, it.code, it.enabled, it.isUserCreated, it.lastUsedAt) },
                variants = cheatManager.variants.map { CheatVariantInfo(it.variantRegion, it.variantVersion, it.cheatCount) },
                selectedVariant = cheatManager.selectedVariant,
                scanner = cheatManager.memoryScanner,
                initialTab = lastCheatsTab,
                onToggleCheat = cheatManager::handleToggleCheat,
                onCreateCheat = cheatManager::handleCreateCheat,
                onUpdateCheat = cheatManager::handleUpdateCheat,
                onDeleteCheat = cheatManager::handleDeleteCheat,
                onSelectVariant = { region, version ->
                    cheatManager.selectVariant(region, version, hardcoreMode)
                },
                onGetRam = { retroView.getSystemRam() },
                onTabChange = { lastCheatsTab = it },
                onDismiss = ::closeMenuSection
            )
            com.nendo.argosy.libretro.ui.InGameMenuSection.SETTINGS -> buildSettingsScreen()
            com.nendo.argosy.libretro.ui.InGameMenuSection.WALKTHROUGH -> buildWalkthroughSection()
            com.nendo.argosy.libretro.ui.InGameMenuSection.NETPLAY -> buildNetplaySection()
        }

    @androidx.compose.runtime.Composable
    private fun buildNetplaySection(): InputHandler {
        val role = netplay.role
        return com.nendo.argosy.libretro.ui.InGameNetplaySection(
            session = com.nendo.argosy.libretro.ui.NetplaySectionSession(
                isInSession = netplay.inSession,
                role = role,
                isReserved = netplay.sessionIsReserved,
                peerConnected = netplay.peerConnected,
                seat = netplay.seat,
                canInvite = netplay.room?.let { it.canInvite && !it.isHidden } == true,
                canRemove = role == NetplayMenuRole.Host && netplay.room?.participants.orEmpty().size > 1
            ),
            players = netplay.menuPlayers(),
            focusedIndex = netplayFocusIndex,
            onFocusChange = { netplayFocusIndex = it },
            onAction = ::handleNetplaySectionAction,
            onDismiss = ::closeMenuSection
        )
    }

    private fun handleNetplaySectionAction(action: com.nendo.argosy.libretro.ui.NetplaySectionAction) {
        hideMenu()
        when (action) {
            com.nendo.argosy.libretro.ui.NetplaySectionAction.OpenServer -> {
                netplay.showModePicker()
            }
            com.nendo.argosy.libretro.ui.NetplaySectionAction.PassController -> netplay.handlePassController()
            com.nendo.argosy.libretro.ui.NetplaySectionAction.TakeController -> netplay.handleTakeController()
            com.nendo.argosy.libretro.ui.NetplaySectionAction.InviteFriend -> netplay.handleInviteFriend()
            com.nendo.argosy.libretro.ui.NetplaySectionAction.RemoveGuest -> netplay.handleRemoveGuest()
            com.nendo.argosy.libretro.ui.NetplaySectionAction.OpenToAllFriends -> netplay.handleClearReservation()
            com.nendo.argosy.libretro.ui.NetplaySectionAction.CloseServer,
            com.nendo.argosy.libretro.ui.NetplaySectionAction.LeaveSession -> netplay.handleCloseSession()
        }
    }

    @androidx.compose.runtime.Composable
    private fun buildWalkthroughSection(): InputHandler {
        val reader = inGameDocuments.reader(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH)
        com.nendo.argosy.ui.screens.gamedetail.components.DocumentReaderPane(
            reader = reader,
            showsControllerHints = isGamepadConnectedState,
            onDismiss = ::closeMenuSection,
            modifier = Modifier.fillMaxSize()
        )
        return androidx.compose.runtime.remember(reader) {
            reader.menuPanelInputHandler(onDismiss = ::closeMenuSection)
        }
    }

    @androidx.compose.runtime.Composable
    private fun buildStateManagerScreen(): InputHandler = InGameStateManager(
        slots = stateManagerSlots,
        channelName = activeSaveChannel,
        focusedIndex = stateManagerFocusIndex,
        viewMode = stateManagerViewMode,
        showDeleteConfirmation = stateManagerShowDelete,
        onFocusChange = { stateManagerFocusIndex = it },
        onViewModeToggle = {
            stateManagerViewMode = when (stateManagerViewMode) {
                StateManagerViewMode.SPLIT -> StateManagerViewMode.CAROUSEL
                StateManagerViewMode.CAROUSEL -> StateManagerViewMode.SPLIT
            }
        },
        onSave = ::handleStateManagerSave,
        onDeleteRequest = { slot ->
            stateManagerDeleteTarget = slot
            stateManagerShowDelete = true
        },
        onDeleteConfirm = {
            if (stateManagerDeleteTarget >= SaveStateManager.AUTO_SLOT) {
                saveStateManager.deleteSlot(stateManagerDeleteTarget)
                stateManagerSlots = saveStateManager.getSlotInfoList()
            }
            stateManagerShowDelete = false
            stateManagerDeleteTarget = -1
        },
        onDeleteCancel = {
            stateManagerShowDelete = false
            stateManagerDeleteTarget = -1
        },
        onDismiss = ::closeMenuSection,
        loadAllowed = !netplay.inSession,
        showLoadConfirmation = stateManagerShowLoadConfirm,
        onLoadRequest = { slot ->
            stateManagerLoadTarget = slot
            stateManagerShowLoadConfirm = true
        },
        onLoadConfirm = {
            stateManagerShowLoadConfirm = false
            handleStateManagerLoad(stateManagerLoadTarget)
        },
        onLoadCancel = { stateManagerShowLoadConfirm = false }
    )

    private fun openMenuSection(section: com.nendo.argosy.libretro.ui.InGameMenuSection) {
        if (menuSection == section) return
        closeMenuSection()
        collapseQuickHistory()
        when (section) {
            com.nendo.argosy.libretro.ui.InGameMenuSection.STATES -> {
                stateManagerSlots = saveStateManager.getSlotInfoList()
                stateManagerFocusIndex = 0
            }
            com.nendo.argosy.libretro.ui.InGameMenuSection.ACHIEVEMENTS -> achievementsFocusIndex = 0
            com.nendo.argosy.libretro.ui.InGameMenuSection.NETPLAY -> netplayFocusIndex = 0
            com.nendo.argosy.libretro.ui.InGameMenuSection.WALKTHROUGH ->
                inGameDocuments.open(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH)
            com.nendo.argosy.libretro.ui.InGameMenuSection.CHEATS,
            com.nendo.argosy.libretro.ui.InGameMenuSection.SETTINGS -> Unit
        }
        menuSection = section
    }

    private fun closeMenuSection() {
        when (menuSection) {
            com.nendo.argosy.libretro.ui.InGameMenuSection.CHEATS -> {
                cheatManager.memoryScanner.markGameRan()
                cheatManager.flushCheatReset()
            }
            com.nendo.argosy.libretro.ui.InGameMenuSection.STATES -> {
                stateManagerShowDelete = false
                stateManagerShowLoadConfirm = false
                stateManagerDeleteTarget = -1
            }
            com.nendo.argosy.libretro.ui.InGameMenuSection.WALKTHROUGH -> {
                if (sidePanelContent != com.nendo.argosy.libretro.ui.SidePanelContent.WALKTHROUGH) {
                    inGameDocuments.reader(com.nendo.argosy.libretro.ui.InGameDocumentKind.WALKTHROUGH).dismiss()
                }
            }
            com.nendo.argosy.libretro.ui.InGameMenuSection.ACHIEVEMENTS -> achievementComments.close()
            com.nendo.argosy.libretro.ui.InGameMenuSection.SETTINGS,
            com.nendo.argosy.libretro.ui.InGameMenuSection.NETPLAY,
            null -> Unit
        }
        menuSection = null
    }

    @androidx.compose.runtime.Composable
    private fun buildSettingsScreen(): InputHandler {
        return InGameSettingsScreen(
            accessor = InGameLibretroSettingsAccessor(
                getCurrentValue = videoSettings::getVideoSettingValue,
                globalValue = videoSettings::getGlobalVideoSettingValue,
                onCycle = videoSettings::cycleVideoSetting,
                onToggle = videoSettings::toggleVideoSetting,
                onReset = videoSettings::resetVideoSetting,
                onActionCallback = { setting ->
                    if (setting.key == "filter" && videoSettings.currentShader == "Custom") {
                        openInGameShaderChainEditor()
                    } else if (setting.key == "frame") {
                        menuVisible = false
                        openInGameFrameEditor()
                    }
                }
            ),
            platformSlug = platformSlug,
            canEnableBFI = canEnableBFI,
            menuWrapMode = menuWrapMode,
            controlsState = InGameControlsState(
                gameSpecificControls = perGameControlsEnabled,
                supportsGameSpecificControls = gameId != -1L,
                controllerPorts = buildControllerPortOptions(),
                rumbleEnabled = videoSettings.currentRumbleEnabled,
                motionEnabled = videoSettings.currentMotionEnabled,
                gyroAimAvailable = gyroAimWanted(),
                gyroAimSensitivity = touchSettingsState.gyroAimSensitivity,
                gyroAimInvertX = touchSettingsState.gyroAimInvertX,
                gyroAimInvertY = touchSettingsState.gyroAimInvertY,
                analogAsDpad = videoSettings.currentAnalogAsDpad,
                dpadAsAnalog = videoSettings.currentDpadAsAnalog,
                limitHotkeysToPlayer1 = limitHotkeysToPlayer1,
                fastForwardMode = videoSettings.fastForwardMode,
                selectAsBack = selectAsBack,
                fastForwardPreservePitch = videoSettings.fastForwardPreservePitch,
                controllerOrderCount = inputConfig.controllerOrderCount,
                gripReserveMode = gripReserveModeState,
                gripReservePercent = gripReservePercentState,
                gripAutoControllers = gripAutoControllersState.controllers,
                touchEnabled = touchSettingsState.showTouchControlsWhenNoGamepad,
                touchOpacityLandscape = touchSettingsState.touchControlsOpacityLandscape,
                touchOpacityPortrait = touchSettingsState.touchControlsOpacityPortrait,
                touchSizeScale = touchSettingsState.touchControlsSizeScale,
                touchHaptic = touchSettingsState.touchControlsHaptic,
                touchLockOrientation = touchSettingsState.touchControlsLockOrientation,
                touchGenesis6Button = touchSettingsState.touchControlsGenesis6Button,
                overlay = overlayLayout,
                overlayUniversal = overlayUniversal,
                overlayGameId = gameId.takeIf { it != -1L },
                overlayCanDrag = !isTelevision(),
                overlayHasRoot = gameFrameProbe.isAvailable
            ),
            overlayLive = com.nendo.argosy.ui.components.overlay.OverlayLiveInputs(
                sessionStartMs = sessionLink.playClockStart.collectAsState().value?.toEpochMilli(),
                lastSaveAtMs = lastSaveWrittenAtMs,
                fps = measuredFps.takeIf { it > 0 }
            ),
            overlayHardwareReader = hardwareStatsReader,
            onControlsAction = ::handleControlsAction,
            coreOptions = buildCoreOptionItems(),
            coreOptionsSupported = resolvedCoreId?.let {
                CoreOptionManifestRegistry.getManifest(it) != null
            } ?: false,
            onCoreOptionCycle = ::cycleCoreOption,
            onCoreOptionReset = ::resetCoreOption,
            perGameSettingsSupported = gameId != -1L && resolvedCoreId?.let {
                CoreOptionManifestRegistry.getManifest(it) != null
            } ?: false,
            perGameSettingsEnabled = perGameSettingsEnabled,
            onTogglePerGameSettings = ::applyPerGameSettingsToggle,
            modalCallbacks = buildModalCallbacks(),
            onDismiss = ::closeMenuSection
        )
    }

    private fun buildModalCallbacks(): InGameModalCallbacks {
        val repo = inputConfig.inputConfigRepository
        return InGameModalCallbacks(
            hotkeys = inputConfig.hotkeyList,
            connectedControllers = connectedControllers,
            activeController = connectedControllerTracker.activeController,
            onHoldActiveController = connectedControllerTracker::holdActiveController,
            lockedProfileIndexFor = { controller ->
                InputDevice.getDevice(controller.deviceId)?.let { device ->
                    MappingPlatforms.ALL.indexOfFirst { it == inputConfig.profileForDevice(device) }
                        .takeIf { index -> index >= 0 }
                }
            },
            onGetMapping = { controller, mappingPlatformId ->
                val device = InputDevice.getDevice(controller.deviceId)
                if (device != null) {
                    ScopedMapping(
                        mapping = repo.getOrCreateExtendedMappingForDevice(device, mappingPlatformId, perGameMappingId),
                        inherited = repo.getInheritedExtendedMappingForDevice(device, mappingPlatformId, perGameMappingId)
                    )
                } else {
                    ScopedMapping()
                }
            },
            onSaveMapping = { controller, mapping, presetName, isAutoDetected, mappingPlatformId ->
                val device = InputDevice.getDevice(controller.deviceId)
                if (device != null) {
                    repo.saveExtendedMapping(device, mapping, presetName, isAutoDetected, mappingPlatformId, perGameMappingId)
                    inputConfig.refreshInputMappings()
                }
            },
            onApplyPreset = { controller, presetName ->
                val device = InputDevice.getDevice(controller.deviceId)
                if (device != null) {
                    repo.applyPreset(device, presetName)
                    inputConfig.refreshInputMappings()
                }
            },
            onSaveHotkey = { action, keyCodes, scopeType, scopeKey ->
                repo.setHotkey(action, keyCodes, scopeType = scopeType, scopeKey = scopeKey)
                inputConfig.refreshHotkeys()
            },
            onClearHotkey = { action, scopeType, scopeKey ->
                repo.clearScopedHotkey(action, scopeType, scopeKey)
                inputConfig.refreshHotkeys()
            },
            onSetHotkeyHoldMs = { action, holdMs, scopeType, scopeKey ->
                repo.setHotkeyHoldMs(action, holdMs, scopeType = scopeType, scopeKey = scopeKey)
                inputConfig.refreshHotkeys()
            },
            coreId = resolvedCoreId,
            coreName = resolvedCoreId?.let { LibretroCoreRegistry.getCoreById(it)?.displayName },
            platformSlug = platformSlug,
            platformName = com.nendo.argosy.data.platform.PlatformDefinitions.deriveDisplayName(platformSlug)?.first,
            coreControls = resolvedCoreId?.let { CoreControlManifestRegistry.getManifest(it)?.controls } ?: emptyList(),
            onSaveCoreControl = { retropadId, mode, keyCodes ->
                resolvedCoreId?.let { coreId ->
                    repo.setCoreControlHotkey(
                        id = null,
                        keyCodes = keyCodes,
                        retropadId = retropadId,
                        mode = mode,
                        coreId = coreId
                    )
                    inputConfig.refreshHotkeys()
                }
            },
            onClearCoreBind = { id ->
                repo.deleteHotkeyById(id)
                inputConfig.refreshHotkeys()
            }
        )
    }

    private fun setupRumble() {
        vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }

        lifecycleScope.launch {
            retroView.getRumbleEvents().collect { event ->
                val strength = maxOf(event.strengthStrong, event.strengthWeak)
                if (strength > 0f) {
                    val amplitude = (strength * 255).toInt().coerceIn(1, 255)
                    val duration = 50L
                    vibrator?.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                }
            }
        }
    }

    private fun startRollingSave() {
        if (!firstFrameRendered || coreDestroyed || isGuestJoinedSession) return
        if (rollingSaveJob?.isActive == true) return
        batterySaveGuard.start()
        rollingSaveJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(ROLLING_SAVE_INTERVAL_MS)
                if (coreDestroyed) break
                withLiveCore { view -> saveStateManager.saveSram(view) }
            }
        }
        saveWriteWatchJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                reportNewlyWrittenSaves()
                delay(SAVE_WRITE_CHECK_INTERVAL_MS)
            }
        }
    }

    private fun reportNewlyWrittenSaves() {
        if (coreDestroyed || isGuestJoinedSession) return
        if (saveStateManager.takeNewlyWrittenSaves()) {
            sessionLink.reportSaveWritten()
            captureSaveScreenshot()
        }
    }

    private fun captureSaveScreenshot() {
        val game = gameId.takeIf { it > 0 } ?: return
        lifecycleScope.launch {
            delay(SAVE_SCREENSHOT_DELAY_MS)
            if (coreDestroyed) return@launch
            val frame = runCatching { retroView.captureRawFrame() }.getOrNull() ?: return@launch
            withContext(Dispatchers.IO) {
                saveScreenshotCapture.store(saveVersionKeys.pictureVersionOf(game, variantFileId.takeIf { it >= 0 }), frame)
                frame.recycle()
            }
        }
    }

    private val batterySaveGuard by lazy { BatterySaveGuard(this, lifecycleScope) { writeSramForLowBattery() } }

    private suspend fun writeSramForLowBattery() {
        if (isGuestJoinedSession || isClosing) return
        withContext(Dispatchers.IO) { withLiveCore { view -> saveStateManager.saveSram(view) } }
    }

    private fun stopRollingSave() {
        batterySaveGuard.stop()
        rollingSaveJob?.cancel()
        rollingSaveJob = null
        saveWriteWatchJob?.cancel()
        saveWriteWatchJob = null
    }

    private fun rewindBudgetBytes(): Long {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return RewindBudget.budgetBytes(memoryInfo.availMem, LibretroBuildbot.processIs64Bit)
    }

    /**
     * Rewind serializes once per frame, so it must not arm before the capability check has run.
     * Waiting on [stateSupportChecked] rather than on SurfaceCreated is what orders the two: the
     * check runs at the first rendered frame, which is strictly after the surface exists, and a
     * rewind toggled on mid-session gets an already-completed signal instead of waiting for a
     * surface event that will not come again.
     */
    private fun setupRewind(settings: BuiltinEmulatorSettings) {
        rewindSetupJob?.cancel()
        rewindSetupJob = lifecycleScope.launch {
            stateSupportChecked.await()
            if (!canSerialize) {
                retroView.rewindEnabled = false
                Log.d(TAG, "Rewind skipped: core=$resolvedCoreId cannot serialize this content")
                return@launch
            }
            val fps = LibretroDroid.getContentFps()
            val duration = RewindBudget.durationSeconds(
                settings.rewindBufferDuration,
                LibretroBuildbot.processIs64Bit
            )
            val maxSlots = (duration * fps).toInt()
            val budget = rewindBudgetBytes()
            retroView.initRewindBuffer(maxSlots, budget)
            retroView.rewindEnabled = true
            retroView.rewindSpeed = settings.rewindSpeed
            Log.d(TAG, "Rewind requested: $maxSlots slots (${duration}s), budget=${budget / (1024 * 1024)}MiB, speed=${settings.rewindSpeed}x")
        }
    }

    private fun setQuickHistoryFocus(focus: QuickHistoryFocus, index: Int) {
        val opening = menuQuickHistoryFocus == QuickHistoryFocus.NONE && focus != QuickHistoryFocus.NONE
        menuQuickHistoryFocus = focus
        menuQuickHistoryIndex = index
        if (opening) refreshQuickHistoryEntries()
    }

    private fun refreshQuickHistoryEntries() {
        quickHistoryLoadJob?.cancel()
        quickHistoryLoadJob = lifecycleScope.launch {
            menuQuickHistoryEntries = withContext(Dispatchers.IO) { saveStateManager.getQuickRingInfoList() }
        }
    }

    private fun collapseQuickHistory() {
        menuQuickHistoryFocus = QuickHistoryFocus.NONE
        menuQuickHistoryIndex = 0
    }

    private fun loadQuickHistorySlot(slotNumber: Int) {
        if (!canSerialize) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_quicktimeline_load_unsupported_core)
            hideMenu()
            return
        }
        loadStateOffMain({ view -> saveStateManager.performSlotLoad(view, slotNumber) }) { loaded ->
            if (loaded) {
                showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_quicktimeline_load_success)
            } else {
                showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_quicktimeline_load_failure)
            }
            hideMenu()
        }
    }

    private fun readCoreDiscCount() {
        if (discPaths.isNotEmpty()) return
        lifecycleScope.launch {
            coreDiscCount = withContext(Dispatchers.IO) { retroView.getAvailableDisks() }
        }
    }

    private fun discLabels(): List<String> =
        if (discPaths.isNotEmpty()) {
            discPaths.map { it.nameWithoutExtension }
        } else {
            (1..coreDiscCount).map { getString(R.string.ingame_libretro_disc_swap_fallback_name, it) }
        }

    private fun openDiscMenu() {
        lifecycleScope.launch {
            val current = withContext(Dispatchers.IO) { retroView.getCurrentDisk() }
            val labels = discLabels()
            discMenuLabels = labels
            discMenuCurrentIndex = current.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
            discMenuFocusIndex = discMenuCurrentIndex
            menuVisible = false
            discMenuVisible = true
        }
    }

    private fun swapToDisc(index: Int) {
        val path = discPaths.getOrNull(index)?.absolutePath
        lifecycleScope.launch(Dispatchers.IO) {
            if (path != null) retroView.changeDisk(index, path) else retroView.changeDisk(index)
        }
    }

    private fun handleMenuAction(action: InGameMenuAction) {
        if (!gameReady) {
            if (action == InGameMenuAction.Quit) finish()
            return
        }
        when (action) {
            InGameMenuAction.SwapDisc -> openDiscMenu()
            InGameMenuAction.Resume -> hideMenu()
            InGameMenuAction.QuickSave -> {
                if (!canSerialize) {
                    showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_menu_quicksave_unsupported_core)
                } else {
                    quickSaveOffMain(pendingScreenshotCopy()) { saved ->
                        if (saved) {
                            showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_menu_quicksave_success)
                        } else {
                            showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_menu_quicksave_failure)
                        }
                    }
                }
                hideMenu()
            }
            InGameMenuAction.QuickLoad -> {
                if (!canSerialize) {
                    showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_menu_quickload_unsupported_core)
                    hideMenu()
                } else {
                    loadStateOffMain(saveStateManager::performQuickLoad) { loaded ->
                        if (loaded) {
                            showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_menu_quickload_success)
                        } else {
                            showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_menu_quickload_failure)
                        }
                        hideMenu()
                    }
                }
            }
            InGameMenuAction.ManageStates -> openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.STATES)
            InGameMenuAction.Settings -> openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.SETTINGS)
            InGameMenuAction.Cheats -> openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.CHEATS)
            InGameMenuAction.Achievements -> openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.ACHIEVEMENTS)
            InGameMenuAction.ViewManual -> openReader(com.nendo.argosy.libretro.ui.InGameDocumentKind.MANUAL)
            InGameMenuAction.ViewWalkthrough -> openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.WALKTHROUGH)
            InGameMenuAction.ToggleWalkthroughPanel -> {
                toggleWalkthroughPanel()
                hideMenu()
            }
            InGameMenuAction.CustomizeTouchControls -> {
                enterTouchEditMode()
            }
            InGameMenuAction.SwapScreens -> {
                hideMenu()
                com.nendo.argosy.DualScreenManagerHolder.instance?.swapRoles()
            }
            InGameMenuAction.Reset -> {
                retroView.reset()
                speedrunTimer.onGameReset(speedrunStartOnReset)
                hideMenu()
            }
            InGameMenuAction.ToggleSpeedrun -> {
                if (speedrunTimer.isArmed) {
                    speedrunTimer.disarm()
                    if (sidePanelContent == com.nendo.argosy.libretro.ui.SidePanelContent.SPEEDRUN) setSidePanel(null)
                    hideMenu()
                } else {
                    requestSpeedrunArm()
                }
            }
            InGameMenuAction.Quit -> quitWithAutoSave {
                awaitSaveFlushWindow()
                withContext(Dispatchers.Main) { menuVisible = false }
            }
            InGameMenuAction.Netplay -> if (!hardcoreMode) {
                openMenuSection(com.nendo.argosy.libretro.ui.InGameMenuSection.NETPLAY)
            }
        }
    }

    private fun resolveCoreIdFromPath(path: String): String? {
        val fileName = File(path).name
        val known = LibretroCoreRegistry.getAllCores().firstOrNull { it.fileName == fileName }
        if (known != null) return known.coreId
        return fileName.removeSuffix("_libretro_android.so")
            .removeSuffix("_libretro.so")
            .takeIf { it.isNotBlank() }
    }

    /**
     * Whether the core can be asked to serialize at all. Every path that reaches retro_serialize
     * has to check this, not just save states: rewind serializes once per frame and cheat removal
     * round-trips a state. A core that cannot serialize the loaded content may take the process
     * with it rather than returning an error - Beetle Saturn aborts inside retro_serialize_size
     * when its second save attempt throws, which no Kotlin catch can absorb.
     */
    private val canSerialize: Boolean
        get() = statesSupported && !hardcoreMode && coreLoadedSuccessfully && !coreDestroyed

    private fun <T> withLiveCore(block: (GLRetroView) -> T): T? = coreGate.withLiveCore {
        if (coreLoadedSuccessfully && ::retroView.isInitialized) block(retroView) else null
    }

    private fun <T> withSerializableCore(block: (GLRetroView) -> T): T? =
        withLiveCore { view -> if (canSerialize) block(view) else null }

    private fun destroyCore() {
        coreGate.destroy { if (::retroView.isInitialized) retroView.destroyNative() }
    }

    private fun endNetplayBeforeCoreDestroy() {
        if (!::netplay.isInitialized) return
        netplay.gracefullyEndIfActive()
        netplay.shutdown()
    }

    private fun runReservedOffMain(work: () -> Unit) {
        val reservation = coreGate.reserve()
        lifecycleScope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            try {
                work()
            } finally {
                reservation.release()
            }
        }
    }

    private fun quickSaveOffMain(screenshot: Bitmap?, onResult: (Boolean) -> Unit) {
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    quickSaveLiveCore(screenshot)
                } finally {
                    screenshot?.recycle()
                }
            }
            onResult(saved)
        }
    }

    private fun quickSaveLiveCore(screenshot: Bitmap?): Boolean {
        val captured = withSerializableCore { view ->
            saveStateManager.serializeStateOf(view)?.let { state -> state to saveStateManager.saveMemoryOf(view) }
        } ?: return false
        return saveStateManager.performQuickSave(captured.first, screenshot, captured.second)
    }

    private fun loadStateOffMain(load: (GLRetroView) -> Boolean, onResult: (Boolean) -> Unit) {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                withSerializableCore { view ->
                    try {
                        load(view)
                    } catch (_: Exception) {
                        false
                    }
                } == true
            }
            onResult(loaded)
        }
    }

    private fun claimAutoState(): Boolean =
        !isGuestJoinedSession && canSerialize && autoSaveEnabled && autoSaveStateCaptured.compareAndSet(false, true)

    private fun autoSaveScreenshot(fallback: Bitmap?): Bitmap? =
        pendingScreenshotCopy() ?: fallback?.let { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }

    private fun performAutoSaveStateAndSram(stateClaimed: Boolean, screenshot: Bitmap?) {
        val captured = withLiveCore { view -> captureAutoSave(view, stateClaimed) }
        val stateData = captured?.first
        if (captured == null || stateData == null) {
            if (stateClaimed) autoSaveStateCaptured.set(false)
            return
        }
        saveStateManager.performSlotSave(SaveStateManager.AUTO_SLOT, stateData, screenshot) { captured.second }
        Log.d(TAG, "Auto-saved state on close")
    }

    private fun captureAutoSave(view: GLRetroView, stateClaimed: Boolean): Pair<ByteArray?, ByteArray?> {
        val stateData = if (stateClaimed) saveStateManager.serializeStateOf(view) else null
        val sram = if (isGuestJoinedSession) {
            SaveStateManager.SramCapture.NotAsked
        } else {
            saveStateManager.saveSramCapturingMemory(view)
        }
        val saveMemory = when (sram) {
            is SaveStateManager.SramCapture.Captured -> sram.bytes
            SaveStateManager.SramCapture.Empty -> null
            SaveStateManager.SramCapture.NotAsked ->
                if (stateData == null || isFinishing) null else saveStateManager.saveMemoryOf(view)
        }
        return stateData to saveMemory
    }

    private fun quitWithAutoSave(captureSaves: Boolean = true, beforeSave: suspend () -> Unit) {
        if (isClosing) return
        isClosing = true
        deferredMenuPause?.cancel()
        val screenshot = if (captureSaves) pendingScreenshotCopy() else null
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                    try {
                        beforeSave()
                        if (captureSaves) performAutoSaveStateAndSram(claimAutoState(), screenshot)
                    } finally {
                        screenshot?.recycle()
                    }
                    endNetplayBeforeCoreDestroy()
                    destroyCore()
                    sessionLink.cacheForQuit()
                }
            } finally {
                finish()
            }
        }
    }

    /**
     * The signal fires only once the verdict is written. Waiters resume undispatched on
     * Main.immediate, so completing this before the checks below would resume them inline while
     * [statesSupported] still holds its initializer, arming rewind on a core the check is about
     * to reject and serializing it before the probe marker exists.
     */
    private fun checkStateSupport() {
        try {
            evaluateStateSupport()
        } finally {
            stateSupportChecked.complete(Unit)
        }
    }

    private fun evaluateStateSupport() {
        if (hardcoreMode) {
            statesSupported = false
            return
        }
        if (!LibretroCoreRegistry.coreStatesAllowed(resolvedCoreId, hwCoreSaveStatesEnabled)) {
            statesSupported = false
            Log.d(TAG, "State support disabled for core=$resolvedCoreId")
            return
        }
        if (com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug) in
            LibretroCoreRegistry.PLATFORMS_WITHOUT_STATE_SUPPORT
        ) {
            statesSupported = false
            Log.d(TAG, "State support disabled for platform=$platformSlug")
            return
        }
        val marker = serializeProbeMarker()
        if (marker.exists()) {
            statesSupported = false
            Log.w(TAG, "State support disabled: probing core=$resolvedCoreId took the process down on an earlier launch")
            return
        }
        val markerWritten = runCatching {
            marker.parentFile?.mkdirs()
            marker.createNewFile()
        }.getOrDefault(false)
        if (!markerWritten) {
            statesSupported = false
            Log.w(TAG, "State support disabled: could not write the serialize probe marker")
            return
        }
        statesSupported = try {
            retroView.getSerializeSize() > 0
        } catch (_: Exception) {
            false
        } finally {
            marker.delete()
        }
        Log.d(TAG, "State support check: statesSupported=$statesSupported")
    }

    /**
     * Determining state support means asking the core, and a core that cannot serialize this
     * content may abort instead of answering - which no catch here can survive. The marker is
     * written before the call and cleared after it returns, so finding one on entry means the
     * previous launch died inside the probe and this core and game must not be asked again. It
     * is deliberately left in place once found: clearing it re-probes on the next launch, which
     * turns a permanent crash into a crash on every other launch.
     */
    private fun serializeProbeMarker(): File =
        File(File(filesDir, "serialize-probe"), "${resolvedCoreId ?: "unknown"}-$gameId")

    private fun handleStateManagerSave(slotNumber: Int) {
        if (slotNumber >= SaveStateManager.QUICK_SLOT_BASE) return
        if (!canSerialize) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_state_save_unsupported_core)
            return
        }
        val screenshot = pendingScreenshotCopy()
        lifecycleScope.launch(Dispatchers.IO) {
            val saved = try {
                val stateData = withSerializableCore { view -> saveStateManager.serializeStateOf(view) }
                stateData?.let {
                    saveStateManager.performSlotSave(slotNumber, it, screenshot) {
                        withLiveCore { view -> saveStateManager.saveMemoryOf(view) }
                    }
                }
            } finally {
                screenshot?.recycle()
            }
            val slots = saveStateManager.getSlotInfoList()
            withContext(Dispatchers.Main) {
                when {
                    saved == null ->
                        showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_state_save_serialize_failed)
                    !saved -> showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_state_save_failure)
                    slotNumber == SaveStateManager.AUTO_SLOT ->
                        showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_state_saved_to_auto)
                    else ->
                        showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_state_saved_to_slot, slotNumber)
                }
                stateManagerSlots = slots
            }
        }
    }

    private fun pendingScreenshotCopy(): Bitmap? =
        pendingSaveScreenshot?.let { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }

    private fun handleStateManagerLoad(slotNumber: Int) {
        if (!canSerialize) {
            showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_state_load_unsupported_core)
            return
        }
        loadStateOffMain({ view -> saveStateManager.performSlotLoad(view, slotNumber) }) { loaded ->
            if (loaded) {
                if (slotNumber == SaveStateManager.AUTO_SLOT) {
                    showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_state_loaded_from_auto)
                } else {
                    showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_state_loaded_from_slot, slotNumber)
                }
                hideMenu()
            } else {
                showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_state_load_failure)
            }
        }
    }

    private suspend fun attemptAutoRestore() {
        if (isGuestJoinedSession) return
        val resumeFile = saveStateManager.getSlotFile(SaveStateManager.RESUME_SLOT)
        if (resumeFile.exists()) {
            if (!canSerialize) {
                Log.w(TAG, "One-shot resume state kept: core=$resolvedCoreId cannot load it in this session")
                return
            }
            launchStatus = LaunchStatusPhase.RESTORING_STATE
            val resumed = withContext(Dispatchers.IO) {
                withSerializableCore { view -> saveStateManager.performSlotLoad(view, SaveStateManager.RESUME_SLOT) }
            } ?: return
            if (resumed) {
                showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_resume_success)
            } else {
                showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_resume_restore_failure)
                Log.w(TAG, "Failed to restore one-shot resume state")
            }
            resumeFile.delete()
            return
        }
        if (launchMode != LaunchMode.RESUME || !canSerialize) return
        val autoFile = saveStateManager.getSlotFile(SaveStateManager.AUTO_SLOT)
        if (!autoFile.exists()) return

        val settings = withContext(Dispatchers.IO) {
            effectiveLibretroSettingsResolver.getEffectiveSettings(platformId, platformSlug)
        }

        if (!settings.autoRestoreState || hardcoreMode || coreDestroyed) return

        launchStatus = LaunchStatusPhase.RESTORING_STATE
        val outcome = withContext(Dispatchers.IO) {
            withSerializableCore { view -> saveStateManager.loadAutoSlotMatchingSave(view) }
        } ?: return
        when (outcome) {
            SaveStateManager.AutoLoadOutcome.LOADED -> {
                showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_auto_restore_success)
                Log.d(TAG, "Auto-restored state from auto slot")
            }
            SaveStateManager.AutoLoadOutcome.KEPT_SAVE -> {
                showNotice(NotificationSeverity.INFO, R.string.ingame_libretro_auto_restore_skipped_for_save)
                Log.i(TAG, "Auto state does not match the save; started from the save")
            }
            SaveStateManager.AutoLoadOutcome.FAILED -> {
                showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_auto_restore_failure)
                Log.w(TAG, "Failed to auto-restore state from auto slot")
            }
        }
    }

    private fun handleAutoRestoreResponse(restore: Boolean) {
        autoRestorePromptVisible = false
        if (restore) {
            if (!canSerialize) {
                showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_auto_restore_response_unsupported_core)
                return
            }
            loadStateOffMain({ view -> saveStateManager.performSlotLoad(view, SaveStateManager.AUTO_SLOT) }) { loaded ->
                if (loaded) {
                    showNotice(NotificationSeverity.SUCCESS, R.string.ingame_libretro_auto_restore_response_success)
                } else {
                    showNotice(NotificationSeverity.ERROR, R.string.ingame_libretro_auto_restore_response_failure)
                }
            }
        }
    }

    private fun openInGameShaderChainEditor() {
        capturedGameFrame = retroView.captureRawFrame()
        retroView.pauseEmulation()

        val registry = ShaderRegistry(this)
        val manager = ShaderChainManager(
            shaderRegistry = registry,
            shaderDownloader = ShaderDownloader(registry.getCatalogDir()),
            previewRenderer = ShaderPreviewRenderer(),
            scope = lifecycleScope,
            previewInputProvider = {
                val frame = capturedGameFrame
                frame?.copy(frame.config ?: Bitmap.Config.ARGB_8888, false)
            },
            sourceStore = com.nendo.argosy.libretro.shader.ShaderSourceStore(
                read = { builtinPreferencesRepository.getShaderSourcesJson().first() },
                write = { json -> builtinPreferencesRepository.setShaderSourcesJson(json) }
            ),
            canImportFiles = false,
            previewsGameFrame = true,
            onChainChanged = { config -> applyShaderChain(config) },
            wrapMode = { menuWrapMode }
        )

        lifecycleScope.launch {
            val settings =
                effectiveLibretroSettingsResolver.getEffectiveSettings(platformId, platformSlug, touchSettingsState)
            if (isClosing || coreDestroyed || !menuVisible) return@launch manager.destroy()
            manager.loadChain(settings.shaderChainJson)
            inGameShaderChainManager = manager
            menuVisible = false
            shaderChainEditorVisible = true
        }
    }

    private fun applyShaderChain(config: ShaderChainConfig) {
        videoSettings.applyCustomChain(config)
    }

    private fun closeInGameShaderChainEditor() {
        val manager = inGameShaderChainManager ?: return
        val config = manager.getChainConfig()
        applyShaderChain(config)
        videoSettings.persistShaderChain(config.toJson())
        manager.destroy()
        inGameShaderChainManager = null
        capturedGameFrame?.recycle()
        capturedGameFrame = null
        shaderChainEditorVisible = false
        menuVisible = true
        Log.d(TAG, "closeInGameShaderChainEditor: done, menu reopened on $menuSection")
    }

    private fun openInGameFrameEditor() {
        val registry = frameRegistry
        var shownFrameId = videoSettings.currentFrame
        val manager = FrameManager(
            frameRegistry = registry,
            frameDownloader = FrameDownloader(registry),
            platformSlug = platformSlug,
            scope = lifecycleScope,
            initialFrameId = videoSettings.currentFrame,
            onFrameChanged = { frameId ->
                if (frameId == shownFrameId) {
                    videoSettings.applyFrame(frameId)
                } else {
                    shownFrameId = frameId
                    videoSettings.resetFrameAdjustment(frameId)
                }
            }
        )
        inGameFrameManager = manager
        retroView.enablePreviewMode()
        frameEditorVisible = true
    }

    private fun confirmInGameFrameEditor() {
        val manager = inGameFrameManager ?: return
        val frameId = manager.selectedFrameId
        videoSettings.currentFrame = frameId
        videoSettings.persistFrame(frameId)
        videoSettings.persistFrameAdjustment()
        if (frameId != null) {
            lifecycleScope.launch {
                val globalSettings = builtinPreferencesRepository.getBuiltinEmulatorSettings().first()
                if (!globalSettings.framesEnabled) {
                    builtinPreferencesRepository.setBuiltinFramesEnabled(true)
                }
            }
        }
        closeInGameFrameEditorInternal()
    }

    private fun closeInGameFrameEditor() {
        lifecycleScope.launch {
            val stored = platformLibretroSettingsDao.getByPlatformId(platformId)
            videoSettings.frameOffsetX = stored?.frameOffsetX ?: 0f
            videoSettings.frameOffsetY = stored?.frameOffsetY ?: 0f
            videoSettings.frameZoom = stored?.frameZoom ?: 1f
            videoSettings.applyFrame(videoSettings.currentFrame)
        }
        closeInGameFrameEditorInternal()
    }

    private fun closeInGameFrameEditorInternal() {
        retroView.disablePreviewMode()
        inGameFrameManager?.destroy()
        inGameFrameManager = null
        frameEditorVisible = false
        frameAdjustMode = false
        menuVisible = true
    }

    private fun handleControlsAction(action: InGameControlsAction) {
        when (action) {
            is InGameControlsAction.SetGameSpecificControls -> applyPerGameControlsToggle(action.enabled)
            is InGameControlsAction.SetRumble -> {
                videoSettings.currentRumbleEnabled = action.enabled
                if (action.enabled) {
                    if (vibrator == null) setupRumble()
                } else {
                    vibrator = null
                }
                videoSettings.persistControlSetting("rumbleEnabled", action.enabled)
            }
            is InGameControlsAction.SetMotion -> {
                videoSettings.currentMotionEnabled = action.enabled
                retroView.motionSensorsEnabled = action.enabled
                syncGyroAim()
                videoSettings.persistControlSetting("motionEnabled", action.enabled)
            }
            is InGameControlsAction.StepGyroAimSensitivity -> {
                val next = com.nendo.argosy.data.preferences.GyroAimSensitivity.step(
                    touchSettingsState.gyroAimSensitivity,
                    action.direction
                )
                lifecycleScope.launch { builtinPreferencesRepository.setBuiltinGyroAimSensitivity(next) }
            }
            is InGameControlsAction.SetGyroAimInvertX -> {
                lifecycleScope.launch { builtinPreferencesRepository.setBuiltinGyroAimInvertX(action.enabled) }
            }
            is InGameControlsAction.SetGyroAimInvertY -> {
                lifecycleScope.launch { builtinPreferencesRepository.setBuiltinGyroAimInvertY(action.enabled) }
            }
            is InGameControlsAction.SetAnalogAsDpad -> {
                videoSettings.currentAnalogAsDpad = action.enabled
                videoSettings.persistControlSetting("analogAsDpad", action.enabled)
            }
            is InGameControlsAction.SetDpadAsAnalog -> {
                videoSettings.currentDpadAsAnalog = action.enabled
                videoSettings.persistControlSetting("dpadAsAnalog", action.enabled)
            }
            is InGameControlsAction.CycleGripReserveMode -> {
                val modes = com.nendo.argosy.data.preferences.GripReserveMode.entries
                val current = modes.indexOf(gripReserveModeState).coerceAtLeast(0)
                val next = modes[(current + action.direction).mod(modes.size)]
                lifecycleScope.launch { displayPreferencesRepository.setGripReserveMode(next) }
            }
            is InGameControlsAction.AddGripAutoController -> {
                lifecycleScope.launch {
                    displayPreferencesRepository.setGripAutoControllers(
                        gripAutoControllersState.with(action.controllerId, action.name)
                    )
                }
            }
            is InGameControlsAction.RemoveGripAutoController -> {
                lifecycleScope.launch {
                    displayPreferencesRepository.setGripAutoControllers(
                        gripAutoControllersState.without(action.controllerId)
                    )
                }
            }
            is InGameControlsAction.AdjustGripReservePercent -> {
                val next = (gripReservePercentState + action.delta)
                    .coerceIn(GRIP_RESERVE_MIN_PERCENT, GRIP_RESERVE_MAX_PERCENT)
                if (next != gripReservePercentState) {
                    lifecycleScope.launch { displayPreferencesRepository.setGripReservePercent(next) }
                }
            }
            is InGameControlsAction.CycleControllerType ->
                cycleControllerType(action.port, action.direction)
            is InGameControlsAction.SelectControllerType ->
                selectControllerType(action.port, action.optionIndex)
            is InGameControlsAction.ResetControllerType ->
                resetControllerType(action.port)
            is InGameControlsAction.SetLimitHotkeys -> {
                limitHotkeysToPlayer1 = action.enabled
                inputConfig.hotkeyManager.setLimitToPlayer1(action.enabled)
                lifecycleScope.launch {
                    builtinPreferencesRepository.setBuiltinLimitHotkeysToPlayer1(action.enabled)
                }
            }
            is InGameControlsAction.SetFastForwardMode -> {
                videoSettings.fastForwardMode = action.mode
                lifecycleScope.launch {
                    builtinPreferencesRepository.setBuiltinFastForwardMode(action.mode)
                }
            }
            is InGameControlsAction.SetSelectAsBack -> {
                selectAsBack = action.mode
                lifecycleScope.launch {
                    builtinPreferencesRepository.setBuiltinSelectAsBack(action.mode)
                }
            }
            is InGameControlsAction.SetFastForwardPreservePitch -> {
                videoSettings.fastForwardPreservePitch = action.enabled
                audioController.setPitchPreservationEnabled(action.enabled)
                lifecycleScope.launch {
                    builtinPreferencesRepository.setBuiltinFastForwardPreservePitch(action.enabled)
                }
            }
            InGameControlsAction.ShowControllerOrder -> openSeatScreen()
            InGameControlsAction.ShowInputMapping,
            InGameControlsAction.ShowGripSettings,
            InGameControlsAction.ShowHotkeys -> {}
            is InGameControlsAction.SetTouchEnabled -> {
                lifecycleScope.launch { builtinPreferencesRepository.setTouchControlsShowWhenNoGamepad(action.enabled) }
            }
            is InGameControlsAction.SetTouchHaptic -> {
                lifecycleScope.launch { builtinPreferencesRepository.setTouchControlsHaptic(action.enabled) }
            }
            is InGameControlsAction.SetTouchLockOrientation -> {
                lifecycleScope.launch { builtinPreferencesRepository.setTouchControlsLockOrientation(action.enabled) }
            }
            is InGameControlsAction.SetTouchGenesis6Button -> {
                lifecycleScope.launch { builtinPreferencesRepository.setTouchControlsGenesis6Button(action.enabled) }
            }
            is InGameControlsAction.SetOverlayEnabled -> {
                lifecycleScope.launch { gameOverlayLayouts.edit(gameId) { it.copy(enabled = action.enabled) } }
            }
            is InGameControlsAction.EditOverlay -> {
                lifecycleScope.launch {
                    gameOverlayLayouts.editIn(action.scope, gameId.takeIf { it != -1L }, action.transform)
                }
            }
            is InGameControlsAction.SetOverlayScope -> if (gameId != -1L) {
                lifecycleScope.launch { gameOverlayLayouts.applyScope(action.scope, gameId) }
            }
            InGameControlsAction.ClearOverlayPerGame -> {
                lifecycleScope.launch { gameOverlayLayouts.clearPerGame(gameId) }
            }
        }
    }

    private val saveFlushWindowMs: Long
        get() = coreName?.let { LibretroCoreRegistry.getCoreById(it)?.saveFlushWindowMs } ?: 0L

    private var menuOpenedAtMs = 0L
    private var deferredMenuPause: kotlinx.coroutines.Job? = null

    private fun pauseForMenu() {
        retroView.suppressAutoResume = true
        val window = saveFlushWindowMs
        if (window <= 0L) {
            retroView.pauseEmulation()
            return
        }
        deferredMenuPause?.cancel()
        deferredMenuPause = lifecycleScope.launch {
            kotlinx.coroutines.delay(window)
            if ((isAnyMenuOpen || controllerPauseHeld) && !isClosing && !coreDestroyed) retroView.pauseEmulation()
        }
    }

    private suspend fun awaitSaveFlushWindow() {
        val window = saveFlushWindowMs
        if (window <= 0L) return
        val remaining = window - (System.currentTimeMillis() - menuOpenedAtMs)
        if (remaining > 0) {
            Log.i(TAG, "[SRAM] holding quit ${remaining}ms so the core can flush its own save file")
            kotlinx.coroutines.delay(remaining)
        }
    }

    private fun showMenu() {
        if (!gameReady) return
        if (!netplay.inSession) {
            menuOpenedAtMs = System.currentTimeMillis()
            pauseForMenu()
        }
        pendingSaveScreenshot?.recycle()
        pendingSaveScreenshot = try { retroView.captureRawFrame() } catch (_: Exception) { null }
        menuDiscCount = if (netplay.inSession) 0 else discCount
        val discSwapShown = menuDiscCount > 1
        menuFocusIndex = if (discSwapShown) 1 else 0
        collapseQuickHistory()
        closeMenuSection()
        menuVisible = true
    }

    private fun hideMenu() {
        menuVisible = false
        collapseQuickHistory()
        quickHistoryLoadJob?.cancel()
        menuQuickHistoryEntries = emptyList()
        closeMenuSection()
        pendingSaveScreenshot?.recycle()
        pendingSaveScreenshot = null
        if (controllerPauseHeld) return
        deferredMenuPause?.cancel()
        deferredMenuPause = null
        if (!netplay.inSession) {
            retroView.suppressAutoResume = false
            retroView.resumeEmulation()
        }
    }

    private fun promptForSeatsIfNeeded(savedOrder: List<com.nendo.argosy.data.local.entity.ControllerOrderEntity>) {
        if (isGuestJoinedSession || netplay.inSession) return
        lifecycleScope.launch {
            val pads = com.nendo.argosy.core.input.currentSeatPads()
            val connected = pads.map { SeatedPad(it.controllerId, it.builtIn) }
            val roster = inputConfigRepository.seatRoster()
            val known = roster + savedOrder.map { it.controllerId }
            ControllerSeating.soloSeat(connected, known)?.let { solo ->
                return@launch inputConfig.seatAlone(pads.first { it.controllerId == solo.controllerId })
            }
            if (!ControllerSeating.shouldPromptForSeats(connected, roster, inputConfigRepository.seatsStale())) return@launch
            openSeatScreen(atLaunch = true)
            retroView.suppressAutoResume = true
            if (firstFrameRendered) retroView.pauseEmulation()
        }
    }

    private fun openSeatScreen(atLaunch: Boolean = false, keeping: List<SeatHolder?>? = null) {
        seatPromptAtLaunch = atLaunch
        seatPromptClosing = false
        controllerSeats.open(keeping)
        if (::controllerNotices.isInitialized) controllerNotices.onSeatScreenOpened()
        seatPromptVisible = true
        captureSeatPromptFrame()
    }

    private fun captureSeatPromptFrame() {
        if (!firstFrameRendered || coreDestroyed) return
        seatPromptAwaitingFrame = true
        lifecycleScope.launch {
            seatPromptFrame = withContext(Dispatchers.IO) { captureFrameOrNull() }
            seatPromptAwaitingFrame = false
        }
    }

    private fun openSeatScreenForLostPad() {
        if (seatPromptVisible || !firstFrameRendered || isGuestJoinedSession) return
        if (::netplay.isInitialized && netplay.inSession) return
        openSeatScreen(keeping = seatsHeldBy(VirtualPads.status.value.pads))
        retroView.suppressAutoResume = true
        retroView.pauseEmulation()
    }

    private fun closeSeatPrompt() {
        seatPromptClosing = true
    }

    private fun hideSeatPrompt() {
        if (::controllerNotices.isInitialized) {
            controllerNotices.onSeatScreenClosed(connectedControllerTracker.controllers.value, controllerSeats.state.value.unplugged)
        }
        seatPromptVisible = false
        seatPromptClosing = false
        seatPromptAtLaunch = false
        seatPromptAwaitingFrame = false
        seatPromptFrame = null
    }

    private fun cancelSeatPrompt() {
        if (seatPromptClosing || !controllerSeats.canClose()) return
        closeSeatPrompt()
        if (seatPromptAtLaunch) quitWithAutoSave(captureSaves = false) {}
    }

    private val seatPromptInputHandler = object : InputHandler {
        override fun onBack(): InputResult {
            cancelSeatPrompt()
            return InputResult.HANDLED
        }
    }

    fun enterTouchEditMode() {
        menuVisible = false
        closeMenuSection()
        touchEditMode = true
    }

    /**
     * Lets the game surface reach the edges of a display with a cutout.
     *
     * The mode has to be written back through [android.view.Window.setAttributes]: the getter hands
     * out the live parameters, so changing the field in place never reaches the window manager and
     * the game stays letterboxed away from the notch.
     */
    private fun allowContentIntoDisplayCutout() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        if (!gameReady) return true
        val event = PadInput.translate(received) ?: return true
        event.actionKey()?.let { return !VirtualPads.status.value.readsActionKeys || actionKeyInput.onKey(it, event) }
        if (com.nendo.argosy.ui.components.keyboard.ControllerKeyboard.typePhysicalKey(event)) return true
        observeVirtualPad(event)
        connectedControllerTracker.noteInput(event)
        if (joyConWaitGate.holdsBack(event) || consumedByControllerNotices(event)) return true
        return dispatchKeyFrom(backAsSelect.translate(event), KeyPressGate.Source.Key, coreBound = true)
    }

    private fun observeVirtualPad(event: android.view.InputEvent) {
        if (VirtualPad.observe(event) && ::inputConfig.isInitialized) {
            lifecycleScope.launch { inputConfig.refreshInputMappings() }
        }
    }

    @SuppressLint("RestrictedApi")
    private fun dispatchKeyFrom(event: KeyEvent, source: KeyPressGate.Source, coreBound: Boolean): Boolean {
        val hotkeysReadRaw = event.isRemappedPadKey()
        if (event.action == KeyEvent.ACTION_UP) {
            val release = keyPressGate.onUp(event.deviceId, event.keyCode, source)
            if (release.toHotkeys && !hotkeysReadRaw && ::hotkeyDispatcher.isInitialized) {
                hotkeyDispatcher.onKeyUp(event.keyCode)
            }
            if (!release.toCore && !isAnyMenuOpen) return true
        } else if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            !isAnyMenuOpen && ::hotkeyDispatcher.isInitialized
        ) {
            val controllerId = event.device?.let { com.nendo.argosy.core.input.seatedControllerIdOf(it) }
            val forward = keyPressGate.onDown(event.deviceId, event.keyCode, source, coreBound) {
                !hotkeysReadRaw && hotkeyDispatcher.onKeyDown(event.keyCode, controllerId)
            }
            if (!forward) return true
        }
        if (isAnyMenuOpen) {
            if (!touchEditMode && isMenuHotkeyEvent(event)) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && menuVisible) hideMenu()
                return true
            }
            if (gamepadInputBridge.handleKeyEvent(event)) return true
            if (menuInputHandler.mapKeyToEvent(event.keyCode, event.deviceId) != null) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isMenuHotkeyEvent(event: KeyEvent): Boolean {
        if (!::hotkeyDispatcher.isInitialized) return false
        val controllerId = event.device?.let { com.nendo.argosy.core.input.seatedControllerIdOf(it) }
        return hotkeyDispatcher.isMenuToggleKey(event.keyCode, controllerId)
    }

    fun dispatchTouchKey(action: Int, keyCode: Int) {
        if (isAnyMenuOpen) return
        val event = KeyEvent(action, keyCode)
        if (action == KeyEvent.ACTION_DOWN) {
            val forward = keyPressGate.onDown(event.deviceId, keyCode, KeyPressGate.Source.Touch, coreBound = true) {
                hotkeyDispatcher.onKeyDown(keyCode, null)
            }
            if (!forward) return
            if (hotkeyDispatcher.isPotentialComboKey(keyCode, null)) {
                deferredCoreKeys.hold(keyCode, event)
                return
            }
            if (retroView.onKeyDown(keyCode, event)) coreHeldKeys[keyCode] = event
        } else {
            val release = keyPressGate.onUp(event.deviceId, keyCode, KeyPressGate.Source.Touch)
            if (release.toHotkeys) hotkeyDispatcher.onKeyUp(keyCode)
            if (!release.toCore) return
            if (deferredCoreKeys.release(keyCode, event)) return
            coreHeldKeys.remove(keyCode)
            retroView.onKeyUp(keyCode, event)
        }
    }

    private fun dispatchTouchHotkey(action: HotkeyAction, pressed: Boolean) {
        if (!gameReady) return
        if (!pressed) hotkeyDispatcher.onTouchHotkeyUp(action)
        else if (!isAnyMenuOpen) hotkeyDispatcher.onTouchHotkeyDown(action)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isAnyMenuOpen) return super.onKeyDown(keyCode, event)

        if (event.repeatCount > 0) {
            if (keyPressGate.isWithheld(event.deviceId, keyCode) || deferredCoreKeys.isHolding(keyCode)) return true
        } else {
            val controllerId = event.device?.let { com.nendo.argosy.core.input.seatedControllerIdOf(it) }
            if (hotkeyDispatcher.isPotentialComboKey(keyCode, controllerId)) {
                deferredCoreKeys.hold(keyCode, event)
                return true
            }
        }

        if (shouldFilterShoulderButton(keyCode, event.device)) return true

        val handled = event.device?.isArgosyKeys() != true && retroView.onKeyDown(keyCode, event)
        if (handled) {
            coreHeldKeys[keyCode] = event
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.repeatCount == 0) startBackHold()
            return true
        }
        if (HomeKeys.isHome(event) && !event.isRemappedPadKey()) {
            if (event.repeatCount == 0) startGuideHold()
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    private val backgroundsOnReturn: Boolean
        get() = keepsGameOpen && !netplay.inSession

    private fun onSystemGuideKey(pressed: Boolean) {
        if (pressed) startGuideHold() else releaseGuideHold()
    }

    private fun onOverlayCombo(overlay: com.nendo.argosy.libretro.slot.GameOverlay) {
        if (!gameReady) return
        when (overlay) {
            com.nendo.argosy.libretro.slot.GameOverlay.QUICK_PANEL -> onBackHeld()
            com.nendo.argosy.libretro.slot.GameOverlay.RESUME -> onGuideHeld()
        }
    }

    private fun startGuideHold() {
        guideHoldJob?.cancel()
        guideHoldFired = false
        guideHoldJob = lifecycleScope.launch {
            delay(SystemHotkeyDetector.GUIDE_HOLD_MS)
            guideHoldFired = true
            onGuideHeld()
        }
    }

    private fun releaseGuideHold(): Boolean {
        val job = guideHoldJob ?: return false
        job.cancel()
        guideHoldJob = null
        if (!guideHoldFired && !isAnyMenuOpen) requestReturn()
        return true
    }

    private fun onGuideHeld() {
        if (isAnyMenuOpen || !gameReady) return
        if (backgroundsOnReturn) openResumeOverlay() else requestReturn()
    }

    private fun requestReturn() {
        if (confirmReturnHome || netplay.inSession) showReturnPrompt() else returnToArgosy()
    }

    private fun openResumeOverlay() {
        resumeOverlayOpen = true
        pauseForMenu()
        sessionLink.showResumeOverlay(gameDisplayId()) { shown ->
            if (!shown && !isFinishing) leaveForArgosy(openRunning = true)
            resumeOverlayOpen = false
        }
    }

    private fun showReturnPrompt() {
        if (!netplay.inSession) {
            menuOpenedAtMs = System.currentTimeMillis()
            pauseForMenu()
        }
        returnPromptFocusIndex = 0
        returnPromptVisible = true
    }

    private fun dismissReturnPrompt() {
        returnPromptVisible = false
    }

    private fun returnToArgosy() {
        returnPromptVisible = false
        if (!backgroundsOnReturn) {
            handleMenuAction(InGameMenuAction.Quit)
            return
        }
        leaveForArgosy(openRunning = false)
    }

    private fun leaveForArgosy(openRunning: Boolean) {
        leavingForHome = true
        lifecycleScope.launch {
            delay(com.nendo.argosy.ui.theme.Motion.durationDrawer / 2 + PROMPT_CLEAR_MARGIN_MS)
            if (isFinishing) return@launch
            val home = com.nendo.argosy.ArgosyHomeIntent.create(this@LibretroActivity, openRunning)
            runCatching { startActivity(home) }.onFailure {
                leavingForHome = false
                Log.w(TAG, "Argosy home could not be shown: ${it.message}")
            }
        }
    }

    private val returnPromptInputHandler = object : InputHandler {
        override fun onLeft(): InputResult {
            returnPromptFocusIndex = 0
            return InputResult.HANDLED
        }

        override fun onRight(): InputResult {
            returnPromptFocusIndex = 1
            return InputResult.HANDLED
        }

        override fun onConfirm(): InputResult {
            if (returnPromptFocusIndex == 1) returnToArgosy() else dismissReturnPrompt()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            dismissReturnPrompt()
            return InputResult.HANDLED
        }

        override fun onUp(): InputResult = InputResult.HANDLED
        override fun onDown(): InputResult = InputResult.HANDLED
        override fun onMenu(): InputResult = InputResult.HANDLED
    }

    private fun startBackHold() {
        backHoldJob?.cancel()
        backHoldFired = false
        backHoldJob = lifecycleScope.launch {
            delay(BACK_HOLD_MS)
            backHoldFired = true
            onBackHeld()
        }
    }

    private fun releaseBackHold(): Boolean {
        val job = backHoldJob ?: return false
        job.cancel()
        backHoldJob = null
        if (!backHoldFired && !isAnyMenuOpen) showMenu()
        return true
    }

    private fun onBackHeld() {
        if (isAnyMenuOpen) return
        val shown = quickPanelOverlay.show(
            gameDisplayId(),
            resultOwner = this,
            tuningControls = slotTuningControls,
            overlayLive = overlayLiveSource,
            bookControls = slotBookControls
        )
        if (!shown) {
            showMenu()
            return
        }
        quickPanelOpen = true
        if (!netplay.inSession) pauseForMenu()
    }

    private fun gameDisplayId(): Int {
        val current = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) display else null
        @Suppress("DEPRECATION")
        return (current ?: windowManager.defaultDisplay).displayId
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && releaseBackHold()) return true
        if (HomeKeys.isHome(event) && !event.isRemappedPadKey() && releaseGuideHold()) return true
        if (isAnyMenuOpen) return super.onKeyUp(keyCode, event)

        if (deferredCoreKeys.release(keyCode, event)) return true

        if (shouldFilterShoulderButton(keyCode, event.device)) return true

        coreHeldKeys.remove(keyCode)
        return (event.device?.isArgosyKeys() != true && retroView.onKeyUp(keyCode, event)) ||
            HomeKeys.isHome(event) ||
            super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(received: MotionEvent): Boolean {
        if (!gameReady) return true
        val event = PadInput.translate(received)
        observeVirtualPad(event)
        connectedControllerTracker.noteInput(event)
        if (joyConWaitGate.holdsBack(event)) return true
        val device = event.device
        if (device != null && ::controllerNotices.isInitialized && device.isPhysicalGamepad() &&
            controllerNotices.consumesMotion(controllerIdOf(device))
        ) {
            return true
        }
        triggerAxisKeyEmitter.emitByAxis(event).forEach { (axis, key) ->
            val analogMapped = device != null && inputMapper.hasAnalogMappingForAxis(device, axis)
            if (!analogMapped || !isAnyMenuOpen) {
                dispatchKeyFrom(key, KeyPressGate.Source.Axis(axis), coreBound = !analogMapped)
            }
        }

        if (isAnyMenuOpen) {
            if (gamepadInputBridge.handleMotionEvent(event) || joyConStickKeys.onMotion(event)) return true
            return super.onGenericMotionEvent(event)
        }

        joyConStickKeys.clear()
        portSticks.onMotion(received)
        val sticksHandled = motionProcessor.processGamepadMotion(event)
        triggerPositions.onMotion(event)
        if (sticksHandled) return true

        return retroView.onGenericMotionEvent(event) || super.onGenericMotionEvent(event)
    }

    private fun watchTuningSignals() {
        if (tuningSignalsJob != null) return
        tuningSignalsJob = lifecycleScope.launch {
            launch {
                androidx.compose.runtime.snapshotFlow { videoSettings.currentBFI }.collect { reportContentFps() }
            }
            androidx.compose.runtime.snapshotFlow { (isAnyMenuOpen || controllerPauseHeld) && !netplay.inSession }
                .collect { paused -> if (gameId != -1L) sessionLink.reportMenuPause(gameId, paused) }
        }
    }

    private fun reportContentFps() {
        if (gameId == -1L) return
        val fps = if (videoSettings.currentBFI) {
            null
        } else {
            LibretroDroid.getContentFps().takeIf { it > 0 }?.let { kotlin.math.round(it).toInt() }
        }
        sessionLink.reportContentFps(gameId, fps)
    }

    private fun openPlaySession(isNewGame: Boolean) {
        playSessionOpened = true
        ownLiveGame?.let { own ->
            val updated = own.copy(hardcore = hardcoreConfirmed)
            if (liveGame === own) liveGame = updated
            ownLiveGame = updated
        }
        sessionLink.startSession(
            com.nendo.argosy.libretro.slot.SessionStartRequest(
                gameId = gameId,
                coreName = coreName,
                isHardcore = hardcoreConfirmed,
                isNewGame = isNewGame,
                isNetplayGuest = isGuestJoinedSession,
                variantFileId = variantFileId.takeIf { it >= 0 },
                origin = launchOrigin
            )
        )
        if (netplay.isSpectating) sessionLink.onSpectatingChanged(true)
        if (coreLoadedSuccessfully) reportContentFps()
    }

    private fun saveAndCloseForHost() {
        val onScreen = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        if (!onScreen && slotIndex > 0) {
            sessionLink.endSessionIfOwned(gameId, variantFileId.takeIf { it >= 0 }, skipSaveSync = isGuestJoinedSession)
            sessionLink.release()
            android.os.Process.killProcess(android.os.Process.myPid())
            return
        }
        if (coreDestroyed || isClosing || !onScreen) {
            finish()
            return
        }
        handleMenuAction(InGameMenuAction.Quit)
    }

    private fun reopenPlaySessionIfEnded() {
        if (!playSessionOpened || gameId == -1L || isFinishing) return
        if (sessionLink.hasActiveSession()) return
        Log.d(TAG, "Game returned after its session ended, opening a new session")
        com.nendo.argosy.DualScreenManagerHolder.instance?.setEmulatorDisplay(currentDisplayId())
        openPlaySession(isNewGame = false)
    }

    private fun refreshKeepsGameOpen() {
        lifecycleScope.launch {
            keepsGameOpen = keepAlivePolicy.keepsAlive(EmulatorRegistry.BUILTIN_PACKAGE)
        }
    }

    override fun onResume() {
        super.onResume()
        leavingForHome = false
        reopenPlaySessionIfEnded()
        sessionLink.onResumed()
        padSessionReporter.onInFront(true)
        JoyCons.setInGame(true)
        refreshKeepsGameOpen()
        autoSaveStateCaptured.set(false)
        window.hideSystemBars()
        if (gameReady) resumeGame()
    }

    private fun resumeGame() {
        padSeats.publish()
        retroView.onResume()
        syncGyroAim()
        setUpSecondScreen()
        showSecondScreen()
        startRollingSave()
    }

    /**
     * Puts the console's lower screen on the other display, for the cores that have one.
     *
     * The crops assume the core's own screen arrangement, so the layout option that produces it is
     * set alongside them rather than left to whatever the user last chose.
     */
    private fun setUpSecondScreen() {
        val output = splitOutputForCurrentDisplays()
        if (output == null) {
            val wasSplit = dualScreenOutput != null
            clearScreenSplit()
            if (wasSplit) applyDsScreenLayout()
            return
        }

        dualScreenOutput = output
        output.coreOptions.forEach { (key, value) ->
            if (hardcoreBlocks(key, value)) {
                achievementBridge.sessionManager?.abandonHardcore("$key=$value")
                showNotice(NotificationSeverity.WARNING, R.string.ingame_libretro_hardcore_off_core_setting, key, value)
            }
            retroView.updateVariables(Variable(key, value))
        }
        retroView.setScreenSplit(output.primary, output.primaryAspect)
        retroView.secondaryCrop = output.secondary
        retroView.secondaryAspectRatio = output.secondaryAspect
        applyMatchedScreens(output, secondScreenDisplay())
    }

    private fun splitOutputForCurrentDisplays(): DualScreenOutput? =
        DualScreenOutput.forCore(resolvedCoreId)
            ?.takeIf {
                !isDockedDark() &&
                    !com.nendo.argosy.util.DesktopMode.isActive(this) &&
                    secondScreenDisplay() != null
            }

    private fun applyMatchedScreens(output: DualScreenOutput, secondDisplay: android.view.Display?) {
        val panels = KnownPanels.forModel()
        @Suppress("DEPRECATION")
        val primaryPanel = windowManager.defaultDisplay.panelSpec(panels)
        val secondaryPanel = secondDisplay?.panelSpec(panels)
        matchedScreens = if (
            dualScreenMatchSize && output.matchesScreenSize && primaryPanel != null && secondaryPanel != null
        ) {
            MatchedScreens.of(primaryPanel, secondaryPanel, output.primaryAspect, output.secondaryAspect)
        } else {
            null
        }
        val column = splitColumn ?: return
        column.post {
            val padding = matchedScreens?.primaryPadding(column.width, column.height)
            column.setPadding(padding?.left ?: 0, padding?.top ?: 0, padding?.right ?: 0, 0)
            column.setBackgroundColor(if (padding != null) android.graphics.Color.BLACK else android.graphics.Color.TRANSPARENT)
        }
    }

    private fun android.view.Display.panelSpec(panels: List<PanelSpec>): PanelSpec? {
        val mode = mode
        return KnownPanels.specFor(panels, mode.physicalWidth, mode.physicalHeight)
    }

    /**
     * Puts the frame back the way a one-screen console needs it. The emulator is a single object
     * for the life of the process, so a split left behind is drawn over the next game loaded.
     */
    private fun clearScreenSplit() {
        dualScreenOutput = null
        matchedScreens = null
        splitColumn?.setPadding(0, 0, 0, 0)
        splitColumn?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        if (!::retroView.isInitialized) return
        retroView.setScreenSplit(null, 0f)
        retroView.secondaryCrop = RectF(0f, 0f, 0f, 0f)
        retroView.secondaryAspectRatio = 0f
    }

    private fun isDockedDark(): Boolean =
        com.nendo.argosy.util.DisplayAffinityHelper.dockedExternalDisplayId(this) != null

    private fun secondScreenDisplay(): android.view.Display? =
        screenCatalog.secondScreenFor(windowManager.defaultDisplay.displayId)
            ?.takeIf { it.displayId != android.view.Display.DEFAULT_DISPLAY }

    /**
     * Rebuilds the second screen's window. Its surface belongs to the display, not to us, so it is
     * taken down whenever this activity leaves and built again on the way back rather than kept.
     */
    private fun showSecondScreen() {
        if (dualScreenOutput == null || secondScreen != null) return
        val display = secondScreenDisplay()
        if (display == null) {
            Log.w(TAG, "Second screen: no display to show on yet")
            return
        }
        val presentation = SecondScreenPresentation(
            context = this,
            display = display,
            arrivesCovered = !arrival.revealed,
            pictureHeightPx = matchedScreens?.secondary?.height,
            onSurfaceChanged = { surface ->
                if (::retroView.isInitialized) retroView.setSecondaryOutput(surface)
            },
            onTouch = { x, y, width, height ->
                val output = dualScreenOutput
                if (output != null && ::retroView.isInitialized) {
                    retroView.sendSecondaryTouch(output.frameTouchAt(x, y, width, height))
                }
            },
            onTouchReleased = {
                if (::retroView.isInitialized) retroView.sendSecondaryTouch(null)
            }
        )
        val shown = runCatching { presentation.show() }
            .onFailure { Log.w(TAG, "Second screen could not be shown: ${it.message}") }
            .isSuccess
        secondScreen = presentation.takeIf { shown }
        Log.i(TAG, "Second screen: show on display ${display.displayId} shown=$shown")
        if (shown && !arrival.revealed) {
            lifecycleScope.launch {
                snapshotFlow { arrival.revealed }.first { it }
                if (secondScreen === presentation) presentation.reveal()
            }
        }
    }

    private fun hideSecondScreen() {
        secondScreen?.let { presentation ->
            secondScreen = null
            runCatching { presentation.dismiss() }
        }
        if (::retroView.isInitialized) retroView.setSecondaryOutput(null)
    }

    private val isHwCore: Boolean
        get() = LibretroCoreRegistry.isHardwareRendered(resolvedCoreId)

    private val perGameMappingId: Long?
        get() = gameId.takeIf { perGameControlsEnabled && it != -1L }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (backgroundsOnReturn) return
        com.nendo.argosy.DualScreenManagerHolder.instance?.onSessionChanged(-1L)
        finish()
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            super.finish()
        } else {
            super.finish()
            overridePendingTransition(0, 0)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when (intent.action) {
            ACTION_SHOW_MENU -> showMenu()
            ACTION_QUIT -> finish()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideSystemBars() else joyConStickKeys.clear()
    }

    override fun onPause() {
        sessionLink.onPaused()
        padSessionReporter.onInFront(false)
        JoyCons.setInGame(false)
        if (::padSeats.isInitialized) padSeats.clear()
        gyroAim.stop()
        releaseCoreHeldKeys()
        hideSecondScreen()
        stopRollingSave()
        Log.i(
            TAG,
            "[SRAM] onPause gates | isClosing=$isClosing coreLoaded=$coreLoadedSuccessfully " +
                "isFinishing=$isFinishing coreDestroyed=$coreDestroyed isHwCore=$isHwCore " +
                "guest=$isGuestJoinedSession netplayInit=${::netplay.isInitialized}"
        )
        if (::netplay.isInitialized) netplay.gracefullyEndIfActive()
        if (isClosing) {
            Log.w(TAG, "[SRAM] onPause SKIP ALL | isClosing=true, no sram write on this path")
            super.onPause()
            return
        }
        if (!coreLoadedSuccessfully) {
            Log.w(TAG, "[SRAM] onPause SKIP ALL | coreLoadedSuccessfully=false, no sram write")
        }
        if (coreLoadedSuccessfully) {
            if (!isFinishing && !coreDestroyed && isHwCore && !isGuestJoinedSession &&
                !(::netplay.isInitialized && netplay.inSession)
            ) {
                runReservedOffMain { withLiveCore { view -> saveStateManager.saveSram(view) } }
                captureFrameOrNull()?.let { persistPauseFrame(it, touchBackdrop = false) }
                retroView.onPause()
                super.onPause()
                return
            }
            val pauseFrame = if (coreDestroyed) null else captureFrameOrNull()
            val stateClaimed = claimAutoState()
            val autoSaveShot = if (stateClaimed) autoSaveScreenshot(pauseFrame) else null
            runReservedOffMain {
                try {
                    performAutoSaveStateAndSram(stateClaimed, autoSaveShot)
                } finally {
                    autoSaveShot?.recycle()
                }
            }
            if (pauseFrame != null) {
                persistPauseFrame(pauseFrame, touchBackdrop = true)
            }
            if (isFinishing) {
                endNetplayBeforeCoreDestroy()
                destroyCore()
            }
            retroView.onPause()
        }
        super.onPause()
    }

    private fun applyOrientationLock(locked: Boolean) {
        val fixed = screenOrientationMode.fixedRequest()?.takeIf { isOnMainDisplay }
        val dockedOrientation = com.nendo.argosy.util.DisplayAffinityHelper.dockedOrientationFor(this, hostDisplayOrNull())
        lastDockedOrientation = dockedOrientation
        requestedOrientation = if (fixed != null) {
            fixed
        } else if (dockedOrientation != null) {
            dockedOrientation
        } else if (!locked) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        } else if (currentOrientationState == android.content.res.Configuration.ORIENTATION_PORTRAIT) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
        }
    }

    private fun captureFrameOrNull(): Bitmap? = try { retroView.captureRawFrame() } catch (_: Exception) { null }

    private fun persistPauseFrame(bmp: Bitmap, touchBackdrop: Boolean) {
        val backdropSlug = platformSlug.takeIf { touchBackdrop && it.isNotBlank() }
        val resumeTaskId = taskId.takeIf { !isFinishing }
        if (backdropSlug == null && resumeTaskId == null) {
            bmp.recycle()
            return
        }
        val orientation = currentOrientationState
        val ctx = applicationContext
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                resumeTaskId?.let { TaskSnapshots.saveGameFrame(ctx, it, bmp) }
                backdropSlug?.let { com.nendo.argosy.libretro.touch.TouchBackdropCache.save(ctx, it, orientation, bmp) }
            } finally {
                bmp.recycle()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val previousOrientation = currentOrientationState
        currentOrientationState = newConfig.orientation
        currentRotationState = windowManager.defaultDisplay.rotation
        val displayId = currentDisplayId()
        if (displayId != hostDisplayId) onMovedToDisplay(displayId)
        splitColumn?.let { applyPortraitSplit(it) }
        splitRow?.let { applySidePanelSplit(it) }
        if (newConfig.orientation != previousOrientation) applyDsScreenLayout()
    }

    private fun refreshMappingsForDeviceChange() {
        if (!::inputConfig.isInitialized) return
        lifecycleScope.launch { inputConfig.refreshInputMappings() }
    }

    private fun refreshGamepadPresence() {
        val connected = com.nendo.argosy.core.input.ControllerDetector.isAnyGamepadConnected()
        if (connected != isGamepadConnectedState) {
            isGamepadConnectedState = connected
            splitColumn?.let { applyPortraitSplit(it) }
            splitRow?.let { applySidePanelSplit(it) }
        }
    }

    private fun registerGamepadDetection() {
        val im = getSystemService(android.hardware.input.InputManager::class.java) ?: return
        val listener = object : android.hardware.input.InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                refreshGamepadPresence()
                refreshMappingsForDeviceChange()
            }
            override fun onInputDeviceRemoved(deviceId: Int) {
                releaseInputOf(deviceId)
                if (::inputConfig.isInitialized) {
                    val released = inputConfig.releaseDisconnectedControllers()
                    if (::controllerNotices.isInitialized) controllerNotices.onSeatsReleased(released)
                }
                if (::padSeats.isInitialized &&
                    lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                ) {
                    padSeats.publish()
                }
                refreshGamepadPresence()
            }
            override fun onInputDeviceChanged(deviceId: Int) {
                refreshGamepadPresence()
                refreshMappingsForDeviceChange()
            }
        }
        inputDeviceListener = listener
        im.registerInputDeviceListener(listener, null)
    }

    private fun unregisterGamepadDetection() {
        val l = inputDeviceListener ?: return
        getSystemService(android.hardware.input.InputManager::class.java)?.unregisterInputDeviceListener(l)
        inputDeviceListener = null
    }

    private fun registerDockDisplayListener() {
        val displayManager = getSystemService(android.hardware.display.DisplayManager::class.java) ?: return
        dockDisplayListener = object : android.hardware.display.DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = refreshDockOrientationLock()
            override fun onDisplayChanged(displayId: Int) = refreshDockOrientationLock()
            override fun onDisplayRemoved(displayId: Int) = refreshDockOrientationLock()
        }
        displayManager.registerDisplayListener(dockDisplayListener, null)
    }

    private fun unregisterDockDisplayListener() {
        val listener = dockDisplayListener ?: return
        getSystemService(android.hardware.display.DisplayManager::class.java)?.unregisterDisplayListener(listener)
        dockDisplayListener = null
    }

    private fun refreshDockOrientationLock() {
        if (isFinishing || isDestroyed) return
        val docked = com.nendo.argosy.util.DisplayAffinityHelper.dockedOrientationFor(this, hostDisplayOrNull())
        if (docked == lastDockedOrientation) return
        applyOrientationLock(touchSettingsState.touchControlsLockOrientation)
    }

    private fun hostDisplayOrNull(): android.view.Display? = try {
        window.decorView.display ?: windowManager.defaultDisplay
    } catch (e: RuntimeException) {
        android.util.Log.w(TAG, "Host display unavailable, skipping the docked orientation check", e)
        null
    }

    private fun registerOrientationListener() {
        val listener = object : android.view.OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == android.view.OrientationEventListener.ORIENTATION_UNKNOWN) return
                val rot = windowManager.defaultDisplay.rotation
                if (rot != currentRotationState) currentRotationState = rot
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
            orientationEventListener = listener
        }
    }

    private fun unregisterOrientationListener() {
        orientationEventListener?.disable()
        orientationEventListener = null
    }

    /**
     * Third door into save states, alongside HotkeyDispatcher and InGameMenu, so it carries the
     * same hardcore block. Check hardcoreMode per call, not at registration: registration
     * precedes launch-mode parsing and switchToHardcore promotes mid-session.
     */
    private fun createSessionQuickActions() = object : com.nendo.argosy.DualScreenManager.SessionQuickActions {
        override fun quickSave() {
            runOnUiThread {
                if (coreDestroyed || !::retroView.isInitialized) return@runOnUiThread
                if (netplay.inSession && netplay.role != NetplayMenuRole.Host) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_netplay_blocked))
                    return@runOnUiThread
                }
                if (hardcoreMode) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_save_hardcore_blocked))
                    return@runOnUiThread
                }
                if (!canSerialize) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_save_unsupported_core))
                    return@runOnUiThread
                }
                val frame = try { retroView.captureRawFrame() } catch (_: Exception) { null }
                quickSaveOffMain(frame) { ok ->
                    notifyQuickAction(
                        ok,
                        getString(R.string.ingame_libretro_quickaction_save_success),
                        getString(R.string.ingame_libretro_quickaction_save_failure)
                    )
                }
            }
        }

        override fun loadState(slotNumber: Int, savedAtMillis: Long) {
            runOnUiThread {
                if (coreDestroyed || !::retroView.isInitialized) return@runOnUiThread
                if (netplay.inSession) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_netplay_blocked))
                    return@runOnUiThread
                }
                if (hardcoreMode) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_load_hardcore_blocked))
                    return@runOnUiThread
                }
                if (!canSerialize) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_load_unsupported_core))
                    return@runOnUiThread
                }
                lifecycleScope.launch(Dispatchers.IO) {
                    if (saveStateManager.slotSavedAtMillis(slotNumber) != savedAtMillis) {
                        publishSessionControls()
                        notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_load_replaced))
                        return@launch
                    }
                    val ok = withSerializableCore { view ->
                        try {
                            saveStateManager.performSlotLoad(view, slotNumber)
                        } catch (_: Exception) {
                            false
                        }
                    } == true
                    notifyQuickAction(
                        ok,
                        getString(R.string.ingame_libretro_quickaction_load_success),
                        getString(R.string.ingame_libretro_quickaction_load_failure)
                    )
                }
            }
        }

        override fun openCheats() {
            runOnUiThread {
                if (coreDestroyed || isClosing) return@runOnUiThread
                if (netplay.inSession) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_cheats_netplay_blocked))
                    return@runOnUiThread
                }
                if (hardcoreMode || !PlatformWeightRegistry.supportsCheats(platformSlug)) return@runOnUiThread
                showMenu()
                handleMenuAction(InGameMenuAction.Cheats)
            }
        }

        override fun openGameSettings() {
            runOnUiThread {
                if (coreDestroyed || isClosing) return@runOnUiThread
                showMenu()
                handleMenuAction(InGameMenuAction.Settings)
            }
        }

        override fun quit() {
            runOnUiThread {
                if (coreDestroyed || isClosing) return@runOnUiThread
                handleMenuAction(InGameMenuAction.Quit)
            }
        }

        override fun screenshot() {
            runOnUiThread {
                if (coreDestroyed || !::retroView.isInitialized) return@runOnUiThread
                val frame = try { retroView.captureRawFrame() } catch (_: Exception) { null }
                if (frame == null) {
                    notifyQuickAction(false, "", getString(R.string.ingame_libretro_quickaction_screenshot_capture_failed))
                    return@runOnUiThread
                }
                lifecycleScope.launch(Dispatchers.IO) {
                    val ok = contentResolver.saveGameFrameToGallery(frame)
                    notifyQuickAction(
                        ok,
                        getString(R.string.ingame_libretro_quickaction_screenshot_success),
                        getString(R.string.ingame_libretro_quickaction_screenshot_failure)
                    )
                }
            }
        }
    }

    private fun notifyQuickAction(ok: Boolean, successTitle: String, failureTitle: String) {
        com.nendo.argosy.core.notification.NoticeRelayService.relay(
            this,
            com.nendo.argosy.core.notification.ResolvedNotice(
                title = if (ok) successTitle else failureTitle,
                type = if (ok) {
                    com.nendo.argosy.core.notification.NotificationType.SUCCESS
                } else {
                    com.nendo.argosy.core.notification.NotificationType.WARNING
                },
                category = com.nendo.argosy.core.notification.NotificationCategory.SAVE
            )
        )
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy: isFinishing=$isFinishing, isChangingConfigurations=$isChangingConfigurations")
        liveInstances.decrementAndGet()
        if (liveGame === ownLiveGame) liveGame = null
        quickPanelOverlay.hideNow()
        hideSecondScreen()
        endNetplayBeforeCoreDestroy()
        destroyCore()
        if (isFinishing) speedrunTimer.disarm()
        portResolver.removePortClaimedListener(seatClaimedListener)
        mainHandler.removeCallbacksAndMessages(null)
        unregisterGamepadDetection()
        unregisterOrientationListener()
        unregisterDockDisplayListener()
        if (::audioController.isInitialized) audioController.abandonAudioFocus()
        com.nendo.argosy.DualScreenManagerHolder.instance?.let { dsm ->
            dsm.emulatorKeyDispatcher = null
            dsm.emulatorMotionDispatcher = null
            dsm.sessionQuickActions = null
            dsm.sessionRefocus = null
            dsm.unregisterLiveMoveHost(liveMoveHost)
        }
        if (::achievementBridge.isInitialized) achievementBridge.destroy()
        if (isFinishing) {
            sessionLink.endSessionIfOwned(gameId, variantFileId.takeIf { it >= 0 }, skipSaveSync = isGuestJoinedSession)
            val ctx = applicationContext
            val finishedTaskId = taskId
            SafeCoroutineScope(Dispatchers.IO, TAG).launch { TaskSnapshots.deleteGameFrame(ctx, finishedTaskId) }
        }
        sessionLink.release()
        super.onDestroy()
    }

    private fun rightStickDeadzoneForPlatform(): Float {
        val canonical = com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug)
        return if (canonical in PLATFORMS_WITH_DIGITAL_RIGHT_STICK) DIGITAL_RIGHT_STICK_DEADZONE else 0f
    }

    private fun hardcoreBlocks(key: String?, value: String?): Boolean =
        hardcoreMode && key != null && value != null && !LibretroDroid.isCoreSettingAllowed(key, value)

    private fun enforceHardcoreCoreSettings() {
        if (!hardcoreMode) return
        val blocked = coreVariablesFromIntent().firstOrNull { variable ->
            val key = variable.key ?: return@firstOrNull false
            val value = variable.value ?: return@firstOrNull false
            !LibretroDroid.isCoreSettingAllowed(key, value)
        } ?: return
        achievementBridge.sessionManager?.abandonHardcore("${blocked.key}=${blocked.value}")
        showNotice(
            NotificationSeverity.WARNING,
            R.string.ingame_libretro_hardcore_off_core_setting,
            blocked.key.orEmpty(),
            blocked.value.orEmpty()
        )
    }

    private fun coreVariablesFromIntent(): Array<Variable> {
        val keys = intent.getStringArrayExtra(EXTRA_CORE_VAR_KEYS) ?: return emptyArray()
        val values = intent.getStringArrayExtra(EXTRA_CORE_VAR_VALUES) ?: return emptyArray()
        return keys.zip(values) { k, v -> Variable(k, v) }.toTypedArray()
    }

    private fun vulkanDriverFromIntent(): VulkanDriver? {
        val directory = intent.getStringExtra(EXTRA_VULKAN_DRIVER_DIR) ?: return null
        val library = intent.getStringExtra(EXTRA_VULKAN_DRIVER_LIBRARY) ?: return null
        return VulkanDriver(directory, library)
    }

    /**
     * Releases every key the core is still holding. Key ups stop reaching the core the moment a
     * menu opens, so a button held across that boundary stays down for the rest of the session.
     */
    private fun releaseCoreHeldKeys() {
        if (::hotkeyDispatcher.isInitialized) hotkeyDispatcher.releaseHeldInput()
        keyPressGate.clear()
        deferredCoreKeys.clear()
        val held = coreHeldKeys.toMap()
        coreHeldKeys.clear()
        held.forEach { (keyCode, down) ->
            retroView.onKeyUp(keyCode, KeyEvent.changeAction(down, KeyEvent.ACTION_UP))
        }
        triggerPositions.releaseAll()
    }

    private fun releaseInputOf(deviceId: Int) {
        if (::retroView.isInitialized) releaseCoreHeldKeys().also { portSticks.onRemoved(deviceId) }
    }

    private fun triggerHold(device: InputDevice, triggerKeyCode: Int): TriggerPositions.Hold = when {
        keyPressGate.isHeldByHotkey(triggerKeyCode) -> TriggerPositions.Hold.UNTIL_RELEASED
        shouldFilterShoulderButton(triggerKeyCode, device) -> TriggerPositions.Hold.UNTIL_RELEASED
        deferredCoreKeys.isHolding(triggerKeyCode) -> TriggerPositions.Hold.WHILE_WAITING
        else -> TriggerPositions.Hold.NONE
    }

    /**
     * A console without shoulders should not receive a stray trigger press, but the decision has to
     * follow where the user's mapping sends the key rather than the key itself: a shoulder bound to
     * a face button is a binding the console can honour, and dropping it by keycode would void an
     * explicit remap.
     */
    private fun shouldFilterShoulderButton(keyCode: Int, device: InputDevice?): Boolean {
        val isShoulder = keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1 ||
            keyCode == KeyEvent.KEYCODE_BUTTON_L2 || keyCode == KeyEvent.KEYCODE_BUTTON_R2
        if (!isShoulder) return false

        val buttons = MappingPlatforms.profileForSlug(platformSlug).buttons
        val mappedRetroButton = device?.let { inputMapper.retroButtonFor(it, keyCode) }
        if (mappedRetroButton != null) return mappedRetroButton !in buttons

        val isL1R1 = keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1
        if (isL1R1) return RetroButton.L !in buttons && RetroButton.R !in buttons
        return RetroButton.L2 !in buttons && RetroButton.R2 !in buttons
    }

    companion object {
        private const val TAG = "LibretroActivity"

        private val liveInstances = java.util.concurrent.atomic.AtomicInteger(0)

        data class LiveGame(
            val gameId: Long,
            val variantFileId: Long?,
            val startedAtMillis: Long,
            val hardcore: Boolean
        )

        /**
         * Whether a game screen exists in this process. A task left in recents after the process
         * died still names this activity but holds no game.
         */
        val isGameAlive: Boolean get() = liveInstances.get() > 0

        /**
         * The game the newest game screen in this process holds, until that screen is destroyed.
         */
        @Volatile
        var liveGame: LiveGame? = null
            private set

        private const val CORE_INPUT_PULSE_MS = 50L
        private const val SUN_LEVEL_NOTICE_KEY = "sun-level"
        private const val DS_SCREEN_LAYOUT_NOTICE_KEY = "ds-screen-layout"
        private const val DOLPHIN_WAIT_FOR_SHADERS = "dolphin_wait_for_shaders"
        private const val ENABLED_VALUE = "enabled"

        private const val ROLLING_SAVE_INTERVAL_MS = 30_000L
        private const val SAVE_SCREENSHOT_DELAY_MS = 250L
        private const val SAVE_WRITE_CHECK_INTERVAL_MS = 5_000L
        private const val SAVE_INDICATOR_MERGE_MS = 5_000L
        private const val BACK_HOLD_MS = 500L
        private const val PROMPT_CLEAR_MARGIN_MS = 50L

        private const val FPS_SAMPLE_INTERVAL_MS = 1_000L

        private const val SPEEDRUN_PANEL_FRACTION_DEFAULT = 0.30f
        private val SPEEDRUN_PANEL_FRACTION_RANGE = 0.20f..0.40f

        const val EXTRA_ROM_PATH = "rom_path"
        const val EXTRA_CORE_PATH = "core_path"
        const val EXTRA_SYSTEM_DIR = "system_dir"
        const val EXTRA_GAME_NAME = "game_name"
        const val EXTRA_GAME_ID = "game_id"
        const val EXTRA_VARIANT_FILE_ID = "variant_file_id"
        const val EXTRA_DISC_M3U_PATH = "disc_m3u_path"
        const val EXTRA_PLATFORM_SLUG = "platform_slug"
        const val EXTRA_CORE_NAME = "core_name"
        const val EXTRA_CORE_VAR_KEYS = "core_var_keys"
        const val EXTRA_CORE_VAR_VALUES = "core_var_values"
        const val EXTRA_PREFER_VULKAN = "prefer_vulkan"
        const val EXTRA_VULKAN_DRIVER_DIR = "vulkan_driver_dir"
        const val EXTRA_VULKAN_DRIVER_LIBRARY = "vulkan_driver_library"
        const val EXTRA_SAVES_DIR = "saves_dir"
        const val EXTRA_STATES_DIR = "states_dir"
        const val EXTRA_NETPLAY_JOIN_SESSION_ID = "netplay_join_session_id"
        const val EXTRA_NETPLAY_JOIN_HOST_USER_ID = "netplay_join_host_user_id"
        const val EXTRA_NETPLAY_JOIN_ROOM = "netplay_join_room"
        const val EXTRA_NETPLAY_JOIN_SPECTATE = "netplay_join_spectate"
        const val EXTRA_NETPLAY_JOIN_CONFIRMED = "netplay_join_confirmed"
        const val EXTRA_LAUNCH_CONTROLLER_ID = "launch_controller_id"
        const val EXTRA_LAUNCH_BACKDROP = "launch_backdrop"
        const val ACTION_SHOW_MENU = "com.nendo.argosy.action.SHOW_MENU"
        const val ACTION_QUIT = "com.nendo.argosy.action.QUIT"

        private const val DIGITAL_RIGHT_STICK_DEADZONE = 0.5f
        private val PLATFORMS_WITH_DIGITAL_RIGHT_STICK = setOf("n64", "n64dd")
    }
}
