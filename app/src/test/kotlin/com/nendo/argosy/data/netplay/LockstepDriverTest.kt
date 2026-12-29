package com.nendo.argosy.data.netplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class LockstepDriverTest {

    private class ToyGame(val seed: Long, override val numbersPerInput: Int = 1) : LockstepGame {
        override var hasFailed = false
        private val random = Random(seed)
        override val framesPerSecond = 59.73
        var state = seed
        val history = ArrayList<Long>()
        val played = ArrayList<List<Int>>()

        override fun offer(): ByteArray = ByteBuffer.allocate(8).putLong(seed).array()

        var canStart = true

        override fun makeStart(offer: ByteArray): ByteArray? {
            if (!canStart) return null
            state = seed * 31 + ByteBuffer.wrap(offer).long
            return ByteBuffer.allocate(START_BYTES).putLong(state).array()
        }

        override fun loadStart(start: ByteArray): Boolean {
            if (!canStart) return false
            state = ByteBuffer.wrap(start).long
            return start.size == START_BYTES
        }

        override fun readInput(into: IntArray) = into.indices.forEach { into[it] = random.nextInt() }

        var duringStep: () -> Unit = {}

        override fun step(inputs: Array<IntArray>) {
            duringStep()
            history += state
            played += inputs.flatMap { it.toList() }
            state = inputs.fold(state) { total, input -> input.fold(total) { sum, value -> sum * 31 + value } }
        }

        override fun redraw() = Unit

        override fun checksum(): Long = state
    }

    private class Wire : RoomLink {
        lateinit var other: Wire
        val inbox = ArrayDeque<Pair<Long, NetplayPacket>>()
        val packets = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 4096)
        var accepts: (NetplayPacket) -> Boolean = { true }
        var delayTicks: () -> Long = { 0L }
        var now = 0L

        override val userId = "peer"
        override val incoming: Flow<NetplayPacket> = packets

        override suspend fun send(packet: NetplayPacket) {
            if (accepts(packet)) other.inbox += now + delayTicks() to requireNotNull(NetplayPacket.deserialize(packet.serialize()))
        }

        var isClosed = false

        override fun close() {
            isClosed = true
        }

        fun deliver() {
            val due = inbox.filter { it.first <= now }
            inbox.removeAll(due)
            due.forEach { packets.tryEmit(it.second) }
        }
    }

    private class Side(val game: ToyGame, val wire: Wire, scope: CoroutineScope, isHost: Boolean, delay: Int, clock: () -> Long) :
        LockstepDriver.Listener {
        var started = false
        var end: LockstepDriver.End? = null
        val waits = ArrayList<Boolean>()
        val driver = LockstepDriver(game, wire, scope, LockstepDriver.Side(isHost, delay), this, clock)

        override fun onStarted() { started = true }
        override fun onWaiting(isWaiting: Boolean) { waits += isWaiting }
        var lostLinks = 0
        override fun onLinkLost() { lostLinks++ }
        override fun onEnded(end: LockstepDriver.End) { this.end = end }
    }

    private class Match(delay: Int = 3, width: Int = 1) {
        private var ticks = 0L
        private val dispatcher = UnconfinedTestDispatcher()
        private val scope = CoroutineScope(dispatcher + Job())
        private var wires = newWires()
        val host = Side(ToyGame(11, width), wires[0], scope, isHost = true, delay) { ticks * TICK_NANOS }
        val guest = Side(ToyGame(22, width), wires[1], scope, isHost = false, DIFFERENT_DELAY) { ticks * TICK_NANOS }

        fun run(count: Int, hostRuns: (Long) -> Boolean = { true }) = repeat(count) {
            ticks++
            dispatcher.scheduler.advanceTimeBy(TICK_NANOS / 1_000_000)
            wires.forEach {
                it.now = ticks
                it.deliver()
            }
            if (hostRuns(ticks)) host.driver.tick()
            guest.driver.tick()
        }

        fun link(accepts: (NetplayPacket) -> Boolean, delayTicks: () -> Long = { 0L }) = wires.forEach {
            it.accepts = accepts
            it.delayTicks = delayTicks
        }

        private fun newWires() = List(2) { Wire() }.also { (a, b) ->
            a.other = b
            b.other = a
        }

        fun sendToHost(packet: NetplayPacket) {
            wires[0].inbox += ticks to requireNotNull(NetplayPacket.deserialize(packet.serialize()))
        }

        fun relink() {
            wires = newWires()
            host.driver.relink(wires[0])
            guest.driver.relink(wires[1])
        }

        fun isGuestLinkClosed() = wires[1].isClosed

        fun cancel() = scope.cancel()

        fun assertSame(atLeast: Int) {
            val frames = minOf(host.game.history.size, guest.game.history.size)
            assertTrue("only $frames frames ran", frames >= atLeast)
            assertEquals(host.game.history.take(frames), guest.game.history.take(frames))
            assertEquals(host.game.played.take(frames), guest.game.played.take(frames))
            assertNull(host.end)
            assertNull(guest.end)
        }
    }

    @Test
    fun `both devices play the same frames from the host's start`() {
        val match = Match()
        match.run(1200)
        assertTrue(match.host.started && match.guest.started)
        match.assertSame(atLeast = 560)
        assertEquals(11L * 31 + 22, match.guest.game.history.first())
    }

    @Test
    fun `the game keeps its own frame rate`() {
        val match = Match()
        match.run(100)
        val before = match.host.game.history.size
        match.run(1200)
        assertEquals(597.0, (match.host.game.history.size - before).toDouble(), 3.0)
    }

    @Test
    fun `input plays the host's delay after it is read`() {
        val match = Match(delay = 5)
        match.run(300)
        assertEquals(List(5) { listOf(0, 0) }, match.guest.game.played.take(5))
        assertTrue(match.guest.game.played[5].all { it != 0 })
    }

    @Test
    fun `lost and late packets never change the game`() {
        val random = Random(5)
        val match = Match(delay = 4, width = 3)
        match.link(accepts = { random.nextInt(10) != 0 }, delayTicks = { 6L + random.nextInt(12) })
        match.run(6000)
        match.assertSame(atLeast = 1500)
    }

    @Test
    fun `a silent connection pauses both games and says so, then they carry on`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.run(30)
        val paused = match.host.game.history.size
        match.run(300)
        assertEquals(paused, match.host.game.history.size)
        assertEquals(listOf(true), match.host.waits)
        assertEquals(listOf(true), match.guest.waits)
        match.link(accepts = { true })
        match.run(300)
        assertEquals(listOf(true, false), match.host.waits)
        match.assertSame(atLeast = paused + 100)
    }

    @Test
    fun `a match carries on over a new link after the old one died`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.run(100)
        val paused = match.host.game.history.size
        match.relink()
        match.run(400)
        match.assertSame(atLeast = paused + 150)
    }

    @Test
    fun `a device that can't start ends it on both before a frame is played`() {
        for (breaks in listOf<(Match) -> ToyGame>({ it.host.game }, { it.guest.game })) {
            val match = Match()
            breaks(match).canStart = false
            match.run(200)
            assertEquals(listOf(LockstepDriver.End.NO_START, LockstepDriver.End.NO_START), listOf(match.host.end, match.guest.end))
            assertEquals(0, match.host.game.played.size + match.guest.game.played.size)
        }
    }

    @Test
    fun `stopping waits for the frame that is running, so nothing is decided after it`() {
        val match = Match()
        match.run(400)
        val isInFrame = CountDownLatch(1)
        val mayFinish = CountDownLatch(1)
        match.host.game.duringStep = {
            isInFrame.countDown()
            mayFinish.await()
        }
        val playing = thread { match.run(10) }
        assertTrue(isInFrame.await(5, TimeUnit.SECONDS))
        val stopping = thread { match.host.driver.stop() }
        stopping.join(200)
        assertTrue("stop came back during a frame", stopping.isAlive)
        mayFinish.countDown()
        stopping.join(5_000)
        playing.join(5_000)
        assertFalse(stopping.isAlive)
        val frames = match.host.game.played.size
        match.run(10)
        assertEquals(frames, match.host.game.played.size)
    }

    @Test
    fun `a partner whose app started over ends the match, and cards from its own start don't`() {
        val match = Match()
        match.run(400)
        val card = LinkGameCard("Red", 1, "gb", "aa", 16, "core")
        match.sendToHost(LockstepPacket.Card(card, LinkAnswer.READY, match = 1, clock = null))
        match.run(10)
        assertNull(match.host.end)
        match.sendToHost(LockstepPacket.Card(card, answer = null, match = 2, clock = null))
        match.run(10)
        assertEquals(LockstepDriver.End.LEFT, match.host.end)
    }

    @Test
    fun `a new link also brings a match that hadn't started yet to its start`() {
        val match = Match()
        match.link(accepts = { false })
        match.run(100)
        match.relink()
        match.run(800)
        match.assertSame(atLeast = 100)
    }

    @Test
    fun `a device that stops drawing holds the other one at the same frame`() {
        val match = Match()
        match.run(400)
        match.run(600, hostRuns = { false })
        assertTrue(match.guest.game.history.size - match.host.game.history.size <= 4)
        match.run(400)
        match.assertSame(atLeast = 300)
    }

    @Test
    fun `games that stop being the same end the match on both devices`() {
        val match = Match()
        match.run(400)
        match.guest.game.state++
        match.run(400)
        assertEquals(LockstepDriver.End.DIFFERENT, match.host.end)
        assertEquals(LockstepDriver.End.DIFFERENT, match.guest.end)
        val stoppedAt = match.guest.game.history.size
        match.run(200)
        assertEquals(stoppedAt, match.guest.game.history.size)
    }

    @Test
    fun `a game that can't go on ends the match`() {
        val match = Match()
        match.run(400)
        match.host.game.hasFailed = true
        match.guest.game.hasFailed = true
        match.run(10)
        assertEquals(LockstepDriver.End.DIFFERENT, match.host.end)
        assertEquals(LockstepDriver.End.DIFFERENT, match.guest.end)
    }

    @Test
    fun `leaving ends the match for the other device`() {
        val match = Match()
        match.run(400)
        match.guest.driver.stop()
        match.run(10)
        assertEquals(LockstepDriver.End.LEFT, match.host.end)
        assertTrue("still telling a partner who answered", match.guest.wire.isClosed)
    }

    private fun ticksIn(seconds: Long) = (seconds * 1_000_000_000L / TICK_NANOS).toInt()

    @Test
    fun `a partner who still loads isn't a lost link, and one who stays silent longer is`() {
        val match = Match()
        match.link(accepts = { false })
        match.run(ticksIn(seconds = LockstepDriver.LOAD_LIMIT.inWholeSeconds + 5))
        assertEquals(0, match.host.lostLinks)
        match.run(ticksIn(seconds = 15))
        assertEquals(1, match.host.lostLinks)
        assertFalse(match.host.started)
    }

    @Test
    fun `silence in a running match is a lost link after eight seconds`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.run(ticksIn(seconds = 7))
        assertEquals(0, match.host.lostLinks)
        match.run(ticksIn(seconds = 2))
        assertEquals(1, match.host.lostLinks)
        assertEquals(1, match.guest.lostLinks)
    }

    @Test
    fun `a very unsteady link that loses nine packets in ten slows the match and never stops it`() {
        val random = Random(5)
        val match = Match(delay = LockstepDriver.MAX_DELAY)
        match.run(400)
        match.link(accepts = { random.nextInt(10) == 0 }, delayTicks = { 6L + random.nextInt(40) })
        val before = match.host.game.history.size
        match.run(ticksIn(seconds = 60))
        match.assertSame(atLeast = before + 60 * 25)
        assertEquals(0, match.host.lostLinks + match.guest.lostLinks)
    }

    @Test
    fun `a goodbye that got lost is said again until the partner hears it`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.guest.driver.stop()
        match.run(60)
        assertNull(match.host.end)
        match.link(accepts = { true })
        match.run(20)
        assertEquals(LockstepDriver.End.LEFT, match.host.end)
        assertTrue(match.guest.wire.isClosed)
    }

    @Test
    fun `a partner who can't be reached is told for a second`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.guest.driver.stop()
        match.run(100)
        assertFalse(match.guest.wire.isClosed)
        match.run(50)
        assertTrue(match.guest.wire.isClosed)
    }

    @Test
    fun `a player who quits right after a reconnect says goodbye over the new link`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.run(100)
        match.relink()
        match.guest.driver.stop()
        match.run(20)
        assertEquals(LockstepDriver.End.LEFT, match.host.end)
        assertTrue(match.guest.wire.isClosed && match.isGuestLinkClosed())
    }

    @Test
    fun `a new link that comes after the match is over is closed`() {
        val match = Match()
        match.run(400)
        match.guest.driver.stop()
        match.relink()
        assertTrue(match.isGuestLinkClosed())
    }

    @Test
    fun `a match that is cut short during its goodbye closes its link`() {
        val match = Match()
        match.run(400)
        match.link(accepts = { false })
        match.guest.driver.stop()
        match.run(10)
        assertFalse(match.guest.wire.isClosed)
        match.cancel()
        assertTrue(match.guest.wire.isClosed)
        match.host.driver.stop()
        assertTrue(match.host.wire.isClosed)
    }

    @Test
    fun `the partner hears why it ended when the first word got lost`() {
        val match = Match()
        match.host.game.canStart = false
        var lost = 0
        match.link(accepts = { it !is LockstepPacket.CannotStart || ++lost > 3 })
        match.run(100)
        assertEquals(LockstepDriver.End.NO_START, match.host.end)
        assertNull(match.guest.end)
        match.host.driver.stop()
        match.run(60)
        assertEquals(LockstepDriver.End.NO_START, match.guest.end)
    }

    @Test
    fun `the shared start arrives over a bad connection`() {
        val random = Random(9)
        val match = Match()
        match.link(accepts = { random.nextInt(3) != 0 }, delayTicks = { 10L + random.nextInt(20) })
        match.run(6000)
        match.assertSame(atLeast = 300)
    }

    @Test
    fun `packets survive the wire`() {
        val sent = LockstepPacket.Inputs(from = 7, ack = 9, width = 3, values = IntArray(6) { it * -1000 })
        val read = NetplayPacket.deserialize(sent.serialize()) as LockstepPacket.Inputs
        assertEquals(listOf(7L, 9L), listOf(read.from, read.ack))
        assertArrayEquals(sent.values, read.values)
        for (packet in listOf(LockstepPacket.StartLoaded, LockstepPacket.GamesDiffer, LockstepPacket.CannotStart, LockstepPacket.Check(4, -5))) {
            assertEquals(packet, NetplayPacket.deserialize(packet.serialize()))
        }
    }

    @Test
    fun `a packet with impossible sizes is dropped`() {
        val sent = LockstepPacket.Inputs(from = 7, ack = 9, width = 1, values = intArrayOf(1)).serialize()
        sent[sent.size - 5] = 61
        assertNull(NetplayPacket.deserialize(sent))
        sent[sent.size - 5] = 2
        assertNull(NetplayPacket.deserialize(sent))
    }

    @Test
    fun `the delay grows with the connection's`() {
        assertEquals(3, LockstepDriver.delayFor(rttMs = 4, jitterMs = 1, framesPerSecond = 60.0))
        assertEquals(3, LockstepDriver.delayFor(rttMs = 40, jitterMs = 5, framesPerSecond = 60.0))
        assertEquals(5, LockstepDriver.delayFor(rttMs = 100, jitterMs = 10, framesPerSecond = 60.0))
        assertEquals(LockstepDriver.MAX_DELAY, LockstepDriver.delayFor(rttMs = 900, jitterMs = 80, framesPerSecond = 60.0))
        assertEquals(LockstepDriver.MAX_DELAY, LockstepDriver.delayFor(rttMs = 60, jitterMs = 5_000, framesPerSecond = 60.0))
        assertEquals(15, LockstepDriver.MAX_DELAY)
    }

    private companion object {
        const val START_BYTES = 40_000
        const val DIFFERENT_DELAY = 9
        const val TICK_NANOS = 8_333_333L
    }
}
