package com.nendo.argosy.ui.notification

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How long a notice has been on screen, counted only while it shows. [durationMs] null holds the
 * notice until it is replaced.
 */
data class NoticeHold(
    val durationMs: Long?,
    val heldMs: Long = 0L,
    val showingSinceMs: Long? = null
) {
    val isShowing: Boolean get() = showingSinceMs != null

    fun shown(nowMs: Long): NoticeHold = if (isShowing) this else copy(showingSinceMs = nowMs)

    fun hidden(nowMs: Long): NoticeHold {
        val since = showingSinceMs ?: return this
        return copy(heldMs = heldMs + (nowMs - since).coerceAtLeast(0L), showingSinceMs = null)
    }

    fun remainingMs(nowMs: Long): Long? = durationMs?.let { total ->
        val running = showingSinceMs?.let { since -> (nowMs - since).coerceAtLeast(0L) } ?: 0L
        (total - heldMs - running).coerceAtLeast(0L)
    }
}

/**
 * What a notice host draws for its notice: whether the band shows, and the hold left when it last
 * showed or hid.
 */
data class NoticeHoldFrame(val visible: Boolean, val remainingMs: Long?) {
    companion object {
        val Hidden = NoticeHoldFrame(visible = false, remainingMs = null)
        val Expired = NoticeHoldFrame(visible = false, remainingMs = 0L)
    }
}

/**
 * The draining bar for a hold of [durationMs] in this frame: it drains from [NoticeHoldFrame.remainingMs]
 * while the band shows and stands still while it is hidden.
 */
fun NoticeHoldFrame.holdBar(durationMs: Long, restartKey: Any): NoticeBandBar =
    NoticeBandBar.Hold(
        durationMs = durationMs,
        restartKey = restartKey,
        remainingMs = remainingMs ?: durationMs,
        running = visible
    )

/**
 * Holds a notice of [durationMs] on screen, counting only while [gated] is false. [gated] must
 * emit its current value to each new collector. Each show and hide goes to [onFrame]; the call
 * returns once the hold has run out, and never for an untimed hold.
 */
suspend fun runNoticeHold(
    durationMs: Long?,
    gated: Flow<Boolean>,
    onFrame: (NoticeHoldFrame) -> Unit,
    nowMs: () -> Long = ::monotonicNowMs
) {
    var hold = NoticeHold(durationMs)
    while (true) {
        gated.first { covered -> !covered }
        hold = hold.shown(nowMs())
        val remaining = hold.remainingMs(nowMs())
        onFrame(NoticeHoldFrame(visible = true, remainingMs = remaining))
        val covered = if (remaining == null) {
            gated.first { it }
        } else {
            withTimeoutOrNull(remaining) { gated.first { it } }
        }
        if (covered == null) return
        hold = hold.hidden(nowMs())
        onFrame(NoticeHoldFrame(visible = false, remainingMs = hold.remainingMs(nowMs())))
    }
}

private fun monotonicNowMs(): Long = System.nanoTime() / NANOS_PER_MS

private const val NANOS_PER_MS = 1_000_000L
