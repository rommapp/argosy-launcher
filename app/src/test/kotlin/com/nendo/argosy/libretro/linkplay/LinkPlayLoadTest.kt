package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomState
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.LockstepPacket
import com.nendo.argosy.data.netplay.NetplayMeasuredLink
import com.nendo.argosy.data.netplay.NetplayPacket
import com.nendo.argosy.data.netplay.PlayerClock
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.netplay.RoomLink
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder.Settled
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LinkedGames
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class LinkPlayLoadTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class Room : LinkRoom {
        lateinit var onLink: (RoomConnected) -> Unit
        override val state = MutableStateFlow<LinkRoomState>(LinkRoomState.Idle)
        override fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean) = Unit
        @Volatile var hasJoined = false
        override fun join(sessionId: String, hasConfirmed: Boolean) { hasJoined = true }
        override fun answer(userId: String, isAccepted: Boolean) = Unit
        override fun invite(userId: String) = Unit
        override fun onLinkLost() = Unit
        override fun leave() = Unit
    }

    private class AnsweringLink : RoomLink {
        val sent = CopyOnWriteArrayList<NetplayPacket>()
        @Volatile var isClosed = false
        override val userId = "ana"
        override val incoming = flow<NetplayPacket> {
            while (true) {
                emit(LockstepPacket.Card(CARD, LinkAnswer.READY, match = 1, clock = PlayerClock.now()))
                delay(20)
            }
        }
        override suspend fun send(packet: NetplayPacket) { sent += packet }
        override fun close() { isClosed = true }
        val cards: Int get() = sent.count { it is LockstepPacket.Card }
    }

    private class SlowStage : LinkPlayStage {
        val loads = CopyOnWriteArrayList<CompletableDeferred<GLRetroView?>>()
        @Volatile var driver: LockstepDriver? = null
        override suspend fun load(games: LinkedGames, core: LinkCore): GLRetroView? =
            CompletableDeferred<GLRetroView?>().also { loads += it }.await()
        override fun consolesIn(view: GLRetroView, localConsole: Int, own: OwnSave, core: LinkCore): LinkedGame = mockk(relaxUnitFun = true) {
            every { framesPerSecond } returns 60.0
            every { numbersPerInput } returns 1
            every { offer() } returns ByteArray(9)
            every { ownClockStart() } returns null
        }
        override fun play(driver: LockstepDriver) { this.driver = driver }
        override fun stop() = Unit
    }

    private inner class Keeper : LinkMatchKeeper {
        val begun = CopyOnWriteArrayList<Int>()
        var settled = Settled.IN_PLACE
        override fun nextNumber(room: String) = 1 + begun.size
        override suspend fun begin(match: LinkMatch, live: ByteArray?): LinkMatchFolder {
            begun += match.with.number
            return mockk {
                every { saves } returns mockk(relaxed = true) { every { decidedFrame } returns 60L }
            }
        }
        override suspend fun finish(folder: LinkMatchFolder) = settled
    }

    private val games = mockk<LinkGames>()
    private val room = Room()
    private val stage = SlowStage()
    private val keeper = Keeper()
    private lateinit var controller: LinkPlayController

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Default.limitedParallelism(1))
        coEvery { games.corePath(any(), any(), any()) } returns "/cores/gpsp.so"
        coEvery { games.cardOf(any(), any(), any(), any()) } returns CARD
        coEvery { games.check(any(), any(), any(), any()) } returns LinkGames.Checked(LinkAnswer.READY, "/games/emerald.gba")
        val save = LinkPlayerSave(temp.newFile(), ByteArray(4), File(temp.root, "none.rtc"), null, isHardcore = false)
        controller = LinkPlayController(
            game = LinkPlayGame(1, null, "Emerald", "gba", "/games/emerald.gba", "/saves", "gpsp"),
            join = LinkRoomToJoin("room-1", "Ana", "core", hasConfirmed = false),
            parts = LinkPlayController.Parts(games, { save }, keeper),
            stage = stage,
            session = object : LinkPlaySession {
                override fun start() = Unit
                override suspend fun end() = Unit
            },
            openRoom = { onLink -> room.also { it.onLink = onLink } }
        )
        controller.start()
        until("joining") { room.hasJoined }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun until(what: String, isTrue: () -> Boolean) {
        repeat(1_000) {
            if (isTrue()) return
            Thread.sleep(5)
        }
        throw AssertionError("not $what: ${controller.state.value}")
    }

    private fun connect() = AnsweringLink().also {
        room.state.value = LinkRoomState.Connected(NetplayPerson("ana", "Ana", avatarColor = null))
        room.onLink(RoomConnected(it, NetplayMeasuredLink(20, 2, "host")))
    }

    @Test
    fun `a link that comes while the games load carries the same match`() {
        val first = connect()
        until("loading") { stage.loads.size == 1 }
        val second = connect()
        Thread.sleep(1_500)
        assertEquals("one load", 1, stage.loads.size)
        assertEquals("no new introduction", 0, second.cards)
        assertEquals(listOf(1), keeper.begun.toList())

        stage.loads.single().complete(mockk())
        until("playing") { stage.driver != null }
        stage.driver?.tick()
        until("offering over the new link") { second.sent.any { it is NetplayPacket.SnapshotChunk } }
        assertTrue("the old link stays open", first.isClosed)
        assertFalse(second.isClosed)
    }

    @Test
    fun `leaving while the games load closes the link`() {
        val link = connect()
        until("loading") { stage.loads.size == 1 }
        controller.leave()
        until("closed") { controller.state.value == LinkPlayState.Closed }
        assertTrue(link.isClosed)
    }

    @Test
    fun `a save that went to the history isn't called in place`() {
        keeper.settled = Settled.IN_HISTORY
        connect()
        until("loading") { stage.loads.size == 1 }
        stage.loads.single().complete(null)
        until("ended") { controller.state.value is LinkPlayState.Ended }
        assertEquals(LinkSaveNote.IN_HISTORY, (controller.state.value as LinkPlayState.Ended).save)
    }

    private companion object {
        val CARD = LinkGameCard("Emerald", 1, "gba", "aa", 16, "core")
    }
}
