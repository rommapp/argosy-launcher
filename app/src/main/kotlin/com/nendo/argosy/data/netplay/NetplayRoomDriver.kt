package com.nendo.argosy.data.netplay

import android.util.Log
import com.nendo.argosy.data.netplay.NetplayPacket.SessionControl
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.zip.CRC32

/**
 * Runs the game of a version 2 room for any number of players and spectators. The host decides
 * what every controller pressed on every frame. Players guess the buttons they haven't received
 * and correct the game when a guess was wrong. Spectators run only frames that are decided.
 */
class NetplayRoomDriver(
    private val game: RoomGame,
    private val scope: CoroutineScope,
    private val self: Self,
    private val listener: Listener,
    private val framePeriodNanos: Long = FRAME_PERIOD_NANOS
) : NetplayDriver {

    data class Self(val userId: String, val isHost: Boolean, val ports: Int)

    interface Listener {
        fun onSeatChanged(port: Int?)
        fun onLoaded()
        fun onWaiting(isWaiting: Boolean)
        fun onLinkLost(userId: String)
        fun onPassRequested(fromUserId: String, toUserId: String)
    }

    private class Guess(val state: ByteArray, val inputs: IntArray)

    private val commands = ConcurrentLinkedQueue<() -> Unit>()
    private var timeline = RoomTimeline(self.ports)
    private val seats = RoomSeats(self.ports)
    private val receivers = LinkedHashMap<String, RoomPeer>()
    private var source: RoomPeer? = null
    private var wantedSeats: Map<Int, String> = emptyMap()

    private val guesses = HashMap<Long, Guess>()
    private val pressed = HashMap<Long, Int>()
    private var pressedUntil = 0L
    private var port: Int? = null
    private var portFrom = 0L
    private var portUntil = Long.MAX_VALUE
    private var sole = LongRange.EMPTY
    private var seatTurn = 0

    private var hasLoaded = self.isHost
    private var needsState = false
    private var isResuming = false
    private var differences = 0
    private var isBuffering = true
    private var isCatchingUp = false
    private var behindTicks = 0
    private var stuckTicks = 0
    private var liveFrame = 0L
    private val ownHashes = HashMap<Long, Long>()
    private val sourceHashes = HashMap<Long, Long>()
    private var snapshots = SnapshotReceiver({ source?.send(it) }, ::loadState)

    private var ticks = 0L
    private var nextTickNanos = System.nanoTime()
    @Volatile private var stopped = false
    @Volatile override var lastRttNanos: Long = 0L
        private set
    @Volatile override var lastIncomingNanos: Long = System.nanoTime()
        private set
    @Volatile var currentFrame = 0L
        private set

    @Volatile var heldPort: Int? = null
        private set

    /**
     * Starts giving the game to the person at the other end of [link].
     */
    fun feed(link: RoomLink) = command {
        receivers.remove(link.userId)?.close(saysGoodbye = false)
        receivers[link.userId] = RoomPeer(link, scope)
    }

    /**
     * Gets the game from the person at the other end of [link] from now on.
     */
    fun follow(link: RoomLink) = command {
        source?.close(saysGoodbye = false)
        snapshots = SnapshotReceiver({ source?.send(it) }, ::loadState)
        seatTurn = 0
        portUntil = currentFrame
        sole = LongRange.EMPTY
        isResuming = hasLoaded
        source = RoomPeer(link, scope)
        askForGame()
    }

    fun unlink(userId: String) = command { drop(userId, saysGoodbye = true) }

    /**
     * Sets who should hold each controller. Only the host's word counts. Somebody new gets theirs
     * once their game has caught up, and the person before them plays until then.
     */
    fun setSeats(seats: Map<Int, String>) = command { wantedSeats = seats }

    fun passTo(userId: String) = command { source?.send(RoomPacket.PassTo(userId)) }

    private fun command(action: () -> Unit) {
        commands += action
    }

    override fun tick() {
        if (stopped) return
        val now = System.nanoTime()
        if (now < nextTickNanos) return game.redraw()
        nextTickNanos = maxOf(nextTickNanos + framePeriodNanos, now - framePeriodNanos)

        ticks++
        while (true) (commands.poll() ?: break)()
        receive()
        if (self.isHost) arrangeSeats()
        if (ticks % UPKEEP_TICKS == 0L) upkeep(now)
        correct()
        sendStates()
        advance()
        share()
        timeline.trim()
        if (ticks % LOG_TICKS == 0L) {
            Log.d(TAG, "frame=$currentFrame port=$port decided=${timeline.completeUntil - currentFrame} live=${liveFrame - currentFrame}")
        }
    }

    private fun advance() {
        updateSeat()
        val steps = if (!hasLoaded) 0 else if (port != null) playerSteps() else spectatorSteps()
        var ran = 0
        while (ran < steps && canRun()) {
            runFrame()
            ran++
        }
        if (ran == 0) game.redraw()
        if (port != null) press()
        noteWaiting(isStuck = ran == 0 && hasLoaded)
    }

    private fun noteWaiting(isStuck: Boolean) {
        val wasWaiting = stuckTicks >= WAITING_TICKS
        stuckTicks = if (isStuck) stuckTicks + 1 else 0
        val isWaiting = stuckTicks >= WAITING_TICKS
        if (isWaiting != wasWaiting) listener.onWaiting(isWaiting)
    }

    private fun canRun(): Boolean =
        if (port == null) currentFrame < timeline.completeUntil else currentFrame - timeline.completeUntil < GUESSED_FRAMES

    private fun playerSteps(): Int {
        if (self.isHost && wantsToLead()) return 1
        val behind = liveFrame - currentFrame
        behindTicks = if (behind >= BEHIND_FRAMES) behindTicks + 1 else 0
        if (behind >= GUESSED_FRAMES) return FAST_STEPS
        if (behindTicks > BEHIND_TICKS) isCatchingUp = true
        if (behind <= 1) isCatchingUp = false
        return if (isCatchingUp) 2 else 1
    }

    private fun wantsToLead(): Boolean = seats.ports.firstOrNull { seats.holderAt(it, currentFrame) != null } == port

    private fun spectatorSteps(): Int {
        val available = timeline.completeUntil - currentFrame
        if (available <= 0) isBuffering = true
        if (isBuffering && available < BUFFERED_FRAMES) return 0
        isBuffering = false
        if (available > 2 * BUFFERED_FRAMES) isCatchingUp = true
        if (available <= BUFFERED_FRAMES) isCatchingUp = false
        return if (available > FAR_BEHIND_FRAMES) FAST_STEPS else if (isCatchingUp) 2 else 1
    }

    private fun runFrame() {
        press()
        val inputs = inputsFor(currentFrame)
        if (currentFrame >= timeline.completeUntil) game.save(currentFrame)?.let { guesses[currentFrame] = Guess(it, inputs) }
        step(currentFrame, inputs)
        currentFrame++
    }

    private fun step(frame: Long, inputs: IntArray) {
        if (frame <= timeline.completeUntil && isChecked(frame)) game.save(frame)?.let { noteHash(frame, it) }
        game.step(inputs)
    }

    private fun inputsFor(frame: Long) = IntArray(self.ports) { each ->
        when {
            timeline.isKnown(frame, each) -> timeline.value(frame, each)
            each == port && frame in portFrom until portUntil -> pressed[frame] ?: 0
            else -> timeline.lastKnown(each)
        }
    }

    private fun press() {
        val held = port ?: return
        val delay = if (currentFrame + INPUT_DELAY in sole) 0 else INPUT_DELAY
        val buttons = game.buttons()
        pressedUntil = maxOf(pressedUntil, portFrom, timeline.completeUntil - GUESSED_FRAMES)
        while (pressedUntil <= currentFrame + delay && pressedUntil < portUntil) {
            pressed[pressedUntil] = buttons
            if (self.isHost) decide(pressedUntil, held, buttons) else if (pressedUntil in sole) decideAlone(pressedUntil, held, buttons)
            pressedUntil++
        }
        pressed.keys.removeAll { it < timeline.completeUntil - GUESSED_FRAMES }
    }

    private fun decideAlone(frame: Long, held: Int, buttons: Int) {
        for (each in 0 until self.ports) timeline.put(frame, each, if (each == held) buttons else 0)
    }

    private fun decide(frame: Long, held: Int, buttons: Int) {
        if (!timeline.put(frame, held, buttons)) return
        for (each in seats.ports) if (seats.holderAt(each, frame) == null) timeline.put(frame, each, 0)
    }

    private fun correct() {
        val wrong = guesses.keys.filter { frame ->
            val inputs = guesses.getValue(frame).inputs
            inputs.indices.any { timeline.isKnown(frame, it) && timeline.value(frame, it) != inputs[it] }
        }.minOrNull()
        for ((frame, guess) in guesses) {
            if (isChecked(frame) && frame <= timeline.completeUntil && frame <= (wrong ?: frame)) noteHash(frame, guess.state)
        }
        if (wrong != null) replayFrom(wrong)
        guesses.keys.removeAll { it < timeline.completeUntil }
    }

    private fun replayFrom(wrong: Long) {
        if (!game.load(guesses.getValue(wrong).state, wrong)) {
            needsState = !self.isHost
            return
        }
        for (frame in wrong until currentFrame) {
            val inputs = inputsFor(frame)
            if (frame >= timeline.completeUntil) game.save(frame)?.let { guesses[frame] = Guess(it, inputs) }
            step(frame, inputs)
        }
    }

    private fun updateSeat() {
        if (self.isHost) {
            val held = seats.portOf(self.userId)
            if (held != null && held != port) takeSeat(held, seats.finalFrom(held))
            port?.let { if (held == null) portUntil = seats.finalFrom(it) }
            sole = seats.soleRange(self.userId)
        }
        if (port != null && currentFrame >= portUntil) {
            port = null
            isBuffering = true
        }
        if (heldPort != port) {
            heldPort = port
            listener.onSeatChanged(port)
        }
    }

    private fun takeSeat(held: Int, from: Long) {
        port = held
        portFrom = from
        portUntil = Long.MAX_VALUE
        pressedUntil = from
        isCatchingUp = false
    }

    private fun arrangeSeats() {
        for (each in seats.ports) {
            val wanted = wantedSeats[each]
            if (wanted == seats.finalHolder(each)) continue
            val lead = maxOf(timeline.knownUntil, currentFrame) + SEAT_LEAD_FRAMES
            when {
                wanted == null -> release(each)
                seats.finalFrom(each) > currentFrame || seats.portOf(wanted) != null -> continue
                isCaughtUp(wanted) -> seats.give(each, wanted, if (isFirstSeat()) currentFrame else lead)
            }
        }
        seats.trim(timeline.completeUntil - RoomTimeline.KEPT_FRAMES)
        for (peer in receivers.values) {
            val held = seats.portOf(peer.userId)
            val from = if (held != null) seats.finalFrom(held) else peer.seat.port?.let(seats::finalFrom) ?: 0L
            peer.offerSeat(held, from, if (held != null) seats.soleRange(peer.userId) else LongRange.EMPTY)
        }
    }

    private fun isFirstSeat(): Boolean = seats.ports.all { seats.finalHolder(it) == null }

    private fun isCaughtUp(userId: String): Boolean {
        if (userId == self.userId) return true
        val peer = receivers[userId] ?: return false
        return peer.hasLoaded && peer.needs > timeline.completeUntil - CAUGHT_UP_FRAMES
    }

    private fun release(each: Int) {
        val holder = seats.finalHolder(each) ?: return
        seats.drop(holder, timeline::firstUnknown)
        fillEmptySeats()
    }

    private fun fillEmptySeats() {
        val until = timeline.knownUntil
        for (frame in timeline.completeUntil until until) {
            for (each in seats.ports) if (seats.holderAt(each, frame) == null) timeline.put(frame, each, 0)
        }
    }

    private fun receive() {
        source?.let { peer -> drain(peer) { fromSource(peer, it) } }
        for (peer in receivers.values.toList()) drain(peer) { fromReceiver(peer, it) }
        lastIncomingNanos = (source ?: receivers.values.maxByOrNull { it.lastIncomingNanos })?.lastIncomingNanos ?: lastIncomingNanos
        lastRttNanos = source?.lastRttNanos ?: receivers.values.maxOfOrNull { it.lastRttNanos } ?: 0L
        if (self.isHost) liveFrame = liveFrameOfHost()
    }

    private fun liveFrameOfHost(): Long {
        val leader = seats.ports.firstNotNullOfOrNull { seats.holderAt(it, currentFrame) }
        return if (leader == null || leader == self.userId) currentFrame else receivers[leader]?.frame ?: currentFrame
    }

    private inline fun drain(peer: RoomPeer, handle: (NetplayPacket) -> Unit) {
        while (true) {
            when (val packet = peer.incoming.tryReceive().getOrNull() ?: return) {
                is NetplayPacket.Ping -> peer.send(NetplayPacket.Pong(packet.timestampNanos))
                is NetplayPacket.Pong -> peer.lastRttNanos = (System.nanoTime() - packet.timestampNanos).coerceAtLeast(0L)
                is SessionControl.SnapshotAck -> peer.snapshots.onAck(packet)
                is SessionControl.Goodbye -> return lose(peer)
                else -> handle(packet)
            }
        }
    }

    private fun fromSource(peer: RoomPeer, packet: NetplayPacket) {
        when (packet) {
            is NetplayPacket.SnapshotChunk -> snapshots.onChunk(System.nanoTime(), packet)
            is NetplayPacket.DesyncCheck -> if (packet.frameIndex in checkedFrames()) {
                sourceHashes[packet.frameIndex] = packet.stateHash
                compare(packet.frameIndex)
            }
            is RoomPacket.Inputs -> if (hasLoaded) learn(packet)
            is RoomPacket.Seat -> {
                if (packet.turn > seatTurn) acceptSeat(packet)
                peer.send(RoomPacket.SeatAck(packet.turn))
            }
            else -> Unit
        }
    }

    private fun checkedFrames(): LongRange =
        currentFrame - RoomTimeline.KEPT_FRAMES..currentFrame + RoomTimeline.KEPT_FRAMES

    internal fun storedChecksForTest(): Set<Long> = sourceHashes.keys.toSet()

    private fun acceptSeat(packet: RoomPacket.Seat) {
        seatTurn = packet.turn
        sole = packet.sole
        when {
            packet.port == null -> portUntil = packet.from
            packet.port != port || packet.from != portFrom -> takeSeat(packet.port, packet.from)
        }
    }

    private fun learn(packet: RoomPacket.Inputs) {
        if (isResuming) {
            if (packet.from != timeline.completeUntil) return
            isResuming = false
        }
        liveFrame = maxOf(liveFrame, packet.live)
        packet.frames.forEachIndexed { index, frame ->
            val number = packet.from + index
            frame.forEachPort { each, value ->
                val isNew = timeline.put(number, each, value)
                if (!isNew && timeline.isKnown(number, each) && timeline.value(number, each) != value) needsState = true
            }
        }
    }

    private fun fromReceiver(peer: RoomPeer, packet: NetplayPacket) {
        when (packet) {
            is RoomPacket.Ready -> start(peer, packet.next)
            is RoomPacket.Inputs -> {
                peer.frame = maxOf(peer.frame, packet.live)
                peer.onAck(packet.ack)
                if (self.isHost) decideFor(peer.userId, packet)
            }
            is RoomPacket.SeatAck -> if (packet.turn == peer.seat.turn) peer.hasSeenSeat = true
            is RoomPacket.PassTo -> if (self.isHost) listener.onPassRequested(peer.userId, packet.userId)
            else -> Unit
        }
    }

    private fun decideFor(userId: String, packet: RoomPacket.Inputs) {
        packet.frames.forEachIndexed { index, frame ->
            val number = packet.from + index
            frame.forEachPort { each, value ->
                if (each in seats.ports && seats.holderAt(each, number) == userId) decide(number, each, value)
            }
        }
    }

    private fun start(peer: RoomPeer, next: Long?) {
        if (next != null && timeline.remembers(next)) {
            peer.hasStarted = true
            peer.onAck(next)
        } else if (!peer.snapshots.isBusy) {
            peer.wantsState = true
        }
    }

    private fun sendStates() {
        if (!hasLoaded || needsState || receivers.values.none { it.wantsState }) return
        val frame = minOf(currentFrame, timeline.completeUntil)
        val state = (if (frame == currentFrame) game.save(frame) else guesses[frame]?.state) ?: return
        receivers.values.filter { it.wantsState }.forEach { it.sendState(state, frame) }
    }

    private fun share() {
        for (peer in receivers.values) {
            if (!peer.hasStarted || peer.seat.port == null && ticks % SPECTATOR_TICKS != 0L) continue
            if (timeline.remembers(peer.needs)) sendInputs(peer, peer.needs, timeline.batch(peer.needs, MAX_PACKET_BYTES))
        }
        val upstream = source ?: return
        if (!hasLoaded || isResuming) return
        val held = port
        if (held == null) {
            if (ticks % UPKEEP_TICKS == 0L) sendInputs(upstream, timeline.completeUntil, emptyList())
            return
        }
        val from = maxOf(portFrom, minOf(timeline.completeUntil, pressedUntil - REPEATED_FRAMES))
        val own = (from until minOf(pressedUntil, from + RoomPacket.MAX_FRAMES)).map { frame ->
            RoomFrame().also { it[held] = pressed[frame] ?: timeline.value(frame, held) }
        }
        sendInputs(upstream, from, own)
    }

    private fun sendInputs(peer: RoomPeer, from: Long, frames: List<RoomFrame>) =
        peer.send(RoomPacket.Inputs(from, timeline.completeUntil, if (peer === source) currentFrame else liveFrame, frames))

    private fun upkeep(now: Long) {
        val peers = receivers.values + listOfNotNull(source)
        for (peer in peers) {
            if (!peer.hasSeenSeat) peer.send(peer.seat)
            if (ticks % PING_TICKS == 0L) peer.send(NetplayPacket.Ping(now))
            peer.snapshots.retransmit()
        }
        snapshots.acknowledge(now)
        snapshots.dropStalled(now)
        if ((!hasLoaded || needsState || isResuming) && !snapshots.isReceiving) askForGame()
        peers.filter { now - it.lastIncomingNanos > SILENCE_NANOS }.forEach(::lose)
    }

    private fun askForGame() {
        source?.send(RoomPacket.Ready(timeline.completeUntil.takeIf { hasLoaded && !needsState }))
    }

    private fun lose(peer: RoomPeer) {
        drop(peer.userId, saysGoodbye = false)
        listener.onLinkLost(peer.userId)
    }

    private fun drop(userId: String, saysGoodbye: Boolean) {
        receivers.remove(userId)?.close(saysGoodbye)
        source?.takeIf { it.userId == userId }?.let {
            it.close(saysGoodbye)
            source = null
        }
        if (!self.isHost) return
        seats.drop(userId, timeline::firstUnknown)
        wantedSeats = wantedSeats.filterValues { it != userId }
        fillEmptySeats()
    }

    private fun loadState(id: Int, state: ByteArray, frame: Long): Boolean {
        if (hasLoaded && !needsState && !isResuming) return true
        if (!game.load(state, frame)) return false
        Log.d(TAG, "loaded state $id at frame $frame")
        if (isResuming) forgetOldGame()
        timeline.restart(frame)
        currentFrame = frame
        guesses.clear()
        ownHashes.clear()
        sourceHashes.keys.removeAll { it < frame }
        needsState = false
        isBuffering = true
        if (!hasLoaded) {
            hasLoaded = true
            listener.onLoaded()
        }
        source?.let { sendInputs(it, timeline.completeUntil, emptyList()) }
        return true
    }

    private fun forgetOldGame() {
        isResuming = false
        timeline = RoomTimeline(self.ports)
        sourceHashes.clear()
        pressed.clear()
        port = null
        liveFrame = 0L
    }

    private fun isChecked(frame: Long): Boolean = frame % CHECKED_FRAMES == 0L && (source != null || receivers.isNotEmpty())

    private fun noteHash(frame: Long, state: ByteArray) {
        val hash = CRC32().apply { update(state) }.value
        ownHashes[frame] = hash
        ownHashes.keys.removeAll { it < frame - RoomTimeline.KEPT_FRAMES }
        sourceHashes.keys.removeAll { it < frame - RoomTimeline.KEPT_FRAMES }
        for (peer in receivers.values) if (peer.hasLoaded) peer.send(NetplayPacket.DesyncCheck(frame, hash))
        compare(frame)
    }

    private fun compare(frame: Long) {
        val theirs = sourceHashes[frame] ?: return
        val ours = ownHashes[frame] ?: return
        sourceHashes.remove(frame)
        if (theirs == ours) {
            differences = 0
        } else if (!needsState && ++differences <= MAX_DIFFERENCES) {
            Log.w(TAG, "game differs at frame $frame, asking for the state")
            needsState = true
        }
    }

    override fun stop() {
        if (stopped) return
        stopped = true
        (receivers.values + listOfNotNull(source)).forEach { it.close(saysGoodbye = true) }
    }

    internal companion object {
        private const val TAG = "NetplayRoomDriver"
        private const val FRAME_PERIOD_NANOS = 16_666_667L
        private const val SILENCE_NANOS = 10_000_000_000L
        private const val INPUT_DELAY = 2
        const val GUESSED_FRAMES = 12L
        private const val REPEATED_FRAMES = 6L
        private const val BUFFERED_FRAMES = 15L
        private const val FAR_BEHIND_FRAMES = 120L
        private const val BEHIND_FRAMES = 3L
        private const val BEHIND_TICKS = 30
        private const val WAITING_TICKS = 45
        private const val FAST_STEPS = 4
        private const val SEAT_LEAD_FRAMES = 45L
        private const val CAUGHT_UP_FRAMES = 90L
        private const val CHECKED_FRAMES = 60L
        private const val MAX_DIFFERENCES = 3
        private const val MAX_PACKET_BYTES = 1100
        private const val UPKEEP_TICKS = 6L
        private const val SPECTATOR_TICKS = 3L
        private const val PING_TICKS = 18L
        private const val LOG_TICKS = 60L
    }
}
