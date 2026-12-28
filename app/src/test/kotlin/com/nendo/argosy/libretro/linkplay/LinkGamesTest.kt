package com.nendo.argosy.libretro.linkplay

import android.content.Context
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.netplay.CoreHashCache
import com.nendo.argosy.data.netplay.GameVerifyResult
import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.NetplayPreflightChecker
import com.nendo.argosy.data.repository.GameRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LinkGamesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val context = mockk<Context>()
    private val preflight = mockk<NetplayPreflightChecker>()
    private val library = mockk<GameRepository>()
    private val hashes = mockk<CoreHashCache>()
    private val games by lazy { LinkGames(context, mockk(), hashes, preflight, library) }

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
