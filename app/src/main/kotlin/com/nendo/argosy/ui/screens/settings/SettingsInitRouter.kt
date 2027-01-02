package com.nendo.argosy.ui.screens.settings

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.emulator.EmulatorDownloadState
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.emulator.BUILTIN_SAVES_TOKEN
import com.nendo.argosy.data.emulator.BiosPathRegistry
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.RetroArchConfigSource
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.core.input.DetectedLayout
import com.nendo.argosy.ui.screens.settings.delegates.StorageSettingsDelegate
import com.nendo.argosy.ui.screens.settings.sections.steamMaxFocusIndex
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.isTelevision
import com.nendo.argosy.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AUDIOBOOK_SECTIONS = setOf(
    SettingsSection.AUDIOBOOKSHELF,
    SettingsSection.AUDIOBOOKSHELF_SERVER,
    SettingsSection.STORAGE_AUDIOBOOKS
)

internal fun routeObserveDelegateStates(vm: SettingsViewModel) {
    vm.displayDelegate.state.onEach { display ->
        vm._uiState.update { current ->
            val newConfig = if (display.gradientPreset != GradientPreset.CUSTOM &&
                current.display.gradientPreset != display.gradientPreset) {
                display.gradientPreset.toConfig()
            } else {
                current.gradientConfig
            }
            current.copy(
                display = display,
                colorFocusIndex = vm.displayDelegate.colorFocusIndex,
                gradientConfig = newConfig
            )
        }
    }.launchIn(vm.viewModelScope)

    vm.displayDelegate.previewGame.onEach { previewGame ->
        vm._uiState.update { it.copy(previewGame = previewGame) }
    }.launchIn(vm.viewModelScope)

    combine(vm.controlsDelegate.state, vm.virtualControllers.state) { controls, virtualControllers ->
        controls.copy(virtualControllers = virtualControllers)
    }.onEach { controls ->
        vm._uiState.update { state ->
            val updated = state.copy(controls = controls)
            if (state.currentSection == SettingsSection.CONTROLLER) {
                updated.copy(focusedIndex = updated.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.installerDelegate.state.onEach { installers ->
        vm._uiState.update { it.copy(managedInstallers = installers) }
    }.launchIn(vm.viewModelScope)

    routeObserveCustomEmulators(vm)

    vm.argosyKeyboardDelegate.state.onEach { keyboard ->
        vm._uiState.update { state ->
            val updated = state.copy(argosyKeyboard = keyboard)
            if (state.currentSection == SettingsSection.INTERFACE) {
                updated.copy(focusedIndex = updated.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.dsScreenLayoutDelegate.state.onEach { layouts ->
        vm._uiState.update { it.copy(dsScreenLayout = layouts) }
    }.launchIn(vm.viewModelScope)

    vm.screensaverDelegate.state.onEach { page ->
        vm._uiState.update { it.copy(screensaver = page) }
    }.launchIn(vm.viewModelScope)

    vm.performanceProfilesDelegate.state.onEach { performance ->
        vm._uiState.update { state ->
            val updated = state.copy(performanceProfiles = performance)
            when {
                state.currentSection == SettingsSection.PERFORMANCE_PROFILES ->
                    updated.copy(focusedIndex = updated.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
                else -> updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.soundsDelegate.state.onEach { sounds ->
        vm._uiState.update { it.copy(sounds = sounds) }
    }.launchIn(vm.viewModelScope)

    vm.ambientAudioDelegate.state.onEach { ambientAudio ->
        vm._uiState.update { it.copy(ambientAudio = ambientAudio) }
    }.launchIn(vm.viewModelScope)
    vm.ambientAudioDelegate.initFlowCollection(vm.viewModelScope)

    vm.emulatorDelegate.state.onEach { emulators ->
        vm._uiState.update { it.copy(emulators = emulators) }
    }.launchIn(vm.viewModelScope)

    vm.overlayLayoutRepository.universal.onEach { layout ->
        vm._uiState.update { state ->
            val updated = state.withOverlayLayout(layout)
            when (state.currentSection) {
                SettingsSection.INTERFACE, SettingsSection.BUILTIN_EMULATOR ->
                    updated.copy(focusedIndex = updated.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
                else -> updated
            }
        }
    }.launchIn(vm.viewModelScope)

    val canDrag = !vm.context.isTelevision()
    RootShell.routes.onEach { routes ->
        vm._uiState.update { it.copy(overlay = it.overlay.copy(canDrag = canDrag, hasRoot = routes.root)) }
    }.launchIn(vm.viewModelScope)

    vm.emulatorDelegate.observeCoreUpdateCount().onEach { count ->
        vm.emulatorDelegate.updateCoreUpdatesAvailable(count)
    }.launchIn(vm.viewModelScope)

    vm.emulatorDelegate.observeAvailableUpdates().onEach { updates ->
        val versions = updates.associate { it.emulatorId to it.latestVersion }
        vm.emulatorDelegate.updateEmulatorUpdateVersions(versions)
    }.launchIn(vm.viewModelScope)

    vm.emulatorDelegate.observeDownloadProgress().onEach { progress ->
        if (progress != null) {
            vm.emulatorDelegate.updatePickerDownloadState(progress.emulatorId, progress.state)
            vm.emulatorDelegate.updateUpdateModalProgress(progress.emulatorId, progress.state)
            if (progress.state is EmulatorDownloadState.Installed) vm.refreshEmulators()
        } else {
            vm.emulatorDelegate.updatePickerDownloadState(null, EmulatorDownloadState.Idle)
        }
    }.launchIn(vm.viewModelScope)

    vm.serverDelegate.state.onEach { server ->
        vm._uiState.update { it.copy(server = server) }
    }.launchIn(vm.viewModelScope)

    vm.accountsDelegate.state.onEach { accounts ->
        vm._uiState.update { it.copy(accounts = accounts) }
    }.launchIn(vm.viewModelScope)
    vm.accountsDelegate.start(vm.viewModelScope)

    vm.storageDelegate.state.onEach { storage ->
        vm._uiState.update { it.copy(storage = storage) }
    }.launchIn(vm.viewModelScope)

    vm.platformSyncQueue.busyPlatformIds.onEach { ids ->
        vm._uiState.update { it.copy(storage = it.storage.copy(busyPlatformIds = ids)) }
    }.launchIn(vm.viewModelScope)

    vm.platformSyncQueue.isLibraryBusy.onEach { busy ->
        vm._uiState.update { it.copy(storage = it.storage.copy(isLibrarySyncing = busy)) }
    }.launchIn(vm.viewModelScope)

    vm.storageDelegate.launchFolderPicker.onEach { launch ->
        vm._uiState.update { it.copy(launchFolderPicker = launch) }
    }.launchIn(vm.viewModelScope)

    vm.storageDelegate.showMigrationDialog.onEach { show ->
        vm._uiState.update { it.copy(showMigrationDialog = show) }
    }.launchIn(vm.viewModelScope)

    vm.storageDelegate.pendingStoragePath.onEach { path ->
        vm._uiState.update { it.copy(pendingStoragePath = path) }
    }.launchIn(vm.viewModelScope)

    vm.storageDelegate.isMigrating.onEach { migrating ->
        vm._uiState.update { it.copy(isMigrating = migrating) }
    }.launchIn(vm.viewModelScope)

    vm.attributionDelegate.state.onEach { attribution ->
        vm._uiState.update { it.copy(attribution = attribution) }
    }.launchIn(vm.viewModelScope)
    vm.attributionDelegate.initFlowCollection(vm.viewModelScope)

    vm.storagePlatformGamesDelegate.state.onEach { storagePlatformGames ->
        vm._uiState.update { state ->
            val updated = state.copy(storagePlatformGames = storagePlatformGames)
            if (state.currentSection == SettingsSection.STORAGE_PLATFORM_GAMES) {
                val maxIndex = com.nendo.argosy.ui.screens.settings.sections
                    .storagePlatformGamesMaxFocusIndex(
                        com.nendo.argosy.ui.screens.settings.sections
                            .createStoragePlatformGamesLayoutInfo(updated)
                    )
                val clampedFocus = state.focusedIndex.coerceAtMost(maxIndex).coerceAtLeast(0)
                val focusedBuckets = storagePlatformGames.visibleGames.getOrNull(clampedFocus)?.buckets?.size ?: 0
                val clampedCategory = storagePlatformGames.highlightedCategoryIndex.coerceIn(0, focusedBuckets)
                updated.copy(
                    focusedIndex = clampedFocus,
                    storagePlatformGames = storagePlatformGames.copy(highlightedCategoryIndex = clampedCategory)
                )
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.storageCachesDelegate.state.onEach { storageCaches ->
        vm._uiState.update { it.copy(storageCaches = storageCaches) }
    }.launchIn(vm.viewModelScope)

    vm.playTimeDelegate.state.onEach { playTime ->
        vm._uiState.update { state ->
            val updated = state.copy(playTime = playTime)
            if (state.currentSection == SettingsSection.PLAY_TIME ||
                state.currentSection == SettingsSection.PLAY_TIME_PLATFORMS ||
                state.currentSection == SettingsSection.PLAY_TIME_DEVICES ||
                state.currentSection == SettingsSection.PLAY_TIME_GAMES
            ) {
                updated.copy(focusedIndex = state.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.syncDelegate.state.onEach { syncSettings ->
        vm._uiState.update { it.copy(syncSettings = syncSettings) }
    }.launchIn(vm.viewModelScope)

    vm.steamDelegate.state.onEach { steam ->
        routeUpdateSteamState(vm, steam)
    }.launchIn(vm.viewModelScope)

    vm.jellyfinDelegate.state.onEach { jellyfin ->
        vm._uiState.update { it.copy(jellyfin = jellyfin) }
    }.launchIn(vm.viewModelScope)

    vm.navidromeDelegate.state.onEach { navidrome ->
        vm._uiState.update { state ->
            val updated = state.copy(navidrome = navidrome)
            if (state.currentSection == SettingsSection.NAVIDROME) {
                updated.copy(focusedIndex = state.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.audiobookshelfDelegate.state.onEach { audiobookshelf ->
        vm._uiState.update { state ->
            val updated = state.copy(audiobookshelf = audiobookshelf)
            if (state.currentSection in AUDIOBOOK_SECTIONS) {
                updated.copy(focusedIndex = state.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.raDelegate.state.onEach { ra ->
        vm._uiState.update { it.copy(retroAchievements = ra) }
    }.launchIn(vm.viewModelScope)

    vm.metadataProvidersDelegate.state.onEach { providers ->
        vm._uiState.update { it.copy(metadataProviders = providers) }
    }.launchIn(vm.viewModelScope)

    vm.missingRomsDelegate.state.onEach { missing ->
        vm._uiState.update { it.copy(missingRoms = missing) }
    }.launchIn(vm.viewModelScope)

    vm.clientCertDelegate.state.onEach { clientCert ->
        vm._uiState.update { it.copy(clientCert = clientCert) }
    }.launchIn(vm.viewModelScope)
    vm.clientCertDelegate.start(vm.viewModelScope)

    vm.permissionsDelegate.state.onEach { permissions ->
        vm._uiState.update { it.copy(permissions = permissions) }
    }.launchIn(vm.viewModelScope)

    vm.biosDelegate.state.onEach { bios ->
        vm._uiState.update { it.copy(bios = bios) }
    }.launchIn(vm.viewModelScope)

    vm.milestoneDelegate.notices.onEach { mode ->
        vm._uiState.update { state ->
            val updated = state.copy(milestoneNotices = mode)
            if (state.currentSection == SettingsSection.SOCIAL) {
                updated.copy(focusedIndex = state.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)

    vm.driversDelegate.state.onEach { drivers ->
        vm._uiState.update { it.copy(drivers = drivers) }
    }.launchIn(vm.viewModelScope)

    vm.emulatorOptionsDelegate.state.onEach { emulatorOptions ->
        vm._uiState.update { state ->
            val updated = state.copy(emulatorOptions = emulatorOptions)
            if (state.currentSection == SettingsSection.EMULATOR_OPTIONS) {
                updated.copy(focusedIndex = state.focusedIndex.coerceIn(0, routeMaxFocusIndexOf(vm, updated)))
            } else {
                updated
            }
        }
    }.launchIn(vm.viewModelScope)
}

internal fun routeUpdateSteamState(vm: SettingsViewModel, steam: SteamSettingsState) {
    vm._uiState.update { state ->
        state.copy(
            steam = steam,
            focusedIndex = if (state.currentSection == SettingsSection.STEAM_SETTINGS) {
                state.focusedIndex.coerceIn(0, steamMaxFocusIndex(steam))
            } else state.focusedIndex
        )
    }
}

internal fun routeObserveDelegateEvents(vm: SettingsViewModel) {
    merge(
        vm.steamDelegate.requestStoragePermissionEvent,
        vm.storageDelegate.requestStoragePermissionEvent
    ).onEach {
        vm._requestStoragePermissionEvent.emit(Unit)
    }.launchIn(vm.viewModelScope)

    vm.permissionsDelegate.grantRequests.onEach { permission ->
        vm._grantPermissionEvent.emit(permission)
    }.launchIn(vm.viewModelScope)

    vm.emulatorDelegate.openUrlEvent.onEach { url ->
        vm._openUrlEvent.emit(url)
    }.launchIn(vm.viewModelScope)

    vm.jellyfinQuickConnectRequestEvent.onEach { serverUrl ->
        vm.startJellyfinQuickConnect(serverUrl)
    }.launchIn(vm.viewModelScope)

    vm.jellyfinPasswordSignInRequestEvent.onEach { request ->
        vm.startJellyfinPasswordSignIn(request)
    }.launchIn(vm.viewModelScope)

    vm.steamDelegate.openUrlEvent.onEach { url ->
        vm._openUrlEvent.emit(url)
    }.launchIn(vm.viewModelScope)

    vm.steamDelegate.downloadProgress.onEach { progress ->
        val steamState = vm.steamDelegate.state.value
        if (progress != null && steamState.downloadingLauncherId == progress.emulatorId) {
            val dlProgress = when (val state = progress.state) {
                is EmulatorDownloadState.Downloading -> state.progress
                is EmulatorDownloadState.WaitingForInstall -> null
                is EmulatorDownloadState.Installed -> null
                is EmulatorDownloadState.Failed -> null
                is EmulatorDownloadState.Idle -> null
            }
            val stillDownloading = progress.state is EmulatorDownloadState.Downloading ||
                progress.state is EmulatorDownloadState.WaitingForInstall
            vm.steamDelegate.updateState(
                steamState.copy(
                    downloadingLauncherId = if (stillDownloading) progress.emulatorId else null,
                    downloadProgress = dlProgress
                )
            )
            if (progress.state is EmulatorDownloadState.Installed) {
                vm.steamDelegate.loadSteamSettings(vm.context, vm.viewModelScope)
            }
        } else if (progress == null && steamState.downloadingLauncherId != null) {
            vm.steamDelegate.updateState(
                steamState.copy(downloadingLauncherId = null, downloadProgress = null)
            )
        }
    }.launchIn(vm.viewModelScope)
}

internal fun routeObserveConnectionState(vm: SettingsViewModel) {
    combine(vm.romMRepository.connectionState, vm.romMRepository.serverState, ::Pair).onEach { (connectionState, serverState) ->
        val status = serverState.toConnectionStatus()
        val connected = connectionState as? ConnectionState.Connected
        val version = connected?.version
        val capabilities = connected?.capabilities
        val screenshotUpload = capabilities?.supportsScreenshotUpload == true
        val musicApi = capabilities?.supportsMusicApi == true
        val deviceInstall = capabilities?.supportsDeviceInstall == true
        vm.serverDelegate.updateState(vm._uiState.value.server.copy(
            connectionStatus = status,
            rommVersion = version,
            screenshotUploadSupported = screenshotUpload,
            musicApiSupported = musicApi,
            deviceInstallSupported = deviceInstall
        ))
        vm.soundsDelegate.setMusicApiSupported(musicApi)
    }.launchIn(vm.viewModelScope)

    vm.streamingConfigStore.enabled.onEach { available ->
        vm.serverDelegate.updateState(vm._uiState.value.server.copy(streamingAvailable = available))
    }.launchIn(vm.viewModelScope)

    vm.jellyfinConnectionManager.connectionState.onEach { jellyfinState ->
        val capabilities = (jellyfinState as? JellyfinConnectionState.Connected)?.capabilities
        vm.jellyfinDelegate.onServerCapabilities(
            connected = capabilities != null,
            supportsQuickConnect = capabilities?.supportsQuickConnect == true
        )
    }.launchIn(vm.viewModelScope)
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun routeObserveSecondScreen(vm: SettingsViewModel) {
    com.nendo.argosy.DualScreenManagerHolder.instanceFlow
        .flatMapLatest { it?.isDualScreenDevice ?: flowOf(false) }
        .distinctUntilChanged()
        .drop(1)
        .onEach { hasSecondary ->
            vm.displayDelegate.updateState(
                vm.displayDelegate.state.value.copy(
                    hasSecondaryDisplay = hasSecondary,
                    hasPhysicalSecondaryDisplay = vm.displayAffinityHelper.hasPhysicalSecondaryDisplay
                )
            )
            vm.controlsDelegate.updateState(vm.controlsDelegate.state.value.copy(hasSecondaryDisplay = hasSecondary))
            routeRefreshLaunchTargets(vm)
            routeRefreshScreenPins(vm)
        }
        .launchIn(vm.viewModelScope)
}

internal fun routeObservePlatformLibretroSettings(vm: SettingsViewModel) {
    combine(
        vm.libretroSettingsRepo.observeAll(),
        vm.platformRepository.observeSettingsPlatformIds()
    ) { settingsList, settingsRows ->
        val byRow = settingsList.associateBy { it.platformId }
        settingsRows.mapNotNull { (platformId, settingsRow) -> byRow[settingsRow]?.let { platformId to it } }.toMap()
    }.onEach { settingsMap ->
        vm._uiState.update { current ->
            val platformContext = current.builtinVideo.currentPlatformContext
            val hasControlOverrides = platformContext?.let {
                settingsMap[it.platformId]?.hasAnyControlOverrides()
            } == true
            current.copy(
                platformLibretro = current.platformLibretro.copy(
                    platformSettings = settingsMap
                ),
                builtinControls = current.builtinControls.copy(
                    showResetAll = !current.builtinVideo.isGlobalContext && hasControlOverrides
                )
            )
        }
    }.launchIn(vm.viewModelScope)
}

internal fun routeObservePlatforms(vm: SettingsViewModel) {
    vm.syncDelegate.observePlatforms(vm.viewModelScope)
    vm.viewModelScope.launch {
        vm.platformRepository.observeAllPlatforms()
            .map { all ->
                all.filter { it.syncEnabled && LibretroCoreRegistry.isPlatformSupported(it.slug) }
                    .distinctBy { it.slug }
                    .map { PlatformContext(it.id, it.name, it.slug) }
            }
            .distinctUntilChanged()
            .collect { platforms ->
                vm._uiState.update { state ->
                    val video = state.builtinVideo
                    val coreOptions = state.coreOptions
                    state.copy(
                        builtinVideo = video.copy(
                            availablePlatforms = platforms,
                            platformContextIndex = reindexPlatformContext(
                                video.availablePlatforms, video.platformContextIndex, platforms, firstIsGlobal = true
                            )
                        ),
                        coreOptions = if (coreOptions.availablePlatforms.isEmpty()) coreOptions else coreOptions.copy(
                            availablePlatforms = platforms,
                            platformContextIndex = reindexPlatformContext(
                                coreOptions.availablePlatforms, coreOptions.platformContextIndex, platforms, firstIsGlobal = false
                            )
                        )
                    )
                }
                routeLoadControllerPorts(vm)
                routeRefreshBuiltinGraphics(vm)
            }
    }
}

internal fun reindexPlatformContext(
    previous: List<PlatformContext>,
    previousIndex: Int,
    current: List<PlatformContext>,
    firstIsGlobal: Boolean
): Int {
    val offset = if (firstIsGlobal) 1 else 0
    val selectedId = previous.getOrNull(previousIndex - offset)?.platformId ?: return 0
    val found = current.indexOfFirst { it.platformId == selectedId }
    return if (found >= 0) found + offset else 0
}

private suspend fun routeExtraSavePathEntries(
    vm: SettingsViewModel,
    platformId: Long,
    platformSlug: String,
    effectivePackage: String?,
    effectiveSaveConfigId: String?,
    installedPackages: Set<String>,
    builtinEnabled: Boolean
): List<ExtraSavePathEntry> =
    vm.emulatorConfigRepo.getGameOverridePackages(platformId)
        .filter { it.packageName != effectivePackage && it.packageName in installedPackages }
        .filter { builtinEnabled || it.packageName != EmulatorRegistry.BUILTIN_PACKAGE }
        .mapNotNull { override ->
            val def = vm.emulatorDetector.getByPackage(override.packageName) ?: return@mapNotNull null
            val request = com.nendo.argosy.data.emulator.savepath.SavePathRequest(
                platformSlug = platformSlug,
                emulatorId = def.id,
                emulatorPackage = def.packageName,
                platformId = platformId
            )
            val saveConfig = vm.savePathAuthority.configFor(request) ?: return@mapNotNull null
            if (saveConfig.emulatorId == effectiveSaveConfigId) return@mapNotNull null
            if (vm.savePathAuthority.isRetroArchManaged(saveConfig)) return@mapNotNull null
            val resolution = vm.savePathAuthority.resolve(request)
            ExtraSavePathEntry(
                emulatorId = def.id,
                saveConfigId = saveConfig.emulatorId,
                emulatorPackage = def.packageName,
                emulatorName = def.displayName,
                effectiveSavePath = resolution.basePath,
                isUserOverride = resolution.source ==
                    com.nendo.argosy.data.emulator.savepath.SavePathSource.USER_OVERRIDE,
                gameCount = override.gameCount
            )
        }
        .distinctBy { it.saveConfigId }

private fun builtinSaveLayoutFor(platformSlug: String): String? =
    SavePathRegistry.getConfigForPlatform(EmulatorRegistry.BUILTIN_ID, platformSlug)
        ?.defaultPaths
        ?.firstOrNull()
        ?.takeIf { it.startsWith("$BUILTIN_SAVES_TOKEN/") }
        ?.removePrefix("$BUILTIN_SAVES_TOKEN/")
        ?.trim('/')
        ?.takeIf { it.isNotEmpty() }

internal fun routeStartControllerDetectionPolling(vm: SettingsViewModel) {
    vm.viewModelScope.launch {
        while (true) {
            delay(1000)
            vm.controlsDelegate.refreshDetectedLayout()
        }
    }
}

internal fun routeObserveModalResetSignal(vm: SettingsViewModel) {
    vm.modalResetSignal.signal.onEach {
        vm.emulatorDelegate.dismissEmulatorPicker()
        vm.emulatorDelegate.dismissSavePathModal()
        vm.storageDelegate.closePlatformSettingsModal()
        vm.biosDelegate.closeEmulatorFolderEditor()
        vm.soundsDelegate.dismissSoundPicker()
        vm.syncDelegate.dismissRegionPicker()
        vm.syncDelegate.dismissRegionPriority()
        vm.steamDelegate.dismissAddSteamGameDialog()
    }.launchIn(vm.viewModelScope)
}

internal fun routeLoadSettings(vm: SettingsViewModel): kotlinx.coroutines.Job =
    vm.viewModelScope.launch {
        val offersBuiltin = vm.preferencesRepository.preferences.first().builtinLibretroEnabled
        vm.customEmulatorRepository.reload()
        val installedEmulators = vm.emulatorDetector.detectEmulators()
        val platforms = vm.platformRepository.observeAllPlatforms().first()

        val installedPackages = installedEmulators.map { it.def.packageName }.toSet()
        val customBiosFolders = vm.biosRepository.customBiosFolders()

        val platformConfigs = platforms
            .map { platform ->
            val canonicalSlug = PlatformDefinitions.getCanonicalSlug(platform.slug)
            val defaultConfig = vm.emulatorConfigRepo.getDefaultForPlatform(platform.id)
            val available = installedEmulators
                .filter { canonicalSlug in it.def.supportedPlatforms }
                .filter { offersBuiltin || it.def.packageName != EmulatorRegistry.BUILTIN_PACKAGE }
            val isUserConfigured = defaultConfig != null

            val recommended = EmulatorRegistry.getRecommendedEmulators()[canonicalSlug] ?: emptyList()
            val downloadable = (
                recommended.mapNotNull { EmulatorRegistry.getById(it) } +
                    EmulatorRegistry.getCustomForPlatform(canonicalSlug)
                )
                .distinctBy { it.id }
                .filter { it.packageName !in installedPackages && EmulatorRegistry.offersDownload(it) }

            val rawSelectedEmulatorDef = defaultConfig?.packageName?.let { vm.emulatorDetector.getByPackage(it) }
            val selectedEmulatorDef = if (!offersBuiltin && rawSelectedEmulatorDef?.id == EmulatorRegistry.BUILTIN_ID) {
                null
            } else {
                rawSelectedEmulatorDef
            }
            val adHocConfig = defaultConfig?.takeIf { cfg ->
                val pkg = cfg.packageName
                selectedEmulatorDef == null && pkg != null &&
                    !EmulatorRegistry.isKnownPackage(pkg) && vm.installedAppResolver.isAppInstalled(pkg)
            }
            val autoResolvedEmulator = vm.emulatorDetector.getPreferredEmulator(platform.slug, offersBuiltin)?.def
            val effectiveEmulatorDef = selectedEmulatorDef ?: if (adHocConfig != null) null else autoResolvedEmulator
            val isRetroArch = effectiveEmulatorDef?.launchConfig is com.nendo.argosy.data.emulator.LaunchConfig.RetroArch
            val hasCoreSelection = effectiveEmulatorDef?.launchConfig?.isCoreSelectable == true
            val isBuiltInEmulator = effectiveEmulatorDef?.launchConfig is com.nendo.argosy.data.emulator.LaunchConfig.BuiltIn
            val availableCores = if (hasCoreSelection) {
                EmulatorRegistry.getSelectableCores(platform.slug, isBuiltInEmulator)
            } else {
                emptyList()
            }

            val storedCore = defaultConfig?.coreName
            val defaultCore = EmulatorRegistry.getDefaultSelectableCore(platform.slug, isBuiltInEmulator)?.id
            val selectedCore = when {
                !hasCoreSelection -> null
                isBuiltInEmulator -> vm.builtinCoreResolver.resolveCoreId(
                    gameId = null,
                    platformId = platform.id,
                    platformSlug = platform.slug
                )
                storedCore != null && availableCores.any { it.id == storedCore } -> storedCore
                else -> defaultCore ?: availableCores.firstOrNull()?.id
            }

            val emulatorId = effectiveEmulatorDef?.id
            val emulatorPackage = effectiveEmulatorDef?.packageName
            val savePathRequest = com.nendo.argosy.data.emulator.savepath.SavePathRequest(
                platformSlug = platform.slug,
                emulatorId = emulatorId,
                emulatorPackage = emulatorPackage,
                platformId = platform.id
            )
            val savePathConfig = vm.savePathAuthority.configFor(savePathRequest)
            val showSavePath = savePathConfig != null
            val effectiveSaveConfigId = savePathConfig?.emulatorId

            val retroArchSave = if (isRetroArch && emulatorId != null && savePathConfig != null) {
                vm.retroArchPathResolver.describeSavePath(
                    com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
                        emulatorId = emulatorId,
                        coreName = selectedCore,
                        romPath = null,
                    )
                )
            } else null
            val retroArchConfigSource = retroArchSave?.source
            val savePathResolution = if (savePathConfig != null && retroArchSave == null) {
                vm.savePathAuthority.resolve(savePathRequest)
            } else null
            val isUserSavePathOverride = if (effectiveSaveConfigId == EmulatorRegistry.BUILTIN_ID) {
                savePathResolution?.source == com.nendo.argosy.data.emulator.savepath.SavePathSource.USER_OVERRIDE
            } else {
                effectiveSaveConfigId != null && vm.emulatorDelegate.hasUserSavePath(effectiveSaveConfigId, platform.slug)
            }
            val effectiveSavePath = when {
                savePathConfig == null -> null
                retroArchSave != null -> when (val display = retroArchSave.path) {
                    is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.ContentDirectory ->
                        vm.context.getString(R.string.settings_shell_router_content_dir_save2)
                    is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Resolved -> display.path
                    com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Unknown -> null
                }
                else -> savePathResolution?.basePath
            }

            val savesBesideRom = savePathConfig != null && retroArchSave == null &&
                vm.emulatorDelegate.savesBesideRom(savePathConfig, platform.slug)

            val extraSavePaths = routeExtraSavePathEntries(
                vm = vm,
                platformId = platform.id,
                platformSlug = platform.slug,
                effectivePackage = effectiveEmulatorDef?.packageName ?: adHocConfig?.packageName,
                effectiveSaveConfigId = effectiveSaveConfigId,
                installedPackages = installedPackages,
                builtinEnabled = offersBuiltin
            )

            val extensionOptions = EmulatorRegistry.getExtensionOptionsForPlatform(platform.slug)
            val selectedExtension = vm.emulatorDelegate.getPreferredExtension(platform.id)

            val biosEmulator = if (BiosPathRegistry.hasBiosRequirements(platform.slug)) {
                vm.biosRepository.launchEmulatorForBios(platform.id, platform.slug)
            } else {
                null
            }
            val biosFolder = biosEmulator
                ?.takeIf { vm.biosRepository.hasChoosableBiosFolder(it.emulatorId, platform.slug) }
                ?.let { vm.biosRepository.effectiveBiosFolder(it.emulatorId, customBiosFolders) }
                ?.let(PlatformBiosFolder::of)

            PlatformEmulatorConfig(
                platform = platform,
                selectedEmulator = defaultConfig?.displayName,
                selectedEmulatorPackage = defaultConfig?.packageName,
                selectedCore = selectedCore,
                isUserConfigured = isUserConfigured,
                availableEmulators = available,
                downloadableEmulators = downloadable,
                availableCores = availableCores,
                effectiveEmulatorIsRetroArch = isRetroArch,
                effectiveEmulatorId = emulatorId,
                effectiveEmulatorPackage = effectiveEmulatorDef?.packageName ?: adHocConfig?.packageName,
                effectiveEmulatorName = effectiveEmulatorDef?.displayName ?: adHocConfig?.displayName,
                effectiveSavePath = effectiveSavePath,
                savesBesideRom = savesBesideRom,
                isUserSavePathOverride = isUserSavePathOverride,
                isEvaluatedSavePath = savePathResolution?.isEvaluatedDefault == true,
                isFallbackSavePath = savePathResolution?.isFallbackDefault == true,
                isPreferredSavePathReadable = savePathResolution?.preferredReadable != false,
                showSavePath = showSavePath,
                retroArchConfigStatus = when (retroArchConfigSource) {
                    is RetroArchConfigSource.Loaded -> RetroArchConfigStatus.LOADED
                    is RetroArchConfigSource.Unreadable -> RetroArchConfigStatus.UNREADABLE
                    else -> RetroArchConfigStatus.MISSING
                },
                retroArchConfigPath = when (retroArchConfigSource) {
                    is RetroArchConfigSource.Loaded -> retroArchConfigSource.path
                    is RetroArchConfigSource.Unreadable -> retroArchConfigSource.path
                    else -> null
                },
                extensionOptions = extensionOptions,
                selectedExtension = selectedExtension,
                useFileUri = defaultConfig?.useFileUri ?: false,
                displayTarget = EmulatorDisplayTarget.fromString(defaultConfig?.displayTarget),
                hasSecondaryDisplay = vm.displayAffinityHelper.hasSecondaryDisplay,
                biosEmulatorId = biosEmulator?.emulatorId,
                biosEmulatorName = biosEmulator?.displayName,
                biosFolder = biosFolder,
                extraSavePaths = extraSavePaths,
                builtinSaveLayout = builtinSaveLayoutFor(platform.slug)
            )
        }

        val connectionState = vm.romMRepository.connectionState.value
        val connectionStatus = vm.romMRepository.serverState.value.toConnectionStatus()
        val rommVersion = (connectionState as? ConnectionState.Connected)?.version
        val rommCapabilities = (connectionState as? ConnectionState.Connected)?.capabilities

        val downloadedSize = vm.gameRepository.getDownloadedGamesSize()
        val downloadedCount = vm.gameRepository.getDownloadedGamesCount()
        val localOnlyCount = vm.gameRepository.getLocalOnlyGamesCount()
        val availableSpace = vm.gameRepository.getAvailableStorageBytes()
        val box3dCapableGames = vm.gameRepository.countBox3dCapableGames()
        val libraryRegionOptions = vm.gameRepository.getDistinctRegions()
        val iconPacks = vm.iconPackRepository.installedPacks()
        val prefs = vm.preferencesRepository.preferences.first()

        vm.displayDelegate.updateState(DisplayState(
            themeMode = prefs.display.themeMode,
            primaryColor = prefs.display.primaryColor,
            surfaceTintBleed = prefs.display.surfaceTintBleed,
            surfaceMaterial = prefs.display.surfaceMaterial,
            surfaceMaterialStrength = prefs.display.surfaceMaterialStrength,
            surfaceBackdrop = com.nendo.argosy.ui.theme.backdrop.BackdropConfig(
                enabled = prefs.display.backdropEnabled,
                preset = prefs.display.backdropPreset,
                cellSize = prefs.display.backdropCellSize,
                scatter = prefs.display.backdropScatter,
                scaleJitter = prefs.display.backdropScaleJitter,
                strength = prefs.display.backdropStrength,
                edgeStyle = prefs.display.backdropEdgeStyle,
                vertexIcons = prefs.display.backdropVertexIcons,
                seed = prefs.display.backdropSeed,
                motion = prefs.display.backdropMotion,
                motionSpeed = prefs.display.backdropMotionSpeed,
                driftAngle = prefs.display.backdropDriftAngle
            ),
            displayFontName = prefs.display.displayFontName,
            bodyFontName = prefs.display.bodyFontName,
            displayFontScale = prefs.display.displayFontScale,
            bodyFontScale = prefs.display.bodyFontScale,
            gridDensity = prefs.display.gridDensity,
            libraryLayout = prefs.display.libraryLayout,
            homeArtBlur = prefs.display.homeArtBlur,
            backgroundSaturation = prefs.display.backgroundSaturation,
            backgroundOpacity = prefs.display.backgroundOpacity,
            customBackgroundPath = prefs.display.customBackgroundPath,
            homeBackground = prefs.display.homeBackground,
            homeLayout = prefs.display.homeLayout,
            presentationStyle = prefs.display.presentationStyle,
            presentationBackgroundBlur = prefs.display.presentationBackgroundBlur,
            box3dCapableGames = box3dCapableGames,
            libraryBoxArt3d = prefs.display.libraryBoxArt3d,
            hideSystemNavigationBar = prefs.display.hideSystemNavigationBar,
            hideSystemStatusBar = prefs.display.hideSystemStatusBar,
            screenOrientation = prefs.display.screenOrientation,
            filePicker = com.nendo.argosy.data.preferences.FilePickerMode.resolve(
                prefs.display.filePicker,
                vm.context.isTelevision()
            ),
            quickPanelInEmulators = prefs.controls.quickPanelInEmulators,
            lockScreen = prefs.display.lockScreen,
            homeAppAvailable = prefs.display.homeAppAvailable,
            isDefaultHome = vm.displayDelegate.isDefaultHome,
            preLaunchRecaps = prefs.app.preLaunchRecapsEnabled,
            monthlyRecap = prefs.app.monthlyRecapEnabled,
            notificationsEnabled = prefs.app.notificationsEnabled,
            notifyDownloadsFinished = prefs.app.notifyDownloadsFinished,
            notifyBattery = prefs.app.notifyBattery,
            notifyCharging = prefs.app.notifyCharging,
            notifyControllers = prefs.app.notifyControllers,
            noticeCorner = prefs.app.noticeCorner,
            iconPack = prefs.display.iconPack,
            iconPacks = iconPacks,
            boxArtShape = prefs.display.boxArtShape,
            boxArtCornerRadius = prefs.display.boxArtCornerRadius,
            boxArtBorderThickness = prefs.display.boxArtBorderThickness,
            boxArtBorderStyle = prefs.display.boxArtBorderStyle,
            glassBorderTint = prefs.display.glassBorderTint,
            boxArtGlowStrength = prefs.display.boxArtGlowStrength,
            boxArtOuterEffect = prefs.display.boxArtOuterEffect,
            boxArtOuterEffectThickness = prefs.display.boxArtOuterEffectThickness,
            glowColorMode = prefs.display.glowColorMode,
            boxArtInnerEffect = prefs.display.boxArtInnerEffect,
            boxArtInnerEffectThickness = prefs.display.boxArtInnerEffectThickness,
            gradientPreset = prefs.display.gradientPreset,
            gradientAdvancedMode = prefs.display.gradientAdvancedMode,
            systemIconPosition = prefs.display.systemIconPosition,
            systemIconPadding = prefs.display.systemIconPadding,
            platformIndicatorStyle = prefs.display.platformIndicatorStyle,
            platformIndicatorContent = prefs.display.platformIndicatorContent,
            libraryDefaultSort = prefs.display.libraryDefaultSort,
            libraryDefaultSortDescending = prefs.display.libraryDefaultSortDescending,
            sortInstalledFirst = prefs.display.sortInstalledFirst,
            sortFavoritesFirst = prefs.display.sortFavoritesFirst,
            libraryDefaultSource = prefs.display.libraryDefaultSource,
            libraryDefaultPlatformId = prefs.display.libraryDefaultPlatformId,
            libraryDefaultRegions = prefs.display.libraryDefaultRegions,
            libraryDefaultPlayers = prefs.display.libraryDefaultPlayers,
            libraryRegionOptions = libraryRegionOptions,
            videoWallpaperEnabled = prefs.display.videoWallpaperEnabled,
            videoWallpaperDelaySeconds = prefs.display.videoWallpaperDelaySeconds,
            videoWallpaperMuted = prefs.display.videoWallpaperMuted,
            videoWallpaperStyle = prefs.display.videoWallpaperStyle,
            videoWallpaperDim = prefs.display.videoWallpaperDim,
            uiScaleStep = prefs.display.uiScaleStep,
            largestUiScale = prefs.display.largestUiScale,
            reduceAnimations = prefs.display.reduceAnimations,
            gripReserveMode = prefs.display.gripReserveMode,
            gripReservePercent = prefs.display.gripReservePercent,
            gripAutoControllers = prefs.display.gripAutoControllers,
            ambientLedEnabled = prefs.display.ambientLedEnabled,
            ambientLedBrightness = prefs.display.ambientLedBrightness,
            ambientLedAudioBrightness = prefs.display.ambientLedAudioBrightness,
            ambientLedAudioColors = prefs.display.ambientLedAudioColors,
            ambientLedColorMode = prefs.display.ambientLedColorMode,
            ambientLedCoverArtEnabled = prefs.display.ambientLedCoverArtEnabled,
            ambientLedCustomColor = prefs.display.ambientLedCustomColor,
            ambientLedCustomColorHue = prefs.display.ambientLedCustomColorHue,
            ambientLedTransitionMs = prefs.display.ambientLedTransitionMs,
            ambientLedScreenEnabled = prefs.display.ambientLedScreenEnabled,
            ambientLedAchievementFlash = prefs.display.ambientLedAchievementFlash,
            ambientLedAvailable = vm.displayDelegate.isAmbientLedAvailable(),
            hasScreenCapturePermission = vm.displayDelegate.hasScreenCapturePermission(),
            hasSecondaryDisplay = vm.displayAffinityHelper.hasSecondaryDisplay,
            hasPhysicalSecondaryDisplay = vm.displayAffinityHelper.hasPhysicalSecondaryDisplay,
            lidSleepSupported = vm.lidSleepGuard.isSupported,
            lidSleepEnabled = prefs.display.lidSleepEnabled,
            dualScreenEnabled = prefs.display.dualScreenEnabled,
            dualScreenMatchSize = vm.libretroSettingsRepo.getBuiltinEmulatorSettings().first().dualScreenMatchSize,
            dualScreenMatchSizeAvailable = vm.displayAffinityHelper.hasPhysicalSecondaryDisplay &&
                com.nendo.argosy.libretro.KnownPanels.forModel().isNotEmpty(),
            displayRoleOverride = vm.preferencesRepository.preferences.first().display.displayRoleOverride,
            gamesLaunchTarget = prefs.display.gamesDisplayTarget,
            appsLaunchTarget = prefs.display.appsDisplayTarget,
            installedOnlyHome = prefs.display.installedOnlyHome,
            recentNewGamesLimit = prefs.display.recentNewGamesLimit,
            newBadgePlacement = prefs.display.newBadgePlacement,
            showStatusClock = prefs.statusBar.showClock,
            showStatusBattery = prefs.statusBar.showBattery,
            showStatusNetwork = prefs.statusBar.showNetwork,
            compactStatusBar = prefs.statusBar.compact
        ))
        routeRefreshLaunchTargets(vm)
        routeRefreshScreenPins(vm)

        val detectionResult = vm.controlsDelegate.detectActiveController()
        val detectedLayoutName = when (detectionResult.layout) {
            DetectedLayout.XBOX -> "Xbox"
            DetectedLayout.NINTENDO -> "Nintendo"
            null -> null
        }
        val activeController = vm.controlsDelegate.activeControllerProfile(prefs)
        vm.controlsDelegate.updateState(ControlsState(
            hapticEnabled = prefs.controls.hapticEnabled,
            vibrationStrength = prefs.controls.hapticStrength,
            controllerLayout = activeController.profile.controllerLayout,
            detectedLayout = detectedLayoutName,
            detectedDeviceName = detectionResult.deviceName,
            swapAB = activeController.profile.swapAB,
            swapXY = activeController.profile.swapXY,
            swapStartSelect = activeController.profile.swapStartSelect,
            buttonIcons = activeController.profile.buttonIcons,
            controllerProfileSaved = activeController.saved,
            selectLCombo = prefs.controls.selectLCombo,
            selectRCombo = prefs.controls.selectRCombo,
            hasSecondaryDisplay = vm.displayAffinityHelper.hasSecondaryDisplay,
            menuWrapMode = prefs.controls.menuWrapMode,
            selectSwapMode = prefs.controls.selectSwapMode,
            gameButtons = prefs.controls.gameButtons,
            openNavigationKey = prefs.controls.openNavigationKey,
            openQuickPanelKey = prefs.controls.openQuickPanelKey,
            navRingRoutes = com.nendo.argosy.ui.navigation.NavRing.resolve(prefs.controls.navRingRoutes),
            navRingHidden = vm.controlsDelegate.navRingHiddenNow(),
            drawerHiddenPages = com.nendo.argosy.ui.navigation.NavRing.resolveHiddenPages(
                prefs.controls.drawerHiddenPages
            ),
            quickNavigation = prefs.controls.quickNavigation,
            navBarAutoHide = prefs.controls.navBarAutoHide,
            ignoreControllerTouchpad = prefs.controls.ignoreControllerTouchpad,
            systemHotkeysEnabled = prefs.controls.systemHotkeysEnabled,
            homeButtonInGames = prefs.controls.homeButtonInGames,
            systemHomeCombo = prefs.controls.systemHomeCombo,
            systemBackCombo = prefs.controls.systemBackCombo,
            systemScreenshotCombo = prefs.controls.systemScreenshotCombo,
            overlayCombos = prefs.controls.overlayCombos
        ))
        vm.controlsDelegate.refreshUsageStatsPermission()

        vm.soundsDelegate.updateState(SoundState(
            enabled = prefs.controls.soundEnabled,
            volume = prefs.controls.soundVolume,
            soundConfigs = prefs.controls.soundConfigs,
            musicApiSupported = rommCapabilities?.supportsMusicApi == true
        ))

        vm.ambientAudioDelegate.updateState(AmbientAudioState(
            enabled = prefs.controls.ambientAudioEnabled,
            volume = prefs.controls.ambientAudioVolume,
            gameVolume = prefs.controls.ambientAudioGameVolume,
            bookGameVolume = prefs.controls.audiobookGameVolume,
            shuffle = prefs.controls.ambientAudioShuffle,
            gameDetailThemeEnabled = prefs.controls.gameDetailThemeEnabled,
            currentTrackName = vm.ambientAudioDelegate.state.value.currentTrackName,
            playlistEntryCount = vm.ambientAudioDelegate.state.value.playlistEntryCount,
            musicDirPath = vm.ambientAudioDelegate.state.value.musicDirPath,
            pendingMusicRelocation = vm.ambientAudioDelegate.state.value.pendingMusicRelocation
        ))
        vm.ambientAudioDelegate.refreshMusicDirPath(vm.viewModelScope)

        val filteredPlatformConfigs = platformConfigs.inPlatformsListOrder { it.platform }

        val anchoredPlatformId = vm._uiState.value.emulators.platforms
            .getOrNull(vm._uiState.value.platformDetail.platformIndex)?.platform?.id
        val archOverride = vm.libretroSettingsRepo.getArchitectureOverride().first()
        val builtinSettings = vm.libretroSettingsRepo.getBuiltinEmulatorSettings().first()
        val externalGamesStayOpen = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            vm.keepAlivePolicy.isSupported
        }
        val currentEmulatorState = vm.emulatorDelegate.state.value
        vm.emulatorDelegate.updateState(EmulatorState(
            platforms = filteredPlatformConfigs,
            systemIds = vm.platformRepository.getPlatformSystemIds(),
            installedEmulators = installedEmulators,
            platformSubFocusIndex = currentEmulatorState.platformSubFocusIndex,
            builtinLibretroEnabled = prefs.builtinLibretroEnabled,
            closeEmulatorOnSessionEnd = prefs.app.closeEmulatorOnSessionEnd,
            externalGamesStayOpen = externalGamesStayOpen,
            architectureDisplay = architectureAbiToDisplay(archOverride),
            ingameMenuTwoColumn = builtinSettings.ingameMenuTwoColumn,
            emulatorUpdateVersions = currentEmulatorState.emulatorUpdateVersions,
            coreUpdatesAvailable = currentEmulatorState.coreUpdatesAvailable
        ))
        vm.emulatorDelegate.reopenPickerAfterReload(currentEmulatorState, filteredPlatformConfigs)
        vm.emulatorDelegate.updateCoreCounts()
        anchoredPlatformId?.let { anchorId ->
            val reanchored = filteredPlatformConfigs.indexOfFirst { it.platform.id == anchorId }
            if (reanchored >= 0) {
                vm._uiState.update { st ->
                    st.copy(platformDetail = st.platformDetail.copy(platformIndex = reanchored))
                }
            }
        }

        vm.serverDelegate.updateState(ServerState(
            connectionStatus = connectionStatus,
            rommUrl = prefs.sync.rommBaseUrl ?: "",
            rommUsername = prefs.sync.rommUsername ?: "",
            rommVersion = rommVersion,
            lastRommSync = prefs.sync.lastRommSync,
            syncScreenshotsEnabled = prefs.sync.syncScreenshotsEnabled,
            uploadScreenshotsEnabled = prefs.sync.uploadScreenshotsEnabled,
            boxArtCacheEnabled = prefs.sync.boxArtCacheEnabled,
            screenshotUploadSupported = rommCapabilities?.supportsScreenshotUpload == true,
            musicApiSupported = rommCapabilities?.supportsMusicApi == true,
            deviceInstallSupported = rommCapabilities?.supportsDeviceInstall == true,
            streamingAvailable = vm.streamingConfigStore.isEnabled(),
            notOnDeviceAction = prefs.sync.notOnDeviceAction
        ))

        val jellyfinInFlight = vm.jellyfinDelegate.state.value
        vm.jellyfinDelegate.updateState(JellyfinState(
            serverUrl = prefs.jellyfin.serverUrl ?: "",
            secondServerUrl = prefs.jellyfin.secondServerUrl ?: "",
            configUrl = if (jellyfinInFlight.configuring) jellyfinInFlight.configUrl else prefs.jellyfin.serverUrl ?: "",
            configSecondUrl = if (jellyfinInFlight.configuring) jellyfinInFlight.configSecondUrl else prefs.jellyfin.secondServerUrl ?: "",
            configChecking = jellyfinInFlight.configChecking,
            isSignedIn = prefs.isJellyfinSignedIn,
            userName = prefs.jellyfin.userName ?: "",
            quickConnectRequested = jellyfinInFlight.quickConnectRequested,
            quickConnectCode = jellyfinInFlight.quickConnectCode,
            quickConnectAvailable = jellyfinInFlight.quickConnectAvailable,
            showLoginForm = jellyfinInFlight.showLoginForm,
            loginUsername = jellyfinInFlight.loginUsername,
            loginPassword = jellyfinInFlight.loginPassword,
            isSigningIn = jellyfinInFlight.isSigningIn,
            signInError = jellyfinInFlight.signInError,
            passwordFallbackOffered = jellyfinInFlight.passwordFallbackOffered,
            configuring = jellyfinInFlight.configuring,
            configFocusField = jellyfinInFlight.configFocusField,
            configError = jellyfinInFlight.configError,
            loginFocusField = jellyfinInFlight.loginFocusField,
            showSignOutConfirm = jellyfinInFlight.showSignOutConfirm,
            pendingMediaRelocation = jellyfinInFlight.pendingMediaRelocation,
            downloadQuality = prefs.jellyfin.downloadQuality,
            streamingQuality = prefs.jellyfin.streamingQuality,
            audioLanguage = prefs.jellyfin.audioLanguage,
            subtitleMode = prefs.jellyfin.subtitleMode,
            subtitleLanguage = prefs.jellyfin.subtitleLanguage,
            burnInImageSubtitles = prefs.jellyfin.burnInImageSubtitles,
            confirmPlayerExit = prefs.jellyfin.confirmPlayerExit,
            sharePresence = prefs.jellyfin.shareMediaPresence,
            mediaDirPath = jellyfinInFlight.mediaDirPath,
            isSyncingLibrary = jellyfinInFlight.isSyncingLibrary,
            lastLibrarySync = jellyfinInFlight.lastLibrarySync,
            librarySyncError = jellyfinInFlight.librarySyncError
        ))
        vm.jellyfinDelegate.refreshMediaDirPath(vm.viewModelScope)
        vm.navidromeDelegate.hydrate()

        vm.storageDelegate.updateState(StorageState(
            romStoragePath = prefs.storage.romStoragePath ?: "",
            downloadedGamesSize = downloadedSize,
            downloadedGamesCount = downloadedCount,
            localOnlyGamesCount = localOnlyCount,
            maxConcurrentDownloads = prefs.storage.maxConcurrentDownloads,
            allowRemoteInstalls = prefs.storage.allowRemoteInstalls,
            autoStartDownloads = prefs.storage.autoStartDownloads,
            instantDownloadThresholdMb = prefs.storage.instantDownloadThresholdMb,
            stageDownloadsInternally = prefs.storage.stageDownloadsInternally,
            folderNameFromRom = prefs.storage.folderNameFromRom,
            platformFoldersFromServer = prefs.storage.platformFoldersFromServer,
            availableSpace = availableSpace,
            screenDimmerEnabled = prefs.display.screenDimmerEnabled,
            screenDimmerTimeoutMinutes = prefs.display.screenDimmerTimeoutMinutes,
            screenDimmerLevel = prefs.display.screenDimmerLevel,
            weeklyIntegrityCheckEnabled = prefs.storage.weeklyIntegrityCheckEnabled,
            peanutsBuildPath = prefs.storage.peanutsBuildPath
        ))
        vm.storageDelegate.checkAllFilesAccess()
        val platformEmulatorInfoMap = mutableMapOf<Long, StorageSettingsDelegate.PlatformEmulatorInfo>()
        val builtinStateSettings = vm.libretroSettingsRepo.getBuiltinEmulatorSettings().first()
        for (config in platformConfigs) {
            val emulatorId = config.effectiveEmulatorId
            val userStateConfig = emulatorId?.let { vm.emulatorDelegate.getEmulatorSaveConfig(it) }
            val builtinStateOverride = if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
                vm.libretroSettingsRepo.getByPlatformId(config.platform.id)?.statePath?.takeIf { it.isNotBlank() }
                    ?: builtinStateSettings.customStatePath?.takeIf { it.isNotBlank() }
            } else null
            val isUserStatePathOverride = if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
                builtinStateOverride != null
            } else {
                userStateConfig?.isUserStateOverride == true
            }
            val userStatePathPattern = userStateConfig?.statePathPattern

            val statePath = when {
                config.effectiveEmulatorIsRetroArch && emulatorId != null -> {
                    val req = com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
                        emulatorId = emulatorId,
                        coreName = config.selectedCore,
                        romPath = null,
                    )
                    when (val display = vm.retroArchPathResolver.displayStatePath(req)) {
                        is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.ContentDirectory ->
                            vm.context.getString(R.string.settings_shell_router_content_dir_state2)
                        is com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Resolved -> display.path
                        com.nendo.argosy.data.emulator.RetroArchPathResolver.DisplayPath.Unknown -> null
                    }
                }
                config.effectiveEmulatorId == EmulatorRegistry.BUILTIN_ID ->
                    builtinStateOverride ?: AppPaths.libretroStatesDir(vm.context.filesDir, config.platform.slug).absolutePath
                isUserStatePathOverride && userStatePathPattern != null -> userStatePathPattern
                else -> null
            }

            val emulatorIdForStateCheck = config.effectiveEmulatorId
            val supportsStatePath = when {
                emulatorIdForStateCheck == null -> false
                emulatorIdForStateCheck == EmulatorRegistry.BUILTIN_ID -> true
                config.effectiveEmulatorIsRetroArch -> true
                else -> com.nendo.argosy.data.emulator.StatePathRegistry.getConfig(emulatorIdForStateCheck) != null
            }

            val selectedMemcard = if (config.platform.slug == "ps2") {
                val effectiveSaveConfigIdMc = emulatorId?.let { id ->
                    val pkg = config.effectiveEmulatorPackage
                    pkg?.let { SavePathRegistry.getConfigByPackage(it) }?.emulatorId
                        ?: SavePathRegistry.getConfig(id)?.emulatorId
                }
                effectiveSaveConfigIdMc?.let { vm.emulatorDelegate.selectedMemcardPath(it) }
            } else null

            val folderMemcards = if (
                config.platform.slug == "ps2" && emulatorId != null && emulatorId != EmulatorRegistry.BUILTIN_ID
            ) {
                vm.emulatorDelegate.listPs2FolderMemcardsForEmulator(
                    emulatorId = emulatorId,
                    emulatorPackage = config.effectiveEmulatorPackage
                )
            } else null
            val folderMemcardCount = folderMemcards?.size ?: -1

            platformEmulatorInfoMap[config.platform.id] = StorageSettingsDelegate.PlatformEmulatorInfo(
                supportsStatePath = supportsStatePath,
                emulatorId = emulatorId,
                effectiveSavePath = config.effectiveSavePath,
                isUserSavePathOverride = config.isUserSavePathOverride,
                isEvaluatedSavePath = config.isEvaluatedSavePath,
                isFallbackSavePath = config.isFallbackSavePath,
                effectiveStatePath = statePath,
                isUserStatePathOverride = isUserStatePathOverride,
                folderMemcardCount = folderMemcardCount,
                onlyMemcardPath = folderMemcards?.singleOrNull()?.path,
                selectedMemcardPath = selectedMemcard
            )
        }
        vm.storageDelegate.setPendingEmulatorInfo(platformEmulatorInfoMap)
        vm.storageDelegate.loadPlatformConfigs(vm.viewModelScope)

        vm.syncDelegate.updateState(SyncSettingsState(
            syncFilters = prefs.sync.syncFilters,
            regionPriority = prefs.sync.regionPriority,
            secureSaves = prefs.sync.secureSaves,
            stateCacheEnabled = prefs.sync.stateCacheEnabled,
            saveCacheLimit = prefs.sync.saveCacheLimit,
            pendingUploadsCount = vm.saveCacheDao.countNeedingRemoteSync(),
            imageCachePath = prefs.sync.imageCachePath,
            defaultImageCachePath = vm.imageCacheManager.getDefaultCachePath()
        ))

        val refreshSettings = vm.libretroSettingsRepo.getBuiltinEmulatorSettings().first()
        val displayManager = vm.context.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager
        val display = displayManager.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        val refreshRate = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f
        vm._uiState.update {
            it.copy(
                autoUpdateCheckEnabled = prefs.app.autoUpdateCheckEnabled,
                betaUpdatesEnabled = prefs.app.betaUpdatesEnabled,
                debugUpdateChecksEnabled = prefs.app.debugUpdateChecksEnabled,
                appLanguage = prefs.app.appLanguage,
                fileLoggingEnabled = prefs.app.fileLoggingEnabled,
                fileLoggingPath = prefs.app.fileLoggingPath,
                fileLogLevel = prefs.app.fileLogLevel,
                saveDebugLoggingEnabled = prefs.sync.saveDebugLoggingEnabled,
                builtinVideo = it.builtinVideo.copy(
                    shader = refreshSettings.shader,
                    shaderChainJson = refreshSettings.shaderChainJson,
                    filter = refreshSettings.filter,
                    aspectRatio = refreshSettings.aspectRatio,
                    portraitPosition = refreshSettings.portraitPosition,
                    skipDuplicateFrames = refreshSettings.skipDuplicateFrames,
                    blackFrameInsertion = refreshSettings.blackFrameInsertion,
                    framesEnabled = refreshSettings.framesEnabled,
                    blurredFill = refreshSettings.blurredFill,
                    displayRefreshRate = refreshRate,
                    fastForwardEnabled = refreshSettings.fastForwardEnabled,
                    fastForwardSpeed = refreshSettings.fastForwardSpeedDisplay,
                    rotation = refreshSettings.rotationDisplay,
                    overscanCrop = refreshSettings.overscanCropDisplay,
                    lowLatencyAudio = refreshSettings.lowLatencyAudio,
                    audioVolume = refreshSettings.audioVolumeDisplay,
                    audioLatency = refreshSettings.audioLatencyDisplay,
                    vsync = !refreshSettings.forceSoftwareTiming,
                    rewindEnabled = refreshSettings.rewindEnabled,
                    rewindSpeed = refreshSettings.rewindSpeedDisplay,
                    rewindBufferDuration = refreshSettings.rewindBufferDurationDisplay,
                    autoSaveState = refreshSettings.autoSaveState,
                    autoRestoreState = refreshSettings.autoRestoreState,
                    preferNewerServerSave = refreshSettings.preferNewerServerSave,
                    hwCoreSaveStatesEnabled = refreshSettings.hwCoreSaveStatesEnabled,
                    savePath = refreshSettings.customSavePath
                        ?: AppPaths.libretroSavesDir(vm.context.filesDir).absolutePath,
                    statePath = refreshSettings.customStatePath
                        ?: AppPaths.libretroStatesDir(vm.context.filesDir).absolutePath,
                    isCustomSavePath = refreshSettings.customSavePath != null,
                    isCustomStatePath = refreshSettings.customStatePath != null,
                    gpuDriver = refreshSettings.gpuDriver
                ),
                builtinControls = BuiltinControlsState(
                    controllerOrderCount = it.builtinControls.controllerOrderCount,
                    rumbleEnabled = refreshSettings.rumbleEnabled,
                    motionEnabled = refreshSettings.motionEnabled,
                    gyroAimInvertX = refreshSettings.gyroAimInvertX,
                    gyroAimInvertY = refreshSettings.gyroAimInvertY,
                    gyroAimSensitivity = refreshSettings.gyroAimSensitivity,
                    limitHotkeysToPlayer1 = refreshSettings.limitHotkeysToPlayer1,
                    confirmReturnHome = refreshSettings.confirmReturnHome,
                    speedrunStartOnReset = refreshSettings.speedrunStartOnReset,
                    speedrunPanelSide = refreshSettings.speedrunPanelSide,
                    speedrunPanelWidthPercent = refreshSettings.speedrunPanelWidthPercent,
                    fastForwardMode = refreshSettings.fastForwardMode,
                    selectAsBack = refreshSettings.selectAsBack,
                    fastForwardPreservePitch = refreshSettings.fastForwardPreservePitch,
                    analogAsDpad = refreshSettings.analogAsDpad,
                    dpadAsAnalog = refreshSettings.dpadAsAnalog,
                    touchEnabled = refreshSettings.showTouchControlsWhenNoGamepad,
                    touchOpacityLandscape = refreshSettings.touchControlsOpacityLandscape,
                    touchOpacityPortrait = refreshSettings.touchControlsOpacityPortrait,
                    touchSizeScale = refreshSettings.touchControlsSizeScale,
                    touchHaptic = refreshSettings.touchControlsHaptic,
                    touchFadeOnIdle = refreshSettings.touchControlsFadeOnIdle,
                    touchSwapHanded = refreshSettings.touchControlsSwapHanded,
                    touchLockOrientation = refreshSettings.touchControlsLockOrientation,
                    touchMirror180 = refreshSettings.touchControlsMirror180,
                    touchColouredFaceButtons = refreshSettings.touchControlsColouredFaceButtons,
                    touchGenesis6Button = refreshSettings.touchControlsGenesis6Button
                )
            )
        }

        vm.soundManager.setVolume(prefs.controls.soundVolume)

        vm.permissionsDelegate.refreshPermissions()
        vm.biosDelegate.init(vm.viewModelScope)
    }
