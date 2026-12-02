package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPageSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How long the section at the cursor waits before its music may play: zero once [intervalMs] has
 * passed since the last track pickup at [lastPickupMs], or when nothing has been picked up yet.
 */
fun sectionMusicDelay(nowMs: Long, lastPickupMs: Long?, intervalMs: Long): Long =
    if (lastPickupMs == null) 0L else (lastPickupMs + intervalMs - nowMs).coerceAtLeast(0L)

/**
 * Whether handing the music from [heard] to [next] changes what plays.
 */
fun sectionMusicChanges(heard: GridPageSettings, next: GridPageSettings): Boolean =
    heard.audioKind != next.audioKind ||
        (next.audioKind == PageAudioKind.THEME && heard.audioPath != next.audioPath)

/**
 * Moves a scrolling grid's music onto the section holding the cursor, at most one track pickup per
 * [intervalMs]. A move during the wait reschedules nothing; the wait ends on whichever section the
 * cursor is in by then. A section whose music matches the one playing takes over at once without
 * counting as a pickup. [onHeardChanged] runs after every hand-over.
 */
class SectionMusicFollower(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val intervalMs: Long,
    private val read: () -> CustomGridState,
    private val setHeard: (Int?) -> Unit,
    private val onHeardChanged: () -> Unit
) {
    private var pending: Job? = null
    private var lastPickupMs: Long? = null

    fun follow() {
        if (pending?.isActive == true) return
        val wait = settle(pickupAllowed = false)
        if (wait <= 0L) return
        pending = scope.launch {
            delay(wait)
            settle(pickupAllowed = true)
        }
    }

    private fun settle(pickupAllowed: Boolean): Long {
        val current = read()
        if (!current.isScrolling) return 0L
        val target = current.currentSectionStart
        if (target == current.heardSectionStart) return 0L
        val changes = current.heardSectionStart == null ||
            sectionMusicChanges(current.heardPageSettings, current.currentPageSettings)
        if (!changes) {
            hear(target)
            return 0L
        }
        val now = clock()
        val wait = sectionMusicDelay(now, lastPickupMs, intervalMs)
        if (wait > 0L && !pickupAllowed) return wait
        lastPickupMs = now
        hear(target)
        return 0L
    }

    private fun hear(start: Int?) {
        setHeard(start)
        onHeardChanged()
    }
}
