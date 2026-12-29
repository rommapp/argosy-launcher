package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.netplay.NetplayPacket.SessionControl
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlin.time.Duration.Companion.seconds

/**
 * A game two devices run frame by frame with the same input. Every call comes from the thread that
 * calls [LockstepDriver.tick].
 */
interface LockstepGame {
    val framesPerSecond: Double
    val numbersPerInput: Int
    val hasFailed: Boolean get() = false

    /**
     * Whether a game changed its save and [savedMoment] hasn't come yet.
     */
    val isSaving: Boolean get() = false

    /**
     * What the host needs from the guest's device for [makeStart].
     */
    fun offer(): ByteArray

    /**
     * Makes the start both devices share from both players' games and loads it here. Null when it
     * can't.
     */
    fun makeStart(offer: ByteArray): ByteArray?
    fun loadStart(start: ByteArray): Boolean
    fun readInput(into: IntArray)

    /**
     * Runs a frame. The host's input comes first in [inputs].
     */
    fun step(inputs: Array<IntArray>)
    fun redraw()
    fun checksum(): Long

    /**
     * The saves to agree on, on the one frame after which both games have finished writing them.
     */
    fun savedMoment(): SaveMoment? = null
}

/**
 * Runs the same game on two devices from one shared start. A frame runs only once both players'
 * input for it is known, so the game waits while the connection does. Input is played [inputDelay]
 * frames after it is read, which hides a steady connection's delay.
 */
class LockstepDriver(
    private val game: LockstepGame,
    link: RoomLink,
    private val scope: CoroutineScope,
    private val side: Side,
    private val listener: Listener,
    private val clock: () -> Long = System::nanoTime
) : NetplayDriver {

    /**
     * This device's part in the match numbered [match]. The host's [inputDelay] counts for both
     * devices.
     */
    class Side(val isHost: Boolean, val inputDelay: Int = DEFAULT_DELAY, val saves: AgreedSaves? = null, val match: Int = 1)

    enum class End { LEFT, DIFFERENT, NO_START }

    interface Listener {
        fun onStarted()
        fun onWaiting(isWaiting: Boolean)
        fun onLinkLost()
        fun onEnded(end: End)
    }

    private val turn = Any()
    private val isHost = side.isHost
    private val inputDelay = side.inputDelay

    @Volatile private var peer = RoomPeer(link, scope)
    private val links = Any()
    private var nextLink: RoomLink? = null
    private var hasTakenLast = false
    private val snapshots = SnapshotReceiver({ peer.send(it) }) { _, bytes, delay -> onSnapshot(bytes, delay.toInt()) }
    private val agreement = side.saves?.let { SaveAgreement(isHost, it) { packet -> peer.send(packet) } }
    private val period = (NANOS_PER_SECOND / game.framesPerSecond).toLong()
    private val inputs = Array(2) { HashMap<Long, IntArray>() }
    private val known = LongArray(2)
    private val checks = HashMap<Long, Long>()
    private val peerChecks = HashMap<Long, Long>()

    private val local = if (isHost) 0 else 1
    private val remote = 1 - local

    override val lastRttNanos: Long get() = peer.lastRttNanos
    override val lastIncomingNanos: Long get() = peer.lastIncomingNanos

    @Volatile var frame = 0L
        private set
    private var delay = inputDelay
    private var peerNeeds = 0L
    private var ticks = 0L
    private var nextFrameAt = 0L
    private var waitingSince: Long? = null
    private var isWaiting = false
    private var isLinkLost = false
    private var heardAt = clock()
    private var start: ByteArray? = null
    private var outgoing: ByteArray? = null
    private var nextSnapshotId = 0
    private var snapshotSentAt: Long? = null
    private var hasStarted = false
    @Volatile private var hasEnded = false
    @Volatile private var ended: End? = null
    @Volatile private var hasPartnerEnded = false
    @Volatile private var farewell: Job? = null
    @Volatile private var leavingSince: Long? = null

    override fun tick() = synchronized(turn) {
        if (hasEnded) game.redraw() else advance(clock())
    }

    private fun advance(now: Long) {
        takeNextLink()?.let {
            changeLink(it)
            heardAt = now
        }
        handleIncoming(now)
        if (++ticks % UPKEEP_TICKS == 0L) upkeep(now)
        leavingSince?.let { if (canLeave() || now - it > LEAVE_LIMIT_NANOS) end(End.LEFT) }
        when {
            hasEnded -> game.redraw()
            !hasStarted -> {
                prepare(now)
                game.redraw()
            }
            now < nextFrameAt -> game.redraw()
            else -> play(now)
        }
    }

    /**
     * Carries the match on over [link], from the frame it stopped at. Closes [link] after [stop].
     */
    fun relink(link: RoomLink) {
        val unused = synchronized(links) { if (hasTakenLast) link else nextLink.also { nextLink = link } }
        unused?.close()
    }

    private fun takeNextLink(isLast: Boolean = false): RoomLink? = synchronized(links) {
        hasTakenLast = hasTakenLast || isLast
        nextLink.also { nextLink = null }
    }

    private fun changeLink(link: RoomLink) {
        peer.closeNow()
        peer = RoomPeer(link, scope)
        snapshotSentAt = null
        isLinkLost = false
    }

    private fun prepare(now: Long) {
        val sentAt = snapshotSentAt
        if (peer.snapshots.isBusy || sentAt != null && now - sentAt < RESEND_START_NANOS) return
        val payload = outgoing ?: (if (isHost) start else game.offer())?.let(::compress)?.also { outgoing = it } ?: return
        snapshotSentAt = now
        peer.snapshots.send(nextSnapshotId++, payload, inputDelay.toLong())
    }

    private fun onSnapshot(bytes: ByteArray, chosenDelay: Int): Boolean {
        if (hasStarted || hasEnded) return true
        val payload = decompress(bytes) ?: return false
        if (isHost) {
            if (start == null) start = game.makeStart(payload) ?: return fail()
            return true
        }
        if (!game.loadStart(payload)) return fail()
        delay = chosenDelay.coerceIn(0, MAX_DELAY)
        peer.send(LockstepPacket.StartLoaded)
        begin()
        return true
    }

    private fun fail(): Boolean {
        Logger.warn(TAG, "couldn't make or load the shared start")
        peer.send(LockstepPacket.CannotStart)
        end(End.NO_START)
        return false
    }

    private fun begin() {
        if (hasStarted) return
        hasStarted = true
        outgoing = null
        peer.snapshots.clear()
        val nothing = IntArray(game.numbersPerInput)
        for (player in inputs.indices) {
            for (early in 0L until delay) inputs[player][early] = nothing
            known[player] = delay.toLong()
        }
        peerNeeds = delay.toLong()
        nextFrameAt = clock()
        listener.onStarted()
    }

    private fun play(now: Long) {
        while (known[local] <= frame + delay) {
            inputs[local][known[local]] = IntArray(game.numbersPerInput).also(game::readInput)
            known[local]++
        }
        val theirs = inputs[remote][frame] ?: return waitForInput(now)
        val mine = inputs[local].getValue(frame)
        if (frame % CHECK_FRAMES == 0L && !check()) return game.redraw()
        stopWaiting()
        nextFrameAt = maxOf(nextFrameAt + period, now - period)
        game.step(if (isHost) arrayOf(mine, theirs) else arrayOf(theirs, mine))
        inputs[remote].remove(frame)
        frame++
        sendInputs()
        if (game.hasFailed) return end(End.DIFFERENT)
        game.savedMoment()?.let { agreement?.onMoment(it) }
    }

    /**
     * Ends the match once a save in progress is finished and both devices agree on it. [stop] ends
     * it at once.
     */
    fun leave() {
        if (leavingSince == null) leavingSince = clock()
    }

    /**
     * Whether the game's last save was never agreed on. Final once [stop] returned.
     */
    val hasUndecidedSave: Boolean get() = synchronized(turn) { agreement?.hasUndecidedSave == true }

    private fun canLeave(): Boolean = !hasStarted || !game.isSaving && agreement?.isSettled != false

    private fun waitForInput(now: Long) {
        val since = waitingSince ?: now.also { waitingSince = it }
        if (!isWaiting && now - since >= SHOW_WAITING_NANOS) {
            isWaiting = true
            listener.onWaiting(true)
        }
        if (ticks % WAITING_SEND_TICKS == 0L) sendInputs()
        game.redraw()
    }

    private fun stopWaiting() {
        waitingSince = null
        if (!isWaiting) return
        isWaiting = false
        listener.onWaiting(false)
    }

    private fun check(): Boolean {
        val checksum = game.checksum()
        checks[frame] = checksum
        checks.keys.removeAll { it < frame - KEPT_CHECK_FRAMES }
        peer.send(LockstepPacket.Check(frame, checksum))
        return compare(frame)
    }

    private fun compare(at: Long): Boolean {
        val mine = checks[at] ?: return true
        val theirs = peerChecks.remove(at) ?: return true
        if (mine == theirs) return true
        Logger.warn(TAG, "the games differ at frame $at")
        peer.send(LockstepPacket.GamesDiffer)
        end(End.DIFFERENT)
        return false
    }

    private fun sendInputs() {
        val from = peerNeeds
        val count = (known[local] - from).coerceIn(0, LockstepPacket.MAX_FRAMES.toLong()).toInt()
        val width = game.numbersPerInput
        val values = IntArray(count * width)
        for (index in 0 until count) inputs[local].getValue(from + index).copyInto(values, index * width)
        peer.send(LockstepPacket.Inputs(from, known[remote], width, values))
    }

    private fun handleIncoming(now: Long) {
        while (!hasEnded) {
            val packet = peer.incoming.tryReceive().getOrNull() ?: return
            heardAt = now
            when (packet) {
                is NetplayPacket.Ping -> peer.send(NetplayPacket.Pong(packet.timestampNanos))
                is NetplayPacket.Pong -> peer.lastRttNanos = (System.nanoTime() - packet.timestampNanos).coerceAtLeast(0L)
                is NetplayPacket.SnapshotChunk -> if (!hasStarted) snapshots.onChunk(System.nanoTime(), packet)
                is SessionControl.SnapshotAck -> peer.snapshots.onAck(packet)
                is SessionControl.Goodbye -> endWithPartner(End.LEFT)
                is LockstepPacket.StartLoaded -> if (isHost && start != null) begin()
                is LockstepPacket.Inputs -> learn(packet)
                is LockstepPacket.Check -> if (hasStarted && packet.frame <= frame + MAX_AHEAD) {
                    peerChecks[packet.frame] = packet.checksum
                    peerChecks.keys.removeAll { it < frame - KEPT_CHECK_FRAMES }
                    compare(packet.frame)
                }
                is LockstepPacket.GamesDiffer -> endWithPartner(End.DIFFERENT)
                is LockstepPacket.CannotStart -> endWithPartner(End.NO_START)
                is LockstepPacket.Save -> agreement?.onPacket(packet)
                is LockstepPacket.Card -> if (packet.match > side.match) end(End.LEFT)
                else -> Unit
            }
        }
    }

    private fun learn(packet: LockstepPacket.Inputs) {
        if (isHost && start != null) begin()
        if (!hasStarted || packet.width != game.numbersPerInput) return
        peerNeeds = packet.ack.coerceIn(peerNeeds, known[local])
        inputs[local].keys.removeAll { it < minOf(peerNeeds, frame) }
        for (index in 0 until packet.frames) {
            val number = packet.from + index
            if (number != known[remote] || number > frame + MAX_AHEAD) continue
            inputs[remote][number] = packet.values.copyOfRange(index * packet.width, (index + 1) * packet.width)
            known[remote]++
        }
    }

    private fun upkeep(now: Long) {
        peer.snapshots.retransmit()
        snapshots.acknowledge(System.nanoTime())
        if (ticks % PING_TICKS == 0L) peer.send(NetplayPacket.Ping(System.nanoTime()))
        if (hasStarted && !isHost && frame == 0L) peer.send(LockstepPacket.StartLoaded)
        if (hasStarted && now >= nextFrameAt + period) sendInputs()
        agreement?.resend()
        if (!isLinkLost && now - heardAt > if (hasStarted) SILENCE_NANOS else SILENCE_BEFORE_START_NANOS) {
            isLinkLost = true
            listener.onLinkLost()
        }
    }

    private fun end(end: End) {
        if (hasEnded) return
        hasEnded = true
        ended = end
        listener.onEnded(end)
    }

    private fun endWithPartner(end: End) {
        hasPartnerEnded = true
        end(end)
        peer.send(lastWord())
    }

    /**
     * Returns once no [tick] runs any more, so the saves agreed on are final.
     */
    override fun stop() {
        synchronized(turn) {
            hasEnded = true
            if (farewell != null) return
            takeNextLink(isLast = true)?.let(::changeLink)
            val last = peer
            farewell = scope.launch { sayLastWord(last) }.also { it.invokeOnCompletion { last.closeNow() } }
        }
    }

    /**
     * Returns once the partner knows after [stop] that the match is over, or a second later.
     */
    suspend fun awaitFarewell() {
        farewell?.join()
    }

    private suspend fun sayLastWord(peer: RoomPeer) {
        val word = lastWord()
        if (hasPartnerEnded) {
            repeat(LAST_SENDS) { peer.send(word) }
            delay(LAST_WORD_PAUSE)
        } else {
            withTimeoutOrNull(LAST_WORD_LIMIT) {
                val telling = launch {
                    while (true) {
                        synchronized(turn) { if (hasStarted) sendInputs() }
                        peer.send(word)
                        delay(LAST_WORD_PAUSE)
                    }
                }
                peer.incoming.receiveAsFlow().first(::isLastWord)
                telling.cancel()
            }
        }
    }

    private fun lastWord(): NetplayPacket = when (ended) {
        End.DIFFERENT -> LockstepPacket.GamesDiffer
        End.NO_START -> LockstepPacket.CannotStart
        End.LEFT, null -> SessionControl.Goodbye
    }

    private fun isLastWord(packet: NetplayPacket) =
        packet is SessionControl.Goodbye || packet is LockstepPacket.GamesDiffer || packet is LockstepPacket.CannotStart

    private fun compress(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> DeflaterOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun decompress(bytes: ByteArray): ByteArray? = runCatching {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        InflaterInputStream(bytes.inputStream()).use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                if (out.size() > MAX_START_BYTES) return@runCatching null
            }
        }
        out.toByteArray()
    }.getOrNull()

    companion object {
        /**
         * How long a device may take to load the games. It sends nothing meanwhile.
         */
        val LOAD_LIMIT = 30.seconds
        const val DEFAULT_DELAY = 3
        const val MIN_DELAY = 3
        const val MAX_DELAY = 15
        private const val TAG = "LockstepDriver"
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val LAST_SENDS = 3
        private const val LAST_WORD_PAUSE = 50L
        private const val LAST_WORD_LIMIT = 1000L
        private const val CHECK_FRAMES = 60L
        private const val KEPT_CHECK_FRAMES = 1200L
        private const val MAX_AHEAD = 60L
        private const val UPKEEP_TICKS = 6L
        private const val PING_TICKS = 30L
        private const val WAITING_SEND_TICKS = 3L
        private const val SHOW_WAITING_NANOS = 700_000_000L
        private const val SILENCE_NANOS = 8_000_000_000L
        private val SILENCE_BEFORE_START_NANOS = (LOAD_LIMIT + 10.seconds).inWholeNanoseconds
        private const val RESEND_START_NANOS = 3_000_000_000L
        private const val LEAVE_LIMIT_NANOS = 15_000_000_000L
        private const val MAX_START_BYTES = 8 * 1024 * 1024

        /**
         * The delay that hides a connection's usual round trip and its swings, in frames.
         */
        fun delayFor(rttMs: Int, jitterMs: Int, framesPerSecond: Double): Int {
            val oneWayMs = rttMs / 2.0 + jitterMs
            return (kotlin.math.ceil(oneWayMs * framesPerSecond / 1000.0).toInt() + 1).coerceIn(MIN_DELAY, MAX_DELAY)
        }
    }
}
