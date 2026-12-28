package com.nendo.argosy.libretro.linkplay

import android.content.Context
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.netplay.CoreHashCache
import com.nendo.argosy.data.netplay.GameVerifyResult
import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.libretro.CoreUpdateCheck
import com.nendo.argosy.libretro.LibretroCoreManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

class LinkGamesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val context = mockk<Context>()
    private val preflight = mockk<NetplayPreflightChecker>()
    private val library = mockk<GameRepository>()
    private val hashes = mockk<CoreHashCache>()
    private val cores = mockk<LibretroCoreManager>()
    private val updates = mockk<CoreUpdateCheck>()
    private val games by lazy { LinkGames(context, cores, updates, hashes, preflight, library) }

    private fun hostPath(installed: String?, hasUpdate: Boolean?, download: Result<File>): String? {
        var path = installed
        every { cores.getCorePathForCoreId("gpsp") } answers { path }
        coEvery { updates.hasUpdate(any()) } returns hasUpdate
        coEvery { cores.downloadCore(any()) } answers { download.also { it.onSuccess { file -> path = file.path } } }
        return runBlocking { games.corePath(LinkCore.GPSP, wantedHash = null) { downloads++ } }
    }

    private var downloads = 0

    @Test
    fun `nobody waits long to hear of a newer build`() {
        every { cores.getCorePathForCoreId("gpsp") } returns "/cores/old.so"
        coEvery { updates.hasUpdate(any()) } answers {
            Thread.sleep(3_000)
            true
        }
        games.longestUpdateCheck =100.milliseconds
        val startedAt = System.nanoTime()
        assertEquals("/cores/old.so", runBlocking { games.corePath(LinkCore.GPSP, wantedHash = null) { downloads++ } })
        assertTrue("waited too long", System.nanoTime() - startedAt < 2_000_000_000L)
        assertEquals(0, downloads)
    }

    @Test
    fun `a download goes on when the player stops waiting for it`() = runBlocking {
        val finished = CompletableDeferred<Unit>()
        every { cores.getCorePathForCoreId("gpsp") } returns null
        coEvery { cores.downloadCore(any()) } coAnswers {
            delay(500)
            finished.complete(Unit)
            Result.success(File("/cores/new.so"))
        }
        val hasBegun = CompletableDeferred<Unit>()
        val waiting = launch(Dispatchers.Default) { games.corePath(LinkCore.GPSP, wantedHash = null) { hasBegun.complete(Unit) } }
        hasBegun.await()
        waiting.cancelAndJoin()
        assertFalse("only stopped waiting after the download", finished.isCompleted)
        withTimeout(5_000) { finished.await() }
    }

    @Test
    fun `a host opens a room with the newest build`() {
        val newest = Result.success(File("/cores/new.so"))
        assertEquals("/cores/new.so", hostPath(installed = "/cores/old.so", hasUpdate = true, newest))
        assertEquals("/cores/new.so", hostPath(installed = null, hasUpdate = null, newest))
    }

    @Test
    fun `a host whose core can't be updated opens a room with the one it has`() {
        val failed = Result.failure<File>(IOException("no connection"))
        assertEquals("/cores/old.so", hostPath(installed = "/cores/old.so", hasUpdate = true, failed))
        assertNull(hostPath(installed = null, hasUpdate = null, failed))
    }

    @Test
    fun `nothing is downloaded without an update, or when nobody could be asked`() {
        for (answer in listOf(false, null)) {
            assertEquals("/cores/old.so", hostPath("/cores/old.so", answer, Result.success(File("/cores/new.so"))))
        }
        coVerify(exactly = 0) { cores.downloadCore(any()) }
    }

    @Before
    fun setUp() {
        every { context.cacheDir } returns temp.root
        coEvery { hashes.getHashForCore(any()) } returns "core"
        coEvery { library.getById(any()) } returns mockk<GameEntity>(relaxed = true) { every { igdbId } returns null }
    }

    private fun rom(name: String, type: Int) = File(temp.root, name).apply {
        writeBytes(ByteArray(0x8000).also {
            byteArrayOf(0xCE.toByte(), 0xED.toByte(), 0x66, 0x66).copyInto(it, 0x104)
            it[0x147] = type.toByte()
        })
    }

    private fun card(hash: String, size: Long) = LinkGameCard("Robopon", 1, "gbc", hash, size, "core")

    private fun answerTo(theirs: File): LinkAnswer = runBlocking {
        val here = mockk<GameEntity> { every { localPath } returns theirs.path }
        coEvery { preflight.findCandidatesStep(any()) } returns listOf(here)
        coEvery { preflight.verifyGameStep(here, "theirs") } returns GameVerifyResult.Matched(gameId = 2, localPath = theirs.path)
        games.check(card("theirs", theirs.length()), card("mine", 1), "/games/mine.gbc", LinkCore.GAMBATTE).answer
    }

    @Test
    fun `a device also refuses the partner's game when its chip can't be linked`() {
        assertEquals(LinkAnswer.READY, answerTo(rom("fine.gbc", type = 0x10)))
        assertEquals(LinkAnswer.CANNOT_LINK, answerTo(rom("huc3.gbc", type = 0xFE)))
    }

    @Test
    fun `a player brings no game that can't be linked`() = runBlocking {
        val brought = listOf(0x10, 0xFE).map { games.cardOf(1, rom("$it.gbc", it).path, "/cores/gambatte.so", LinkCore.GAMBATTE) != null }
        assertEquals(listOf(true, false), brought)
    }
}
