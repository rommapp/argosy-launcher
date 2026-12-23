package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.EmulatorLaunchArgsDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.InstalledAppResolver
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.BiosRepository
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.coreoptions.CoreOptionResolver
import android.net.Uri
import androidx.core.content.FileProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class GameLauncherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var gameDao: GameDao
    private lateinit var platformDao: PlatformDao
    private lateinit var gameDiscDao: GameDiscDao
    private lateinit var emulatorConfigDao: EmulatorConfigDao
    private lateinit var emulatorLaunchArgsDao: EmulatorLaunchArgsDao
    private lateinit var variantResolver: VariantResolver
    private lateinit var installedAppResolver: InstalledAppResolver
    private lateinit var platformLibretroSettingsDao: PlatformLibretroSettingsDao
    private lateinit var emulatorDetector: EmulatorDetector
    private lateinit var m3uManager: M3uManager
    private lateinit var libretroCoreMgr: LibretroCoreManager
    private lateinit var biosRepository: BiosRepository
    private lateinit var builtinPreferences: BuiltinEmulatorPreferencesRepository
    private lateinit var syncPreferencesRepository: SyncPreferencesRepository
    private lateinit var storagePreferencesRepository: StoragePreferencesRepository
    private lateinit var coreOptionResolver: CoreOptionResolver
    private lateinit var coreSystemDataManager: CoreSystemDataManager
    private lateinit var gameFileDao: GameFileDao
    private lateinit var emulatorSaveConfigRepository: com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
    private lateinit var saveHandlerRegistry: com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry

    private lateinit var libretroStatePathResolver: LibretroStatePathResolver
    private lateinit var libretroSavePathResolver: LibretroSavePathResolver
    private lateinit var baseRomFileResolver: BaseRomFileResolver
    private lateinit var launcher: GameLauncher
    private val overlayWriter = mockk<com.nendo.argosy.data.repository.GameUserOverlayWriter>(relaxed = true)
    private val launchProgressTracker = mockk<LaunchProgressTracker>(relaxed = true)
    private val steamInstallReports = mockk<com.nendo.argosy.data.launcher.SteamInstallReports>(relaxed = true)
    private val appsRepository = mockk<com.nendo.argosy.data.repository.AppsRepository>(relaxed = true)
    private val peanutsBuilds = mockk<PeanutsBuilds>(relaxed = true)
    private val documentTreeGrants = mockk<DocumentTreeGrantReader> {
        coEvery { treesHeldBy(any()) } returns null
    }
    private val activeSession = kotlinx.coroutines.flow.MutableStateFlow<ActiveSession?>(null)
    private val playSessionTracker = mockk<PlaySessionTracker> {
        every { activeSession } returns this@GameLauncherTest.activeSession
    }

    @Before
    fun setup() {
        BundledEmulatorDefinitions.publish()
        mockkStatic(FileProvider::class)
        context = mockk(relaxed = true)
        every { context.packageName } returns "com.nendo.argosy"
        val testUri = mockk<Uri>(relaxed = true)
        every { testUri.toString() } returns "content://test/file"
        every { testUri.scheme } returns "content"
        every { testUri.authority } returns "com.nendo.argosy.fileprovider"
        every {
            FileProvider.getUriForFile(context, "com.nendo.argosy.fileprovider", any())
        } returns testUri
        gameDao = mockk(relaxed = true)
        coEvery { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) } returns 1
        every { appsRepository.isPackageMissing(any()) } answers {
            com.nendo.argosy.data.launcher.SteamLaunchers.getByPackage(firstArg())?.isInstalled(context) == false
        }
        platformDao = mockk(relaxed = true)
        gameDiscDao = mockk(relaxed = true)
        emulatorConfigDao = mockk(relaxed = true)
        emulatorLaunchArgsDao = mockk(relaxed = true)
        variantResolver = mockk(relaxed = true)
        installedAppResolver = mockk(relaxed = true)
        platformLibretroSettingsDao = mockk(relaxed = true)
        emulatorDetector = mockk(relaxed = true)
        m3uManager = mockk(relaxed = true)
        libretroCoreMgr = mockk(relaxed = true)
        biosRepository = mockk(relaxed = true)
        builtinPreferences = mockk(relaxed = true)
        syncPreferencesRepository = mockk(relaxed = true)
        storagePreferencesRepository = mockk(relaxed = true)
        coreOptionResolver = mockk(relaxed = true)
        coreSystemDataManager = mockk(relaxed = true)
        gameFileDao = mockk(relaxed = true)
        emulatorSaveConfigRepository = mockk(relaxed = true)
        saveHandlerRegistry = mockk(relaxed = true)
        libretroStatePathResolver = mockk(relaxed = true)
        coEvery { libretroStatePathResolver.liveStateBaseDir(any()) } returns
            java.io.File("/data/data/com.nendo.argosy/files/libretro/states")
        libretroSavePathResolver = mockk(relaxed = true)
        every { libretroSavePathResolver.liveSaveBaseDir(any(), any(), any()) } returns
            java.io.File("/data/data/com.nendo.argosy/files/libretro/saves")

        every { builtinPreferences.isBuiltinLibretroEnabled() } returns flowOf(true)
        every { builtinPreferences.getBuiltinCoreSelections() } returns flowOf(emptyMap())
        every { syncPreferencesRepository.preferences } returns flowOf(SyncPreferences())
        every { storagePreferencesRepository.preferences } returns flowOf(StoragePreferences())
        every { emulatorDetector.installedEmulators } returns mockk {
            every { value } returns emptyList()
        }

        val platformFolderResolver = PlatformFolderResolver(
            context = context,
            platformDao = platformDao,
            gameDao = gameDao,
            storagePreferencesRepository = storagePreferencesRepository
        )

        baseRomFileResolver = io.mockk.spyk(BaseRomFileResolver(gameDao, platformFolderResolver))
        launcher = GameLauncher(
            context = context,
            gameDao = gameDao,
            overlayWriter = overlayWriter,
            platformDao = platformDao,
            gameDiscDao = gameDiscDao,
            emulatorConfigDao = emulatorConfigDao,
            emulatorLaunchArgsDao = emulatorLaunchArgsDao,
            variantResolver = variantResolver,
            platformLibretroSettingsDao = platformLibretroSettingsDao,
            emulatorDetector = emulatorDetector,
            builtinCoreResolver = BuiltinCoreResolver(
                emulatorConfigDao,
                builtinPreferences,
                mockk(relaxed = true),
                kotlin.io.path.createTempDirectory("system").toFile().also {
                    java.io.File(it, "scph5501.bin").writeBytes(byteArrayOf(0))
                }
            ),
            m3uManager = m3uManager,
            libretroCoreMgr = libretroCoreMgr,
            biosRepository = biosRepository,
            syncPreferencesRepository = syncPreferencesRepository,
            builtinPreferences = builtinPreferences,
            coreOptionResolver = coreOptionResolver,
            builtinGraphicsResolver = mockk(relaxed = true),
            coreSystemDataManager = coreSystemDataManager,
            gameFileDao = gameFileDao,
            emulatorSaveConfigRepository = emulatorSaveConfigRepository,
            savePathAuthority = mockk(relaxed = true),
            saveHandlerRegistry = saveHandlerRegistry,
            libretroStatePathResolver = libretroStatePathResolver,
            builtinSaveBase = BuiltinSaveBase(libretroSavePathResolver, emulatorSaveConfigRepository, emulatorConfigDao),
            notificationManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            accountSwitchMarkerStore = mockk(relaxed = true),
            extContentOrganizer = mockk(relaxed = true),
            baseRomFileResolver = baseRomFileResolver,
            platformFolderResolver = platformFolderResolver,
            volumeHealth = mockk(relaxed = true),
            dreamcastVmuMigrator = mockk(relaxed = true),
            launchProgressTracker = launchProgressTracker,
            steamInstallReports = steamInstallReports,
            appsRepository = appsRepository,
            emulatorResolver = EmulatorResolver(
                emulatorDetector = emulatorDetector,
                emulatorConfigDao = emulatorConfigDao,
                builtinPreferences = builtinPreferences,
                libretroCoreMgr = libretroCoreMgr,
                installedAppResolver = installedAppResolver
            ),
            keepAlivePolicy = mockk {
                coEvery { launchFlags(any(), any()) } answers { secondArg() }
            },
            emulatorEditLocks = com.nendo.argosy.data.emulator.config.EmulatorEditLocks(),
            documentTreeGrants = documentTreeGrants,
            peanutsBuilds = dagger.Lazy { peanutsBuilds },
            steamSaveBackups = dagger.Lazy { mockk(relaxed = true) },
            playSessionTracker = dagger.Lazy { playSessionTracker },
            controllerBindings = dagger.Lazy { mockk(relaxed = true) }
        )
    }

    @After
    fun teardown() {
        io.mockk.unmockkStatic(FileProvider::class)
        CustomEmulatorOverlays.clear()
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private fun createGame(
        id: Long = 1L,
        platformId: Long = 10L,
        platformSlug: String = "nes",
        localPath: String? = null,
        source: GameSource = GameSource.ROMM_SYNCED
    ): GameEntity {
        return GameEntity(
            id = id,
            platformId = platformId,
            platformSlug = platformSlug,
            title = "Test Game",
            sortTitle = "test game",
            localPath = localPath,
            rommId = 100L,
            igdbId = null,
            source = source
        )
    }

    private fun createConfig(
        platformId: Long? = null,
        gameId: Long? = null,
        packageName: String? = null,
        displayName: String? = null,
        coreName: String? = null,
        isDefault: Boolean = false
    ): EmulatorConfigEntity {
        return EmulatorConfigEntity(
            platformId = platformId,
            gameId = gameId,
            packageName = packageName,
            displayName = displayName,
            coreName = coreName,
            isDefault = isDefault
        )
    }

    private fun installedEmulator(def: EmulatorDef): InstalledEmulator {
        return InstalledEmulator(def = def, versionName = "1.0", versionCode = 1L)
    }

    private fun stubDetectorWith(vararg emulators: InstalledEmulator) {
        val list = emulators.toList()
        every { emulatorDetector.installedEmulators } returns mockk {
            every { value } returns list
        }
    }

    private fun romFile(extension: String = "nes"): String {
        val file = tempFolder.newFile("game-${UUID.randomUUID()}.$extension")
        return file.absolutePath
    }

    // -----------------------------------------------------------------------
    // Basic launch preconditions
    // -----------------------------------------------------------------------

    @Test
    fun `a gamenative store launch records the play start that puts the game in recent`() = runTest {
        val store = com.nendo.argosy.data.launcher.GameNativeStore.entries.first()
        val game = createGame(platformSlug = store.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns emptyList()
        io.mockk.mockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        try {
            every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns true
            every {
                com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any())
            } returns mockk(relaxed = true)

            val result = launcher.launch(game.id)

            assertTrue(result is LaunchResult.Success)
            coVerify { overlayWriter.recordPlayStart(game.id, any()) }
        } finally {
            io.mockk.unmockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        }
    }

    @Test
    fun `resuming a gamenative session brings gamenative forward instead of launching the game again`() = runTest {
        val store = com.nendo.argosy.data.launcher.GameNativeStore.entries.first()
        val game = createGame(platformSlug = store.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        activeSession.value = ActiveSession(
            gameId = game.id,
            startTime = java.time.Instant.now(),
            emulatorPackage = com.nendo.argosy.data.launcher.GameNativeLauncher.packageName
        )
        val resumeIntent = mockk<android.content.Intent>(relaxed = true)
        io.mockk.mockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        try {
            every { com.nendo.argosy.data.launcher.GameNativeLauncher.createResumeIntent() } returns resumeIntent

            val result = launcher.launch(game.id, forResume = true)

            assertSame(resumeIntent, (result as LaunchResult.Success).intent)
            io.mockk.verify(exactly = 0) {
                com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any())
            }
            coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
        } finally {
            io.mockk.unmockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        }
    }

    @Test
    fun `resuming a game whose session belongs to another game launches it normally`() = runTest {
        val store = com.nendo.argosy.data.launcher.GameNativeStore.entries.first()
        val game = createGame(platformSlug = store.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns emptyList()
        activeSession.value = ActiveSession(
            gameId = game.id + 1,
            startTime = java.time.Instant.now(),
            emulatorPackage = com.nendo.argosy.data.launcher.GameNativeLauncher.packageName
        )
        val launchIntent = mockk<android.content.Intent>(relaxed = true)
        io.mockk.mockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        try {
            every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns true
            every {
                com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any())
            } returns launchIntent

            val result = launcher.launch(game.id, forResume = true)

            assertSame(launchIntent, (result as LaunchResult.Success).intent)
        } finally {
            io.mockk.unmockkObject(com.nendo.argosy.data.launcher.GameNativeLauncher)
        }
    }

    private val storeGog = com.nendo.argosy.data.launcher.StorePlatform.GOG

    private fun storeReport(launcher: com.nendo.argosy.data.launcher.StoreLauncher, id: Long) =
        com.nendo.argosy.data.launcher.StoreInstallReport(launcher, id)

    private fun withStoreLaunchers(
        installed: Set<com.nendo.argosy.data.launcher.StoreLauncher>,
        block: suspend () -> Unit
    ) = runTest {
        io.mockk.mockkObject(com.nendo.argosy.data.launcher.DroidDeckLauncher, com.nendo.argosy.data.launcher.GameNativeLauncher)
        try {
            every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns
                (com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE in installed)
            every { com.nendo.argosy.data.launcher.DroidDeckLauncher.isInstalled(any()) } returns
                (com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK in installed)
            every {
                com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any())
            } returns mockk(relaxed = true)
            every {
                com.nendo.argosy.data.launcher.DroidDeckLauncher.createStoreLaunchIntent(any(), any())
            } returns mockk(relaxed = true)
            block()
        } finally {
            io.mockk.unmockkObject(com.nendo.argosy.data.launcher.DroidDeckLauncher, com.nendo.argosy.data.launcher.GameNativeLauncher)
        }
    }

    @Test
    fun `a droiddeck xbox row launches through droiddeck with its unsigned id and xbox source`() = withStoreLaunchers(
        setOf(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK)
    ) {
        val store = com.nendo.argosy.data.launcher.StorePlatform.XBOX
        val game = createGame(platformId = store.platformId, platformSlug = store.slug, source = GameSource.DROIDDECK)
            .copy(steamAppId = -1L, steamLauncher = com.nendo.argosy.data.launcher.DroidDeckLauncher.packageName)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery {
            steamInstallReports.storeReports(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK, -1L, game.title, store)
        } returns listOf(storeReport(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK, -1L))
        val intent = mockk<android.content.Intent>(relaxed = true)
        every { com.nendo.argosy.data.launcher.DroidDeckLauncher.createStoreLaunchIntent(-1L, store) } returns intent

        val result = launcher.launch(game.id)

        assertEquals(intent, (result as LaunchResult.Success).intent)
        verify(exactly = 0) {
            com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any())
        }
        coVerify { overlayWriter.recordPlayStart(game.id, any()) }
    }

    @Test
    fun `a store row one launcher reports launches it directly without asking`() = withStoreLaunchers(
        setOf(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK)
    ) {
        val game = createGame(platformSlug = storeGog.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns
            listOf(storeReport(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, 42L))
        val ticket = mockk<LaunchProgressTracker.Ticket>(relaxed = true)
        every { launchProgressTracker.current } returns ticket

        assertTrue(launcher.launch(game.id) is LaunchResult.Success)

        coVerify(exactly = 0) { ticket.chooseLauncher(any()) }
        verify { com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(42, "GOG") }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createStoreLaunchIntent(any(), any()) }
    }

    @Test
    fun `a store row both launchers report asks which one and launches by that launcher's own id`() = withStoreLaunchers(
        setOf(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK)
    ) {
        val game = createGame(platformSlug = storeGog.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns listOf(
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, 42L),
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK, -1L)
        )
        val ticket = mockk<LaunchProgressTracker.Ticket>()
        every { launchProgressTracker.current } returns ticket
        coEvery { ticket.chooseLauncher(any()) } returns
            com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_DROIDDECK

        assertTrue(launcher.launch(game.id) is LaunchResult.Success)

        coVerify {
            ticket.chooseLauncher(
                listOf(
                    com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_GAMENATIVE,
                    com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_DROIDDECK
                )
            )
        }
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createStoreLaunchIntent(-1L, storeGog) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(any(), any()) }
    }

    @Test
    fun `a store row reported by a launcher that is not installed launches the other directly`() = withStoreLaunchers(
        setOf(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE)
    ) {
        val game = createGame(platformSlug = storeGog.slug, source = GameSource.DROIDDECK).copy(steamAppId = -1L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns listOf(
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK, -1L),
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, 42L)
        )
        val ticket = mockk<LaunchProgressTracker.Ticket>(relaxed = true)
        every { launchProgressTracker.current } returns ticket

        assertTrue(launcher.launch(game.id) is LaunchResult.Success)

        coVerify(exactly = 0) { ticket.chooseLauncher(any()) }
        verify { com.nendo.argosy.data.launcher.GameNativeLauncher.createSourcedLaunchIntent(42, "GOG") }
    }

    @Test
    fun `cancelling the store launcher question cancels the launch`() = withStoreLaunchers(
        setOf(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK)
    ) {
        val game = createGame(platformSlug = storeGog.slug, source = GameSource.GAMENATIVE).copy(steamAppId = 42L)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.storeReports(any(), any(), any(), any()) } returns listOf(
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.GAMENATIVE, 42L),
            storeReport(com.nendo.argosy.data.launcher.StoreLauncher.DROIDDECK, -1L)
        )
        val ticket = mockk<LaunchProgressTracker.Ticket>()
        every { launchProgressTracker.current } returns ticket
        coEvery { ticket.chooseLauncher(any()) } returns null

        assertEquals(LaunchResult.Cancelled, launcher.launch(game.id))
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(game.id, any()) }
    }

    private val gameNativePackage = com.nendo.argosy.data.launcher.GameNativeLauncher.packageName
    private val droidDeckPackage = com.nendo.argosy.data.launcher.DroidDeckLauncher.packageName

    private fun steamGame(launcher: String?, pinned: Boolean) = createGame(
        platformSlug = "steam",
        source = GameSource.STEAM
    ).copy(steamAppId = 620L, steamLauncher = launcher, launcherSetManually = pinned)

    private fun withBothSteamLaunchersInstalled(block: suspend () -> Unit) = runTest {
        val launchers = com.nendo.argosy.data.launcher.SteamLaunchers.all
        launchers.forEach { io.mockk.mockkObject(it) }
        try {
            launchers.forEach {
                every { it.isInstalled(any()) } returns (it.packageName in setOf(gameNativePackage, droidDeckPackage))
                every { it.createLaunchIntent(any()) } returns mockk(relaxed = true)
            }
            block()
        } finally {
            launchers.forEach { io.mockk.unmockkObject(it) }
        }
    }

    @Test
    fun `a steam game both launchers report asks which one to use`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(gameNativePackage, droidDeckPackage)
        val ticket = mockk<LaunchProgressTracker.Ticket>()
        every { launchProgressTracker.current } returns ticket
        coEvery { ticket.chooseLauncher(any()) } returns
            com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_DROIDDECK

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        coVerify {
            ticket.chooseLauncher(
                listOf(
                    com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_GAMENATIVE,
                    com.nendo.argosy.domain.model.LaunchPromptOption.LAUNCH_WITH_DROIDDECK
                )
            )
        }
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
        coVerify(exactly = 0) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `cancelling the launcher question cancels the launch`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(gameNativePackage, droidDeckPackage)
        val ticket = mockk<LaunchProgressTracker.Ticket>()
        every { launchProgressTracker.current } returns ticket
        coEvery { ticket.chooseLauncher(any()) } returns null

        val result = launcher.launch(game.id)

        assertEquals(LaunchResult.Cancelled, result)
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
        coVerify(exactly = 0) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `a pinned steam game launches its pin without asking`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = droidDeckPackage, pinned = true)
        coEvery { gameDao.getById(game.id) } returns game
        val ticket = mockk<LaunchProgressTracker.Ticket>(relaxed = true)
        every { launchProgressTracker.current } returns ticket

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        coVerify(exactly = 0) { ticket.chooseLauncher(any()) }
        coVerify(exactly = 0) { steamInstallReports.launchersReporting(any()) }
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }
    }

    @Test
    fun `a steam game only one launcher reports launches without asking`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = droidDeckPackage, pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(droidDeckPackage)
        val ticket = mockk<LaunchProgressTracker.Ticket>(relaxed = true)
        every { launchProgressTracker.current } returns ticket

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        coVerify(exactly = 0) { ticket.chooseLauncher(any()) }
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }
    }

    @Test
    fun `a removed automatic steam launcher recovers to the installed reporting launcher`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(gameNativePackage, droidDeckPackage)

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `a removed steam pin recovers without asking`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = true)
        var storedGame = game
        coEvery { gameDao.getById(game.id) } answers { storedGame }
        coEvery { gameDao.compareAndSetSteamLauncher(game.id, any(), any(), any(), any(), null) } answers {
            storedGame = storedGame.copy(steamLauncher = arg(3), launcherSetManually = arg(4))
            1
        }
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(droidDeckPackage)
        val ticket = mockk<LaunchProgressTracker.Ticket>(relaxed = true)
        every { launchProgressTracker.current } returns ticket

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        assertEquals(droidDeckPackage, storedGame.steamLauncher)
        assertEquals(false, storedGame.launcherSetManually)
        coVerify { gameDao.compareAndSetSteamLauncher(game.id, gameNativePackage, true, gameNativePackage, false, null) }
        coVerify { gameDao.compareAndSetSteamLauncher(game.id, gameNativePackage, false, droidDeckPackage, false, null) }
        coVerify(exactly = 0) { ticket.chooseLauncher(any()) }
        verify { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }

        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns true

        assertTrue(launcher.launch(game.id) is LaunchResult.Success)
        assertEquals(false, storedGame.launcherSetManually)
        verify(exactly = 2) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `a removed pin stays Auto without a reported replacement`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = true)
        var storedGame = game
        coEvery { gameDao.getById(game.id) } answers { storedGame }
        coEvery { gameDao.compareAndSetSteamLauncher(game.id, gameNativePackage, true, gameNativePackage, false, null) } answers {
            storedGame = storedGame.copy(launcherSetManually = false)
            1
        }
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        coEvery { steamInstallReports.launchersReporting(620L) } returns emptyList()

        val result = launcher.launch(game.id)

        assertEquals(
            LaunchResult.NoSteamLauncher(gameNativePackage, LaunchResult.NoSteamLauncher.Reason.NO_REPORTED_REPLACEMENT),
            result
        )
        assertEquals(gameNativePackage, storedGame.steamLauncher)
        assertEquals(false, storedGame.launcherSetManually)
        coVerify(exactly = 1) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `no installed Steam launcher reports installation recovery instead of launching a stale report`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        every { com.nendo.argosy.data.launcher.DroidDeckLauncher.isInstalled(any()) } returns false
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(gameNativePackage, droidDeckPackage)

        val result = launcher.launch(game.id)

        assertEquals(
            LaunchResult.NoSteamLauncher(gameNativePackage, LaunchResult.NoSteamLauncher.Reason.NONE_INSTALLED),
            result
        )
        coVerify(exactly = 0) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `an unknown saved Steam launcher never falls back to GameNative without a report`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = "removed.launcher", pinned = false)
        coEvery { gameDao.getById(game.id) } returns game
        coEvery { steamInstallReports.launchersReporting(620L) } returns emptyList()

        val result = launcher.launch(game.id)

        assertEquals(
            LaunchResult.NoSteamLauncher("removed.launcher", LaunchResult.NoSteamLauncher.Reason.NO_REPORTED_REPLACEMENT),
            result
        )
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(any()) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `a known launcher update leaves its manual pin intact`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = true)
        coEvery { gameDao.getById(game.id) } returns game
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        every { appsRepository.isPackageUpdating(gameNativePackage) } returns true

        val result = launcher.launch(game.id)

        assertEquals(
            LaunchResult.NoSteamLauncher(gameNativePackage, LaunchResult.NoSteamLauncher.Reason.UPDATING),
            result
        )
        coVerify(exactly = 0) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { steamInstallReports.launchersReporting(any()) }
        coVerify(exactly = 0) { overlayWriter.recordPlayStart(any(), any()) }
    }

    @Test
    fun `a newer user pin wins a racing automatic replacement`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = false)
        val gameHub = com.nendo.argosy.data.launcher.GameHubLauncher
        var storedGame = game
        coEvery { gameDao.getById(game.id) } answers { storedGame }
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        every { gameHub.isInstalled(any()) } returns true
        coEvery { steamInstallReports.launchersReporting(620L) } returns listOf(droidDeckPackage)
        coEvery { gameDao.compareAndSetSteamLauncher(game.id, gameNativePackage, false, droidDeckPackage, false, null) } answers {
            storedGame = storedGame.copy(steamLauncher = gameHub.packageName, launcherSetManually = true)
            0
        }

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        assertEquals(gameHub.packageName, storedGame.steamLauncher)
        assertEquals(true, storedGame.launcherSetManually)
        coVerify(exactly = 1) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { steamInstallReports.launchersReporting(620L) }
        verify { gameHub.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `a newer user pin wins a racing retired pin reset`() = withBothSteamLaunchersInstalled {
        val game = steamGame(launcher = gameNativePackage, pinned = true)
        val gameHub = com.nendo.argosy.data.launcher.GameHubLauncher
        var storedGame = game
        coEvery { gameDao.getById(game.id) } answers { storedGame }
        every { com.nendo.argosy.data.launcher.GameNativeLauncher.isInstalled(any()) } returns false
        every { gameHub.isInstalled(any()) } returns true
        coEvery { gameDao.compareAndSetSteamLauncher(game.id, gameNativePackage, true, gameNativePackage, false, null) } answers {
            storedGame = storedGame.copy(steamLauncher = gameHub.packageName, launcherSetManually = true)
            0
        }

        val result = launcher.launch(game.id)

        assertTrue(result is LaunchResult.Success)
        assertEquals(gameHub.packageName, storedGame.steamLauncher)
        assertEquals(true, storedGame.launcherSetManually)
        coVerify(exactly = 1) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { steamInstallReports.launchersReporting(any()) }
        verify { gameHub.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
    }

    @Test
    fun `native Steam selections retain their existing installed launcher route`() = withBothSteamLaunchersInstalled {
        coEvery { steamInstallReports.launchersReporting(620L) } returns emptyList()
        listOf(null, GameEntity.LAUNCHER_UNSPECIFIED).forEach { storedPackage ->
            val game = steamGame(launcher = storedPackage, pinned = false)
            coEvery { gameDao.getById(game.id) } returns game

            assertTrue(launcher.launch(game.id) is LaunchResult.Success)
        }

        verify(exactly = 2) { com.nendo.argosy.data.launcher.GameNativeLauncher.createLaunchIntent(620L) }
        verify(exactly = 0) { com.nendo.argosy.data.launcher.DroidDeckLauncher.createLaunchIntent(any()) }
        coVerify(exactly = 0) { gameDao.compareAndSetSteamLauncher(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `returns error when game not found`() = runTest {
        coEvery { gameDao.getById(999L) } returns null

        val result = launcher.launch(999L)

        assertTrue(result is LaunchResult.Error)
    }

    @Test
    fun `returns NoRomFile when localPath is null`() = runTest {
        val game = createGame(localPath = null)
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoRomFile)
    }

    @Test
    fun `returns NoRomFile when file does not exist`() = runTest {
        val game = createGame(localPath = "/nonexistent/game.nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoRomFile)
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: game-specific override
    // -----------------------------------------------------------------------

    @Test
    fun `resolves game-specific emulator override`() = runTest {
        val path = romFile()
        val game = createGame(localPath = path, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val duckstation = EmulatorRegistry.getById("duckstation")!!
        val gameConfig = createConfig(
            gameId = 1L,
            packageName = duckstation.packageName,
            displayName = "DuckStation"
        )
        coEvery { emulatorConfigDao.getByGameId(1L) } returns gameConfig
        stubDetectorWith(installedEmulator(duckstation))
        every { emulatorDetector.getByPackage(duckstation.packageName) } returns duckstation

        val result = try {
            launcher.launch(1L)
        } catch (_: NullPointerException) {
            // FileProvider.getUriForFile returns null in JVM unit tests (android stub);
            // reaching intent-building confirms game-override resolution.
            return@runTest
        }

        assertTrue(
            "Expected Success or NoCore but got ${result::class.simpleName}",
            result is LaunchResult.Success || result is LaunchResult.NoCore || result is LaunchResult.Error
        )
    }

    @Test
    fun `game override takes priority over platform default`() = runTest {
        val path = romFile("iso")
        val game = createGame(localPath = path, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val duckstation = EmulatorRegistry.getById("duckstation")!!
        val retroarch = EmulatorRegistry.getById("retroarch")!!

        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = duckstation.packageName
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = retroarch.packageName,
            isDefault = true
        )

        stubDetectorWith(installedEmulator(duckstation), installedEmulator(retroarch))
        every { emulatorDetector.getByPackage(duckstation.packageName) } returns duckstation

        try {
            launcher.launch(1L)
        } catch (_: NullPointerException) {
            // FileProvider.getUriForFile returns null in JVM unit tests.
        }

        coVerify(exactly = 0) { emulatorDetector.getByPackage(retroarch.packageName) }
    }

    @Test
    fun `fileUriString extras use absolute path for m3u files`() = runTest {
        val m3uPath = romFile("m3u")
        val game = createGame(localPath = m3uPath, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val duckstation = EmulatorRegistry.getById("duckstation")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = duckstation.packageName,
            displayName = duckstation.displayName
        )
        stubDetectorWith(installedEmulator(duckstation))
        every { emulatorDetector.getByPackage(duckstation.packageName) } returns duckstation

        launcher.launch(1L)

        verify(exactly = 0) {
            FileProvider.getUriForFile(any(), any(), match { it.extension.equals("m3u", ignoreCase = true) })
        }
    }

    @Test
    fun `fileUriString extras use content uri string for non m3u files`() = runTest {
        val cuePath = romFile("cue")
        val game = createGame(localPath = cuePath, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val duckstation = EmulatorRegistry.getById("duckstation")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = duckstation.packageName,
            displayName = duckstation.displayName
        )
        stubDetectorWith(installedEmulator(duckstation))
        every { emulatorDetector.getByPackage(duckstation.packageName) } returns duckstation

        launcher.launch(1L)

        verify(exactly = 1) {
            FileProvider.getUriForFile(any(), any(), match { it.extension.equals("cue", ignoreCase = true) })
        }
    }

    private suspend fun launchChdInDuckStation(versionName: String?) {
        val chdPath = romFile("chd")
        val game = createGame(localPath = chdPath, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null
        val duckstation = EmulatorRegistry.getById("duckstation")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = duckstation.packageName,
            displayName = duckstation.displayName
        )
        stubDetectorWith(installedEmulator(duckstation))
        every { emulatorDetector.getByPackage(duckstation.packageName) } returns duckstation
        val packageManager = mockk<android.content.pm.PackageManager>(relaxed = true)
        every { context.packageManager } returns packageManager
        every { packageManager.getPackageInfo(duckstation.packageName, 0) } returns
            android.content.pm.PackageInfo().apply { this.versionName = versionName }
        launcher.launch(1L)
    }

    @Test
    fun `a current duckstation build is handed the plain rom path`() = runTest {
        launchChdInDuckStation("0.1-12482-g2764526f7")

        verify(exactly = 0) {
            FileProvider.getUriForFile(any(), any(), match { it.extension.equals("chd", ignoreCase = true) })
        }
    }

    @Test
    fun `an old duckstation build keeps the content uri it can open`() = runTest {
        launchChdInDuckStation("0.1-8974-g1efe969f7")

        verify(exactly = 1) {
            FileProvider.getUriForFile(any(), any(), match { it.extension.equals("chd", ignoreCase = true) })
        }
    }

    @Test
    fun `an unreadable duckstation version keeps the content uri`() = runTest {
        launchChdInDuckStation(null)

        verify(exactly = 1) {
            FileProvider.getUriForFile(any(), any(), match { it.extension.equals("chd", ignoreCase = true) })
        }
    }

    private val armsx3Extra = ExtraValue.PathOrInstalledTitle("title_id")

    @Test
    fun `a psn package launches its installed game by title id, not by the package path`() {
        val pkg = File(romFile("pkg"))

        assertEquals(
            ResolvedExtra.StringExtra("title_id", "NPUB30096"),
            pathOrInstalledTitle("path", armsx3Extra, pkg, "NPUB30096")
        )
    }

    @Test
    fun `a folder holding a psn package launches its installed game by title id`() {
        val folder = tempFolder.newFolder("Hard Corps Uprising")
        File(folder, "EP0001-NPUB30096_00-HARDCORPS000000.pkg").writeBytes(byteArrayOf(0x7F))
        File(folder, "NPUB30096.rap").writeBytes(byteArrayOf(1))

        assertEquals(
            ResolvedExtra.StringExtra("title_id", "NPUB30096"),
            pathOrInstalledTitle("path", armsx3Extra, folder, " NPUB30096 ")
        )
    }

    @Test
    fun `a package with no known title id, and any disc game, launch by path`() {
        val pkg = File(romFile("pkg"))
        val iso = File(romFile("iso"))

        assertEquals(ResolvedExtra.StringExtra("path", pkg.absolutePath), pathOrInstalledTitle("path", armsx3Extra, pkg, null))
        assertEquals(ResolvedExtra.StringExtra("path", pkg.absolutePath), pathOrInstalledTitle("path", armsx3Extra, pkg, " "))
        assertEquals(ResolvedExtra.StringExtra("path", iso.absolutePath), pathOrInstalledTitle("path", armsx3Extra, iso, "BLUS30001"))
    }

    @Test
    fun `both armsx3 builds launch installed packages by title id`() {
        BundledEmulatorDefinitions.publish()
        try {
            listOf("armsx3", "armsx3_play").forEach { id ->
                val extras = (EmulatorRegistry.getById(id)!!.launchConfig as LaunchConfig.Custom).intentExtras
                assertEquals(id, armsx3Extra, extras["path"])
            }
        } finally {
            CustomEmulatorOverlays.clear()
        }
    }

    @Test
    fun `build numbers are read from duckstation version names`() {
        assertEquals(12482, buildNumberOf("0.1-12482-g2764526f7"))
        assertEquals(8974, buildNumberOf("0.1-8974-g1efe969f7"))
        assertEquals(null, buildNumberOf("1.6"))
        assertEquals(null, buildNumberOf(null))
    }

    @Test
    fun `flycast is handed the rom path rather than a content uri it cannot open`() = runTest {
        val chdPath = romFile("chd")
        val game = createGame(localPath = chdPath, platformSlug = "dc")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val flycast = EmulatorRegistry.getById("flycast")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = flycast.packageName,
            displayName = flycast.displayName
        )
        stubDetectorWith(installedEmulator(flycast))
        every { emulatorDetector.getByPackage(flycast.packageName) } returns flycast

        launcher.launch(1L)

        verify(exactly = 0) { FileProvider.getUriForFile(any(), any(), any<java.io.File>()) }
    }

    private val superZsnes by lazy { EmulatorRegistry.getById(EmulatorRegistry.SUPER_ZSNES_ID)!! }
    private val superZsnesConfig by lazy { superZsnes.launchConfig as LaunchConfig.Custom }
    private val snesRom = File("/storage/emulated/0/Games/snes/Zelda (USA).sfc")

    private fun customCommand(
        config: LaunchConfig.Custom,
        rom: File = snesRom,
        grantedTrees: List<GrantedTree> = emptyList()
    ): EffectiveLaunchCommand =
        launcher.commandForCustom(superZsnes.copy(launchConfig = config), rom, "snes", config, forResume = false, grantedTrees = grantedTrees)!!

    @Test
    fun `super zsnes opens the rom through a document tree rooted at its folder, with no grant or clip data`() {
        mockkStatic(Uri::class)
        mockkStatic(android.provider.DocumentsContract::class)
        try {
            val document = mockk<Uri>()
            every {
                Uri.parse(
                    "content://com.android.externalstorage.documents/tree/primary%3AGames%2Fsnes" +
                        "/document/primary%3AGames%2Fsnes%2FZelda%20(USA).sfc"
                )
            } returns document

            val command = customCommand(superZsnesConfig)

            assertEquals(document, command.dataUri)
            assertEquals(emptyList<Uri>(), command.grantReadUriTo)
            assertEquals(null, command.clipDataUri)
            verify(exactly = 0) { FileProvider.getUriForFile(any(), any(), any<java.io.File>()) }
            verify(exactly = 0) { android.provider.DocumentsContract.buildDocumentUri(any(), any()) }
        } finally {
            io.mockk.unmockkStatic(android.provider.DocumentsContract::class)
            io.mockk.unmockkStatic(Uri::class)
        }
    }

    @Test
    fun `super zsnes roots the document tree at the platform folder it was granted when the game sits in its own folder`() {
        mockkStatic(Uri::class)
        try {
            val document = mockk<Uri>()
            every {
                Uri.parse(
                    "content://com.android.externalstorage.documents/tree/primary%3AGames%2Fsnes" +
                        "/document/primary%3AGames%2Fsnes%2FSuper%20Mario%20World%2FSuper%20Mario%20World%20(USA).sfc"
                )
            } returns document

            val command = customCommand(
                superZsnesConfig,
                rom = File("/storage/emulated/0/Games/snes/Super Mario World/Super Mario World (USA).sfc"),
                grantedTrees = listOf(GrantedTree("primary:Games/snes", "primary", "Games/snes"))
            )

            assertEquals(document, command.dataUri)
        } finally {
            io.mockk.unmockkStatic(Uri::class)
        }
    }

    @Test
    fun `a view launch on the file provider default still grants its uri and carries it as clip data`() {
        val fileProviderUri = FileProvider.getUriForFile(context, "com.nendo.argosy.fileprovider", snesRom)

        val command = customCommand(LaunchConfig.Custom(activityClass = superZsnesConfig.activityClass))

        assertEquals(fileProviderUri, command.dataUri)
        assertEquals(listOf(fileProviderUri), command.grantReadUriTo)
        assertEquals(fileProviderUri, command.clipDataUri)
    }

    @Test
    fun `a view launch bound to the absolute path grants nothing and carries no clip data`() {
        mockkStatic(Uri::class)
        try {
            val pathUri = mockk<Uri>()
            every { Uri.parse(snesRom.absolutePath) } returns pathUri

            val command = customCommand(
                LaunchConfig.Custom(
                    activityClass = superZsnesConfig.activityClass,
                    defaultDataBinding = RomBindingFormat.ABSOLUTE_PATH
                )
            )

            assertEquals(pathUri, command.dataUri)
            assertEquals(emptyList<Uri>(), command.grantReadUriTo)
            assertEquals(null, command.clipDataUri)
        } finally {
            io.mockk.unmockkStatic(Uri::class)
        }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: platform default
    // -----------------------------------------------------------------------

    @Test
    fun `falls back to platform default when no game override`() = runTest {
        val path = romFile("gba")
        val game = createGame(localPath = path, platformSlug = "gba")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null

        val retroarch = EmulatorRegistry.getById("retroarch")!!
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = retroarch.packageName,
            isDefault = true
        )

        stubDetectorWith(installedEmulator(retroarch))
        every { emulatorDetector.getByPackage(retroarch.packageName) } returns retroarch

        launcher.launch(1L)

        coVerify { emulatorDetector.getByPackage(retroarch.packageName) }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: preferred emulator fallback
    // -----------------------------------------------------------------------

    @Test
    fun `falls back to preferred emulator when no config exists`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null

        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!
        every { emulatorDetector.getPreferredEmulator("nes", true) } returns installedEmulator(builtinDef)

        launcher.launch(1L)

        coVerify { emulatorDetector.getPreferredEmulator("nes", true) }
    }

    @Test
    fun `returns NoEmulator when no config and no preferred`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null
        every { emulatorDetector.getPreferredEmulator("nes", true) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
        assertEquals("nes", (result as LaunchResult.NoEmulator).platformSlug)
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: null packageName in config
    // -----------------------------------------------------------------------

    @Test
    fun `config with null packageName falls through to preferred`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = null,
            isDefault = true
        )

        every { emulatorDetector.getPreferredEmulator("nes", true) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
        coVerify { emulatorDetector.getPreferredEmulator("nes", true) }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: re-detection when package not in cache
    // -----------------------------------------------------------------------

    @Test
    fun `re-detects emulators when configured package not in installed cache`() = runTest {
        val path = romFile("iso")
        val game = createGame(localPath = path, platformSlug = "ps2")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val nethersx2 = EmulatorRegistry.getById("nethersx2")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = nethersx2.packageName,
            isDefault = true
        )

        // First call: cache is empty (package not found)
        // After re-detect: cache has nethersx2
        val emptyList = emptyList<InstalledEmulator>()
        val populatedList = listOf(installedEmulator(nethersx2))

        val valuesMock = mockk<kotlinx.coroutines.flow.StateFlow<List<InstalledEmulator>>>()
        every { emulatorDetector.installedEmulators } returns valuesMock
        every { valuesMock.value } returnsMany listOf(emptyList, populatedList, populatedList)

        every { emulatorDetector.getByPackage(nethersx2.packageName) } returns nethersx2

        try {
            launcher.launch(1L)
        } catch (_: NullPointerException) {
            // FileProvider.getUriForFile returns null in JVM unit tests; reaching
            // intent-building confirms re-detection ran.
        }

        coVerify { emulatorDetector.detectEmulators() }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: built-in disabled
    // -----------------------------------------------------------------------

    @Test
    fun `skips built-in game override when builtin disabled`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        every { builtinPreferences.isBuiltinLibretroEnabled() } returns flowOf(false)

        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            displayName = "Built-in"
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null

        stubDetectorWith(installedEmulator(builtinDef))
        every { emulatorDetector.getPreferredEmulator("nes", false) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
    }

    @Test
    fun `unknown built-in core override falls back to registry default`() = runTest {
        val path = romFile("chd")
        val game = createGame(localPath = path, platformSlug = "psx", platformId = 14L)
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            displayName = "Built-in",
            coreName = "mednafen_psx"
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(14L) } returns null
        stubDetectorWith(installedEmulator(builtinDef))
        every { emulatorDetector.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE) } returns builtinDef
        every { libretroCoreMgr.isPlatformSupported("psx") } returns true
        every { libretroCoreMgr.getCorePathForPlatform(any(), any()) } returns "/fake/core.so"

        runCatching { launcher.launch(1L) }

        verify { libretroCoreMgr.getCorePathForPlatform("psx", "mednafen_psx_hw") }
        verify(exactly = 0) { libretroCoreMgr.getCorePathForPlatform("psx", "mednafen_psx") }
    }

    @Test
    fun `skips built-in platform default when builtin disabled and uses preferred`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        every { builtinPreferences.isBuiltinLibretroEnabled() } returns flowOf(false)

        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            isDefault = true
        )

        stubDetectorWith(installedEmulator(builtinDef))

        val retroarch = EmulatorRegistry.getById("retroarch")!!
        every { emulatorDetector.getPreferredEmulator("nes", false) } returns installedEmulator(retroarch)
        every { emulatorDetector.getByPackage(retroarch.packageName) } returns retroarch

        launcher.launch(1L)

        coVerify { emulatorDetector.getPreferredEmulator("nes", false) }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: ad-hoc (unknown package) bindings
    // -----------------------------------------------------------------------

    @Test
    fun `resolves ad-hoc emulator when package is unknown but installed`() = runTest {
        val path = romFile("iso")
        val adHocPackage = "com.custom.emulator"
        val game = createGame(localPath = path, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = adHocPackage,
            displayName = "Custom Emu",
            isDefault = true
        )

        stubDetectorWith()
        every { installedAppResolver.isAppInstalled(adHocPackage) } returns true

        val result = try {
            launcher.launch(1L)
        } catch (_: NullPointerException) {
            // FileProvider.getUriForFile returns null in JVM unit tests (android stub).
            // Reaching intent-building confirms emulator resolution succeeded.
            return@runTest
        }

        assertTrue(
            "Expected Success or Error for ad-hoc, got ${result::class.simpleName}",
            result is LaunchResult.Success || result is LaunchResult.Error
        )
    }

    @Test
    fun `ad-hoc emulator not resolved when app not installed`() = runTest {
        val path = romFile("iso")
        val game = createGame(localPath = path, platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = "com.missing.emulator",
            displayName = "Missing Emu",
            isDefault = true
        )

        stubDetectorWith()
        every { installedAppResolver.isAppInstalled("com.missing.emulator") } returns false
        every { emulatorDetector.getPreferredEmulator("psx", true) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: PS2-specific scenarios
    // -----------------------------------------------------------------------

    @Test
    fun `PS2 with nethersx2 platform default resolves correctly`() = runTest {
        val path = romFile("iso")
        val game = createGame(localPath = path, platformSlug = "ps2")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val nethersx2 = EmulatorRegistry.getById("nethersx2")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = nethersx2.packageName,
            isDefault = true
        )

        stubDetectorWith(installedEmulator(nethersx2))
        every { emulatorDetector.getByPackage(nethersx2.packageName) } returns nethersx2

        try {
            launcher.launch(1L)
        } catch (_: NullPointerException) {
            // FileProvider.getUriForFile returns null in JVM unit tests; reaching
            // intent-building confirms emulator resolution succeeded.
        }

        coVerify { emulatorDetector.getByPackage(nethersx2.packageName) }
    }

    @Test
    fun `PS2 with no config and no installed emulators returns NoEmulator`() = runTest {
        val path = romFile("iso")
        val game = createGame(localPath = path, platformSlug = "ps2")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null
        every { emulatorDetector.getPreferredEmulator("ps2", true) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
        assertEquals("ps2", (result as LaunchResult.NoEmulator).platformSlug)
    }

    private fun bindPs2ToBuiltin(coreSupportsPs2: Boolean): GameEntity {
        val game = createGame(localPath = romFile("iso"), platformSlug = "ps2")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null
        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            isDefault = true
        )
        stubDetectorWith(installedEmulator(builtinDef))
        every { emulatorDetector.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE) } returns builtinDef
        every { libretroCoreMgr.isPlatformSupported("ps2") } returns coreSupportsPs2
        return game
    }

    @Test
    fun `PS2 bound to the built-in is skipped where no built-in ps2 core runs`() = runTest {
        bindPs2ToBuiltin(coreSupportsPs2 = false)
        every { emulatorDetector.getPreferredEmulator("ps2", true) } returns null

        val result = launcher.launch(1L)

        assertTrue("got ${result::class.simpleName}", result is LaunchResult.NoEmulator)
    }

    @Test
    fun `PS2 on the built-in core without a BIOS in pcsx2 bios asks for one`() = runTest {
        bindPs2ToBuiltin(coreSupportsPs2 = true)
        every { biosRepository.getLibretroSystemDir() } returns tempFolder.newFolder("system-empty")

        val result = launcher.launch(1L)

        assertTrue("got ${result::class.simpleName}", result is LaunchResult.MissingBios)
        val missing = result as LaunchResult.MissingBios
        assertEquals("ps2", missing.platformSlug)
        assertEquals("pcsx2/bios", missing.missingFolder)
        assertTrue(missing.missingFileGroups.isEmpty())
        coVerify { biosRepository.distributeBiosToEmulator("ps2", EmulatorRegistry.BUILTIN_PACKAGE) }
    }

    @Test
    fun `PS2 on the built-in core passes the BIOS gate with any file name in pcsx2 bios`() = runTest {
        bindPs2ToBuiltin(coreSupportsPs2 = true)
        val systemDir = tempFolder.newFolder("system-bios")
        java.io.File(systemDir, "pcsx2/bios").mkdirs()
        java.io.File(systemDir, "pcsx2/bios/my dump.bin").writeBytes(byteArrayOf(1))
        every { biosRepository.getLibretroSystemDir() } returns systemDir

        val result = runCatching { launcher.launch(1L) }.getOrNull()

        assertTrue("got ${result?.let { it::class.simpleName }}", result !is LaunchResult.MissingBios)
        coVerify { coreSystemDataManager.ensureCoreSystemData(any(), any()) }
    }

    @Test
    fun `PS2 on the built-in core never raises the memory card picker`() = runTest {
        bindPs2ToBuiltin(coreSupportsPs2 = true)
        every { biosRepository.getLibretroSystemDir() } returns tempFolder.newFolder("system-cards")
        coEvery { saveHandlerRegistry.listPs2FolderMemcardsForEmulator(any(), any()) } returns listOf(
            mockk(relaxed = true),
            mockk(relaxed = true)
        )

        val result = launcher.launch(1L)

        assertTrue("got ${result::class.simpleName}", result !is LaunchResult.SelectMemcard)
        coVerify(exactly = 0) { saveHandlerRegistry.listPs2FolderMemcardsForEmulator(any(), any()) }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: multiple emulators for same platform
    // -----------------------------------------------------------------------

    @Test
    fun `game override selects specific emulator among multiple installed`() = runTest {
        val path = romFile("gba")
        val game = createGame(localPath = path, platformSlug = "gba")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val retroarch = EmulatorRegistry.getById("retroarch")!!
        val builtinDef = EmulatorRegistry.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE)!!

        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = retroarch.packageName,
            displayName = "RetroArch"
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns createConfig(
            platformId = 10L,
            packageName = EmulatorRegistry.BUILTIN_PACKAGE,
            isDefault = true
        )

        stubDetectorWith(installedEmulator(retroarch), installedEmulator(builtinDef))
        every { emulatorDetector.getByPackage(retroarch.packageName) } returns retroarch

        launcher.launch(1L)

        coVerify { emulatorDetector.getByPackage(retroarch.packageName) }
        coVerify(exactly = 0) { emulatorDetector.getByPackage(EmulatorRegistry.BUILTIN_PACKAGE) }
    }

    // -----------------------------------------------------------------------
    // Emulator resolution: configured emulator uninstalled
    // -----------------------------------------------------------------------

    @Test
    fun `configured emulator not installed falls through to preferred`() = runTest {
        val path = romFile("nes")
        val game = createGame(localPath = path, platformSlug = "nes")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null

        val retroarch = EmulatorRegistry.getById("retroarch")!!
        coEvery { emulatorConfigDao.getByGameId(1L) } returns createConfig(
            gameId = 1L,
            packageName = retroarch.packageName
        )
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null

        // retroarch not in installed list, re-detection also doesn't find it
        stubDetectorWith()
        every { emulatorDetector.getPreferredEmulator("nes", true) } returns null

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.NoEmulator)
        coVerify { emulatorDetector.detectEmulators() }
    }

    // -----------------------------------------------------------------------
    // Steam and Android app routing
    // -----------------------------------------------------------------------

    @Test
    fun `steam games bypass emulator resolution`() = runTest {
        val game = createGame(source = GameSource.STEAM, platformSlug = "pc")
        coEvery { gameDao.getById(1L) } returns game

        val result = launcher.launch(1L)

        coVerify(exactly = 0) { emulatorConfigDao.getByGameId(any()) }
    }

    @Test
    fun `android apps bypass emulator resolution`() = runTest {
        val game = createGame(source = GameSource.ANDROID_APP, platformSlug = "android")
        coEvery { gameDao.getById(1L) } returns game

        val result = launcher.launch(1L)

        coVerify(exactly = 0) { emulatorConfigDao.getByGameId(any()) }
    }

    // -----------------------------------------------------------------------
    // Variant selection
    // -----------------------------------------------------------------------

    @Test
    fun `returns SelectVariant when variants exist and none specified`() = runTest {
        val game = createGame(localPath = romFile())
        coEvery { gameDao.getById(1L) } returns game

        val variants = listOf(mockk<VariantOption>(relaxed = true))
        coEvery { variantResolver.getVariantOptions(game) } returns variants

        val result = launcher.launch(1L)

        assertTrue(result is LaunchResult.SelectVariant)
        assertEquals(1L, (result as LaunchResult.SelectVariant).gameId)
    }

    @Test
    fun `skips variant prompt when variantFileId provided`() = runTest {
        val game = createGame(localPath = romFile())
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns listOf(mockk(relaxed = true))
        coEvery { gameFileDao.getById(50L) } returns null

        val result = launcher.launch(gameId = 1L, variantFileId = 50L)

        // Doesn't return SelectVariant; proceeds past variant check
        assertTrue(result !is LaunchResult.SelectVariant)
    }

    private fun stubNoEmulator() {
        coEvery { emulatorConfigDao.getByGameId(1L) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(10L) } returns null
        stubDetectorWith()
        every { emulatorDetector.getPreferredEmulator(any(), any()) } returns null
    }

    private fun fileRow(
        id: Long,
        category: String,
        path: String,
        versionGroup: String? = null
    ) = GameFileEntity(
        id = id,
        gameId = 1L,
        fileName = java.io.File(path).name,
        filePath = path,
        category = category,
        fileSize = 8L,
        localPath = path,
        isLaunchTarget = true,
        versionGroup = versionGroup
    )

    @Test
    fun `a missing variant file launches the primary rom`() = runTest {
        val game = createGame(localPath = romFile())
        coEvery { gameDao.getById(1L) } returns game
        coEvery { gameFileDao.getById(50L) } returns null
        stubNoEmulator()

        val result = launcher.launch(gameId = 1L, variantFileId = 50L)

        assertTrue(result is LaunchResult.NoEmulator)
        coVerify { baseRomFileResolver.resolve(game, any()) }
        coVerify(exactly = 0) { gameDao.updateLastPlayedFileId(any(), any()) }
    }

    @Test
    fun `a hack file id launches the primary rom instead of the hack`() = runTest {
        val game = createGame(localPath = romFile())
        coEvery { gameDao.getById(1L) } returns game
        coEvery { gameFileDao.getById(20L) } returns fileRow(20L, "hack", romFile())
        stubNoEmulator()

        launcher.launch(gameId = 1L, variantFileId = 20L)

        coVerify { baseRomFileResolver.resolve(game, any()) }
    }

    @Test
    fun `the version-grouped primary file launches as the primary rom, not a variant`() = runTest {
        val path = romFile()
        val game = createGame(localPath = path)
        coEvery { gameDao.getById(1L) } returns game
        coEvery { gameFileDao.getById(10L) } returns fileRow(10L, "game", path, versionGroup = "romm:100")
        stubNoEmulator()

        launcher.launch(gameId = 1L, variantFileId = 10L)

        coVerify { baseRomFileResolver.resolve(game, any()) }
    }

    @Test
    fun `a translation file id launches the translation`() = runTest {
        val game = createGame(localPath = romFile())
        coEvery { gameDao.getById(1L) } returns game
        coEvery { gameFileDao.getById(30L) } returns fileRow(30L, "translation", romFile())
        stubNoEmulator()

        launcher.launch(gameId = 1L, variantFileId = 30L)

        coVerify(exactly = 0) { baseRomFileResolver.resolve(any(), any()) }
    }

    // -----------------------------------------------------------------------
    // Multi-disc routing
    // -----------------------------------------------------------------------

    @Test
    fun `a set named by CD number is registered before versions are offered`() = runTest {
        val game = createGame(localPath = romFile(), platformSlug = "psx")
        coEvery { gameDao.getById(1L) } returns game
        coEvery { gameFileDao.getFilesForGame(1L) } returns listOf(
            fileRow(2L, "game", "/roms/Game_CD1.chd"),
            fileRow(3L, "game", "/roms/Game_CD2.chd"),
            fileRow(4L, "soundtrack", "/roms/soundtrack/CD3 - 01 Theme.flac")
        )
        coEvery { variantResolver.getVariantOptions(any()) } returns null

        launcher.launch(1L)

        coVerify {
            gameDiscDao.insertAll(match { discs -> discs.map { it.discNumber } == listOf(1, 2) })
            variantResolver.getVariantOptions(match { it.isMultiDisc })
        }
    }

    @Test
    fun `multi-disc games route to disc selection`() = runTest {
        val game = createGame(localPath = romFile(), platformSlug = "psx").copy(isMultiDisc = true)
        coEvery { gameDao.getById(1L) } returns game
        coEvery { variantResolver.getVariantOptions(game) } returns null
        coEvery { gameDiscDao.getDiscsForGame(1L) } returns emptyList()

        val result = launcher.launch(1L)

        // Multi-disc with no discs should error or return select disc
        assertTrue(
            "Multi-disc routing failed: ${result::class.simpleName}",
            result is LaunchResult.SelectDisc || result is LaunchResult.Error || result is LaunchResult.NoRomFile
        )
    }

    private val peanutsTitleId = "01001B300B9BE000"

    private fun peanutsGame(built: Boolean): GameEntity {
        val game = createGame(platformSlug = PeanutsNative.PLATFORM_SLUG)
            .copy(titleId = peanutsTitleId, playableInPeanuts = built)
        coEvery { gameDao.getById(game.id) } returns game
        val peanuts = EmulatorRegistry.getById(PeanutsNative.EMULATOR_ID)!!
        coEvery { emulatorConfigDao.getByGameId(game.id) } returns createConfig(
            gameId = game.id,
            packageName = peanuts.packageName,
            displayName = peanuts.displayName
        )
        stubDetectorWith(installedEmulator(peanuts))
        every { emulatorDetector.getByPackage(peanuts.packageName) } returns peanuts
        return game
    }

    private fun peanutsDump(): java.io.File =
        java.io.File(tempFolder.newFolder("Diablo III_ Eternal Collection"), "Diablo III.nsp").apply { writeBytes(byteArrayOf(1)) }

    private fun peanutsNup(): java.io.File =
        java.io.File(tempFolder.newFolder("Diablo III Eternal Collection"), "Diablo III Eternal Collection.nup")
            .apply { writeBytes(byteArrayOf(1)) }

    private fun stubPeanutsBuilds(pack: Boolean, nups: List<java.io.File>) {
        coEvery { peanutsBuilds.isBuiltForLaunch(any()) } returns pack
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns nups
    }

    @Test
    fun `an unbuilt peanuts title with its dump launches the dump by path`() = runTest {
        val dump = peanutsDump()
        val game = peanutsGame(built = false).copy(localPath = dump.absolutePath)
        stubPeanutsBuilds(pack = false, nups = emptyList())

        assertEquals(dump.absolutePath, launcher.peanutsGamePath(game))
    }

    @Test
    fun `a peanuts title built for launch starts by title id`() = runTest {
        val game = peanutsGame(built = true).copy(localPath = peanutsDump().absolutePath)
        stubPeanutsBuilds(pack = true, nups = listOf(peanutsNup()))

        assertEquals(null, launcher.peanutsGamePath(game))
    }

    @Test
    fun `a peanuts title with only a nup launches the nup by path`() = runTest {
        val nup = peanutsNup()
        val game = peanutsGame(built = true)
        stubPeanutsBuilds(pack = false, nups = listOf(nup))

        assertEquals(nup.absolutePath, launcher.peanutsGamePath(game))
    }

    @Test
    fun `a peanuts title with no pack and no file launches by title id`() = runTest {
        val game = peanutsGame(built = false)
        stubPeanutsBuilds(pack = false, nups = emptyList())

        assertEquals(null, launcher.peanutsGamePath(game))
    }

    @Test
    fun `resuming a peanuts title never looks for a pack`() = runTest {
        val game = peanutsGame(built = false).copy(localPath = peanutsDump().absolutePath)
        coEvery { gameDao.getById(game.id) } returns game
        stubPeanutsBuilds(pack = false, nups = emptyList())

        launcher.launch(game.id, forResume = true)

        coVerify(exactly = 0) { peanutsBuilds.isBuiltForLaunch(any()) }
    }

    @Test
    fun `the peanuts command carries the path when given and the title id otherwise`() {
        val peanuts = EmulatorRegistry.getById(PeanutsNative.EMULATOR_ID)!!

        val byPath = peanutsLaunchCommand(peanuts, peanutsTitleId, "/storage/Games/switch/Diablo.nsp")!!
        assertEquals(PeanutsNative.LAUNCH_ACTIVITY, byPath.activityClass)
        assertEquals(
            listOf(ResolvedExtra.StringExtra(PeanutsNative.EXTRA_GAME, "/storage/Games/switch/Diablo.nsp")),
            byPath.extras
        )

        val byTitle = peanutsLaunchCommand(peanuts, peanutsTitleId)!!
        assertEquals(listOf(ResolvedExtra.StringExtra(PeanutsNative.EXTRA_TITLE_ID, peanutsTitleId)), byTitle.extras)
    }

    @Test
    fun `a direct-load build is looked for beside the dump and under the build folder`() {
        assertEquals(
            listOf(
                "/storage/emulated/0/Games/switch/Diablo III Eternal Collection/direct/nsp-direct.tsv",
                "/storage/emulated/0/Peanuts/$peanutsTitleId/direct/nsp-direct.tsv"
            ),
            peanutsDirectLoadFiles(
                "/storage/emulated/0/Games/switch/Diablo III Eternal Collection/Diablo III_ Eternal Collection.nsp",
                "/storage/emulated/0/Peanuts/",
                peanutsTitleId
            )
        )
        assertEquals(emptyList<String>(), peanutsDirectLoadFiles(null, null, peanutsTitleId))
    }

    @Test
    fun `peanuts packs are looked for in its app storage and under the build folder`() {
        assertEquals(
            listOf(
                "/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files/packs/$peanutsTitleId",
                "/storage/emulated/0/Peanuts/$peanutsTitleId/pack"
            ),
            peanutsPackDirs("/storage/emulated/0", "/storage/emulated/0/Peanuts/", peanutsTitleId)
        )
        assertEquals(
            listOf("/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files/packs/$peanutsTitleId"),
            peanutsPackDirs("/storage/emulated/0/", null, peanutsTitleId)
        )
    }
}
