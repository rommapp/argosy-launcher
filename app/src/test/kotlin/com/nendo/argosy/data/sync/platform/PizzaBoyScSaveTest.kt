package com.nendo.argosy.data.sync.platform

import android.os.Environment
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.route
import com.nendo.sigil.SigilException
import com.nendo.sigil.SigilResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PizzaBoyScSaveTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private lateinit var tempDir: File
    private val connectionManager = mockk<RomMConnectionManager>(relaxed = true)

    @Before
    fun setUp() {
        tempDir = createTempDirectory("pizzaboy_sc").toFile()
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageDirectory() } returns tempDir
    }

    @After
    fun tearDown() {
        unmockkStatic(Environment::class)
        tempDir.deleteRecursively()
    }

    private fun handler(): SigilSaveHandler {
        val gameDao = mockk<GameDao>(relaxed = true)
        coEvery { gameDao.getById(GAME.id) } returns GAME
        return SigilSaveHandler(
            context = mockk(relaxed = true),
            versionFiles = mainVersionFiles(gameDao),
            emulatorResolver = mockk(relaxed = true) {
                coEvery { getEmulatorPackageForGame(any(), any(), any()) } returns PACKAGE
            },
            emulatorSaveConfigRepository = mockk(relaxed = true) {
                coEvery { resolveUserSavePath(any(), any(), any()) } returns tempDir.path
            },
            switchProfileParser = mockk(relaxed = true),
            titleDbRepository = mockk(relaxed = true),
            emulatorConfigDao = mockk(relaxed = true),
            fal = mockk<FileAccessLayer>(relaxed = true),
            connectionManager = { connectionManager },
            saveUnitResolver = mockk(relaxed = true),
            builtinSaveBase = mockk(relaxed = true),
            retroArchPathResolver = mockk(relaxed = true),
            sigilSyncStateDao = mockk(relaxed = true),
            syncPreferencesRepository = mockk(relaxed = true),
            cartFeatureScanner = mockk(relaxed = true),
            saveLocator = mockk(relaxed = true),
            titleIdReader = mockk(relaxed = true)
        )
    }

    @Test
    fun `a packed save goes through Sigil on servers with and without Sigil units`() = runTest {
        for (units in listOf(true, false)) {
            every { connectionManager.snapshotsEnabled() } returns units
            val handler = handler()

            assertEquals(SigilSaveHandler.PIZZABOY_SC_LAYOUT, handler.route(GAME.id, EMULATOR)?.layout)
            assertTrue(handler.routes(EMULATOR, "genesis"))
            assertFalse(handler.routes(EMULATOR, "sms"))
        }
    }

    @Test
    fun `the save memory in the ROM header reaches the identity and is read once`() {
        val rom = File(tempDir, "Shining Force (USA).md").apply { writeBytes(ByteArray(512)) }
        var reads = 0
        val memory = GenesisSaveMemory { reads++; HEADER }

        repeat(3) {
            val identity = memory.addTo(IDENTITY, rom)
            assertEquals("genesis", identity.platformSlug)
            assertEquals(0xF820L, identity.genesisRamType)
            assertEquals(0x200001L, identity.genesisRamStart)
            assertEquals(0x203FFFL, identity.genesisRamEnd)
        }
        assertEquals(1, reads)
    }

    @Test
    fun `a ROM that is missing or can't be read leaves the save memory unknown`() {
        val rom = File(tempDir, "Interleaved.smd").apply { writeBytes(ByteArray(512)) }
        val memory = GenesisSaveMemory { throw SigilException(SigilException.UNSUPPORTED_FORMAT, "no header") }

        assertEquals(IDENTITY, memory.addTo(IDENTITY, rom))
        assertEquals(IDENTITY, memory.addTo(IDENTITY, File(tempDir, "gone.md")))
        assertEquals(IDENTITY, memory.addTo(IDENTITY, null))
    }

    private companion object {
        const val EMULATOR = "pizza_boy_sc"
        const val PACKAGE = "it.dbtecno.pizzaboyscbasic"
        val GAME = GameEntity(
            id = 7L,
            platformId = 8L,
            platformSlug = "genesis",
            title = "Shining Force",
            sortTitle = "shining force",
            localPath = "/roms/Shining Force (USA).md",
            rommId = 70L,
            igdbId = null,
            source = GameSource.ROMM_SYNCED
        )
        val IDENTITY = SigilResult.persisted("genesis-slash-megadrive", "", "", 0)
        val HEADER = SigilResult.persisted(
            "genesis", "", "", 0, genesisRamType = 0xF820L, genesisRamStart = 0x200001L, genesisRamEnd = 0x203FFFL
        )
    }
}
