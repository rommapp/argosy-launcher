package com.nendo.argosy.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.ui.dualscreen.PresentOnCompanion
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.components.ScreenBackdropLayer
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.theme.SurfaceRole
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.libretro.frame.FrameRegistry
import androidx.compose.ui.text.input.KeyboardType
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.rememberStorageAccessRequest
import com.nendo.argosy.ui.components.permissions.rememberPermissionGrantLauncher
import com.nendo.argosy.ui.common.androidNameRes
import com.nendo.argosy.ui.components.CustomTileMenuModal
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.screens.settings.components.ControllerOrderModal
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.filebrowser.FileBrowserMode
import com.nendo.argosy.ui.filebrowser.FileBrowserScreen
import com.nendo.argosy.ui.filebrowser.FileFilter
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.navigation.depthEntryMotion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.ArgosyHoldConfirmModalHost
import com.nendo.argosy.ui.primitives.LocalFocusedEnumPickerToken
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.ui.screens.musicbrowser.MusicBrowserMode
import com.nendo.argosy.ui.screens.musicbrowser.MusicBrowserScreen
import com.nendo.argosy.data.sync.UnflushedQueuePolicy
import com.nendo.argosy.ui.screens.settings.components.HardResetModal
import com.nendo.argosy.ui.screens.settings.components.PlatformSettingsModal
import com.nendo.argosy.ui.screens.settings.components.ReleaseChangelogModal
import com.nendo.argosy.ui.screens.settings.components.SoundPickerPopup
import com.nendo.argosy.ui.screens.settings.delegates.BuiltinNavigationTarget
import com.nendo.argosy.ui.screens.settings.sections.AboutSection
import com.nendo.argosy.ui.screens.settings.sections.PresentationSection
import com.nendo.argosy.ui.screens.settings.sections.AccountsSection
import com.nendo.argosy.ui.screens.settings.sections.BiosSection
import com.nendo.argosy.ui.screens.settings.sections.BiosDownloadFailureModal
import com.nendo.argosy.ui.screens.settings.sections.DistributeResultModal
import com.nendo.argosy.ui.screens.settings.sections.rommSettings
import com.nendo.argosy.ui.screens.settings.sections.rommSyncLibraryRow
import com.nendo.argosy.ui.screens.settings.sections.raSettings
import com.nendo.argosy.ui.screens.settings.sections.raWebApiKeyRow
import com.nendo.argosy.ui.screens.settings.sections.DriversSection
import com.nendo.argosy.ui.screens.settings.sections.AmbientLedSection
import com.nendo.argosy.ui.screens.settings.sections.AudioSection
import com.nendo.argosy.ui.screens.settings.sections.BoxArtSection
import com.nendo.argosy.ui.screens.settings.sections.DisplaysSection
import com.nendo.argosy.ui.screens.settings.sections.ScreensSection
import com.nendo.argosy.ui.screens.settings.sections.LaunchTargetsSection
import com.nendo.argosy.ui.screens.settings.sections.ManagedInstallersSection
import com.nendo.argosy.ui.screens.settings.sections.NavigationSection
import com.nendo.argosy.ui.screens.settings.sections.focusedShortcut
import com.nendo.argosy.ui.screens.settings.sections.focusedSystemCombo
import com.nendo.argosy.ui.input.UiShortcutKeys
import com.nendo.argosy.ui.screens.settings.sections.BuiltinEmulatorSection
import com.nendo.argosy.ui.screens.settings.sections.EmulatorsSection
import com.nendo.argosy.ui.screens.settings.sections.PlatformDetailSection
import com.nendo.argosy.ui.screens.settings.sections.PlatformDetailItem
import com.nendo.argosy.ui.screens.settings.sections.platformDetailItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.extraSavePathAt
import com.nendo.argosy.ui.screens.settings.sections.EmulatorOptionsSection
import com.nendo.argosy.ui.screens.settings.sections.emulatorOptionsSections
import com.nendo.argosy.ui.screens.settings.sections.FrameSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinVideoSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinControlsSection
import com.nendo.argosy.ui.screens.settings.sections.BuiltinSavesSection
import com.nendo.argosy.ui.screens.settings.sections.CoreManagementSection
import com.nendo.argosy.ui.screens.settings.sections.CoreOptionItem
import com.nendo.argosy.ui.screens.settings.sections.CoreOptionsSection
import com.nendo.argosy.ui.screens.settings.sections.coreOptionsItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.RomMSection
import com.nendo.argosy.ui.screens.settings.sections.SavesSection
import com.nendo.argosy.ui.screens.settings.sections.ControllerGripSection
import com.nendo.argosy.ui.home.sections.HomeSectionsEditorState
import com.nendo.argosy.ui.home.sections.homeSectionsHints
import com.nendo.argosy.ui.screens.settings.sections.HomeScreenSection
import com.nendo.argosy.ui.screens.settings.sections.InterfaceSection
import com.nendo.argosy.ui.screens.settings.sections.JellyfinSection
import com.nendo.argosy.ui.screens.settings.sections.NavidromeSection
import com.nendo.argosy.ui.screens.settings.sections.NetworkSection
import com.nendo.argosy.ui.components.connections.quickConnectionsCanForget
import com.nendo.argosy.ui.components.connections.quickConnectionsFocusedRow
import com.nendo.argosy.ui.screens.settings.frame.SettingsFrame
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfileEditorSection
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfilesItem
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfilesSection
import com.nendo.argosy.ui.screens.settings.sections.performanceProfilesItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.PermissionsSection
import com.nendo.argosy.ui.screens.settings.sections.RASettingsSection
import com.nendo.argosy.ui.screens.settings.sections.RAWebApiKeyModal
import com.nendo.argosy.ui.screens.settings.sections.IgdbCredentialModal
import com.nendo.argosy.ui.screens.settings.sections.MetadataProvidersSection
import com.nendo.argosy.ui.screens.settings.sections.MissingRomsSection
import com.nendo.argosy.ui.screens.settings.sections.ShaderStackSection
import com.nendo.argosy.ui.screens.settings.sections.SocialSection
import com.nendo.argosy.ui.screens.settings.sections.SteamSection
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageGamesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageMediaSection
import com.nendo.argosy.ui.screens.settings.sections.StoragePlatformGamesSection
import com.nendo.argosy.ui.screens.settings.sections.StorageSection
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeListSection
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeSection
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeConfirmAction
import com.nendo.argosy.ui.screens.settings.sections.createPlayTimeLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.playTimeConfirmActionOf
import com.nendo.argosy.ui.screens.settings.sections.playTimeFigureOf
import com.nendo.argosy.ui.screens.settings.sections.playTimeItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.SyncSettingsSection
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.ui.screens.settings.sections.ThemeBackdropSection
import com.nendo.argosy.ui.screens.settings.sections.ThemeFontsSection
import com.nendo.argosy.ui.screens.settings.sections.ThemeSection
import com.nendo.argosy.ui.screens.settings.sections.focusedSoundType
import com.nendo.argosy.ui.screens.settings.sections.builtinControlsOverrideResettable
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesFolderResettable
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesOverrideResettable
import com.nendo.argosy.ui.screens.settings.sections.isResettableFolder
import com.nendo.argosy.ui.screens.settings.sections.audioMusicLocationRow
import com.nendo.argosy.ui.screens.settings.sections.audioSettings
import com.nendo.argosy.ui.icons.InputIcons
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.observeTouchDown
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.SettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.sections.LibrarySection
import com.nendo.argosy.ui.screens.common.ClientCertPasswordModal
import com.nendo.argosy.ui.screens.settings.components.ClientCertManagerModal

const val SETTINGS_ACTION_RA_WEB_API_KEY = "raWebApiKey"

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    initialSection: String? = null,
    initialAction: String? = null,
    initialPlatformId: Long? = null,
    onNavigateToAvatarEditor: () -> Unit = {},
    onNavigate: (String) -> Unit = {},
    onOpenHome: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val networkState by viewModel.networkConnections.state.collectAsState()
    val homeSectionsState by viewModel.homeSections.state.collectAsState()
    val patternState by viewModel.patternBrowser.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(initialSection, initialAction, initialPlatformId) {
        if (initialSection != null) {
            val section = SettingsSection.entries.find { it.name.equals(initialSection, ignoreCase = true) }
            if (section == SettingsSection.PLATFORM_DETAIL && initialPlatformId != null) {
                viewModel.openPlatformDetailById(initialPlatformId)
            } else if (section != null) {
                viewModel.startAtSection(section)
                kotlinx.coroutines.delay(300)
                when (initialAction) {
                    "rommConfig" -> viewModel.startRommConfig()
                    "syncLibrary" -> viewModel.setFocusIndex(
                        rommSettings.layout.focusIndexOf(rommSyncLibraryRow, viewModel.uiState.value)
                    )
                    SETTINGS_ACTION_RA_WEB_API_KEY ->
                        raSettings.layout.focusIndexOf(raWebApiKeyRow, viewModel.uiState.value)
                            .takeIf { it >= 0 }
                            ?.let(viewModel::setFocusIndex)
                }
            }
        }
    }

    val backgroundPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            viewModel.setCustomBackgroundPath(it.toString())
        }
    }

    var pendingFontSlot by remember { mutableStateOf<FontSlot?>(null) }
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val slot = pendingFontSlot
        pendingFontSlot = null
        if (uri != null && slot != null) {
            viewModel.importFont(slot, uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openFontPickerEvent.collect { slot ->
            pendingFontSlot = slot
            fontPickerLauncher.launch(FONT_PICKER_MIME_TYPES)
        }
    }

    var showFileBrowser by remember { mutableStateOf(false) }
    var fileBrowserTitle by remember { mutableStateOf<String?>(null) }
    var fileBrowserCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var fileBrowserStartPath by remember { mutableStateOf<String?>(null) }
    var showSettingsBackupBrowser by remember { mutableStateOf(false) }
    var showCertBrowser by remember { mutableStateOf(false) }
    var showClientCertBrowser by remember { mutableStateOf(false) }
    var showCustomFrameBrowser by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.onBlePermissionResult(results.values.all { it })
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(onBack) {
        viewModel.createInputHandler(onBack = onBack)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SETTINGS)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_SETTINGS)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(uiState.currentSection) {
        showFileBrowser = false
        fileBrowserCallback = null
        fileBrowserStartPath = null
    }

    LaunchedEffect(uiState.backStack.size) {
        inputDispatcher.blockInputFor(Motion.transitionDebounceMs)
    }

    LaunchedEffect(uiState.launchFolderPicker) {
        if (uiState.launchFolderPicker) {
            fileBrowserCallback = when {
                viewModel.hasPendingBiosCopy -> { path: String -> viewModel.onBiosCopyFolderSelected(path) }
                else -> { path: String -> viewModel.setStoragePath(path) }
            }
            fileBrowserStartPath = if (viewModel.hasPendingBiosCopy) {
                null
            } else {
                uiState.storage.romStoragePath.takeIf { it.isNotEmpty() }
            }
            showFileBrowser = true
            viewModel.clearFolderPickerFlag()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openLogFolderPickerEvent.collect {
            fileBrowserCallback = { path -> viewModel.setFileLoggingPath(path) }
            fileBrowserStartPath = uiState.fileLoggingPath
            showFileBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openSettingsBackupPickerEvent.collect {
            showSettingsBackupBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openCertificatePickerEvent.collect {
            showCertBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openClientCertPickerEvent.collect {
            showClientCertBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openCustomFramePickerEvent.collect {
            showCustomFrameBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openUrlEvent.collect { url ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    LaunchedEffect(onBack) {
        viewModel.hardResetCompletedEvent.collect { onBack() }
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvents.collect { event ->
            onNavigate(event.route)
        }
    }

    LaunchedEffect(onOpenHome) {
        viewModel.openHomeEvent.collect { onOpenHome() }
    }

    LaunchedEffect(Unit) {
        viewModel.openDeviceSettingsEvent.collect {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val requestStorageAccess = rememberStorageAccessRequest(onResult = {
        viewModel.checkStoragePermission()
        viewModel.refreshPermissions()
    })

    LaunchedEffect(requestStorageAccess) {
        viewModel.requestStoragePermissionEvent.collect { requestStorageAccess() }
    }

    val grantPermission = rememberPermissionGrantLauncher(
        grantFor = viewModel::permissionGrantFor,
        onRootGrant = viewModel::grantPermissionOnRoot,
        onPrivilegedEnable = viewModel::enablePrivilegedAccess,
        onResult = viewModel::refreshPermissions
    )

    LaunchedEffect(grantPermission) {
        viewModel.grantPermissionEvent.collect { permission -> grantPermission(permission) }
    }

    LaunchedEffect(Unit) {
        viewModel.requestBlePermissionEvent.collect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blePermissionLauncher.launch(
                    arrayOf(
                        android.Manifest.permission.BLUETOOTH_SCAN,
                        android.Manifest.permission.BLUETOOTH_ADVERTISE,
                        android.Manifest.permission.BLUETOOTH_CONNECT
                    )
                )
            } else {
                viewModel.onBlePermissionResult(true)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.requestScreenCapturePermissionEvent.collect {
            (context as? com.nendo.argosy.ArgosyActivity)?.requestScreenCapturePermission()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openBackgroundPickerEvent.collect {
            backgroundPickerLauncher.launch(arrayOf("image/*"))
        }
    }

    var showBgmPlaylistManager by remember { mutableStateOf(false) }
    var showBgmAddMusicBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.openBgmPlaylistManagerEvent.collect {
            showBgmPlaylistManager = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openBgmAddMusicBrowserEvent.collect {
            showBgmAddMusicBrowser = true
        }
    }

    var showMusicBrowserBgm by remember { mutableStateOf(false) }
    var showMusicLocationBrowser by remember { mutableStateOf(false) }
    var showMediaLocationBrowser by remember { mutableStateOf(false) }
    var musicBrowserSfxTarget by remember { mutableStateOf<SoundType?>(null) }

    LaunchedEffect(Unit) {
        viewModel.openMusicBrowserBgmEvent.collect {
            showMusicBrowserBgm = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openMusicLocationPickerEvent.collect {
            showMusicLocationBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openMediaLocationPickerEvent.collect {
            showMediaLocationBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openMusicBrowserSfxEvent.collect { soundType ->
            musicBrowserSfxTarget = soundType
        }
    }

    var customSoundTargetType by remember { mutableStateOf<SoundType?>(null) }

    LaunchedEffect(Unit) {
        viewModel.openCustomSoundPickerEvent.collect { soundType ->
            customSoundTargetType = soundType
        }
    }

    val platformFallbackName = stringResource(R.string.settings_shell_platform_fallback)
    fun platformName(platformId: Long): String =
        uiState.emulators.platforms.find { it.platform.id == platformId }?.platform?.name ?: platformFallbackName

    fun platformStorage(platformId: Long): PlatformStorageConfig? =
        uiState.storage.platformConfigs.find { it.platformId == platformId }

    val platformRomPathTitleTemplate = stringResource(R.string.settings_shell_filebrowser_platform_rom_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchPlatformFolderPicker.collect { platformId ->
            fileBrowserTitle = platformRomPathTitleTemplate.format(platformName(platformId))
            fileBrowserCallback = { path -> viewModel.setPlatformPath(platformId, path) }
            fileBrowserStartPath = platformStorage(platformId)?.effectivePath
            showFileBrowser = true
        }
    }

    val peanutsBuildFolderTitle = stringResource(R.string.settings_shell_filebrowser_peanuts_build_folder_title)
    LaunchedEffect(Unit) {
        viewModel.launchPeanutsBuildFolderPicker.collect {
            fileBrowserTitle = peanutsBuildFolderTitle
            fileBrowserCallback = { path -> viewModel.setPeanutsBuildPath(path) }
            fileBrowserStartPath = uiState.storage.peanutsBuildPath
            showFileBrowser = true
        }
    }

    val emulatorBiosFolderTitleTemplate = stringResource(R.string.settings_platform_bios_folder_picker_title)
    LaunchedEffect(Unit) {
        viewModel.launchEmulatorBiosFolderPicker.collect { pick ->
            fileBrowserTitle = emulatorBiosFolderTitleTemplate.format(pick.emulatorName)
            fileBrowserCallback = { path -> viewModel.setEmulatorBiosFolder(pick.emulatorId, path) }
            fileBrowserStartPath = pick.currentPath
            showFileBrowser = true
        }
    }

    val gameNativeSyncFolderTitleTemplate = stringResource(R.string.settings_shell_filebrowser_gamenative_sync_folder_title)
    LaunchedEffect(Unit) {
        viewModel.openGameNativeSyncDirPickerEvent.collect { folder ->
            fileBrowserTitle = gameNativeSyncFolderTitleTemplate.format(folder.displayName)
            fileBrowserCallback = { path -> viewModel.setGameNativeSyncDir(folder, path) }
            fileBrowserStartPath = uiState.steam.gameNativeSyncDirs[folder]
            showFileBrowser = true
        }
    }

    val savePathTitle = stringResource(R.string.settings_shell_filebrowser_save_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchSavePathPicker.collect {
            uiState.emulators.savePathModalInfo?.let { info ->
                fileBrowserTitle = savePathTitle
                fileBrowserCallback = { path -> viewModel.setEmulatorSavePath(info.emulatorId, path) }
                fileBrowserStartPath = info.savePath
                showFileBrowser = true
            }
        }
    }

    val platformSavePathTitleTemplate = stringResource(R.string.settings_shell_filebrowser_platform_save_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchPlatformSavePathPicker.collect { platformId ->
            fileBrowserTitle = platformSavePathTitleTemplate.format(platformName(platformId))
            fileBrowserCallback = { path -> viewModel.setPlatformSavePath(platformId, path) }
            fileBrowserStartPath = platformStorage(platformId)?.effectiveSavePath
            showFileBrowser = true
        }
    }

    val emulatorSavePathTitleTemplate = stringResource(R.string.settings_shell_filebrowser_emulator_save_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchEmulatorSavePathPicker.collect { target ->
            fileBrowserTitle = emulatorSavePathTitleTemplate.format(target.entry.emulatorName)
            fileBrowserCallback = { path -> viewModel.setEmulatorTargetSavePath(target, path) }
            fileBrowserStartPath = target.entry.effectiveSavePath
            showFileBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.resetPlatformSavePathEvent.collect { platformId ->
            viewModel.resetPlatformSavePath(platformId)
        }
    }

    val platformStatePathTitleTemplate = stringResource(R.string.settings_shell_filebrowser_platform_state_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchPlatformStatePathPicker.collect { platformId ->
            fileBrowserTitle = platformStatePathTitleTemplate.format(platformName(platformId))
            fileBrowserCallback = { path -> viewModel.setPlatformStatePath(platformId, path) }
            fileBrowserStartPath = platformStorage(platformId)?.effectiveStatePath
            showFileBrowser = true
        }
    }

    val builtinSavePathTitle = stringResource(R.string.settings_shell_filebrowser_builtin_save_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchBuiltinSavePathPicker.collect {
            fileBrowserTitle = builtinSavePathTitle
            fileBrowserCallback = { path -> viewModel.setBuiltinSavePath(path) }
            fileBrowserStartPath = uiState.builtinVideo.savePath.takeIf { it.isNotEmpty() }
            showFileBrowser = true
        }
    }

    val builtinStatePathTitle = stringResource(R.string.settings_shell_filebrowser_builtin_state_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchBuiltinStatePathPicker.collect {
            fileBrowserTitle = builtinStatePathTitle
            fileBrowserCallback = { path -> viewModel.setBuiltinStatePath(path) }
            fileBrowserStartPath = uiState.builtinVideo.statePath.takeIf { it.isNotEmpty() }
            showFileBrowser = true
        }
    }

    val platformBuiltinSavePathTitleTemplate =
        stringResource(R.string.settings_shell_filebrowser_platform_builtin_save_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchPlatformBuiltinSavePathPicker.collect { platformId ->
            fileBrowserTitle = platformBuiltinSavePathTitleTemplate.format(platformName(platformId))
            fileBrowserCallback = { path -> viewModel.setPlatformBuiltinSavePath(platformId, path) }
            fileBrowserStartPath = uiState.platformLibretro.platformSettings[platformId]?.savePath
                ?: uiState.builtinVideo.savePath.takeIf { it.isNotEmpty() }
            showFileBrowser = true
        }
    }

    val platformBuiltinStatePathTitleTemplate =
        stringResource(R.string.settings_shell_filebrowser_platform_builtin_state_path_title)
    LaunchedEffect(Unit) {
        viewModel.launchPlatformBuiltinStatePathPicker.collect { platformId ->
            fileBrowserTitle = platformBuiltinStatePathTitleTemplate.format(platformName(platformId))
            fileBrowserCallback = { path -> viewModel.setPlatformBuiltinStatePath(platformId, path) }
            fileBrowserStartPath = uiState.platformLibretro.platformSettings[platformId]?.statePath
                ?: uiState.builtinVideo.statePath.takeIf { it.isNotEmpty() }
            showFileBrowser = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.avatarEditorEvent.collect { onNavigateToAvatarEditor() }
    }

    LaunchedEffect(Unit) {
        viewModel.patternBrowser.routes.collect { onNavigate(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.builtinNavigationEvent.collect { target ->
            when (target) {
                BuiltinNavigationTarget.VIDEO_SETTINGS -> viewModel.navigateToSection(SettingsSection.BUILTIN_VIDEO)
                BuiltinNavigationTarget.CONTROLS_SETTINGS -> viewModel.navigateToSection(SettingsSection.BUILTIN_CONTROLS)
                BuiltinNavigationTarget.SAVES_SETTINGS -> viewModel.navigateToSection(SettingsSection.BUILTIN_SAVES)
                BuiltinNavigationTarget.CORE_MANAGEMENT -> {
                    viewModel.loadCoreManagementState()
                    viewModel.navigateToSection(SettingsSection.CORE_MANAGEMENT)
                }
                BuiltinNavigationTarget.CORE_OPTIONS -> {
                    viewModel.loadCoreOptionsState()
                    viewModel.navigateToSection(SettingsSection.CORE_OPTIONS)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.resetPlatformStatePathEvent.collect { platformId ->
            viewModel.resetPlatformStatePath(platformId)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkStoragePermission()
                viewModel.refreshPermissions()
                if (viewModel.uiState.value.currentSection == SettingsSection.PLATFORMS) {
                    viewModel.refreshEmulators()
                }
                if (viewModel.uiState.value.currentSection == SettingsSection.STEAM_SETTINGS) {
                    viewModel.refreshSteamLauncherAvailability()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ScreenBackdropLayer(BackdropRole.CONTENT)
        Column(modifier = Modifier.fillMaxSize()) {
            SettingsAmbientPresentation(uiState, viewModel)
            SettingsFrame(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { inputHandler.onBack() },
                modifier = Modifier.weight(1f)
            ) { rowState ->
                SettingsSectionContent(
                    uiState = rowState,
                    viewModel = viewModel,
                    onLaunchSavePathPicker = {
                        uiState.emulators.savePathModalInfo?.let { info ->
                            fileBrowserCallback = { path -> viewModel.setEmulatorSavePath(info.emulatorId, path) }
                            fileBrowserStartPath = info.savePath
                            showFileBrowser = true
                        }
                    }
                )
            }

            SettingsFooter(
                uiState = uiState,
                homeSections = homeSectionsState,
                customFrameFocused = uiState.currentSection == SettingsSection.FRAME_PICKER &&
                    viewModel.getFrameRegistry().getAllFrames()
                        .getOrNull(uiState.focusedIndex - 2)
                        ?.source == FrameRegistry.Source.CUSTOM,
                networkForgetFocused = uiState.currentSection == SettingsSection.NETWORK_BLUETOOTH &&
                    quickConnectionsFocusedRow(networkState)
                        ?.let { quickConnectionsCanForget(networkState, it) } == true,
                patternFocused = uiState.currentSection == SettingsSection.BACKDROP_PATTERNS && patternState.focused != null,
                onHintClick = { button ->
                    when (button) {
                        InputButton.A -> { inputHandler.onConfirm() }
                        InputButton.X -> { inputHandler.onContextMenu() }
                        InputButton.Y -> { inputHandler.onSecondaryAction() }
                        InputButton.SELECT -> { inputHandler.onSelect() }
                        InputButton.B -> { inputHandler.onBack() }
                        else -> Unit
                    }
                }
            )
        }

        if (uiState.builtinControls.showControllerOrderModal) {
            ControllerOrderModal(
                controller = viewModel.controllerSeats,
                onDismiss = { viewModel.hideControllerOrderModal() }
            )
        }

        AnimatedVisibility(
            visible = uiState.sounds.showSoundPicker && uiState.sounds.soundPickerType != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            uiState.sounds.soundPickerType?.let { soundType ->
                SoundPickerPopup(
                    soundType = soundType,
                    presets = uiState.sounds.presets,
                    focusIndex = uiState.sounds.soundPickerFocusIndex,
                    currentPreset = uiState.sounds.getCurrentPresetForType(soundType),
                    onConfirm = { index -> viewModel.confirmSoundPickerSelectionAt(index) },
                    onDismiss = { viewModel.dismissSoundPicker() }
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.storage.platformSettingsModalId != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            uiState.storage.platformSettingsModalId?.let { platformId ->
                val config = uiState.storage.platformConfigs.find { it.platformId == platformId }
                if (config != null) {
                    PlatformSettingsModal(
                        config = config,
                        focusIndex = uiState.storage.platformSettingsFocusIndex,
                        buttonFocusIndex = uiState.storage.platformSettingsButtonIndex,
                        onDismiss = { viewModel.closePlatformSettingsModal() },
                        onToggleSync = { viewModel.togglePlatformSync(platformId, !config.syncEnabled) },
                        onChangeRomPath = { viewModel.openPlatformFolderPicker(platformId) },
                        onResetRomPath = { viewModel.resetPlatformToGlobal(platformId) },
                        onChangeSavePath = { viewModel.openPlatformSavePathPicker(platformId) },
                        onResetSavePath = { viewModel.resetPlatformSavePath(platformId) },
                        onChangeStatePath = { },
                        onResetStatePath = { },
                        onResync = { viewModel.syncPlatform(platformId, config.platformName) },
                        onPurge = { viewModel.requestPurgePlatform(platformId) }
                    )
                }
            }
        }

        ReleaseChangelogModal(
            state = uiState.changelog,
            onLoadMore = { viewModel.loadChangelogPage() },
            onDismiss = { viewModel.closeChangelog() }
        )

        com.nendo.argosy.ui.screens.settings.components.AboutToolsOverlays(tools = viewModel.aboutTools)
        com.nendo.argosy.ui.screens.settings.components.VirtualControllersOverlays(
            controllers = viewModel.virtualControllers
        )

        uiState.rootScriptDialog?.let { dialog ->
            com.nendo.argosy.ui.screens.settings.dialogs.RootScriptDialog(
                state = dialog,
                onMoveFocus = viewModel::moveRootScriptFocus,
                onReboot = viewModel::rebootAfterRootScript,
                onConfirmBackup = viewModel::confirmRootScriptBackup,
                onDismiss = viewModel::dismissRootScriptDialog
            )
        }
        if (uiState.bios.showDistributeResultModal) {
            DistributeResultModal(
                results = uiState.bios.distributeResults,
                onDismiss = { viewModel.dismissDistributeResultModal() }
            )
        }
        if (uiState.bios.showDownloadFailureModal) {
            BiosDownloadFailureModal(
                failures = uiState.bios.downloadFailures,
                onDismiss = { viewModel.dismissDownloadFailureModal() }
            )
        }
    }

    val builtinMigration = uiState.pendingBuiltinPathMigration
    val builtinMigrationTitle = when (builtinMigration?.pathType) {
        BuiltinPathType.SAVE -> stringResource(R.string.settings_shell_modal_builtin_migration_save_title)
        BuiltinPathType.STATE -> stringResource(R.string.settings_shell_modal_builtin_migration_state_title)
        null -> ""
    }
    val builtinMigrationMessage = when (builtinMigration?.pathType) {
        BuiltinPathType.SAVE -> stringResource(
            R.string.settings_shell_modal_builtin_migration_save_message,
            builtinMigration.existingFileCount
        )
        BuiltinPathType.STATE -> stringResource(
            R.string.settings_shell_modal_builtin_migration_state_message,
            builtinMigration.existingFileCount
        )
        null -> ""
    }
    ArgosyConfirmModalHost(
        visible = uiState.showBuiltinPathMigrationDialog && builtinMigration != null,
        title = builtinMigrationTitle,
        message = builtinMigrationMessage,
        confirmLabel = stringResource(R.string.settings_shell_modal_builtin_migration_confirm),
        onConfirm = { viewModel.confirmBuiltinPathMigration() },
        onDismiss = { viewModel.cancelBuiltinPathMigration() },
        neutralLabel = stringResource(R.string.settings_shell_modal_builtin_migration_skip),
        onNeutral = { viewModel.skipBuiltinPathMigration() }
    )

    val musicRelocation = uiState.ambientAudio.pendingMusicRelocation
    ArgosyConfirmModalHost(
        visible = musicRelocation != null,
        title = stringResource(R.string.settings_shell_modal_music_relocation_title),
        message = stringResource(
            R.string.settings_shell_modal_music_relocation_message, musicRelocation?.fileCount ?: 0
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_music_relocation_confirm),
        onConfirm = { viewModel.confirmMusicRelocation() },
        onDismiss = { viewModel.cancelMusicRelocation() },
        neutralLabel = stringResource(R.string.settings_shell_modal_music_relocation_skip),
        onNeutral = { viewModel.skipMusicRelocation() }
    )

    val mediaRelocation = uiState.jellyfin.pendingMediaRelocation
    ArgosyConfirmModalHost(
        visible = mediaRelocation != null,
        title = stringResource(R.string.settings_shell_modal_media_relocation_title),
        message = stringResource(
            R.string.settings_shell_modal_media_relocation_message, mediaRelocation?.fileCount ?: 0
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_media_relocation_confirm),
        onConfirm = { viewModel.confirmMediaRelocation() },
        onDismiss = { viewModel.cancelMediaRelocation() },
        neutralLabel = stringResource(R.string.settings_shell_modal_media_relocation_leave),
        onNeutral = { viewModel.skipMediaRelocation() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.jellyfin.showSignOutConfirm,
        title = stringResource(R.string.settings_shell_modal_jellyfin_signout_title),
        message = stringResource(R.string.settings_shell_modal_jellyfin_signout_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_jellyfin_signout_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmJellyfinSignOut() },
        onDismiss = { viewModel.cancelJellyfinSignOut() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.navidrome.showSignOutConfirm,
        title = stringResource(R.string.settings_navidrome_signout_title),
        message = stringResource(R.string.settings_navidrome_signout_message),
        confirmLabel = stringResource(R.string.settings_navidrome_signout_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmNavidromeSignOut() },
        onDismiss = { viewModel.cancelNavidromeSignOut() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.audiobookshelf.showSignOutConfirm,
        title = stringResource(R.string.settings_audiobookshelf_signout_title),
        message = stringResource(R.string.settings_audiobookshelf_signout_message),
        confirmLabel = stringResource(R.string.settings_audiobookshelf_signout_confirm),
        destructive = true,
        onConfirm = { viewModel.audiobookshelfDelegate.confirmSignOut(viewModel.viewModelScope) },
        onDismiss = { viewModel.audiobookshelfDelegate.cancelSignOut() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.audiobookshelf.locationChange != null,
        title = stringResource(R.string.settings_audiobookshelf_move_title),
        message = groupedPluralResource(
            R.plurals.settings_audiobookshelf_move_message,
            uiState.audiobookshelf.downloads.size,
            uiState.audiobookshelf.downloads.size
        ),
        confirmLabel = stringResource(R.string.settings_audiobookshelf_move_confirm),
        onConfirm = { viewModel.audiobookshelfDelegate.applyLocation(viewModel.viewModelScope, movesBooks = true) },
        onDismiss = { viewModel.audiobookshelfDelegate.cancelLocationChange() },
        neutralLabel = stringResource(R.string.settings_audiobookshelf_move_leave),
        onNeutral = { viewModel.audiobookshelfDelegate.applyLocation(viewModel.viewModelScope, movesBooks = false) }
    )

    ArgosyConfirmModalHost(
        visible = uiState.audiobookshelf.removing != null,
        title = stringResource(R.string.settings_storage_audiobooks_remove_title),
        message = uiState.audiobookshelf.removing?.title.orEmpty(),
        confirmLabel = stringResource(R.string.settings_storage_audiobooks_remove_confirm),
        destructive = true,
        onConfirm = { viewModel.audiobookshelfDelegate.confirmRemoval() },
        onDismiss = { viewModel.audiobookshelfDelegate.cancelRemoval() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.showImportSettingsConfirm,
        title = stringResource(R.string.settings_shell_modal_import_settings_title),
        message = stringResource(R.string.settings_shell_modal_import_settings_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_import_settings_confirm),
        onConfirm = { viewModel.confirmImportSettings() },
        onDismiss = { viewModel.cancelImportSettings() }
    )

    val emulatorOptions = uiState.emulatorOptions
    ArgosyConfirmModalHost(
        visible = uiState.currentSection == SettingsSection.EMULATOR_OPTIONS && emulatorOptions.pendingEdit != null,
        title = stringResource(R.string.settings_emulator_options_edit_confirm_title),
        message = stringResource(
            R.string.settings_emulator_options_edit_confirm_message,
            emulatorOptions.emulatorName.orEmpty()
        ),
        confirmLabel = stringResource(R.string.settings_emulator_options_edit_confirm_action),
        onConfirm = { viewModel.confirmEmulatorOptionEdit() },
        onDismiss = { viewModel.cancelEmulatorOptionEdit() },
        working = if (emulatorOptions.writing) stringResource(R.string.settings_emulator_options_edit_applying) else null
    )

    val syncWarning = uiState.permissions.saveSyncWarning
    val syncWarningName = syncWarning?.androidNameRes?.let { stringResource(it) }.orEmpty()
    ArgosyConfirmModalHost(
        visible = syncWarning != null,
        title = stringResource(R.string.permissions_sync_warning_title),
        message = stringResource(R.string.permissions_sync_warning_message, syncWarningName),
        confirmLabel = stringResource(R.string.permissions_sync_warning_confirm),
        cancelLabel = stringResource(R.string.permissions_sync_warning_keep),
        destructive = true,
        onConfirm = { viewModel.confirmPermissionSyncWarning() },
        onDismiss = { viewModel.dismissPermissionSyncWarning() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.display.showAccessibilityPrompt,
        title = stringResource(R.string.settings_shell_modal_accessibility_title),
        message = stringResource(R.string.settings_shell_modal_accessibility_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_accessibility_confirm),
        cancelLabel = stringResource(R.string.settings_shell_modal_accessibility_not_now),
        onConfirm = { viewModel.openAccessibilitySettingsFromPrompt() },
        onDismiss = { viewModel.dismissAccessibilityPrompt() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.showMigrationDialog,
        title = stringResource(R.string.settings_shell_modal_migrate_downloads_title),
        message = stringResource(
            R.string.settings_shell_modal_migrate_downloads_message,
            uiState.storage.downloadedGamesCount,
            formatBytes(uiState.storage.downloadedGamesSize)
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_migrate_downloads_confirm),
        onConfirm = { viewModel.confirmMigration() },
        onDismiss = { viewModel.cancelMigration() },
        neutralLabel = stringResource(R.string.settings_shell_modal_migrate_downloads_skip),
        onNeutral = { viewModel.skipMigration() }
    )

    val platformMigrationInfo = uiState.storage.showMigratePlatformConfirm
    ArgosyConfirmModalHost(
        visible = platformMigrationInfo != null,
        title = stringResource(
            R.string.settings_shell_modal_migrate_platform_title,
            platformMigrationInfo?.platformName
                ?: stringResource(R.string.settings_shell_modal_migrate_platform_fallback)
        ),
        message = stringResource(R.string.settings_shell_modal_migrate_platform_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_migrate_platform_confirm),
        onConfirm = { viewModel.confirmPlatformMigration() },
        onDismiss = { viewModel.cancelPlatformMigration() },
        neutralLabel = stringResource(R.string.settings_shell_modal_migrate_platform_skip),
        onNeutral = { viewModel.skipPlatformMigration() }
    )

    val folderNameSwitch = uiState.storage.showFolderNameSwitchConfirm
    ArgosyConfirmModalHost(
        visible = folderNameSwitch != null,
        title = stringResource(
            if (folderNameSwitch?.useServerNames == false) R.string.settings_shell_modal_folder_names_off_title
            else R.string.settings_shell_modal_folder_names_on_title
        ),
        message = stringResource(
            if (folderNameSwitch?.useServerNames == false) R.string.settings_shell_modal_folder_names_off_message
            else R.string.settings_shell_modal_folder_names_on_message
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_folder_names_confirm),
        onConfirm = { viewModel.confirmPlatformFolderNames() },
        onDismiss = { viewModel.cancelPlatformFolderNames() }
    )

    val purgePlatformConfig = uiState.storage.showPurgePlatformConfirm?.let { platformId ->
        uiState.storage.platformConfigs.find { it.platformId == platformId }
    }
    val purgePlatformName = purgePlatformConfig?.platformName
        ?: stringResource(R.string.settings_shell_modal_purge_platform_fallback)
    val purgeGameCount = purgePlatformConfig?.gameCount ?: 0
    val purgeAfterDisable = uiState.storage.purgeOfferedAfterDisable
    val purgePlatformPending = uiState.storage.purgePlatformPendingUploads
    ArgosyConfirmModalHost(
        visible = uiState.storage.showPurgePlatformConfirm != null && purgePlatformPending > 0,
        title = stringResource(R.string.settings_shell_modal_sync_first_title),
        message = stringResource(R.string.settings_shell_modal_purge_sync_first_message, purgePlatformPending),
        confirmLabel = stringResource(R.string.settings_shell_modal_sync_first_confirm),
        onConfirm = { viewModel.syncBeforePurge() },
        onDismiss = { viewModel.cancelPurgePlatform() }
    )
    if (uiState.storage.showPurgePlatformConfirm != null && purgePlatformPending == 0) {
        ArgosyHoldConfirmModalHost(
            title = if (purgeAfterDisable) {
                stringResource(R.string.settings_shell_modal_purge_disabled_title, purgePlatformName)
            } else {
                stringResource(R.string.settings_shell_modal_purge_platform_title, purgePlatformName)
            },
            message = if (purgeAfterDisable) {
                stringResource(R.string.settings_shell_modal_purge_disabled_message, purgeGameCount)
            } else {
                stringResource(R.string.settings_shell_modal_purge_platform_message, purgeGameCount)
            },
            confirmLabel = stringResource(R.string.settings_shell_modal_purge_platform_hold),
            cancelLabel = if (purgeAfterDisable) {
                stringResource(R.string.settings_shell_modal_purge_disabled_keep)
            } else {
                stringResource(R.string.ui_confirm_modal_cancel)
            },
            onConfirm = { viewModel.confirmPurgePlatform() },
            onDismiss = { viewModel.cancelPurgePlatform() }
        )
    }

    if (uiState.storage.purgeAllPendingUploads > 0) {
        ArgosyConfirmModalHost(
            visible = uiState.storage.showPurgeAllConfirm,
            title = stringResource(R.string.settings_shell_modal_sync_first_title),
            message = stringResource(
                R.string.settings_shell_modal_sync_first_message, uiState.storage.purgeAllPendingUploads
            ),
            confirmLabel = stringResource(R.string.settings_shell_modal_sync_first_confirm),
            onConfirm = {
                viewModel.cancelPurgeAll()
                viewModel.requestSyncSaves()
            },
            onDismiss = { viewModel.cancelPurgeAll() }
        )
    } else if (uiState.storage.showPurgeAllConfirm) {
        ArgosyHoldConfirmModalHost(
            title = stringResource(R.string.settings_shell_modal_reset_library_title),
            message = withLocalHistoryWarning(
                stringResource(R.string.settings_shell_modal_reset_library_message),
                R.plurals.settings_shell_modal_reset_library_local_history,
                uiState.storage.purgeAllLocalHistory
            ),
            confirmLabel = stringResource(R.string.settings_shell_modal_reset_library_hold),
            onConfirm = { viewModel.confirmPurgeAll() },
            onDismiss = { viewModel.cancelPurgeAll() }
        )
    }

    if (uiState.storage.showHardResetModal) {
        HardResetModal(
            preview = uiState.storage.hardResetPreview,
            pendingUploads = uiState.storage.hardResetPendingUploads,
            localHistory = uiState.storage.hardResetLocalHistory,
            isResetting = uiState.storage.isHardResetting,
            canSyncNow = uiState.server.connectionStatus == ConnectionStatus.ONLINE &&
                !uiState.syncSettings.isSyncing,
            onSyncNow = { viewModel.requestSyncSaves() },
            onHoldStart = { viewModel.hardResetHoldStarted() },
            onConfirm = { viewModel.confirmHardReset() },
            onDismiss = { viewModel.cancelHardReset() }
        )
    }

    val platformGameDelete = uiState.storagePlatformGames.deleteConfirm
    if (platformGameDelete != null) {
        com.nendo.argosy.ui.common.GameConfirmModal(
            confirm = platformGameDelete,
            onConfirm = { withSoundtrack ->
                viewModel.confirmStoragePlatformGameDelete(platformGameDelete.gameId, withSoundtrack)
            },
            onDismiss = { viewModel.dismissStoragePlatformGameDelete() }
        )
    }

    val platformRemoveOriginal = uiState.storagePlatformGames.removeOriginalConfirm
    if (platformRemoveOriginal != null) {
        com.nendo.argosy.ui.common.GameConfirmModal(
            confirm = platformRemoveOriginal,
            onConfirm = { viewModel.confirmStoragePlatformRemoveOriginal(platformRemoveOriginal.gameId) },
            onDismiss = { viewModel.dismissStoragePlatformRemoveOriginal() },
            onDeleteGame = { viewModel.switchStoragePlatformToDeleteGame(platformRemoveOriginal.gameId) }
        )
    }

    val platformCategoryDelete = uiState.storagePlatformGames.categoryDeleteConfirm
    if (platformCategoryDelete != null) {
        val bucketLabel = stringResource(
            com.nendo.argosy.ui.screens.settings.sections
                .bucketDisplayLabelRes(platformCategoryDelete.bucket)
        )
        ArgosyConfirmModalHost(
            visible = true,
            title = stringResource(R.string.settings_storage_category_delete_title, bucketLabel),
            message = pluralStringResource(
                R.plurals.settings_storage_category_delete_message,
                platformCategoryDelete.fileCount,
                platformCategoryDelete.fileCount,
                formatBytes(platformCategoryDelete.totalBytes)
            ),
            confirmLabel = stringResource(R.string.settings_storage_category_delete_confirm),
            confirmIcon = Icons.Default.Delete,
            destructive = com.nendo.argosy.ui.screens.settings.sections
                .groupTrashIsDanger(platformCategoryDelete.bucket),
            onConfirm = {
                viewModel.confirmStoragePlatformCategoryDelete(
                    platformCategoryDelete.gameId,
                    platformCategoryDelete.bucket
                )
            },
            onDismiss = { viewModel.dismissStoragePlatformCategoryDelete() }
        )
    }

    val playTimeDelete = uiState.playTime.deleteConfirm
    if (playTimeDelete != null) {
        val gameTitle = playTimeDelete.gameTitle
            .ifBlank { stringResource(R.string.settings_play_time_list_unknown_game) }
        ArgosyConfirmModalHost(
            visible = true,
            title = stringResource(R.string.settings_play_time_delete_title),
            message = stringResource(R.string.settings_play_time_delete_message, gameTitle),
            confirmLabel = stringResource(R.string.settings_play_time_delete_confirm),
            confirmIcon = Icons.Default.Delete,
            destructive = true,
            onConfirm = { viewModel.confirmPlayTimeGameDelete() },
            onDismiss = { viewModel.dismissPlayTimeGameDelete() }
        )
    }

    AccountModals(uiState, viewModel)

    ArgosyConfirmModalHost(
        visible = uiState.server.showRommSignOutConfirm,
        title = stringResource(R.string.settings_shell_modal_romm_signout_title),
        message = if (uiState.server.rommSignOutPendingUploads > 0) {
            pluralStringResource(
                R.plurals.settings_shell_romm_signout_pending_message,
                uiState.server.rommSignOutPendingUploads,
                uiState.server.rommSignOutPendingUploads
            )
        } else {
            stringResource(R.string.settings_shell_romm_signout_message)
        },
        confirmLabel = stringResource(R.string.settings_shell_modal_romm_signout_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmRommSignOut() },
        onDismiss = { viewModel.cancelRommSignOut() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.server.rommSignOutBlockedBy != null,
        title = stringResource(R.string.settings_shell_romm_signout_blocked_title),
        message = stringResource(
            R.string.settings_shell_romm_signout_blocked_message,
            uiState.server.rommSignOutBlockedBy.orEmpty()
        ),
        cancelLabel = stringResource(R.string.settings_shell_romm_signout_blocked_cancel),
        confirmLabel = stringResource(R.string.settings_shell_romm_signout_blocked_confirm),
        destructive = true,
        onConfirm = { viewModel.forceRommSignOut() },
        onDismiss = { viewModel.dismissRommSignOutBlocked() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.syncSettings.showResetSaveCacheConfirm,
        title = stringResource(R.string.settings_shell_modal_reset_save_cache_title),
        message = withLocalHistoryWarning(
            stringResource(R.string.settings_shell_modal_reset_save_cache_message),
            R.plurals.settings_shell_modal_reset_save_cache_local_history,
            uiState.syncSettings.resetSaveCacheLocalHistory
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_reset_save_cache_confirm),
        confirmIcon = Icons.Default.DeleteSweep,
        destructive = true,
        onConfirm = { viewModel.confirmResetSaveCache() },
        onDismiss = { viewModel.cancelResetSaveCache() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.syncSettings.showClearPathCacheConfirm,
        title = stringResource(R.string.settings_shell_modal_clear_save_path_cache_title),
        message = stringResource(R.string.settings_shell_modal_clear_save_path_cache_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_clear_save_path_cache_confirm),
        confirmIcon = Icons.Default.DeleteSweep,
        onConfirm = { viewModel.confirmClearPathCache() },
        onDismiss = { viewModel.cancelClearPathCache() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.pendingCustomFrameRemovalId != null,
        title = stringResource(R.string.settings_shell_modal_remove_frame_title),
        message = stringResource(R.string.settings_shell_modal_remove_frame_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_remove_frame_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmCustomFrameRemoval() },
        onDismiss = { viewModel.cancelCustomFrameRemoval() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.syncSettings.showSecureSavesConfirm,
        title = stringResource(R.string.settings_shell_modal_secure_saves_off_title),
        message = stringResource(R.string.settings_shell_modal_secure_saves_off_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_secure_saves_off_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmDisableSecureSaves() },
        onDismiss = { viewModel.cancelDisableSecureSaves() }
    )

    ArgosyConfirmModalHost(
        visible = uiState.syncSettings.showClearStateCacheConfirm,
        title = stringResource(R.string.settings_shell_modal_clear_state_cache_title),
        message = withLocalHistoryWarning(
            stringResource(R.string.settings_shell_modal_clear_state_cache_message),
            R.plurals.settings_shell_modal_clear_state_cache_local_history,
            uiState.syncSettings.clearStateCacheLocalHistory
        ),
        confirmLabel = stringResource(R.string.settings_shell_modal_clear_state_cache_confirm),
        confirmIcon = Icons.Default.DeleteSweep,
        destructive = true,
        onConfirm = { viewModel.confirmClearStateCache() },
        onDismiss = { viewModel.cancelClearStateCache() }
    )

    val pendingCachesClear = uiState.storageCaches.pendingClear
    ArgosyConfirmModalHost(
        visible = pendingCachesClear != null,
        title = cachesClearConfirmTitle(pendingCachesClear),
        message = cachesClearConfirmMessage(pendingCachesClear),
        confirmLabel = stringResource(R.string.settings_shell_modal_caches_clear_confirm),
        confirmIcon = Icons.Default.DeleteSweep,
        onConfirm = { viewModel.confirmCachesClear() },
        onDismiss = { viewModel.cancelCachesClear() }
    )

    val pendingDeleteCoreId = uiState.coreOptions.pendingDeleteCoreId
    ArgosyConfirmModalHost(
        visible = pendingDeleteCoreId != null,
        title = stringResource(R.string.settings_shell_modal_delete_core_title),
        message = stringResource(R.string.settings_shell_modal_delete_core_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_delete_core_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmDeleteCore() },
        onDismiss = { viewModel.cancelDeleteCore() }
    )

    ArgosyConfirmModal(
        visible = uiState.syncSettings.showForceSyncConfirm,
        title = stringResource(R.string.settings_shell_modal_sync_saves_title),
        message = stringResource(R.string.settings_shell_modal_sync_saves_message),
        confirmLabel = stringResource(R.string.settings_shell_modal_sync_saves_confirm),
        onConfirm = { viewModel.confirmSyncSaves() },
        onDismiss = { viewModel.cancelSyncSaves() },
        focusedIndex = uiState.syncSettings.syncConfirmButtonIndex
    )

    uiState.server.rommAddressMenu?.let { menu ->
        val rows = uiState.server.rommAddressRows
        val actions = rommAddressActions(rows, menu.row)
        val row = rows.getOrNull(menu.row)
        if (row != null && actions.isNotEmpty()) {
            CustomTileMenuModal(
                header = stringResource(
                    when (row.role) {
                        RomMAddressRole.LOCAL -> R.string.settings_romm_config_menu_local_header
                        RomMAddressRole.REMOTE -> R.string.settings_romm_config_menu_remote_header
                    }
                ),
                title = row.stored,
                entries = actions.map { stringResource(it.labelRes) },
                focusIndex = menu.focusIndex,
                onSelect = { viewModel.selectRommAddressAction(it) },
                onDismiss = { viewModel.closeRommAddressMenu() },
                dangerFromIndex = actions.indexOf(RomMAddressAction.REMOVE).takeIf { it >= 0 }
            )
        }
    }

    uiState.server.rommAddressEditor?.let { editor ->
        val row = uiState.server.rommAddressRows.getOrNull(editor.row)
        if (row != null) {
            TextEntryModal(
                title = stringResource(
                    if (row.stored.isBlank()) R.string.settings_romm_config_editor_add_title
                    else R.string.settings_romm_config_editor_edit_title
                ),
                label = stringResource(R.string.settings_romm_config_editor_label),
                confirmLabel = stringResource(
                    if (row.saving) R.string.settings_romm_config_editor_save_busy
                    else R.string.settings_romm_config_editor_save
                ),
                cancelLabel = stringResource(R.string.settings_romm_config_editor_cancel),
                text = row.text,
                onTextChange = { viewModel.setRommAddressText(editor.row, it) },
                onDismiss = { viewModel.closeRommAddressEditor() },
                onSubmit = { viewModel.saveRommAddress(editor.row) },
                focus = editor.focus,
                placeholder = stringResource(
                    when (row.role) {
                        RomMAddressRole.LOCAL -> R.string.settings_romm_config_editor_placeholder_local
                        RomMAddressRole.REMOTE -> R.string.settings_romm_config_editor_placeholder_remote
                    }
                ),
                canSubmit = row.text.isNotBlank() && !row.saving,
                keyboardType = KeyboardType.Uri
            )
        }
    }

    if (uiState.clientCert.managerOpenFor != null) {
        ClientCertManagerModal(
            state = uiState.clientCert,
            onSelect = { viewModel.selectClientCertAction(it) },
            onDismiss = { viewModel.closeClientCertManager() }
        )
    }

    ArgosyConfirmModalHost(
        visible = uiState.clientCert.confirmingRemoval,
        title = stringResource(R.string.settings_client_cert_remove_title),
        message = stringResource(R.string.settings_client_cert_remove_message),
        confirmLabel = stringResource(R.string.settings_client_cert_remove_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmClientCertRemoval() },
        onDismiss = { viewModel.cancelClientCertRemoval() }
    )

    uiState.clientCert.passwordEntry?.let { entry ->
        ClientCertPasswordModal(
            entry = entry,
            onDraftChange = { viewModel.setClientCertPassword(it) },
            onSubmit = { viewModel.submitClientCertPassword() },
            onDismiss = { viewModel.closeClientCertPassword() }
        )
    }

    uiState.retroAchievements.webApiKeyEditor?.let { editor ->
        RAWebApiKeyModal(
            editor = editor,
            onDraftChange = { viewModel.setRAWebApiKeyDraft(it) },
            onAction = { viewModel.runRAWebApiKeyAction(it) },
            onDismiss = { viewModel.closeRAWebApiKeyEditor() }
        )
    }

    uiState.metadataProviders.igdbEditor?.let { editor ->
        IgdbCredentialModal(
            editor = editor,
            onDraftChange = { viewModel.setIgdbDraft(it) },
            onAction = { viewModel.runIgdbEditorAction(it) },
            onDismiss = { viewModel.closeIgdbEditor() }
        )
    }

    val addressPrompt = uiState.server.rommAddressVerifyPrompt
    ArgosyConfirmModal(
        visible = addressPrompt != null,
        title = stringResource(R.string.settings_romm_config_verify_failed_title),
        message = stringResource(
            R.string.settings_romm_config_verify_failed_message,
            addressPrompt?.url.orEmpty(),
            addressPrompt?.reason.orEmpty()
        ),
        confirmLabel = stringResource(R.string.settings_romm_config_verify_failed_keep),
        onConfirm = { viewModel.keepUnverifiedRommAddress() },
        onDismiss = { viewModel.cancelUnverifiedRommAddress() },
        focusedIndex = uiState.server.rommAddressVerifyFocusIndex
    )

    if (showFileBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            title = fileBrowserTitle,
            initialPath = fileBrowserStartPath,
            onPathSelected = { path ->
                showFileBrowser = false
                fileBrowserTitle = null
                fileBrowserStartPath = null
                fileBrowserCallback?.invoke(path)
                fileBrowserCallback = null
            },
            onDismiss = {
                showFileBrowser = false
                fileBrowserTitle = null
                fileBrowserStartPath = null
                fileBrowserCallback = null
            }
        )
    }

    if (showClientCertBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.settings_client_cert_filebrowser_title),
            fileFilter = com.nendo.argosy.ui.filebrowser.FileFilter.CLIENT_CERTIFICATE,
            onPathSelected = { path ->
                showClientCertBrowser = false
                viewModel.onClientCertFilePicked(path)
            },
            onDismiss = { showClientCertBrowser = false }
        )
    }

    if (showCertBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_certificate_title),
            fileFilter = com.nendo.argosy.ui.filebrowser.FileFilter.CERTIFICATE,
            onPathSelected = { path ->
                showCertBrowser = false
                viewModel.importCertificate(path)
            },
            onDismiss = { showCertBrowser = false }
        )
    }

    if (showCustomFrameBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_custom_frame_title),
            fileFilter = com.nendo.argosy.ui.filebrowser.FileFilter.IMAGE,
            onPathSelected = { path ->
                showCustomFrameBrowser = false
                viewModel.importCustomFrame(path)
            },
            onDismiss = { showCustomFrameBrowser = false }
        )
    }

    if (showSettingsBackupBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_settings_backup_title),
            onPathSelected = { path ->
                showSettingsBackupBrowser = false
                viewModel.importSettingsFrom(path)
            },
            onDismiss = { showSettingsBackupBrowser = false }
        )
    }

    if (showBgmPlaylistManager) {
        BgmPlaylistManagerScreen(
            onAddMusic = { showBgmAddMusicBrowser = true },
            onDismiss = { showBgmPlaylistManager = false }
        )
    }

    if (showBgmAddMusicBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_OR_FOLDER_SELECTION,
            fileFilter = FileFilter.AUDIO,
            title = stringResource(R.string.settings_shell_filebrowser_add_music_title),
            onPathSelected = { path ->
                showBgmAddMusicBrowser = false
                viewModel.addBgmPlaylistEntry(path)
            },
            onDismiss = {
                showBgmAddMusicBrowser = false
            }
        )
    }

    if (showMusicLocationBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_music_location_title),
            initialPath = uiState.ambientAudio.musicDirPath,
            onPathSelected = { path ->
                showMusicLocationBrowser = false
                viewModel.onMusicLocationSelected(path)
            },
            onDismiss = {
                showMusicLocationBrowser = false
            }
        )
    }

    if (showMediaLocationBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_media_location_title),
            initialPath = uiState.jellyfin.mediaDirPath,
            onPathSelected = { path ->
                showMediaLocationBrowser = false
                viewModel.onMediaLocationSelected(path)
            },
            onDismiss = {
                showMediaLocationBrowser = false
            }
        )
    }

    if (uiState.audiobookshelf.picksLocation) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            title = stringResource(R.string.settings_shell_filebrowser_audiobook_location_title),
            initialPath = uiState.audiobookshelf.location,
            onPathSelected = { path -> viewModel.audiobookshelfDelegate.chooseLocation(viewModel.viewModelScope, path) },
            onDismiss = { viewModel.audiobookshelfDelegate.closeLocationPicker() }
        )
    }

    if (showMusicBrowserBgm) {
        MusicBrowserScreen(
            mode = MusicBrowserMode.BGM,
            onDismiss = { showMusicBrowserBgm = false }
        )
    }

    musicBrowserSfxTarget?.let { soundType ->
        MusicBrowserScreen(
            mode = MusicBrowserMode.SFX,
            sfxTargetLabel = soundType.name
                .replace("_", " ")
                .lowercase()
                .split(" ")
                .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
            onSfxSelected = { path ->
                musicBrowserSfxTarget = null
                viewModel.setCustomSoundFile(soundType, path, fromRomm = true)
            },
            onDismiss = { musicBrowserSfxTarget = null }
        )
    }

    customSoundTargetType?.let { soundType ->
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            fileFilter = FileFilter.AUDIO,
            title = stringResource(R.string.settings_shell_filebrowser_custom_sound_title),
            initialPath = uiState.sounds.soundConfigs[soundType]
                ?.takeIf { !it.isRommSource }
                ?.customFilePath,
            onPathSelected = { path ->
                customSoundTargetType = null
                viewModel.setCustomSoundFile(soundType, path)
            },
            onDismiss = {
                customSoundTargetType = null
            }
        )
    }

    var showImageCacheBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.openImageCachePickerEvent.collect {
            showImageCacheBrowser = true
        }
    }

    if (showImageCacheBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            initialPath = uiState.syncSettings.imageCachePath,
            onPathSelected = { path ->
                showImageCacheBrowser = false
                viewModel.setImageCachePath(path)
            },
            onDismiss = {
                showImageCacheBrowser = false
            }
        )
    }

    var showBiosFolderBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.launchBiosFolderPicker.collect {
            showBiosFolderBrowser = true
        }
    }

    if (showBiosFolderBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FOLDER_SELECTION,
            initialPath = uiState.bios.customBiosPath,
            onPathSelected = { path ->
                showBiosFolderBrowser = false
                viewModel.onBiosFolderSelected(path)
            },
            onDismiss = {
                showBiosFolderBrowser = false
            }
        )
    }

    var showGpuDriverFileBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.launchGpuDriverFilePicker.collect {
            showGpuDriverFileBrowser = true
        }
    }

    if (showGpuDriverFileBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            fileFilter = FileFilter(extensions = setOf("zip")),
            onPathSelected = { path ->
                showGpuDriverFileBrowser = false
                viewModel.installGpuDriverFromFile(path)
            },
            onDismiss = {
                showGpuDriverFileBrowser = false
            }
        )
    }
}

@Composable
private fun SettingsAmbientPresentation(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val active = DualScreenManagerHolder.instance
        ?.isCompanionActive?.collectAsState()?.value == true
    if (!active || uiState.currentSection in SECTIONS_WITH_OWN_PRESENTATION) return
    val scope = settingsPlatformScope(uiState)
    val name = scope?.platformName?.uppercase() ?: settingsSectionTitle(uiState)
    val platformId = scope?.platformId
    var covers by remember(platformId) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(platformId) {
        covers = viewModel.ambientShowcaseCovers(platformId)
    }
    val shown = covers?.takeIf { it.isNotEmpty() } ?: return
    PresentOnCompanion(
        SlotOwner("settings.ambient"),
        PresentationSlot.PlatformShowcase(
            name = name,
            yearSpan = null,
            coverPaths = shown,
            facts = emptyList()
        )
    )
}

@Suppress("UNUSED_PARAMETER")
private fun getFilePathFromUri(context: Context, uri: Uri): String? {
    val rawPath = uri.path ?: return null
    val path = Uri.decode(rawPath)

    val treePath = path.substringAfter("/tree/", "")
        .substringBefore("/document/")
    if (treePath.isEmpty()) return null

    return when {
        treePath.startsWith("primary:") -> {
            val relativePath = treePath.removePrefix("primary:")
            if (relativePath.isEmpty()) {
                Environment.getExternalStorageDirectory().absolutePath
            } else {
                "${Environment.getExternalStorageDirectory().absolutePath}/$relativePath"
            }
        }
        treePath.contains(":") -> {
            val parts = treePath.split(":", limit = 2)
            if (parts.size == 2) {
                val storageId = parts[0]
                val subPath = parts[1]
                if (subPath.isEmpty()) {
                    "/storage/$storageId"
                } else {
                    "/storage/$storageId/$subPath"
                }
            } else null
        }
        else -> null
    }
}

/**
 * Every accounts prompt goes through [ArgosyConfirmModalHost] so the modal takes the input stack
 * as it opens; a rendered-only modal would leave the gamepad driving the list behind it.
 */
@Composable
private fun AccountModals(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val accounts = uiState.accounts

    val accountFallbackName = stringResource(R.string.settings_shell_accounts_fallback_name)
    val exitAccount = accounts.exitPromptAccount
    ArgosyConfirmModalHost(
        visible = accounts.exitPromptAccountId != null,
        title = if (accounts.exitPromptIsForAdd) {
            stringResource(R.string.settings_shell_accounts_add_title)
        } else {
            stringResource(R.string.settings_shell_accounts_switch_title, exitAccount?.username ?: accountFallbackName)
        },
        message = stringResource(R.string.settings_shell_accounts_exit_message),
        confirmLabel = if (accounts.exitPromptIsForAdd) {
            stringResource(R.string.settings_shell_accounts_add_confirm)
        } else {
            stringResource(R.string.settings_shell_accounts_switch_confirm)
        },
        onConfirm = { viewModel.confirmAccountExitPrompt() },
        onDismiss = { viewModel.cancelAccountExitPrompt() }
    )

    val removalAccount = accounts.removalAccount
    val removalFallbackName = stringResource(R.string.settings_shell_accounts_remove_fallback_name)
    val removalPendingSuffixTemplate = stringResource(R.string.settings_shell_accounts_removal_pending_suffix)
    val removalMessage = listOfNotNull(
        stringResource(R.string.settings_shell_accounts_removal_message_base),
        accounts.removalPendingSummary?.let { removalPendingSuffixTemplate.format(it) },
        if (accounts.removalIsLastAccount) {
            stringResource(R.string.settings_shell_accounts_removal_last_account_suffix)
        } else {
            null
        },
        stringResource(R.string.settings_shell_accounts_removal_revoke_suffix)
    ).joinToString(" ")
    ArgosyConfirmModalHost(
        visible = accounts.removalAccountId != null && !accounts.isRemoving,
        title = stringResource(R.string.settings_shell_accounts_remove_title, removalAccount?.username ?: removalFallbackName),
        message = removalMessage,
        cancelLabel = stringResource(R.string.settings_shell_accounts_cancel),
        neutralLabel = if (accounts.removalHasPendingWork) {
            stringResource(R.string.settings_shell_accounts_keep_queued_work)
        } else {
            null
        },
        onNeutral = { viewModel.confirmAccountRemoval(UnflushedQueuePolicy.REFUSE) },
        confirmLabel = if (accounts.removalHasPendingWork) {
            stringResource(R.string.settings_shell_accounts_discard_and_remove)
        } else {
            stringResource(R.string.settings_shell_accounts_remove_confirm)
        },
        destructive = true,
        onConfirm = { viewModel.confirmAccountRemoval(UnflushedQueuePolicy.DISCARD) },
        onDismiss = { viewModel.cancelAccountRemoval() }
    )

    ArgosyConfirmModalHost(
        visible = accounts.switchFailure != null,
        title = stringResource(R.string.settings_shell_accounts_switch_failed_title),
        message = stringResource(
            R.string.settings_shell_accounts_switch_failed_message, accounts.switchFailure.orEmpty()
        ),
        confirmLabel = stringResource(R.string.settings_shell_accounts_retry),
        onConfirm = { viewModel.retryInterruptedAccountSwitch() },
        onDismiss = { viewModel.dismissAccountNotice() },
        cancelLabel = stringResource(R.string.settings_shell_accounts_not_now)
    )

    ArgosyConfirmModalHost(
        visible = accounts.switchBlocker != null,
        title = stringResource(R.string.settings_shell_accounts_cannot_switch_title),
        message = accounts.switchBlocker.orEmpty(),
        confirmLabel = stringResource(R.string.settings_shell_accounts_ok),
        onConfirm = { viewModel.dismissAccountNotice() },
        onDismiss = { viewModel.dismissAccountNotice() },
        cancelLabel = stringResource(R.string.settings_shell_accounts_close)
    )

    ArgosyConfirmModalHost(
        visible = accounts.notice != null && accounts.switchBlocker == null && accounts.switchFailure == null,
        title = stringResource(R.string.settings_shell_accounts_notice_title),
        message = accounts.notice.orEmpty(),
        confirmLabel = stringResource(R.string.settings_shell_accounts_ok2),
        onConfirm = { viewModel.dismissAccountNotice() },
        onDismiss = { viewModel.dismissAccountNotice() },
        cancelLabel = stringResource(R.string.settings_shell_accounts_close2)
    )
}

@Composable
private fun SettingsFooter(
    uiState: SettingsUiState,
    homeSections: HomeSectionsEditorState,
    customFrameFocused: Boolean = false,
    networkForgetFocused: Boolean = false,
    patternFocused: Boolean = false,
    onHintClick: ((InputButton) -> Unit)? = null
) {
    if (uiState.emulators.showSavePathModal || uiState.emulators.showEmulatorPicker ||
        uiState.emulators.updateModal != null || uiState.emulators.showLaunchArgsModal ||
        uiState.emulators.showAppPickerModal || uiState.emulators.showMemcardPicker) {
        return
    }
    if (uiState.currentSection == SettingsSection.SHADER_STACK) {
        return
    }
    if (uiState.currentSection == SettingsSection.ACCOUNTS && uiState.accounts.switchInProgress) {
        return
    }
    if (uiState.controls.shortcutCaptureTarget != null || uiState.controls.systemComboCaptureTarget != null) {
        return
    }
    if (uiState.currentSection == SettingsSection.PLATFORMS && uiState.emulators.isReorderingPlatforms) {
        FooterHints(
            hints = liftedReorderHints(
                move = stringResource(R.string.settings_shell_footer_platforms_move),
                cancel = stringResource(R.string.settings_shell_footer_platforms_cancel)
            ),
            onHintClick = onHintClick,
            forced = true
        )
        NavBarClearanceSpacer()
        return
    }
    if (uiState.currentSection == SettingsSection.HOME_SECTIONS) {
        FooterHints(
            hints = homeSectionsHints(homeSections),
            onHintClick = onHintClick,
            forced = homeSections.isHolding
        )
        NavBarClearanceSpacer()
        return
    }

    val navigateHint = stringResource(R.string.settings_shell_footer_navigate)
    val removeFrameHint = stringResource(R.string.settings_shell_footer_remove_frame)
    val resetToDefaultBuiltinVideoHint = stringResource(R.string.settings_shell_footer_reset_to_default_builtinvideo)
    val resetToDefaultStorageHint = stringResource(R.string.settings_shell_footer_reset_to_default_storage)
    val sampleHint = stringResource(R.string.settings_shell_footer_sample)
    val resetToDefaultThemeSoundsHint = stringResource(R.string.settings_shell_footer_reset_to_default_themesounds)
    val resetToDefaultThemeMusicHint = stringResource(R.string.settings_shell_footer_reset_to_default_thememusic)
    val resetToDefaultCoreOptionsHint = stringResource(R.string.settings_shell_footer_reset_to_default_coreoptions)
    val forceSyncHint = stringResource(R.string.settings_shell_footer_force_sync)
    val foldersScanHint = stringResource(R.string.settings_shell_footer_folders_scan)
    val switchRemoveHint = stringResource(R.string.settings_shell_footer_switch_remove)
    val playTimeRefreshHint = stringResource(R.string.settings_shell_footer_play_time_refresh)
    val playTimeInspectHint = stringResource(R.string.settings_shell_footer_play_time_inspect)
    val playTimeMoveHint = stringResource(R.string.settings_shell_footer_play_time_move)
    val playTimeOpenHint = stringResource(R.string.settings_shell_footer_play_time_open)
    val adjustPlatformDetailHint = stringResource(R.string.settings_shell_footer_adjust_platformdetail)
    val updateEmulatorHint = stringResource(R.string.settings_shell_footer_update_emulator)
    val resetPlatformDetailHint = stringResource(R.string.settings_shell_footer_reset_platformdetail)
    val typeBiosFolderHint = stringResource(R.string.settings_platform_bios_folder_footer_type)
    val toggleLabelHint = stringResource(R.string.settings_shell_footer_toggle_label)
    val openLabelHint = stringResource(R.string.settings_shell_footer_open_label)
    val selectLabelHint = stringResource(R.string.settings_shell_footer_select_label)
    val selectDefaultHint = stringResource(R.string.settings_shell_footer_select_default)
    val enableHint = stringResource(R.string.settings_shell_footer_enable)
    val platformsReorderHint = stringResource(R.string.settings_shell_footer_platforms_reorder)
    val updateHint = stringResource(R.string.settings_shell_footer_update)
    val resetBuiltinVideoOverrideHint = stringResource(R.string.settings_shell_footer_reset_builtinvideo_override)
    val resetBuiltinControlsOverrideHint = stringResource(R.string.settings_shell_footer_reset_builtincontrols_override)
    val resetBuiltinSavesOverrideHint = stringResource(R.string.settings_shell_footer_reset_builtinsaves_override)
    val backHint = stringResource(R.string.settings_shell_footer_back)
    val unassignShortcutHint = stringResource(R.string.settings_shell_footer_unassign_shortcut)
    val resetSystemComboHint = stringResource(R.string.settings_shell_footer_reset_system_combo)
    val launchTargetsResetHint = stringResource(R.string.settings_shell_footer_launch_targets_reset)
    val networkForgetHint = stringResource(R.string.settings_shell_footer_network_forget)
    val patternDuplicateHint = stringResource(R.string.pattern_list_hint_duplicate)
    val patternDeleteHint = stringResource(R.string.pattern_list_hint_delete)
    val performanceProfileOptionsHint = stringResource(R.string.settings_shell_footer_performance_profile_options)
    val launchTargetRows = remember(uiState.launchTargets) { launchTargetsLayout(uiState.launchTargets) }
    val inPerformanceProfiles = uiState.currentSection == SettingsSection.PERFORMANCE_PROFILES
    val focusedPerformanceItem = remember(inPerformanceProfiles, uiState.focusedIndex, uiState.performanceProfiles) {
        if (inPerformanceProfiles) {
            performanceProfilesItemAtFocusIndex(uiState.focusedIndex, uiState.performanceProfiles)
        } else {
            null
        }
    }

    val hints = buildList {
        if (uiState.currentSection != SettingsSection.BOX_ART &&
            uiState.currentSection != SettingsSection.PLAY_TIME) {
            add(InputButton.DPAD to navigateHint)
        }
        if (uiState.currentSection == SettingsSection.BUILTIN_SAVES) {
            if (builtinSavesFolderResettable(uiState)) {
                add(InputButton.Y to resetToDefaultBuiltinVideoHint)
            } else if (builtinSavesOverrideResettable(uiState)) {
                add(InputButton.Y to resetBuiltinSavesOverrideHint)
            }
        }
        if (customFrameFocused) {
            add(InputButton.Y to removeFrameHint)
        }
        if (networkForgetFocused) {
            add(InputButton.X to networkForgetHint)
        }
        if (patternFocused) {
            add(InputButton.X to patternDuplicateHint)
            add(InputButton.Y to patternDeleteHint)
        }
        if (uiState.currentSection == SettingsSection.SHORTCUTS) {
            val shortcut = focusedShortcut(uiState)
            val systemCombo = focusedSystemCombo(uiState)
            if (shortcut != null && UiShortcutKeys.isBindable(uiState.controls.shortcutKey(shortcut))) {
                add(InputButton.Y to unassignShortcutHint)
            }
            if (systemCombo != null && uiState.controls.isSystemComboCustom(systemCombo)) {
                add(InputButton.Y to resetSystemComboHint)
            }
        }
        if (uiState.currentSection == SettingsSection.CUSTOMIZE_SOUNDS) {
            val soundType = focusedSoundType(uiState)
            if (soundType != null) {
                add(InputButton.X to sampleHint)
                if (uiState.sounds.soundConfigs.containsKey(soundType)) {
                    add(InputButton.Y to resetToDefaultThemeSoundsHint)
                }
            }
        }
        if (uiState.currentSection == SettingsSection.AUDIO &&
            uiState.ambientAudio.isCustomMusicLocation &&
            audioSettings.focusedRow(uiState) == audioMusicLocationRow
        ) {
            add(InputButton.Y to resetToDefaultThemeMusicHint)
        }
        if (uiState.currentSection == SettingsSection.CORE_OPTIONS &&
            uiState.coreOptions.availablePlatforms.isNotEmpty()) {
            val focusedCoreItem = coreOptionsItemAtFocusIndex(
                uiState.focusedIndex, uiState.coreOptions
            )
            if (focusedCoreItem is CoreOptionItem.Option && focusedCoreItem.isOverridden) {
                add(InputButton.Y to resetToDefaultCoreOptionsHint)
            }
        }
        if (uiState.currentSection == SettingsSection.STEAM_SETTINGS) {
            val steamItem = com.nendo.argosy.ui.screens.settings.sections.steamItemAtFocusIndex(
                uiState.focusedIndex, uiState.steam
            )
            if (steamItem == com.nendo.argosy.ui.screens.settings.sections.SteamItem.SyncLibrary) {
                add(InputButton.X to forceSyncHint)
            }
            if (steamItem == com.nendo.argosy.ui.screens.settings.sections.SteamItem.GameNativeLibrary &&
                uiState.steam.gameNativeSyncDirs.isNotEmpty()
            ) {
                add(InputButton.DPAD_HORIZONTAL to foldersScanHint)
            }
        }
        if (uiState.currentSection == SettingsSection.ACCOUNTS && !uiState.accounts.pairing.active) {
            val focusedAccount = com.nendo.argosy.ui.screens.settings.sections
                .accountsItemAtFocusIndex(uiState.focusedIndex, uiState.accounts)
            if (focusedAccount is com.nendo.argosy.ui.screens.settings.sections.AccountsItem.Account &&
                uiState.accounts.actionsFor(focusedAccount.account).size > 1
            ) {
                add(InputButton.DPAD_HORIZONTAL to switchRemoveHint)
            }
        }
        if (uiState.currentSection == SettingsSection.STORAGE) {
            val storageFocus = com.nendo.argosy.ui.screens.settings.sections.storageItemAtFocusIndex(
                uiState.focusedIndex,
                com.nendo.argosy.ui.screens.settings.sections.createStorageLayoutInfo(uiState)
            )
            if (storageFocus?.isResettableFolder(uiState) == true) {
                add(InputButton.Y to resetToDefaultStorageHint)
            }
        }
        if (inPerformanceProfiles) {
            val performance = uiState.performanceProfiles
            val modalOpen = performance.optionsFor != null || performance.renameFor != null || performance.deleteFor != null
            if (!modalOpen && focusedPerformanceItem is PerformanceProfilesItem.Profile) {
                add(InputButton.X to performanceProfileOptionsHint)
            }
        }
        if (uiState.currentSection == SettingsSection.LAUNCH_TARGETS && !uiState.launchTargets.pickerOpen) {
            if (launchTargetRows.entryAt(uiState.focusedIndex)?.isSet == true) {
                add(InputButton.Y to launchTargetsResetHint)
            }
        }
        if (uiState.currentSection == SettingsSection.PLAY_TIME) {
            val focusedPlayTime = playTimeItemAtFocusIndex(uiState.focusedIndex, createPlayTimeLayoutInfo(uiState))
            val figure = playTimeFigureOf(focusedPlayTime)
            val engaged = figure != null && figure == uiState.playTime.engagedFigure
            add(InputButton.DPAD to if (engaged) playTimeMoveHint else navigateHint)
            when (playTimeConfirmActionOf(focusedPlayTime)) {
                PlayTimeConfirmAction.INSPECT -> if (!engaged) add(InputButton.A to playTimeInspectHint)
                PlayTimeConfirmAction.OPEN -> add(InputButton.A to playTimeOpenHint)
                PlayTimeConfirmAction.RUN -> add(InputButton.A to selectDefaultHint)
                null -> Unit
            }
            add(InputButton.X to playTimeRefreshHint)
        }
        if (uiState.currentSection == SettingsSection.PLATFORM_DETAIL) {
            val config = uiState.emulators.platforms.getOrNull(uiState.platformDetail.platformIndex)
            val storageConfig = config?.let { c ->
                uiState.storage.platformConfigs.find { it.platformId == c.platform.id }
            }
            val focusedItem = config?.let {
                platformDetailItemAtFocusIndex(uiState.focusedIndex, uiState, it)
            }
            if (focusedItem is PlatformDetailItem.Core ||
                focusedItem is PlatformDetailItem.Extension ||
                focusedItem is PlatformDetailItem.DisplayTarget ||
                focusedItem is PlatformDetailItem.DownloadFormat ||
                focusedItem is PlatformDetailItem.PerformanceProfile ||
                focusedItem is PlatformDetailItem.DsLayoutUpright ||
                focusedItem is PlatformDetailItem.DsLayoutSideways ||
                focusedItem is PlatformDetailItem.Emulator) {
                add(InputButton.DPAD_HORIZONTAL to adjustPlatformDetailHint)
            }
            if (focusedItem is PlatformDetailItem.BiosFolder) {
                add(InputButton.X to typeBiosFolderHint)
            } else if (config != null) {
                val emulatorId = config.effectiveEmulatorId
                if (emulatorId != null && emulatorId in uiState.emulators.emulatorUpdateVersions) {
                    add(InputButton.X to updateEmulatorHint)
                }
            }
            val canReset = when (focusedItem) {
                is PlatformDetailItem.RomPath -> storageConfig?.customRomPath != null
                is PlatformDetailItem.PeanutsBuildFolder -> uiState.storage.peanutsBuildPath != null
                is PlatformDetailItem.BiosFolder ->
                    config?.biosFolder?.source == com.nendo.argosy.data.emulator.BiosFolderSource.CUSTOM
                is PlatformDetailItem.SavePath -> storageConfig?.canResetSavePath == true
                is PlatformDetailItem.ExtraSavePath -> config?.extraSavePathAt(focusedItem)?.isUserOverride == true
                is PlatformDetailItem.StatePath -> storageConfig?.isUserStatePathOverride == true
                is PlatformDetailItem.MemoryCard -> storageConfig?.memcardResettable == true
                else -> false
            }
            if (canReset) {
                add(InputButton.Y to resetPlatformDetailHint)
            }
            val aLabel = when (focusedItem) {
                is PlatformDetailItem.SyncToggle, is PlatformDetailItem.LegacyMode -> toggleLabelHint
                is PlatformDetailItem.BuiltinVideo, is PlatformDetailItem.BuiltinControls,
                is PlatformDetailItem.BuiltinSaves, is PlatformDetailItem.BuiltinCoreOptions,
                is PlatformDetailItem.EmulatorOptions -> openLabelHint
                else -> selectLabelHint
            }
            add(InputButton.A to aLabel)
        } else if (uiState.currentSection != SettingsSection.EMULATOR_OPTIONS &&
            uiState.currentSection != SettingsSection.PLAY_TIME &&
            uiState.currentSection != SettingsSection.PLAY_TIME_PLATFORMS &&
            uiState.currentSection != SettingsSection.PLAY_TIME_DEVICES &&
            uiState.currentSection != SettingsSection.PLAY_TIME_GAMES
        ) {
            add(InputButton.A to selectDefaultHint)
        }
        if (uiState.currentSection == SettingsSection.PLATFORMS) {
            val emuLayoutInfo = com.nendo.argosy.ui.screens.settings.sections.createEmulatorsLayoutInfo(
                platforms = uiState.emulators.platforms
            )
            val focusedItem = com.nendo.argosy.ui.screens.settings.sections.emulatorsItemAtFocusIndex(
                uiState.focusedIndex, emuLayoutInfo
            )
            if (focusedItem is com.nendo.argosy.ui.screens.settings.sections.EmulatorsItem.PlatformItem) {
                if (!focusedItem.config.platform.syncEnabled) {
                    add(InputButton.Y to enableHint)
                } else {
                    add(InputButton.Y to platformsReorderHint)
                    val emulatorId = focusedItem.config.effectiveEmulatorId
                    if (emulatorId != null && emulatorId in uiState.emulators.emulatorUpdateVersions) {
                        add(InputButton.X to updateHint)
                    }
                }
            }
        }
        val focusedGraphicsRow = if (uiState.currentSection == SettingsSection.BUILTIN_VIDEO) {
            com.nendo.argosy.ui.screens.settings.sections.builtinGraphicsRowAtFocusIndex(
                uiState.focusedIndex, uiState.builtinVideo
            )
        } else {
            null
        }
        if (focusedGraphicsRow != null && !uiState.builtinVideo.isGlobalContext &&
            com.nendo.argosy.ui.screens.settings.sections.builtinGraphicsRowHasOverride(focusedGraphicsRow, uiState)
        ) {
            add(InputButton.Y to resetBuiltinVideoOverrideHint)
        }
        if (uiState.currentSection == SettingsSection.BUILTIN_VIDEO && !uiState.builtinVideo.isGlobalContext &&
            focusedGraphicsRow == null
        ) {
            val platformContext = uiState.builtinVideo.currentPlatformContext
            val platformSettings = platformContext?.let { uiState.platformLibretro.platformSettings[it.platformId] }
            val currentSetting = com.nendo.argosy.ui.screens.settings.sections.builtinVideoItemAtFocusIndex(
                uiState.focusedIndex, uiState.builtinVideo
            )
            val accessor = com.nendo.argosy.ui.screens.settings.libretro.PlatformLibretroSettingsAccessor(
                platformSettings = platformSettings,
                globalState = uiState.builtinVideo,
                onUpdate = { _, _ -> }
            )
            if (currentSetting != null && accessor.hasOverride(currentSetting)) {
                add(InputButton.Y to resetBuiltinVideoOverrideHint)
            }
        }
        if (uiState.currentSection == SettingsSection.BUILTIN_CONTROLS &&
            builtinControlsOverrideResettable(uiState)
        ) {
            add(InputButton.Y to resetBuiltinControlsOverrideHint)
        }
        add(InputButton.B to backHint)
    }

    FooterHints(hints = hints, onHintClick = onHintClick)
    NavBarClearanceSpacer()
}

@Composable
private fun cachesClearConfirmTitle(target: CachesClearTarget?): String = when (target) {
    CachesClearTarget.IMAGE_CACHE -> stringResource(R.string.settings_shell_caches_image_title)
    CachesClearTarget.ROM_EXTRACTION -> stringResource(R.string.settings_shell_caches_rom_extraction_title)
    CachesClearTarget.ROM_STAGING -> stringResource(R.string.settings_shell_caches_rom_staging_title)
    CachesClearTarget.SFX_CACHE -> stringResource(R.string.settings_shell_caches_sfx_title)
    CachesClearTarget.EMULATOR_APKS -> stringResource(R.string.settings_shell_caches_emulator_apks_title)
    CachesClearTarget.MISC_DOWNLOADS -> stringResource(R.string.settings_shell_caches_misc_downloads_title)
    CachesClearTarget.SHADERS_CATALOG -> stringResource(R.string.settings_shell_caches_shaders_catalog_title)
    CachesClearTarget.FRAMES -> stringResource(R.string.settings_shell_caches_frames_title)
    null -> ""
}

@Composable
private fun withLocalHistoryWarning(
    message: String,
    @androidx.annotation.PluralsRes warningRes: Int,
    localHistory: Int
): String =
    if (localHistory > 0) {
        message + "\n\n" + pluralStringResource(warningRes, localHistory, localHistory)
    } else {
        message
    }

@Composable
private fun cachesClearConfirmMessage(target: CachesClearTarget?): String = when (target) {
    CachesClearTarget.IMAGE_CACHE -> stringResource(R.string.settings_shell_caches_image_message)
    CachesClearTarget.ROM_EXTRACTION -> stringResource(R.string.settings_shell_caches_rom_extraction_message)
    CachesClearTarget.ROM_STAGING -> stringResource(R.string.settings_shell_caches_rom_staging_message)
    CachesClearTarget.SFX_CACHE -> stringResource(R.string.settings_shell_caches_sfx_message)
    CachesClearTarget.MISC_DOWNLOADS -> stringResource(R.string.settings_shell_caches_misc_downloads_message)
    CachesClearTarget.EMULATOR_APKS -> stringResource(R.string.settings_shell_caches_emulator_apks_message)
    CachesClearTarget.SHADERS_CATALOG -> stringResource(R.string.settings_shell_caches_shaders_catalog_message)
    CachesClearTarget.FRAMES -> stringResource(R.string.settings_shell_caches_frames_message)
    null -> ""
}

