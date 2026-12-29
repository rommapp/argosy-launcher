package com.nendo.argosy.libretro

import androidx.compose.runtime.snapshotFlow
import com.nendo.argosy.core.input.pads.SeatScreens
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.hardware.pad.PadSessionReport
import com.nendo.argosy.libretro.slot.GameSessionLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps the main process told whether this game screen is in front, whether a menu or capture on
 * it takes the keys ([keysTaken], read as snapshot state), the mapping of each physical pad, the
 * hotkey combos that fire for each pad, and whether its seat screen is open.
 */
class PadSessionReporter(
    private val scope: CoroutineScope,
    private val link: () -> GameSessionLink,
    private val gameId: () -> Long,
    private val platformSlug: () -> String,
    private val displayId: () -> Int,
    private val keysTaken: () -> Boolean
) {
    private val inFront = MutableStateFlow(false)
    private val mappings = MutableStateFlow<Map<String, Map<InputSource, Int>>>(emptyMap())
    private val hotkeyCombos = MutableStateFlow<Map<String, List<List<Int>>>>(emptyMap())
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(
                inFront,
                mappings,
                hotkeyCombos,
                snapshotFlow { keysTaken() },
                SeatScreens.open
            ) { front, padMappings, combos, taken, seating ->
                PadSessionReport(
                    gameId = gameId(),
                    platformSlug = platformSlug().takeIf { it.isNotEmpty() },
                    displayId = displayId(),
                    inFront = front,
                    suspended = taken,
                    mappings = padMappings,
                    hotkeyCombos = combos,
                    seatScreenOpen = seating
                )
            }
                .distinctUntilChanged()
                .collect { report -> if (report.gameId != -1L) link().reportPadSession(report) }
        }
    }

    fun onInFront(front: Boolean) {
        inFront.value = front
    }

    fun onMappings(resolved: Map<String, Map<InputSource, Int>>) {
        mappings.value = resolved
    }

    fun onHotkeyCombos(firing: Map<String, List<List<Int>>>) {
        hotkeyCombos.value = firing
    }
}
