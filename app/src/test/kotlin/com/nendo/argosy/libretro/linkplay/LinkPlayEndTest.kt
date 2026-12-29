package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.netplay.LinkAnswer
import com.nendo.argosy.data.netplay.LinkGameCard
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomState
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.NetplayMeasuredLink
import com.nendo.argosy.data.netplay.NetplayPacket
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.netplay.RoomLink
import com.nendo.argosy.data.netplay.SaveMoment
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.ui.notification.InGameNotice
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LinkedGames
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class LinkPlayEndTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class Wire(override val userId: String) : RoomLink {
        lateinit var other: Wire
        override val incoming = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 4096)
        @Volatile var accepts: () -> Boolean = { true }
        @Volatile var isClosed = false

        override suspend fun send(packet: NetplayPacket) {
            if (!isClosed && accepts()) other.incoming.tryEmit(requireNotNull(NetplayPacket.deserialize(packet.serialize())))
        }

        override fun close() {
            isClosed = true
        }
    }

    private class Room : LinkRoom {
        lateinit var onLink: (RoomConnected) -> Unit
        override val state = MutableStateFlow<LinkRoomState>(LinkRoomState.Idle)
        override fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean) = Unit
        @Volatile var hasJoined = false
        override fun join(sessionId: String, hasConfirmed: Boolean) {
            hasJoined = true
        }
        override fun answer(userId: String, isAccepted: Boolean) = Unit
        override fun invite(userId: String) = Unit
        override fun onLinkLost() {
            state.value = LinkRoomState.Ended("connection_failed")
        }
        override fun leave() = Unit
    }

    private class Stage : LinkPlayStage {
        @Volatile var driver: LockstepDriver? = null
        val saves = ConcurrentLinkedQueue<SaveMoment>()
        override suspend fun load(games: LinkedGames, core: LinkCore): GLRetroView? = mockk()
        override fun consolesIn(view: GLRetroView, localConsole: Int, own: OwnSave, core: LinkCore): LinkedGame = mockk(relaxUnitFun = true) {
            every { framesPerSecond } returns 60.0
            every { numbersPerInput } returns 1
            every { hasFailed } returns false
            every { isSaving } returns false
            every { offer() } returns ByteArray(9)
            every { makeStart(any()) } returns ByteArray(100)
            every { loadStart(any()) } returns true
            every { checksum() } returns 1L
            every { savedMoment() } answers { saves.poll() }
            every { ownClockStart() } returns null
        }

        override fun play(driver: LockstepDriver) {
            this.driver = driver
        }

        override fun stop() {
            driver = null
        }
    }

    private inner class Player(join: LinkRoomToJoin?, val wire: Wire) {
        val room = Room()
        val stage = Stage()
        val notices = ConcurrentLinkedQueue<InGameNotice>()
        @Volatile private var folder: LinkMatchFolder? = null
        fun savedFrame(): Long? = folder?.saves?.decidedFrame
        private val matches = object : LinkMatchKeeper {
            override fun nextNumber(room: String) = 1
            override suspend fun begin(match: LinkMatch, live: ByteArray?) =
                LinkMatchFolder(File(temp.newFolder(), match.key)).also {
                    it.begin(match, live)
                    folder = it
                }
            override suspend fun finish(folder: LinkMatchFolder) = folder.settle({ true }, { true })
        }
        private val session = object : LinkPlaySession {
            override fun start() = Unit
            override suspend fun end() = Unit
        }
        private val save = LinkPlayerSave(temp.newFile().apply { writeBytes(ByteArray(4)) }, ByteArray(4),File(temp.root, "none.rtc"), null, isHardcore = false)
        val controller = LinkPlayController(
            game = LinkPlayGame(1, null, "Emerald", "gba", "/games/emerald.gba", "/saves", "gpsp"),
            join = join,
            parts = LinkPlayController.Parts(games, { save }, matches, showNotice = notices::add),
            stage = stage,
            session = session,
            openRoom = { onLink -> room.also { it.onLink = onLink } }
        )

        fun begin(roomId: String) {
            controller.start()
            if (!isHost) return until("joining") { room.hasJoined }
            until("ready") { controller.state.value == LinkPlayState.Choosing }
            room.state.value = LinkRoomState.Open(roomId, emptyList())
            until("open") { controller.state.value is LinkPlayState.Open }
        }

        private val isHost = join == null

        fun connect() {
            room.state.value = LinkRoomState.Connected(NetplayPerson(wire.userId, wire.userId, avatarColor = null))
            room.onLink(RoomConnected(wire, NetplayMeasuredLink(20, 2, "host")))
        }

        fun awaitEnd(): LinkPlayEnd {
            until("ended") { controller.state.value is LinkPlayState.Ended }
            return (controller.state.value as LinkPlayState.Ended).end
        }
    }

    private val games = mockk<LinkGames>()
    private lateinit var host: Player
    private lateinit var guest: Player
    @Volatile private var isRunning = true

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Default.limitedParallelism(1))
        coEvery { games.corePath(any(), any(), any()) } returns "/cores/gpsp.so"
        coEvery { games.cardOf(any(), any(), any(), any()) } returns LinkGameCard("Emerald", 1, "gba", "aa", 16, "core")
        coEvery { games.check(any(), any(), any(), any()) } returns LinkGames.Checked(LinkAnswer.READY, "/games/emerald.gba")
        val wires = listOf(Wire("Ben"), Wire("Ana"))
        wires[0].other = wires[1]
        wires[1].other = wires[0]
        host = Player(join = null, wires[0])
        guest = Player(LinkRoomToJoin("room-1", "Ana", "core", hasConfirmed = false), wires[1])
        thread(isDaemon = true) {
            while (isRunning) {
                host.stage.driver?.tick()
                guest.stage.driver?.tick()
                Thread.sleep(4)
            }
        }
        val players = listOf(host, guest)
        players.forEach { it.begin("room-1") }
        players.forEach { it.connect() }
        until("both playing") { players.all { it.controller.state.value is LinkPlayState.Playing } }
    }

    @After
    fun tearDown() {
        isRunning = false
        Dispatchers.resetMain()
    }

    private fun until(what: String, isTrue: () -> Boolean) {
        repeat(2_000) {
            if (isTrue()) return
            Thread.sleep(5)
        }
        throw AssertionError("not $what: ${host.controller.state.value} and ${guest.controller.state.value}")
    }

    private fun lose(percent: Int) = listOf(host, guest).forEach { player ->
        val random = Random(4)
        player.wire.accepts = { random.nextInt(100) >= percent }
    }

    @Test
    fun `the host is told once who joined, and both see the other's game and ping`() {
        until("measured") { listOf(host, guest).all { it.controller.partner.value?.averagePingMs != null } }
        assertEquals(listOf(NotificationText.Raw("Ben")), host.notices.map { it.body })
        assertTrue(guest.notices.isEmpty())
        listOf(host, guest).forEach { assertEquals("Emerald", it.controller.partner.value?.game) }
    }

    @Test
    fun `a friend who quits over a bad connection is said to have left`() {
        lose(percent = 60)
        guest.controller.leave()
        assertEquals(LinkPlayEnd.PARTNER_LEFT, host.awaitEnd())
        assertEquals(LinkPlayEnd.YOU_LEFT, guest.awaitEnd())
        until("closed") { host.wire.isClosed && guest.wire.isClosed }
    }

    @Test
    fun `a goodbye outlives the screen that was closed`() {
        guest.wire.accepts = { false }
        guest.controller.close()
        Thread.sleep(300)
        assertTrue("the link went before the goodbye", !guest.wire.isClosed)
        guest.wire.accepts = { true }
        assertEquals(LinkPlayEnd.PARTNER_LEFT, host.awaitEnd())
        until("closed") { guest.wire.isClosed }
    }

    @Test
    fun `a friend is said to have left when only the server can still tell`() {
        guest.wire.accepts = { false }
        host.room.state.value = LinkRoomState.Ended("guest_left")
        assertEquals(LinkPlayEnd.PARTNER_LEFT, host.awaitEnd())
    }

    @Test
    fun `a connection that carries nothing any more ends the match by itself`() {
        val startedAt = TimeSource.Monotonic.markNow()
        lose(percent = 100)
        assertEquals(listOf(LinkPlayEnd.LOST, LinkPlayEnd.LOST), listOf(host.awaitEnd(), guest.awaitEnd()))
        assertTrue("took ${startedAt.elapsedNow()}", startedAt.elapsedNow() < 10.seconds)
    }

    @Test
    fun `a save the partner never had is said to count for nobody`() {
        fun save(frame: Long, owner: String) = SaveMoment(frame, checksum = frame, save = owner.toByteArray())
        host.stage.saves += save(1, "Ben1")
        guest.stage.saves += save(1, "Ana1")
        until("agreed") { host.savedFrame() == 1L && guest.savedFrame() == 1L }
        host.stage.saves += save(2, "Ben2")
        until("saved again") { host.stage.saves.isEmpty() }
        lose(percent = 100)
        val ended = listOf(host, guest).map {
            it.awaitEnd()
            it.controller.state.value as LinkPlayState.Ended
        }
        assertEquals(listOf(LinkSaveNote.KEPT, LinkSaveNote.KEPT), ended.map { it.save })
        assertEquals(listOf(true, false), ended.map { it.isLastSaveLost })
    }

    @Test
    fun `a room that ended on its own is still a lost connection`() {
        guest.wire.accepts = { false }
        host.room.state.value = LinkRoomState.Ended("disconnected")
        assertEquals(LinkPlayEnd.LOST, host.awaitEnd())
    }
}
