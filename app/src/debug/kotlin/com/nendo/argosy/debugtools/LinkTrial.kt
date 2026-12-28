package com.nendo.argosy.debugtools

import android.os.Debug
import android.util.Log
import com.nendo.argosy.data.netplay.RealLibretroNetplayOps
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CompletableDeferred
import java.io.File

/**
 * Replays recorded buttons in two linked consoles, lines of `FIRST LAST CONSOLE KEY`, then writes both
 * consoles' save memory next to the recording, and their state as a chosen frame begins. Showing changes console every [SHOW_EVERY] frames.
 */
internal class LinkTrial(private val view: GLRetroView, private val folder: File, private val name: String) {

    private class Press(val frames: LongRange, val console: Int, val bit: Int)

    suspend fun run(saves: List<File?>, frames: Int, paced: Boolean, exportAt: Long) {
        val presses = File(folder, "$name.presses").readLines().map { line ->
            val (first, last, console, key) = line.split(' ')
            Press(first.toLong()..last.toLong(), console.toInt(), BUTTONS.indexOf(key))
        }.groupBy { it.frames.first }
        view.withLinkedCore {
            saves.forEachIndexed { console, save -> save?.let { setSaveMemory(console, it.readBytes()) } }
        }
        val times = ArrayList<Long>(frames)
        val finished = CompletableDeferred<Unit>()
        var frame = 0L
        var nextAt = System.nanoTime()
        view.netplayTick = tick@{
            val now = System.nanoTime()
            if (paced && now < nextAt) {
                RealLibretroNetplayOps.renderFrameOnly()
                return@tick
            }
            nextAt = maxOf(nextAt + FRAME_NANOS, now - FRAME_NANOS)
            if (frame >= frames) {
                finished.complete(Unit)
                return@tick
            }
            repeat(if (paced) 1 else FAST_FRAMES) {
                if (frame == exportAt) view.withLinkedCore { exportState() }?.let { File(folder, "$name.state").writeBytes(it) }
                val held = presses[frame].orEmpty()
                for (console in 0..1) {
                    val mask = held.filter { it.console == console }.fold(0) { mask, press -> mask or (1 shl press.bit) }
                    RealLibretroNetplayOps.setInputPortState(console, mask)
                }
                val startedAt = System.nanoTime()
                RealLibretroNetplayOps.stepForNetplay(view)
                times += System.nanoTime() - startedAt
                frame++
                if (frame % SHOW_EVERY == 0L) view.withLinkedCore { show((frame / SHOW_EVERY % 2).toInt()) }
                if (frame % REPORT_EVERY == 0L) report(frame, times)
            }
        }
        finished.await()
        view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
        view.withLinkedCore {
            for (console in 0..1) saveMemory(console)?.let { File(folder, "$name-$console.sav").writeBytes(it) }
        }
    }

    /**
     * Loads [state] in each of [rounds] and plays the recording on from frame [from], one frame per
     * drawn picture. Every state of the first round is written to `rounds/`, and the first one of
     * another round that differs from it.
     */
    suspend fun rounds(state: File, from: Long, frames: Int, rounds: Int) {
        val presses = File(folder, "$name.presses").readLines().map { it.split(' ') }
            .groupBy({ it[0].toLong() }, { it[2].toInt() to (1 shl BUTTONS.indexOf(it[3])) })
        val out = File(folder, "rounds").apply { deleteRecursively(); mkdirs() }
        val start = state.readBytes()
        val expected = ArrayList<Long>()
        for (round in 0 until rounds) {
            val finished = CompletableDeferred<Unit>()
            var frame = -1
            var differs: Int? = null
            view.netplayTick = tick@{
                if (frame >= frames) {
                    finished.complete(Unit)
                    return@tick
                }
                if (frame < 0) {
                    view.withLinkedCore { importState(start) }
                } else {
                    val held = presses[from + frame].orEmpty().takeIf { frame >= INPUT_DELAY }.orEmpty()
                    for (console in 0..1) RealLibretroNetplayOps.setInputPortState(console, held.filter { it.first == console }.fold(0) { all, one -> all or one.second })
                    RealLibretroNetplayOps.stepForNetplay(view)
                }
                frame++
                val checksum = view.withLinkedCore { checksum() }
                if (round == 0) expected += checksum
                val isFirstDifference = differs == null && checksum != expected[frame]
                if (isFirstDifference) differs = frame
                if (round == 0 || isFirstDifference) view.withLinkedCore { exportState() }?.let { File(out, "$round-$frame.state").writeBytes(it) }
            }
            finished.await()
            view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
            Log.i(TAG, "round $round differs from frame $differs, end %016x".format(expected.last()))
        }
        expected.chunked(CHECKS_PER_LINE).forEachIndexed { line, some ->
            Log.i(TAG, "checks ${line * CHECKS_PER_LINE}: ${some.joinToString(" ") { "%016x".format(it) }}")
        }
    }

    private fun report(frame: Long, times: MutableList<Long>) {
        val sorted = times.sorted()
        val state = view.withLinkedCore { exportState() }
        val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo)
        Log.i(
            TAG,
            "$name frame=$frame average=%.2f p99=%.2f state=%d checksum=%016x connected=%b stopped=%b pss=%dKB".format(
                sorted.average() / NANOS_PER_MS, sorted[sorted.size * 99 / 100] / NANOS_PER_MS, state?.size ?: 0,
                view.withLinkedCore { checksum() }, view.withLinkedCore { isConnected() },
                view.withLinkedCore { hasStopped() }, memory.totalPss
            )
        )
        times.clear()
    }

    private companion object {
        const val TAG = "CoreTrial"
        const val SHOW_EVERY = 900L
        const val REPORT_EVERY = 1200L
        const val FAST_FRAMES = 4
        const val INPUT_DELAY = 3
        const val CHECKS_PER_LINE = 10
        const val FRAME_NANOS = 16_742_706L
        const val NANOS_PER_MS = 1_000_000.0
        val BUTTONS = listOf("B", "Y", "SELECT", "START", "UP", "DOWN", "LEFT", "RIGHT", "A", "X", "L", "R")
    }
}
