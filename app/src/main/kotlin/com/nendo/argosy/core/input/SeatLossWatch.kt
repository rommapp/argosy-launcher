package com.nendo.argosy.core.input

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

/**
 * Runs a [SeatLossDetector] against live pad status and screen state. Each [run] is one watch: it
 * starts from the pads seated when it begins and calls its callback with the lowest lost player
 * each time a loss comes due, until the caller cancels it.
 */
class SeatLossWatch(
    private val detector: SeatLossDetector = SeatLossDetector(),
    private val clock: () -> Long = SystemClock::elapsedRealtime
) {
    suspend fun run(
        status: StateFlow<VirtualPadStatus>,
        screenOn: Flow<Boolean>,
        onSeatLost: (player: Int) -> Unit
    ) {
        detector.reset(status.value, clock())
        combine(status, screenOn, ::Pair).collectLatest { (current, on) ->
            detector.onScreen(on, clock())
            detector.onStatus(current, clock())
            while (true) {
                val at = detector.nextCheckAt() ?: break
                val wait = at - clock()
                if (wait > 0) delay(wait)
                val lost = detector.takeDue(clock())
                if (lost != null) onSeatLost(lost) else if (wait <= 0) break
            }
        }
    }
}
