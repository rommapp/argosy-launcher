package com.nendo.argosy.data.netplay

import android.content.Context
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoomEntry
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.NetplayCoreResolution
import com.nendo.argosy.libretro.linkplay.LinkCore
import com.nendo.argosy.libretro.linkplay.LinkGames
import com.nendo.argosy.libretro.linkplay.LinkPlayLauncher
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class NetplayJoinByFileTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val library = NetplayTestLibrary()
    private val cores = mockk<LibretroCoreManager> {
        coEvery { resolveNetplayCorePath(any(), any()) } returns NetplayCoreResolution.Matched("/cores/core.so")
    }
    private val linkPlay = mockk<LinkPlayLauncher> {
        coEvery { partnersOf(any()) } coAnswers { listOf(firstArg<com.nendo.argosy.data.local.entity.GameEntity>()) + library.games.filter { it != firstArg() } }
        coEvery { prepare(any(), any()) } returns LinkPlayLauncher.Prepared.Ready(mockk())
    }
    private val launchGame = mockk<LaunchGameUseCase> {
        coEvery { this@mockk.invoke(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns LaunchResult.Cancelled
    }
    private val preflight by lazy {
        NetplayPreflightChecker(library.gameDao, library.gameFileDao, mockk(), DefaultRomHashProvider, DefaultCoreRegistryAdapter, cores)
    }
    private val service by lazy {
        NetplayJoinService(
            context = mockk(),
            preflight = preflight,
            gameDao = library.gameDao,
            gameFileDao = library.gameFileDao,
            platformDao = mockk { coEvery { getById(any()) } returns null },
            coreManager = cores,
            downloadManager = mockk(),
            launchGameUseCase = launchGame,
            gameArtDao = mockk<GameArtDao>(relaxed = true),
            socialService = mockk(),
            linkPlay = linkPlay
        )
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun rom(name: String, content: String = name): File = File(temp.root, name).apply { writeText(content) }

    private fun cartridge(name: String): File = File(temp.root, name).apply {
        writeBytes(ByteArray(0x8000).also {
            byteArrayOf(0xCE.toByte(), 0xED.toByte(), 0x66, 0x66).copyInto(it, 0x104)
            name.toByteArray().copyInto(it, 0x134)
            it[0x147] = 0x13
        })
    }

    private fun hashOf(file: File) = requireNotNull(RomHashComputer.computeRomHashPrefix(file))

    private fun room(hash: String, title: String, coreId: String = "snes9x", isLink: Boolean = false) = NetplaySession(
        sessionId = "room", gameIgdbId = null, gameTitle = title, coreId = coreId, romHashPrefix = hash, coreHash = "core",
        joinable = true, protocolVersion = 2, entry = NetplayRoomEntry(NetplayRole.PLAYER, needsConfirmation = false, isLink = isLink)
    )

    private fun join(room: NetplaySession, until: (NetplayJoinState) -> Boolean): NetplayJoinState = runBlocking {
        service.start(room, Friend("ana", "ana", "Ana", "#ffffff", "accepted"))
        withTimeout(10_000) { service.state.first(until) }
    }

    private fun failureOf(room: NetplaySession) = (join(room) { it is NetplayJoinState.Failed } as NetplayJoinState.Failed).failure

    @Test
    fun `an ordinary room without an IGDB id starts the version that has its file`() {
        val game = library.game("Zelda", rom("zelda.sfc"))
        val patched = library.file(game, rom("patched.sfc"), category = VariantCategory.PATCH)
        join(room(hashOf(rom("copy", "patched.sfc")), "Zelda Patched")) { it == NetplayJoinState.Idle }
        coVerify { launchGame.invoke(game.id, any(), any(), any(), patched.id,any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a room whose file the player lacks fails, and one that names no file isn't blamed on the game`() {
        library.game("Zelda", rom("zelda.sfc"))
        assertEquals(NetplayJoinFailure.GAME_NOT_FOUND, failureOf(room(hashOf(rom("other", "other")), "Other")))
        assertEquals(NetplayJoinFailure.ROOM_CLOSED, failureOf(room("", "Zelda")))
    }

    private fun assertGuestPlays(hosted: String, own: String, platform: String) {
        library.games.clear()
        library.game(own, cartridge(own), platform)
        library.game(hosted, cartridge(hosted), platform)
        val room = room(hashOf(File(temp.root, hosted)), "Hosted as another name", coreId = "gambatte", isLink = true)
        val asking = join(room) { ((it as? NetplayJoinState.VerifyingGame)?.sub as? VerifySubState.AmbiguousCandidates) != null }
        val choice = (asking as NetplayJoinState.VerifyingGame).sub as VerifySubState.AmbiguousCandidates
        assertTrue("asked for the host's game instead", choice.isOwnGame)
        val picked = choice.candidates.single { it.title == own }
        service.selectCandidate(picked.gameId)
        runBlocking { withTimeout(10_000) { service.state.first { it is NetplayJoinState.LaunchReady } } }
        coVerify { linkPlay.prepare(picked.gameId, any()) }
        service.reset()
    }

    @Test
    fun `a link room takes a guest with the other game of the pair, without IGDB ids`() {
        assertGuestPlays(hosted = "Red", own = "Blue", platform = "gb")
        assertGuestPlays(hosted = "Gold", own = "Silver", platform = "gbc")
        assertGuestPlays(hosted = "Silver", own = "Gold", platform = "gbc")
    }

    @Test
    fun `both players find the other's game of a pair by its file`() {
        val links = LinkGames(mockk<Context> { every { cacheDir } returns temp.root }, cores, mockk(), mockk(), preflight, mockk())
        for ((mine, theirs) in listOf("Red" to "Blue", "Blue" to "Red", "Gold" to "Silver", "Silver" to "Gold")) {
            val platform = if (mine in listOf("Red", "Blue")) "gb" else "gbc"
            library.games.clear()
            library.game("My $mine", cartridge(mine), platform)
            fun card(name: String) = LinkGameCard(name, null, platform, hashOf(cartridge(name)), cartridge(name).length(), "core")
            fun answer() = runBlocking { links.check(card(theirs), card(mine), File(temp.root, mine).path, LinkCore.GAMBATTE) }
            assertEquals(LinkAnswer.NO_GAME, answer().answer)
            library.game("My $theirs", cartridge(theirs), platform)
            assertEquals(LinkAnswer.READY, answer().answer)
            assertEquals(File(temp.root, theirs).path, answer().romPath)
        }
    }
}
