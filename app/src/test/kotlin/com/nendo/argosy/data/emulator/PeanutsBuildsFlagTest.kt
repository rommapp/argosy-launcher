package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.StoragePreferences
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PeanutsBuildsFlagTest {

    @get:Rule
    val buildFolder = TemporaryFolder()

    private val switchPlatformId = 1L
    private val builtGameId = 7L
    private val builtTitleId = "0100F2C0115B6000"

    private val bundled = BundledEmulatorDefinitions.layer()
    private val peanutsDef = bundled.emulatorsById.getValue(PeanutsNative.EMULATOR_ID)
    private val edenDef = bundled.emulatorsById.getValue("eden")

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorResolver = mockk<EmulatorResolver>()

    private fun peanutsBuilds(): PeanutsBuilds {
        buildFolder.newFile("game.nup")
        val prefs = mockk<StoragePreferences> { every { peanutsBuildPath } returns buildFolder.root.absolutePath }
        coEvery { gameDao.getWithTitleIdOnPlatforms(listOf(switchPlatformId)) } returns listOf(switchGame())
        return PeanutsBuilds(
            switchContentReader = SwitchContentReader(
                mockk {
                    every { extractTitleIdWithSource(any(), any(), any()) } returns TitleIdResult(builtTitleId, fromBinary = true)
                }
            ),
            gameDao = gameDao,
            platformDao = mockk<PlatformDao> { coEvery { getAllPlatforms() } returns listOf(switchPlatform()) },
            platformFolderResolver = mockk<PlatformFolderResolver> { coEvery { storageBase() } returns null },
            emulatorResolver = emulatorResolver,
            emulatorDetector = mockk {
                every { installedEmulators } returns MutableStateFlow(listOf(InstalledEmulator(peanutsDef, null, 0)))
            },
            emulatorConfigDao = mockk<EmulatorConfigDao>(relaxed = true),
            storagePreferencesRepository = mockk<StoragePreferencesRepository> { every { preferences } returns flowOf(prefs) },
            playSessionTracker = dagger.Lazy { mockk<PlaySessionTracker>(relaxed = true) },
            fileAccessLayer = mockk(relaxed = true)
        )
    }

    @Test
    fun `a flagged game that now resolves to Eden is written back to 0`() = runTest {
        coEvery { gameDao.getPlayableInPeanutsIds() } returns listOf(builtGameId)
        coEvery { emulatorResolver.resolveEmulatorForGame(builtGameId, switchPlatformId, "switch") } returns edenDef

        peanutsBuilds().refresh()

        coVerify { gameDao.setPlayableInPeanuts(listOf(builtGameId), false) }
        coVerify(exactly = 0) { gameDao.setPlayableInPeanuts(any(), true) }
    }

    @Test
    fun `a built game that resolves to Peanuts is written as 1`() = runTest {
        coEvery { gameDao.getPlayableInPeanutsIds() } returns emptyList()
        coEvery { emulatorResolver.resolveEmulatorForGame(builtGameId, switchPlatformId, "switch") } returns peanutsDef

        peanutsBuilds().refresh()

        coVerify { gameDao.setPlayableInPeanuts(listOf(builtGameId), true) }
        coVerify(exactly = 0) { gameDao.setPlayableInPeanuts(any(), false) }
    }

    @Test
    fun `an unchanged flag writes nothing`() = runTest {
        coEvery { gameDao.getPlayableInPeanutsIds() } returns listOf(builtGameId)
        coEvery { emulatorResolver.resolveEmulatorForGame(builtGameId, switchPlatformId, "switch") } returns peanutsDef

        peanutsBuilds().refresh()

        coVerify(exactly = 0) { gameDao.setPlayableInPeanuts(any(), any()) }
    }

    private fun switchPlatform() = PlatformEntity(
        id = switchPlatformId,
        slug = "switch",
        name = "Nintendo Switch",
        shortName = "Switch",
        romExtensions = ""
    )

    private fun switchGame() = GameEntity(
        id = builtGameId,
        platformId = switchPlatformId,
        platformSlug = "switch",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = 40L,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        titleId = builtTitleId
    )
}
