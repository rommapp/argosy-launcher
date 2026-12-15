package com.nendo.argosy.hardware.overlay

import android.content.Context
import com.nendo.argosy.hardware.autotune.GameLayer
import com.nendo.argosy.hardware.autotune.SurfaceFlingerLatency
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Frame timing of the game's surface, read through root from SurfaceFlinger without clearing its
 * history. Emits once per presented frame, at that frame's own spacing, about one poll behind the
 * game. Emits nothing on a device without root.
 */
@Singleton
class GameFrameProbe @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val isAvailable: Boolean get() = RootShell.isAvailable

    fun pacing(windowMatches: (String) -> Boolean): Flow<FramePacingWindow> = flow {
        if (!RootShell.isAvailable) return@flow
        var layer: String? = null
        var quietPolls = 0
        var lastSeen = 0L
        var refreshNs: Long? = null
        val presents = ArrayDeque<Long>()
        fun keep(frame: Long) {
            presents.addLast(frame)
            while (presents.size > FramePacing.WINDOW_FRAMES + 1) presents.removeFirst()
        }
        while (true) {
            val pollStartNs = System.nanoTime()
            if (layer == null) {
                layer = RootShell.run(context, "dumpsys SurfaceFlinger --list")
                    ?.let { GameLayer.resolve(it.output, windowMatches) }
            }
            val current = layer
            if (current != null) {
                val latency = RootShell.run(context, "dumpsys SurfaceFlinger --latency ${RootShell.quote(current)}")
                    ?.let { SurfaceFlingerLatency.parse(it.output) }
                refreshNs = latency?.refreshPeriodNs ?: refreshNs
                val fresh = latency?.presentTimesNs?.filter { it > lastSeen }.orEmpty()
                if (fresh.isEmpty()) {
                    presents.clear()
                    if (++quietPolls >= STALE_POLLS) {
                        layer = null
                        quietPolls = 0
                    }
                    emit(FramePacing.analyze(presents.toList(), refreshNs))
                } else {
                    quietPolls = 0
                    lastSeen = fresh.last()
                    val replayFrom = fresh.last() - REPLAY_SPAN_NS
                    val (backlog, replay) = fresh.partition { it < replayFrom }
                    backlog.forEach(::keep)
                    val startNs = System.nanoTime()
                    val firstFrame = replay.first()
                    replay.forEach { frame ->
                        val waitMs = (startNs + (frame - firstFrame) - System.nanoTime()) / NS_PER_MS
                        if (waitMs > 0) delay(waitMs)
                        keep(frame)
                        emit(FramePacing.analyze(presents.toList(), refreshNs))
                    }
                }
            } else {
                emit(FramePacingWindow())
            }
            val remainingMs = POLL_MS - (System.nanoTime() - pollStartNs) / NS_PER_MS
            if (remainingMs > 0) delay(remainingMs)
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val POLL_MS = 1_000L
        const val STALE_POLLS = 3
        const val NS_PER_MS = 1_000_000L
        const val REPLAY_SPAN_NS = POLL_MS * NS_PER_MS
    }
}
