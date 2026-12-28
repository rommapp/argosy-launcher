package com.nendo.argosy.debugtools

import android.content.Intent
import android.os.Process
import android.util.Log
import com.nendo.argosy.data.netplay.AgreedSaveFiles
import com.nendo.argosy.data.netplay.AgreedSaves
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.LockstepGame
import com.nendo.argosy.data.netplay.LockstepPacket
import com.nendo.argosy.data.netplay.NetplayPacket
import com.nendo.argosy.data.netplay.NetplayTransport
import com.nendo.argosy.data.netplay.PacketCrypto
import com.nendo.argosy.data.netplay.RealLibretroNetplayOps
import com.nendo.argosy.data.netplay.RoomLink
import com.nendo.argosy.data.netplay.SaveMoment
import com.nendo.argosy.data.netplay.TransportRoomLink
import com.nendo.argosy.libretro.linkplay.LinkCore
import com.nendo.argosy.libretro.linkplay.LinkedGame
import com.nendo.argosy.libretro.linkplay.OwnSave
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onEach
import java.io.File
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/**
 * One side of a match between two devices that know each other's address, with recorded buttons.
 *
 * `--es role host|guest --es peer <address> --es presses <name> --es saves <file> --ei frames <count>
 * [--es start <state> --ei from <frame>] [--ei cutFrame|cutStep|dieFrame|dieStep <number>]`
 *
 * With `start` the host starts from that state of both consoles instead of from their saves. A step is a save file
 * written or a packet about saves sent. At the chosen frame or step this side loses its connection or
 * its app dies. `--ei lag <ms> --ei swing <ms> --ei loss <percent>` makes the connection worse, and
 * `--ei delay <frames>` sets the input delay.
 * `--ez checks true` logs a checksum for each early frame, and `--ez dump true` writes the cores'
 * memory as the first frames begin.
 */
internal class LinkMatchTrial(private val view: GLRetroView, private val folder: File, private val intent: Intent, private val scope: CoroutineScope) {

    private val isHost = intent.getStringExtra("role") == "host"
    private val console = if (isHost) 0 else 1
    private val from = intent.getIntExtra("from", 0).toLong()
    private val frames = intent.getIntExtra("frames", 0).toLong()
    private val weakness = Weakness(intent.getIntExtra("lag", 0), intent.getIntExtra("swing", 0), intent.getIntExtra("loss", 0), scope)
        .takeIf { intent.hasExtra("lag") }
    private val delay = intent.getIntExtra("delay", weakness?.inputDelay ?: LockstepDriver.DEFAULT_DELAY)
    private val gaps = FrameGaps()
    private val trace = PaceTrace()
    private val steps = AtomicInteger()
    private val ended = CompletableDeferred<String>()
    @Volatile private var isCut = false
    private var waits = 0
    private var longestWait = 0L

    suspend fun run() {
        val core = requireNotNull(LinkCore.of(File(requireNotNull(intent.getStringExtra("core"))).nameWithoutExtension))
        val journal = File(folder, "journal").apply { deleteRecursively() }
        val files = AgreedSaveFiles(journal)
        val save = intent.getStringExtra("saves")?.let { File(folder, it) }?.takeIf(File::isFile)
        val game = Replay(LinkedGame(view, console, OwnSave(save?.readBytes(), null), core))
        Log.i(TAG, "interprets by itself=${view.withLinkedCore { interpretsSome() }}")
        val link = CuttableLink(openLink().let { weakness?.around(it) ?: it })
        val driver = LockstepDriver(game, link, scope, LockstepDriver.Side(isHost, delay, Watched(files)), listener)
        val checks = ArrayList<String>()
        val recorded = if (intent.getBooleanExtra("checks", false)) RECORDED_FRAMES else 0
        view.netplayTick = {
            trace.turn({ driver.frame }) { gaps.measure("tick") { driver.tick() } }
            gaps.onTick(System.nanoTime(), driver.frame)
            if (checks.size.toLong() < minOf(driver.frame, recorded)) checks += "%016x".format(view.withLinkedCore { checksum() })
            if (driver.frame == at("cutFrame")) isCut = true
            if (driver.frame == at("dieFrame")) die()
            if (driver.frame >= frames) driver.leave()
        }
        val end = ended.await()
        view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
        checks.chunked(CHECKS_PER_LINE).forEachIndexed { line, some -> Log.i(TAG, "checks ${line * CHECKS_PER_LINE + 1}: ${some.joinToString(" ")}") }
        Log.i(TAG, "pace delay=$delay $gaps")
        Log.i(TAG, "parts ${gaps.details()}")
        Log.i(
            TAG,
            "match end=$end frame=${driver.frame} checksum=%016x steps=${steps.get()} waits=$waits longest=${longestWait}ms rtt=${driver.lastRttNanos / 1_000_000}ms decided=${files.decidedFrame} prepared=${files.preparedFrames}"
                .format(view.withLinkedCore { checksum() })
        )
        driver.stop()
        val stoppedAt = System.nanoTime()
        driver.awaitFarewell()
        Log.i(TAG, "farewell took ${(System.nanoTime() - stoppedAt) / 1_000_000}ms")
        trace.write(File(journal, "pace.txt"))
    }

    private fun at(name: String): Long = intent.getIntExtra(name, -1).toLong()

    private fun openLink(): RoomLink {
        val direction = if (isHost) PacketCrypto.Direction.HostToGuest else PacketCrypto.Direction.GuestToHost
        val transport = NetplayTransport(PacketCrypto.fromMasterKey(ByteArray(KEY_BYTES)), DatagramSocket(PORT), direction, scope)
        return TransportRoomLink("peer", transport, InetSocketAddress(requireNotNull(intent.getStringExtra("peer")), PORT))
    }

    private val listener = object : LockstepDriver.Listener {
        private var since = 0L

        override fun onStarted() {
            Log.i(TAG, "match started")
        }

        override fun onWaiting(isWaiting: Boolean) {
            if (isWaiting) {
                waits++
                since = System.currentTimeMillis()
            } else {
                longestWait = maxOf(longestWait, System.currentTimeMillis() - since)
            }
        }

        override fun onLinkLost() {
            ended.complete("LINK_LOST")
        }

        override fun onEnded(end: LockstepDriver.End) {
            ended.complete(end.name)
        }
    }

    private inner class Replay(private val game: LinkedGame) : LockstepGame by game {
        private val held = File(folder, "${intent.getStringExtra("presses")}.presses").readLines().map { it.split(' ') }
            .filter { it[2].toInt() == console }.groupBy({ it[0].toLong() }, { 1 shl BUTTONS.indexOf(it[3]) })
        private var next = from + delay

        override fun makeStart(offer: ByteArray): ByteArray? {
            val start = intent.getStringExtra("start") ?: return game.makeStart(offer)
            val state = File(folder, start).readBytes()
            return state.takeIf { view.withLinkedCore { importState(it) } }?.let { byteArrayOf(0) + it }
        }

        override fun readInput(into: IntArray) {
            into[0] = held[next++].orEmpty().fold(0) { all, bit -> all or bit }
        }

        override fun step(inputs: Array<IntArray>) {
            if (intent.getBooleanExtra("dump", false) && stepped < DUMPED_FRAMES) dump("frame$stepped")
            stepped++
            gaps.measure("step") { game.step(inputs) }
        }

        override fun redraw() = gaps.measure("redraw") { game.redraw() }

        override fun checksum(): Long = gaps.measure("checksum") { game.checksum() }

        private var stepped = 0

        private fun dump(name: String) {
            val out = File(folder, "journal/dump")
            CoreMemoryDump(File(requireNotNull(intent.getStringExtra("core"))).name, out).write(name)
            view.withLinkedCore { exportState() }?.let { File(out, "$name.state").writeBytes(it) }
        }
    }

    private inner class CuttableLink(private val link: RoomLink) : RoomLink by link {
        override val incoming: Flow<NetplayPacket> = link.incoming.filter { !isCut }.onEach(trace::received)

        override suspend fun send(packet: NetplayPacket) {
            if (packet is LockstepPacket.Save) step()
            if (!isCut) trace.sending(packet) { link.send(packet) }
        }
    }

    private inner class Watched(private val files: AgreedSaves) : AgreedSaves by files {
        override fun prepare(moment: SaveMoment) = around { files.prepare(moment) }
        override fun decide(moment: SaveMoment) = around { files.decide(moment) }
        override fun decidePrepared(frame: Long) = around { files.decidePrepared(frame) }

        private fun around(action: () -> Unit) {
            step()
            action()
            step()
        }
    }

    private fun step() {
        val number = steps.getAndIncrement().toLong()
        if (number == at("cutStep")) isCut = true
        if (number == at("dieStep")) die()
    }

    private fun die() {
        Log.i(TAG, "match dies here")
        Process.killProcess(Process.myPid())
    }

    private companion object {
        const val TAG = "CoreTrial"
        const val PORT = 47_321
        const val KEY_BYTES = 32
        const val RECORDED_FRAMES = 130L
        const val DUMPED_FRAMES = 2
        const val CHECKS_PER_LINE = 10
        val BUTTONS = listOf("B", "Y", "SELECT", "START", "UP", "DOWN", "LEFT", "RIGHT", "A", "X", "L", "R")
    }
}
