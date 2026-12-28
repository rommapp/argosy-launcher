package com.nendo.argosy.debugtools

import android.os.Debug
import com.nendo.argosy.data.netplay.LockstepPacket
import com.nendo.argosy.data.netplay.NetplayPacket
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * When a match ran, sent and received what, in nanoseconds of this device's clock. A line is
 * `T <start> <end> <processor time> <frames run>` for a turn on the game's thread,
 * `S <start> <end> <frames known to the partner after it>` for inputs sent, and
 * `R <time> <frames known here after it>` for inputs received.
 */
internal class PaceTrace {
    private val lines = ConcurrentLinkedQueue<Array<Any>>()

    fun turn(frame: () -> Long, work: () -> Unit) {
        val startedAt = System.nanoTime()
        val busyBefore = Debug.threadCpuTimeNanos()
        work()
        lines += arrayOf("T", startedAt, System.nanoTime(), Debug.threadCpuTimeNanos() - busyBefore, frame())
    }

    suspend fun sending(packet: NetplayPacket, send: suspend () -> Unit) {
        val startedAt = System.nanoTime()
        send()
        if (packet is LockstepPacket.Inputs) lines += arrayOf("S", startedAt, System.nanoTime(), packet.from + packet.frames)
    }

    fun received(packet: NetplayPacket) {
        if (packet is LockstepPacket.Inputs) lines += arrayOf("R", System.nanoTime(), packet.from + packet.frames)
    }

    fun write(file: File) {
        file.parentFile?.mkdirs()
        file.bufferedWriter().use { out -> lines.forEach { out.appendLine(it.joinToString(" ")) } }
    }
}
