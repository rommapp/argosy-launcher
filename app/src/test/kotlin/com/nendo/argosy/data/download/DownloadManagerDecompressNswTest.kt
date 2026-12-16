package com.nendo.argosy.data.download

import com.nendo.argosy.data.download.nsz.NszDecompressor
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerDecompressNswTest {

    @get:Rule
    val storage = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val platformDao = mockk<PlatformDao>(relaxed = true)
    private val containerBytes = "compressed switch container".toByteArray()
    private val convertedBytes = "converted switch package".toByteArray()
    private lateinit var platformDir: File
    private lateinit var manager: DownloadManager

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val storageRoot = storage.newFolder("roms")
        platformDir = File(storageRoot, SWITCH).apply { mkdirs() }

        mockkObject(NszDecompressor)
        every { NszDecompressor.decompress(any(), any()) } answers {
            val input = firstArg<File>()
            File(input.parentFile, "${input.nameWithoutExtension}.nsp").apply { writeBytes(convertedBytes) }
        }

        coEvery { gameDao.getById(any()) } returns null
        coEvery { gameDao.getById(KEEPS_GAME) } returns game(KEEPS_GAME, KEEPS_PLATFORM)
        coEvery { gameDao.getById(CONVERTS_GAME) } returns game(CONVERTS_GAME, CONVERTS_PLATFORM)
        coEvery { gameDao.getById(UNSET_GAME) } returns game(UNSET_GAME, UNSET_PLATFORM)
        coEvery { platformDao.getDecompressNsw(KEEPS_PLATFORM) } returns false
        coEvery { platformDao.getDecompressNsw(CONVERTS_PLATFORM) } returns true
        coEvery { platformDao.getDecompressNsw(UNSET_PLATFORM) } returns null

        val romMRepository = mockk<RomMRepository>(relaxed = true)
        every { romMRepository.isConnected() } returns false
        every { romMRepository.connectionState } returns MutableStateFlow(ConnectionState.Disconnected)
        val preferences = mockk<StoragePreferencesRepository>(relaxed = true)
        every { preferences.preferences } returns flowOf(
            StoragePreferences(autoStartDownloads = false, romStoragePath = storageRoot.absolutePath)
        )
        val displayPreferences = mockk<DisplayPreferencesRepository>(relaxed = true)
        every { displayPreferences.preferences } returns flowOf(DisplayPreferences())

        manager = DownloadManager(
            gameDao = gameDao,
            gameDiscDao = mockk(relaxed = true),
            gameFileDao = mockk(relaxed = true),
            downloadQueueDao = mockk(relaxed = true),
            platformDao = platformDao,
            romMRepository = romMRepository,
            storagePreferencesRepository = preferences,
            displayPreferencesRepository = displayPreferences,
            soundManager = mockk(relaxed = true),
            m3uManager = mockk(relaxed = true),
            thermalManager = dagger.Lazy { mockk(relaxed = true) },
            mediaDownloadManager = dagger.Lazy { mockk(relaxed = true) },
            musicDirectoryManager = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            syncPreferencesRepository = mockk(relaxed = true),
            homeTileRepository = mockk(relaxed = true),
            homeTilePromptQueue = mockk(relaxed = true),
            customGridShapeStore = mockk(relaxed = true),
            extContentOrganizer = mockk(relaxed = true),
            romStagingManager = mockk(relaxed = true),
            platformFolderResolver = PlatformFolderResolver(mockk(relaxed = true), platformDao, gameDao, preferences),
            scope = CoroutineScope(testDispatcher)
        )
    }

    @After
    fun tearDown() {
        unmockkObject(NszDecompressor)
        Dispatchers.resetMain()
    }

    @Test
    fun `a switch platform set to keep compressed returns the untouched nsz`() = runTest {
        val result = File(process(KEEPS_GAME))

        assertEquals("nsz", result.extension)
        assertEquals(platformDir, result.parentFile?.parentFile)
        assertArrayEquals(containerBytes, result.readBytes())
        verify(exactly = 0) { NszDecompressor.decompress(any(), any()) }
    }

    @Test
    fun `a switch platform set to convert runs the nsz converter`() = runTest {
        val result = File(process(CONVERTS_GAME))

        assertEquals("nsp", result.extension)
        assertArrayEquals(convertedBytes, result.readBytes())
        verify(exactly = 1) {
            NszDecompressor.decompress(match { it.extension == "nsz" && it.parentFile?.parentFile == platformDir }, any())
        }
    }

    @Test
    fun `a platform row with no stored value converts`() = runTest {
        val result = File(process(UNSET_GAME))

        assertEquals("nsp", result.extension)
        verify(exactly = 1) { NszDecompressor.decompress(any(), any()) }
    }

    @Test
    fun `a missing game row converts without reading the platform`() = runTest {
        val result = File(process(MISSING_GAME))

        assertEquals("nsp", result.extension)
        verify(exactly = 1) { NszDecompressor.decompress(any(), any()) }
        coVerify(exactly = 0) { platformDao.getDecompressNsw(any()) }
    }

    private suspend fun process(gameId: Long): String {
        val downloaded = File(platformDir, "Game.nsz").apply { writeBytes(containerBytes) }
        return manager.processDownloadedFile(
            targetFile = downloaded,
            platformDir = platformDir,
            platformSlug = SWITCH,
            gameId = gameId,
            gameTitle = "Game"
        )
    }

    private fun game(id: Long, platformId: Long) = GameEntity(
        id = id,
        platformId = platformId,
        platformSlug = SWITCH,
        title = "Game",
        sortTitle = "game",
        localPath = null,
        fileOrigin = FileOrigin.ROMM_DOWNLOAD,
        rommId = null,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    private companion object {
        const val SWITCH = "switch"
        const val KEEPS_PLATFORM = 1L
        const val CONVERTS_PLATFORM = 2L
        const val UNSET_PLATFORM = 3L
        const val KEEPS_GAME = 10L
        const val CONVERTS_GAME = 11L
        const val UNSET_GAME = 12L
        const val MISSING_GAME = 14L
    }
}
