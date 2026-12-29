package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoomEntry
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.libretro.NetplaySupportLevel
import io.mockk.coVerify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NetplayPreflightCheckerTest {

    private val library = NetplayTestLibrary()

    private val supportedDescriptor = CoreDescriptor(
        coreId = "snes9x",
        netplaySupport = NetplaySupportLevel.SUPPORTED,
        supportedPlatforms = setOf("snes")
    )

    private val unsupportedDescriptor = CoreDescriptor(
        coreId = "mupen",
        netplaySupport = NetplaySupportLevel.UNSUPPORTED,
        supportedPlatforms = setOf("n64")
    )

    private fun session(
        coreId: String = "snes9x",
        igdb: Int? = 1234,
        romHash: String = "rom-hash-match",
        coreHash: String = "core-hash-match"
    ) = NetplaySession(
        sessionId = "session-1",
        gameIgdbId = igdb,
        gameTitle = "Super Mario World",
        coreId = coreId,
        romHashPrefix = romHash,
        coreHash = coreHash,
        joinable = true,
        protocolVersion = 1
    )

    private fun ownGame(hash: String?, igdbId: Long? = 1234, platformSlug: String = "snes", name: String = "mario.sfc") {
        val rom = File("/games/$name")
        library.file(library.game("Super Mario World", rom, platformSlug, igdbId), rom, hash)
    }

    private fun checker(
        coreHashLookup: CoreHashLookup = CoreHashLookup { "core-hash-match" },
        romHashProvider: RomHashProvider = RomHashProvider { null },
        coreRegistry: CoreRegistryAdapter = CoreRegistryAdapter { coreId ->
            when (coreId) {
                "snes9x" -> supportedDescriptor
                "mupen" -> unsupportedDescriptor
                else -> null
            }
        }
    ) = NetplayPreflightChecker(
        gameDao = library.gameDao,
        gameFileDao = library.gameFileDao,
        coreHashLookup = coreHashLookup,
        romHashProvider = romHashProvider,
        coreRegistry = coreRegistry
    )

    @Test
    fun `a link room takes the cores that can link, and an ordinary room doesn't take those`() = runTest {
        val checker = checker(coreRegistry = CoreRegistryAdapter { CoreDescriptor(it, NetplaySupportLevel.UNSUPPORTED, setOf("gba")) })
        val link = NetplayRoomEntry(NetplayRole.PLAYER, needsConfirmation = false, isLink = true)

        assertTrue(checker.resolveCoreStep(session(coreId = "gpsp").copy(entry = link)) is CoreResolveResult.Ready)
        assertEquals(CoreResolveResult.Unsupported, checker.resolveCoreStep(session(coreId = "gpsp")))
        assertEquals(CoreResolveResult.Unsupported, checker.resolveCoreStep(session(coreId = "mgba").copy(entry = link)))
    }

    @Test
    fun `unknown core returns CoreNotSupported`() = runTest {
        assertEquals(NetplayPreflightResult.CoreNotSupported, checker().check(session(coreId = "unknown")))
    }

    @Test
    fun `unsupported core returns CoreNotSupported`() = runTest {
        assertEquals(NetplayPreflightResult.CoreNotSupported, checker().check(session(coreId = "mupen")))
    }

    @Test
    fun `a file that matches is joinable with an IGDB id on both sides, on one or on neither`() = runTest {
        for ((theirs, ours) in listOf(1234 to 1234L, null to 1234L, 1234 to null, null to null, 1234 to 99L)) {
            library.games.clear()
            library.files.clear()
            ownGame("rom-hash-match", igdbId = ours)
            val result = checker().check(session(igdb = theirs))
            assertEquals("room $theirs, game $ours", "/games/mario.sfc", (result as? NetplayPreflightResult.Joinable)?.localFilePath)
        }
    }

    @Test
    fun `a library without the game returns RomNotFound`() = runTest {
        assertEquals(NetplayPreflightResult.RomNotFound, checker().check(session()))
        library.game("Super Mario World", rom = null, igdbId = 1234)
        assertEquals(NetplayPreflightResult.RomNotFound, checker().check(session()))
    }

    @Test
    fun `a matching file on a platform the core can't play is not found`() = runTest {
        ownGame("rom-hash-match", platformSlug = "n64")
        assertEquals(NetplayPreflightResult.RomNotFound, checker().check(session()))
    }

    @Test
    fun `hash mismatch on cached hash returns RomVersionMismatch`() = runTest {
        ownGame("different-hash")
        assertEquals(NetplayPreflightResult.RomVersionMismatch, checker().check(session()))
    }

    @Test
    fun `joinable names the entry with the file when the library has several`() = runTest {
        library.game("Super Mario World", rom = null, igdbId = 1234)
        ownGame("different-hash", name = "other.sfc")
        ownGame("rom-hash-match")
        val result = checker().check(session())
        assertEquals(3L, (result as NetplayPreflightResult.Joinable).gameId)
    }

    @Test
    fun `on-demand hash computation persists and matches`() = runTest {
        ownGame(null)
        var reads = 0
        val result = checker(
            romHashProvider = RomHashProvider {
                reads++
                "rom-hash-match"
            }
        ).check(session())
        assertTrue(result is NetplayPreflightResult.Joinable)
        assertEquals(1, reads)
        coVerify { library.gameFileDao.updateRomHashPrefix(100, "rom-hash-match") }
    }

    @Test
    fun `another local core build doesn't stop a join`() = runTest {
        ownGame("rom-hash-match")
        for (build in listOf("different-core-hash", null)) {
            assertTrue(checker(coreHashLookup = CoreHashLookup { build }).check(session()) is NetplayPreflightResult.Joinable)
        }
    }

    @Test
    fun `uncomputable hash falls through to RomNotFound`() = runTest {
        ownGame(null)
        assertEquals(NetplayPreflightResult.RomNotFound, checker().check(session()))
    }

    @Test
    fun `without the file, only an IGDB id offers games to download`() = runTest {
        library.game("Super Mario World", rom = null, igdbId = 1234)
        assertEquals(1, checker().findCandidatesStep(session()).size)
        assertEquals(0, checker().findCandidatesStep(session(igdb = null)).size)
    }
}

private fun CoreHashLookup(lookup: (String) -> String?) = object : CoreHashLookup {
    override fun hashForCoreId(coreId: String): String? = lookup(coreId)
}

private fun RomHashProvider(compute: (File) -> String?) = object : RomHashProvider {
    override fun computeRomHashPrefix(file: File): String? = compute(file)
}

private fun CoreRegistryAdapter(find: (String) -> CoreDescriptor?) = object : CoreRegistryAdapter {
    override fun findCore(coreId: String): CoreDescriptor? = find(coreId)
}
