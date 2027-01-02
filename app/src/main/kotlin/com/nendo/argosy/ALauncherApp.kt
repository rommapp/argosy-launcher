package com.nendo.argosy

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.launcher.GameNativeStoreSync
import com.nendo.argosy.data.launcher.SteamLaunchers
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.cheats.CheatsDownloadObserver
import com.nendo.argosy.data.emulator.TitleIdDownloadObserver
import com.nendo.argosy.data.sync.SaveSyncDownloadObserver
import com.nendo.argosy.data.update.ApkInstallManager
import android.os.SystemClock
import com.nendo.argosy.data.download.DownloadServiceController
import com.nendo.argosy.data.sync.SaveSyncWorker
import com.nendo.argosy.data.sync.SocialSyncWorker
import com.nendo.argosy.data.sync.SyncServiceController
import com.nendo.argosy.data.update.UpdateCheckWorker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.libretro.CoreCrashController
import com.nendo.argosy.libretro.CoreUpdateCheckWorker
import com.nendo.argosy.libretro.CompatCoreCache
import com.nendo.argosy.libretro.LibretroBuildbot
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.data.remote.ssl.UserCertTrustManager.withUserCertTrust
import com.nendo.argosy.ui.coil.AppIconFetcher
import com.nendo.argosy.ui.coil.UprightBox3dFetcher
import com.nendo.argosy.ui.coil.UprightBox3dKeyer
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private const val NEVER_REFRESHED = -1L
private const val FOREGROUND_STEAM_REFRESH_INTERVAL_MS = 60 * 60 * 1000L

@HiltAndroidApp
class ArgosyApp : Application(), Configuration.Provider, ImageLoaderFactory {

    private val appScope = SafeCoroutineScope(Dispatchers.IO, "ArgosyApp")

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var lidSleepGuard: com.nendo.argosy.hardware.LidSleepGuard

    @Inject
    lateinit var backgroundGames: com.nendo.argosy.data.emulator.background.BackgroundGames

    @Inject
    lateinit var runningGames: dagger.Lazy<com.nendo.argosy.data.emulator.background.RunningGames>

    @Inject
    lateinit var userCertStore: com.nendo.argosy.data.remote.ssl.UserCertStore

    @Inject
    lateinit var clientCertStore: com.nendo.argosy.data.remote.ssl.ClientCertStore

    @Inject
    lateinit var clientCertCoordinator: com.nendo.argosy.data.remote.ssl.ClientCertCoordinator

    @Inject
    lateinit var rommConnectionManager: com.nendo.argosy.data.remote.romm.RomMConnectionManager

    @Inject
    lateinit var jellyfinConnectionManager: com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager

    @Inject
    lateinit var audiobookshelfRoutes: dagger.Lazy<com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfRoutes>

    @Inject
    lateinit var socialSyncCoordinator: com.nendo.argosy.data.sync.SocialSyncCoordinator

    @Inject
    lateinit var saveSyncDownloadObserver: SaveSyncDownloadObserver

    @Inject
    lateinit var cheatsDownloadObserver: CheatsDownloadObserver

    @Inject
    lateinit var titleIdDownloadObserver: TitleIdDownloadObserver

    @Inject
    lateinit var platformDao: PlatformDao

    @Inject
    lateinit var biosRepository: com.nendo.argosy.data.repository.BiosRepository

    @Inject
    lateinit var appPreferencesRepository:
        com.nendo.argosy.data.preferences.AppPreferencesRepository

    @Inject
    lateinit var gameDao: GameDao

    @Inject
    lateinit var activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository

    @Inject
    lateinit var localHistoryRepair: com.nendo.argosy.data.sync.LocalHistoryRepair

    @Inject
    lateinit var storedLoginSealer: com.nendo.argosy.data.security.StoredLoginSealer

    @Inject
    lateinit var libraryDefaultPlatformMigration: com.nendo.argosy.data.repository.LibraryDefaultPlatformMigration

    @Inject
    lateinit var apkInstallManager: ApkInstallManager

    @Inject
    lateinit var appUpdateManager: com.nendo.argosy.data.update.AppUpdateManager

    @Inject
    lateinit var downloadServiceController: DownloadServiceController

    @Inject
    lateinit var syncServiceController: SyncServiceController

    @Inject
    lateinit var coreManager: LibretroCoreManager

    @Inject
    lateinit var compatCoreCache: CompatCoreCache

    @Inject
    lateinit var playSessionTracker: PlaySessionTracker

    @Inject
    lateinit var linkMatches: dagger.Lazy<com.nendo.argosy.libretro.linkplay.LinkMatches>

    @Inject
    lateinit var processUptime: com.nendo.argosy.util.ProcessUptime

    @Inject
    lateinit var imageCacheManager: com.nendo.argosy.data.cache.ImageCacheManager

    @Inject
    lateinit var librarySyncPace: com.nendo.argosy.data.remote.romm.LibrarySyncPace

    @Inject
    lateinit var coreCrashController: CoreCrashController

    @Inject
    lateinit var builtinPrefs: BuiltinEmulatorPreferencesRepository

    @Inject
    lateinit var quayPassService: com.nendo.argosy.data.quaypass.QuayPassService

    @Inject
    lateinit var quayPassCredentialManager: com.nendo.argosy.data.quaypass.QuayPassCredentialManager

    @Suppress("unused")
    @Inject
    lateinit var quayPassAvatarSyncCoordinator: com.nendo.argosy.data.quaypass.QuayPassAvatarSyncCoordinator

    @Suppress("unused")
    @Inject
    lateinit var quayPassMessageSyncCoordinator: com.nendo.argosy.data.quaypass.QuayPassMessageSyncCoordinator

    @Suppress("unused")
    @Inject
    lateinit var quayPassFriendRequestQueueCoordinator: com.nendo.argosy.data.quaypass.QuayPassFriendRequestQueueCoordinator

    @Suppress("unused")
    @Inject
    lateinit var quayPassEncounterReporter: com.nendo.argosy.data.quaypass.QuayPassEncounterReporter

    @Suppress("unused")
    @Inject
    lateinit var quayPassWalletCoordinator: com.nendo.argosy.data.quaypass.QuayPassWalletCoordinator

    @Inject
    lateinit var accountSwitchCoordinator: com.nendo.argosy.data.sync.AccountSwitchCoordinator

    @Inject
    lateinit var pushInstallCoordinator: com.nendo.argosy.data.install.PushInstallCoordinator

    @Inject
    lateinit var overAppNoticeWindow: dagger.Lazy<com.nendo.argosy.ui.notification.OverAppNoticeWindow>

    @Inject
    lateinit var gameOverlayWindow: dagger.Lazy<com.nendo.argosy.ui.overlay.GameOverlayWindow>

    @Inject
    lateinit var batteryNoticePoster: dagger.Lazy<com.nendo.argosy.ui.notification.BatteryNoticePoster>

    @Inject
    lateinit var controllerNoticePoster: dagger.Lazy<com.nendo.argosy.ui.notification.ControllerNoticePoster>

    @Inject
    lateinit var milestoneRepository: dagger.Lazy<com.nendo.argosy.data.social.milestones.MilestoneRepository>

    @Inject
    lateinit var milestoneNoticePoster: dagger.Lazy<com.nendo.argosy.ui.notification.milestones.MilestoneNoticePoster>

    @Inject
    lateinit var savedPadSeatsPublisher: dagger.Lazy<com.nendo.argosy.hardware.pad.SavedPadSeatsPublisher>

    @Inject
    lateinit var vpadSessionPublisher: dagger.Lazy<com.nendo.argosy.hardware.pad.VpadSessionPublisher>

    @Inject
    lateinit var virtualControllersSwitch: dagger.Lazy<com.nendo.argosy.hardware.pad.VirtualControllersSwitch>

    @Inject
    lateinit var seatPromptRefresh: dagger.Lazy<com.nendo.argosy.hardware.pad.SeatPromptRefresh>

    @Inject
    lateinit var seatLossPrompter: dagger.Lazy<com.nendo.argosy.hardware.pad.SeatLossPrompter>

    @Inject
    lateinit var siblingGroupRepository: com.nendo.argosy.data.repository.SiblingGroupRepository

    @Inject
    lateinit var siblingGroupDownloadObserver: com.nendo.argosy.data.repository.SiblingGroupDownloadObserver

    @Inject
    lateinit var raPatchDownloadObserver: com.nendo.argosy.data.repository.RAPatchDownloadObserver

    @Inject
    lateinit var raRepository: com.nendo.argosy.data.repository.RetroAchievementsRepository

    @Inject
    lateinit var variantFileCleanup: com.nendo.argosy.data.emulator.VariantFileCleanup

    @Inject
    lateinit var lockScreenArtManager: com.nendo.argosy.data.wallpaper.LockScreenArtManager

    @Inject
    lateinit var iconPackRepository: com.nendo.argosy.data.iconpack.IconPackRepository

    @Inject
    lateinit var homeAppAvailability: com.nendo.argosy.util.HomeAppAvailability

    @Inject
    lateinit var appsRepository: AppsRepository

    @Inject
    lateinit var emulatorDetector: com.nendo.argosy.data.emulator.EmulatorDetector

    @Inject
    lateinit var emulatorChoiceIdBackfill: com.nendo.argosy.data.emulator.EmulatorChoiceIdBackfill

    @Inject
    lateinit var customEmulatorRepository: com.nendo.argosy.data.emulator.definitions.CustomEmulatorRepository

    @Inject
    lateinit var trustedDefinitionUpdater: com.nendo.argosy.data.emulator.definitions.TrustedDefinitionUpdater

    @Inject
    lateinit var gameNativeStoreSync: GameNativeStoreSync

    @Inject
    lateinit var performanceModeStore: com.nendo.argosy.hardware.PerformanceModeStore

    @Inject
    lateinit var performanceProfileSession: com.nendo.argosy.hardware.PerformanceProfileSession

    @Inject
    lateinit var privilegedAccess: com.nendo.argosy.data.access.PrivilegedAccess

    @Inject
    lateinit var deviceAccess: com.nendo.argosy.data.access.DeviceAccess

    @Inject
    lateinit var setupStateRepository: com.nendo.argosy.data.setup.SetupStateRepository

    @Inject
    lateinit var permissionWatch: com.nendo.argosy.data.permissions.PermissionWatch

    @Inject
    lateinit var accessibilityRebind: com.nendo.argosy.hardware.AccessibilityRebind

    @Inject
    lateinit var gameSessionAudioCoordinator: dagger.Lazy<com.nendo.argosy.ui.audio.GameSessionAudioCoordinator>

    @Inject
    lateinit var steamSaveBackupTriggers: dagger.Lazy<com.nendo.argosy.data.sync.steam.SteamSaveBackupTriggers>

    @Inject
    lateinit var playSessionSyncTriggers: dagger.Lazy<com.nendo.argosy.data.social.uploader.PlaySessionSyncTriggers>

    @Inject
    lateinit var audiobookSendTrigger: dagger.Lazy<com.nendo.argosy.data.audiobook.AudiobookSendTrigger>

    @Inject
    lateinit var pixelLookWatcher: com.nendo.argosy.ui.theme.PixelLookWatcher

    private val lastForegroundSteamRefreshAt = AtomicLong(NEVER_REFRESHED)

    private val foregroundObserver = object : androidx.lifecycle.DefaultLifecycleObserver {
        override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
            appScope.launch { quayPassCredentialManager.refreshIfNeeded() }
            appScope.launch { refreshSteamInstallationsIfStale(SystemClock.elapsedRealtime()) }
            appScope.launch { accessibilityRebind.recoverIfUnbound() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.nendo.argosy.util.CrashRecorder.install(this, BuildConfig.VERSION_NAME)
        customEmulatorRepository.publishTrustedAtStartup()
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.nendo.argosy.data.remote.ssl.PinnedHostTrust.installForUrlConnections()
        }
        appScope.launch { userCertStore.initialize() }
        appScope.launch { clientCertStore.initialize() }
        appScope.launch { com.nendo.argosy.hardware.pad.MutedPadDevices.watch(filesDir) }
        appScope.launch { com.nendo.argosy.core.input.VirtualPads.watch(filesDir) }
        appScope.launch { com.nendo.argosy.util.RootShell.checkRoutes() }
        pixelLookWatcher.start(appScope)
        if (com.nendo.argosy.libretro.slot.GameSlots.isSlotProcess) {
            appScope.launch { applyStoredAbiOverride() }
            appScope.launch { customEmulatorRepository.reload() }
            return
        }
        clearForegroundFromEarlierProcess()
        val customEmulatorsLoaded = appScope.launch { customEmulatorRepository.reload() }
        trustedDefinitionUpdater.start(appScope)
        deviceAccess.start(appScope)
        appScope.launch { socialSyncCoordinator.discardQueueWithoutSocialAccount() }
        appScope.launch { variantFileCleanup.runOnce() }
        appScope.launch {
            com.nendo.argosy.hardware.vpad.VpadLauncher.refreshLaunchEnv(this@ArgosyApp)
            playSessionTracker.hasActiveSession.collect { live ->
                com.nendo.argosy.hardware.vpad.VpadLauncher.requestRestartIfStale(this@ArgosyApp, live)
            }
        }
        appScope.launch { homeAppAvailability.applyAtStartup() }
        appScope.launch {
            privilegedAccess.start(appScope)
            performanceModeStore.restoreSavedMode()
        }
        performanceProfileSession.start(appScope)
        emulatorDetector.watchInstalls(appScope, appsRepository.packageChanges)
        emulatorChoiceIdBackfill.start(appScope)
        appScope.launch {
            virtualControllersSwitch.get().startDaemon()
            privilegedAccess.state
                .map { it.reach == com.nendo.argosy.data.model.PrivilegedReach.ROOT }
                .distinctUntilChanged()
                .collect { rooted -> if (rooted) virtualControllersSwitch.get().startDaemon() }
        }
        virtualControllersSwitch.get().start(appScope)
        if (com.nendo.argosy.data.update.BuildChannel.selfUpdates) {
            UpdateCheckWorker.schedule(this)
            appUpdateManager.startupPass()
        }
        SaveSyncWorker.schedule(this)
        SocialSyncWorker.schedule(this)
        CoreUpdateCheckWorker.schedule(this)
        com.nendo.argosy.data.installer.ManagedInstallerUpdateWorker.schedule(this)
        com.nendo.argosy.data.quaypass.QuayPassCredentialRefreshWorker.schedule(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(foregroundObserver)
        setupStateRepository.start()
        permissionWatch.start()
        playSessionSyncTriggers.get().start()
        audiobookSendTrigger.get().start()
        appScope.launch { observeSteamPackageChanges() }
        saveSyncDownloadObserver.start()
        cheatsDownloadObserver.start()
        titleIdDownloadObserver.start()
        downloadServiceController.start()
        syncServiceController.start()
        pushInstallCoordinator.start()
        overAppNoticeWindow.get().start()
        gameOverlayWindow.get().start()
        batteryNoticePoster.get().start()
        controllerNoticePoster.get().start()
        milestoneRepository.get().start()
        milestoneNoticePoster.get().start()
        savedPadSeatsPublisher.get().start()
        vpadSessionPublisher.get().start()
        seatPromptRefresh.get().start()
        seatLossPrompter.get().start()
        gameSessionAudioCoordinator.get().start()
        steamSaveBackupTriggers.get().start()
        clientCertCoordinator.start()
        siblingGroupRepository.start()
        lidSleepGuard.start()
        backgroundGames.start()
        runningGames.get().start()
        siblingGroupDownloadObserver.start()
        raPatchDownloadObserver.start()
        appScope.launch {
            if (raRepository.isLoggedIn()) {
                com.nendo.argosy.data.sync.RAPatchBackfillWorker.schedule(this@ArgosyApp)
            }
        }
        lockScreenArtManager.start()
        appScope.launch {
            applyStoredAbiOverride()
            coreManager.migrateAbiIfNeeded()
            compatCoreCache.evictStale()
        }
        appScope.launch {
            customEmulatorsLoaded.join()
            coreCrashController.runBootDetection()
            playSessionTracker.checkOrphanedSession()
            linkMatches.get().follow()
        }
        appScope.launch {
            playSessionTracker.activeSession
                .map { it != null }
                .distinctUntilChanged()
                .collect { isPlaying ->
                    imageCacheManager.holdForPlay(isPlaying)
                    librarySyncPace.slowForPlay(isPlaying)
                }
        }
        appScope.launch {
            customEmulatorsLoaded.join()
            accountSwitchCoordinator.resumeIfInterrupted()
            storedLoginSealer.run()
            localHistoryRepair.run()
        }
        appScope.launch { activeSaveRepository.resetAllActiveSaveApplied() }
        appScope.launch { libraryDefaultPlatformMigration.run() }
        appScope.launch { deleteRetiredSteamDownloadDirs() }
        appScope.launch { biosRepository.purgeRetiredFirmware() }
        syncPlatformSortOrders()
    }

    private fun clearForegroundFromEarlierProcess() {
        val processStartedAt = processUptime.startedAtWallClockMs()
        if (com.nendo.argosy.data.preferences.SessionStateStore(this).clearForegroundFromEarlierProcess(processStartedAt)) {
            Logger.info("ArgosyApp", "Cleared the launcher-foreground flag left by the process that started the running session")
        }
    }

    private suspend fun applyStoredAbiOverride() {
        val storedOverride = builtinPrefs.getArchitectureOverride().first() ?: return
        if (LibretroBuildbot.isAbiCompatibleWithProcess(storedOverride)) {
            LibretroBuildbot.abiOverride = storedOverride
        } else {
            android.util.Log.w("ALauncherApp", "Stored ABI override '$storedOverride' is incompatible with process bitness; clearing")
            builtinPrefs.setArchitectureOverride(null)
        }
    }

    private fun deleteRetiredSteamDownloadDirs() {
        AppPaths.retiredSteamDownloadDirs(filesDir)
            .filter { it.exists() }
            .forEach { dir ->
                if (!dir.deleteRecursively()) {
                    Logger.warn("ArgosyApp", "Could not fully remove retired Steam download dir ${dir.name}")
                }
            }
    }

    internal suspend fun refreshSteamInstallationsIfStale(now: Long) {
        val last = lastForegroundSteamRefreshAt.get()
        if (last != NEVER_REFRESHED && now - last < FOREGROUND_STEAM_REFRESH_INTERVAL_MS) return
        if (!lastForegroundSteamRefreshAt.compareAndSet(last, now)) return
        try {
            gameNativeStoreSync.refreshSteamInstallations()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error("ArgosyApp", "Failed to refresh Steam installations on foreground", e)
        }
    }

    internal suspend fun observeSteamPackageChanges() {
        appsRepository.packageChanges.collect { packageName ->
            if (SteamLaunchers.getByPackage(packageName) != null) {
                try {
                    gameNativeStoreSync.refreshSteamInstallations()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.error("ArgosyApp", "Failed to refresh Steam installations after package change", e)
                }
            }
        }
    }

    /**
     * Brings stored platform order back in line with the built-in one, unless the user has arranged
     * it themselves, in which case their order is what should survive a relaunch.
     */
    private fun syncPlatformSortOrders() {
        appScope.launch {
            if (appPreferencesRepository.isPlatformOrderCustomised()) return@launch
            PlatformDefinitions.getAll().forEach { def ->
                val platform = platformDao.getBySlug(def.slug) ?: return@forEach
                if (platform.sortOrder != def.sortOrder) {
                    platformDao.updateSortOrder(platform.id, def.sortOrder)
                }
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setDefaultProcessName(packageName)
            .build()

    override fun newImageLoader(): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(
                com.nendo.argosy.data.remote.romm.RomMImageAuthInterceptor(rommConnectionManager)
            )
            .withUserCertTrust(userCertStore, clientCertStore)
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .components {
                add(com.nendo.argosy.ui.coil.PixelLookInterceptor(this@ArgosyApp))
                add(
                    com.nendo.argosy.ui.coil.ServerArtworkInterceptor {
                        jellyfinConnectionManager.addresses?.to(jellyfinConnectionManager.getBaseUrl())
                    }
                )
                add(com.nendo.argosy.ui.coil.ServerArtworkInterceptor { audiobookshelfRoutes.get().liveServerOf(it) })
                add(AppIconFetcher.Factory(packageManager, iconPackRepository))
                add(com.nendo.argosy.ui.coil.AppIconKeyer(iconPackRepository))
                add(UprightBox3dFetcher.Factory())
                add(UprightBox3dKeyer())
                add(coil.decode.SvgDecoder.Factory())
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    add(coil.decode.ImageDecoderDecoder.Factory())
                } else {
                    add(coil.decode.GifDecoder.Factory())
                }
                add(coil.decode.VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}
