package com.nendo.argosy.ui.components.overlay

import com.nendo.argosy.data.emulator.PlaySessionTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * The session readings an overlay settings page shows on its readout chips. A null field has no
 * reading: no session, no save written this session, or no frame counter.
 */
data class OverlayLiveInputs(
    val sessionStartMs: Long? = null,
    val lastSaveAtMs: Long? = null,
    val fps: Int? = null
)

fun interface OverlayLiveSource {
    fun inputs(): Flow<OverlayLiveInputs>

    companion object {
        val None = OverlayLiveSource { flowOf(OverlayLiveInputs()) }

        fun of(tracker: PlaySessionTracker) = OverlayLiveSource {
            combine(tracker.activeSession, tracker.lastSaveWrittenAtMs) { session, lastSave ->
                OverlayLiveInputs(
                    sessionStartMs = session?.startTime?.toEpochMilli(),
                    lastSaveAtMs = lastSave
                )
            }
        }
    }
}
