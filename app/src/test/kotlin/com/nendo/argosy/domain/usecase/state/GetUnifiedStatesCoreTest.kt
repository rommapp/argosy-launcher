package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMState
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.invoke
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * A caller that names no core, such as opening a game's page, still files what it downloads under
 * the core the game runs with.
 */
class GetUnifiedStatesCoreTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val manager = mockk<StateCacheManager>(relaxed = true)
    private val api = mockk<RomMApi>()
    private val game = GameEntity(
        id = GAME,
        platformId = 6L,
        platformSlug = "gba",
        title = "Ace Attorney 3",
        sortTitle = "ace attorney 3",
        localPath = "/roms/gba/Ace.gba",
        rommId = ROM,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )
    private val useCase = GetUnifiedStatesUseCase(
        stateCacheManager = manager,
        saveSyncRepository = mockk(relaxed = true) { every { getApi() } returns api },
        versionFiles = mainVersionFiles(mockk { coEvery { getById(GAME) } returns game }),
        coreVersionExtractor = mockk { coEvery { getCoreIdForEmulator("retroarch", game) } returns "mgba" },
        emulatorResolver = mockk { coEvery { getEmulatorIdForGame(GAME, 6L, "gba") } returns "retroarch" }
    )

    private val autosave = serverState(1L, channel = "autosave", core = "mgba")
    private val speedrun = serverState(2L, channel = "speedrun", core = "mgba")
    private val otherCore = serverState(3L, channel = "autosave", core = "vbam")

    @Before
    fun setUp() {
        coEvery { manager.checkServerStates(ROM, api) } returns listOf(autosave, speedrun, otherCore)
        coEvery { manager.getStateTombstones(GAME) } returns emptySet()
        coEvery { manager.getByGameAndEmulator(MAIN, any()) } returns emptyList()
        coEvery { manager.getStatesForCore(any(), any(), any(), any()) } returns emptyList()
        coEvery { manager.runningCore(GAME, "retroarch") } returns "mgba"
        every { manager.parseStateFileName(any()) } answers {
            StateCacheManager.ParsedStateFileName("Ace", firstArg<String>().substringAfter("].").substringBefore("."), 1)
        }
    }

    @Test
    fun `states download under the running core, and only the channel's own for that core`() = runTest {
        useCase(GAME, channelName = null)

        coVerify(exactly = 1) {
            manager.downloadStateFromRomM(1L, any(), api, MAIN, "gba", "retroarch", "mgba", autosave, "mgba")
        }
        coVerify(exactly = 1) {
            manager.downloadStateFromRomM(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify { manager.getStatesForCore(MAIN, "retroarch", null, "mgba") }
    }

    private fun serverState(id: Long, channel: String, core: String) = RomMState(
        id = id,
        romId = ROM,
        userId = 1L,
        emulator = core,
        fileName = "Ace [2026-12-18_03-38-32].$channel.state1",
        updatedAt = "2026-12-18T03:38:32Z"
    )

    private companion object {
        const val GAME = 962L
        const val ROM = 40L
        val MAIN = SaveVersionKeys.mainOf(GAME)
    }
}
