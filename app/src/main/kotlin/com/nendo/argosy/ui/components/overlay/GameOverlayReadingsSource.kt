package com.nendo.argosy.ui.components.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.hardware.HardwareStatsReader
import com.nendo.argosy.hardware.overlay.FramePacingWindow
import com.nendo.argosy.ui.components.HardwareStatsUi
import com.nendo.argosy.ui.components.rememberBatteryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

private const val TICK_MS = 1_000L

/**
 * The readings [layout] needs, refreshed once a second. [counterFps] is the emulator's own frame
 * counter where it has one; without it the FPS readout comes from [pacing]. Hardware and frame
 * timing are only read while a readout that shows them is on.
 */
@Composable
fun rememberGameOverlayReadings(
    layout: GameOverlayLayout,
    sessionStartMs: Long?,
    lastSaveAtMs: Long?,
    counterFps: Int?,
    hardwareReader: HardwareStatsReader?,
    pacing: Flow<FramePacingWindow>?
): GameOverlayReadings {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(layout.enabled) {
        while (layout.enabled) {
            nowMs = System.currentTimeMillis()
            delay(TICK_MS)
        }
    }
    val battery by rememberBatteryState()

    val wantsHardware = layout.enabled && layout.showsPerformanceGroup && layout.showCpuGpu && hardwareReader != null
    var hardware by remember { mutableStateOf<HardwareStatsUi?>(null) }
    LaunchedEffect(wantsHardware) {
        hardware = null
        while (wantsHardware && hardwareReader != null) {
            val sample = withContext(Dispatchers.IO) { hardwareReader.read() }
            hardware = HardwareStatsUi.from(sample, hardware)
            delay(TICK_MS)
        }
    }

    val wantsPacing = layout.enabled && pacing != null &&
        ((layout.showsPerformanceGroup && layout.showFramePacing) || (layout.showFps && counterFps == null))
    var pacingWindow by remember { mutableStateOf<FramePacingWindow?>(null) }
    LaunchedEffect(wantsPacing, pacing) {
        pacingWindow = null
        if (wantsPacing && pacing != null) pacing.collect { pacingWindow = it }
    }

    return GameOverlayReadings(
        nowMs = nowMs,
        batteryLevel = battery.level,
        batteryCharging = battery.isCharging,
        sessionStartMs = sessionStartMs,
        fps = counterFps ?: pacingWindow?.fps,
        lastSaveAtMs = lastSaveAtMs,
        hardware = hardware,
        pacing = pacingWindow
    )
}
