package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomState
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.LockstepPacket
import com.nendo.argosy.data.netplay.PlayerClock
import com.nendo.argosy.data.netplay.NetplayMeasuredLink
import com.nendo.argosy.data.netplay.NetplayPacket
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.netplay.RoomLink
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayPerson
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LinkedGames
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LinkPlayControllerTest {

    private class FakeRoom : LinkRoom {
        lateinit var onLink: (RoomConnected) -> Unit
        val calls = ArrayList<String>()
        override val state = MutableStateFlow<LinkRoomState>(LinkRoomState.Idle)
        override fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean) { calls += "open ${game.coreId} $access $isHidden" }
        override fun join(sessionId: String, hasConfirmed: Boolean) { calls += "join $sessionId" }
        override fun answer(userId: String, isAccepted: Boolean) { calls += "answer $userId $isAccepted" }
        override fun invite(userId: String) { calls += "invite $userId" }
        override fun onLinkLost() { calls += "link lost" }
        override fun leave() { calls += "leave" }
    }

    private class NoStage : LinkPlayStage {
        override suspend fun load(games: LinkedGames, core: LinkCore): GLRetroView? = null
        override fun play(driver: LockstepDriver) = Unit
        override fun stop() = Unit
    }

    private class CountingSession : LinkPlaySession {
        var changes = 0
        override fun start() { changes++ }
        override suspend fun end() { changes++ }
    }

    private class AnsweringLink(private val card: LinkGameCard, private val answer: LinkAnswer) : RoomLink {
        override val userId = "ana"
        override val incoming = flow<NetplayPacket> {
            while (true) {
                emit(LockstepPacket.Card(card, answer, match = 1, clock = PlayerClock.now()))
                delay(20)
            }
        }
        override suspend fun send(packet: NetplayPacket) = Unit
        override fun close() = Unit
    }

    private val main = UnconfinedTestDispatcher()
    private val games = mockk<LinkGames>()
    private val saves = mockk<LinkPlayerSaves>()
    private val matches = mockk<LinkMatches>()
    private val room = FakeRoom()
    private val session = CountingSession()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        every { matches.nextNumber(any()) } returns 1
        coEvery { saves.load(any()) } returns save(isHardcore = false)
        coEvery { games.corePath(any(), any(), any()) } returns "/cores/gpsp.so"
        coEvery { games.cardOf(any(), any(), any(), any()) } returns EMERALD
        coEvery { games.check(any(), any(), any(), any()) } returns LinkGames.Checked(LinkAnswer.READY, "/games/ruby.gba")
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun save(isHardcore: Boolean) = LinkPlayerSave(File("/saves/Emerald.srm"), ByteArray(4), File("/saves/Emerald.rtc"), null, isHardcore)

    private fun controller(join: LinkRoomToJoin? = null) = LinkPlayController(
        game = LinkPlayGame(1, null, "Emerald", "gba", "/games/emerald.gba", "/saves", "mgba"),
        join = join,
        parts = LinkPlayController.Parts(games, saves, matches),
        stage = NoStage(),
        session = session,
        openRoom = { onLink -> room.also { it.onLink = onLink } }
    ).also { it.start() }

    private fun LinkPlayController.await(isDone: (LinkPlayState) -> Boolean): LinkPlayState {
        repeat(500) {
            if (isDone(state.value)) return state.value
            main.scheduler.advanceTimeBy(50)
            Thread.sleep(5)
        }
        throw AssertionError("still ${state.value}")
    }

    private fun LinkPlayController.awaitEnd() = await { it is LinkPlayState.Ended } as LinkPlayState.Ended

    private fun connect(answer: LinkAnswer) {
        room.state.value = LinkRoomState.Connected(ANA)
        room.onLink(RoomConnected(AnsweringLink(RUBY, answer), NetplayMeasuredLink(20, 2, "host")))
    }

    @Test
    fun `a host picks who may join, and an invited friend is asked once the room is open`() {
        val controller = controller()
        assertEquals(LinkPlayState.Choosing, controller.state.value)
        controller.open(NetplayAccess.INVITE_ONLY, isHidden = true, friendId = "ana")
        room.state.value = LinkRoomState.Open("room-1", emptyList())
        room.state.value = LinkRoomState.Open("room-2", emptyList())
        assertEquals(listOf("open gpsp INVITE_ONLY true", "invite ana"), room.calls)
        assertEquals(LinkPlayState.Open(asking = null), controller.state.value)
    }

    @Test
    fun `a guest joins at once`() {
        controller(JOIN)
        assertEquals(listOf("join room-1"), room.calls)
    }

    @Test
    fun `a hardcore save is refused before any room opens`() {
        coEvery { saves.load(any()) } returns save(isHardcore = true)
        assertEquals(LinkPlayEnd.HARDCORE_SAVE, controller().awaitEnd().end)
        assertTrue(room.calls.none { it.startsWith("open") })
    }

    @Test
    fun `a core that can't be had is named differently for a host and a guest`() {
        coEvery { games.corePath(any(), any(), any()) } returns null
        assertEquals(LinkPlayEnd.NO_CORE, controller().awaitEnd().end)
        assertEquals(LinkPlayEnd.OTHER_CORE, controller(JOIN).awaitEnd().end)
    }

    @Test
    fun `the player is told which side lacks a game`() {
        coEvery { games.check(any(), any(), any(), any()) } returns LinkGames.Checked(LinkAnswer.NO_GAME)
        val mine = controller(JOIN)
        connect(LinkAnswer.READY)
        assertEquals(LinkPlayState.Ended(LinkPlayEnd.YOU_LACK_GAME, "Ana", game = "Ruby"), mine.awaitEnd())

        coEvery { games.check(any(), any(), any(), any()) } returns LinkGames.Checked(LinkAnswer.READY, "/games/ruby.gba")
        val theirs = controller(JOIN)
        connect(LinkAnswer.NO_GAME)
        assertEquals(LinkPlayEnd.PARTNER_LACKS_GAME, theirs.awaitEnd().end)
    }

    @Test
    fun `no match starts when the save can't be backed up`() {
        coEvery { matches.begin(any(), any()) } returns null
        val controller = controller(JOIN)
        connect(LinkAnswer.READY)
        assertEquals(LinkPlayEnd.NO_BACKUP, controller.awaitEnd().end)
        assertEquals(0, session.changes)
    }

    @Test
    fun `a refused room passes the server's reason on`() {
        val controller = controller(JOIN)
        room.state.value = LinkRoomState.Ended("session_full")
        assertEquals("session_full", controller.awaitEnd().let { it.roomReason.takeIf { _ -> it.end == LinkPlayEnd.ROOM } })
    }

    @Test
    fun `leaving while the core downloads closes at once and opens nothing later`() {
        val download = CompletableDeferred<String>()
        coEvery { games.corePath(any(), any(), any()) } coAnswers {
            thirdArg<() -> Unit>()()
            download.await()
        }
        val controller = controller(JOIN)
        controller.await { it == LinkPlayState.Working(LinkPlayStep.GETTING_CORE) }
        controller.leave()
        controller.await { it == LinkPlayState.Closed }
        download.complete("/cores/gpsp.so")
        main.scheduler.advanceUntilIdle()
        assertEquals(LinkPlayState.Closed, controller.state.value)
        assertTrue(room.calls.none { it.startsWith("join") })
    }

    @Test
    fun `leaving before a match just closes, without touching a save or a session`() {
        val controller = controller()
        controller.leave()
        controller.await { it == LinkPlayState.Closed }
        assertTrue("leave" in room.calls)
        assertEquals(0, session.changes)
        coVerify(exactly = 0) { matches.finish(any()) }
    }

    private companion object {
        val ANA = NetplayPerson("ana", "Ana", avatarColor = null)
        val JOIN = LinkRoomToJoin("room-1", "Ana", "core", hasConfirmed = false)
        val EMERALD = LinkGameCard("Emerald", 1, "gba", "aa", 16, "core")
        val RUBY = LinkGameCard("Ruby", 2, "gba", "bb", 16, "core")
    }
}
