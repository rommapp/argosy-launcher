package com.nendo.argosy.ui.components.overlay

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.hardware.overlay.FramePacingWindow
import com.nendo.argosy.ui.components.HardwareStatsUi
import com.nendo.argosy.util.formatClockTime

/**
 * What the game overlay can show right now. A null field has nothing to report: no session yet,
 * no save detected this session, or a reading this device cannot take.
 */
data class GameOverlayReadings(
    val nowMs: Long,
    val batteryLevel: Int? = null,
    val batteryCharging: Boolean = false,
    val sessionStartMs: Long? = null,
    val fps: Int? = null,
    val lastSaveAtMs: Long? = null,
    val hardware: HardwareStatsUi? = null,
    val pacing: FramePacingWindow? = null
)

private const val DURATION_WIDTH = 4
private const val FPS_DIGITS = 3

@Composable
internal fun clockText(nowMs: Long): String = formatClockTime(LocalContext.current, nowMs)

@Composable
internal fun sessionText(startMs: Long, nowMs: Long): String {
    val seconds = ((nowMs - startMs) / 1000L).coerceAtLeast(0L)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val text = if (hours > 0) {
        stringResource(R.string.ingame_libretro_hud_duration_hm, hours, minutes)
    } else {
        stringResource(R.string.ingame_libretro_hud_duration_minutes, minutes)
    }
    return text.padStart(DURATION_WIDTH)
}

@Composable
internal fun fpsText(fps: Int): String =
    stringResource(R.string.ingame_libretro_hud_fps_format, fps.toString().padStart(FPS_DIGITS))

@Composable
internal fun lastSaveText(savedAtMs: Long, nowMs: Long): String {
    val seconds = ((nowMs - savedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        seconds < 60 -> stringResource(R.string.ingame_libretro_hud_last_save_just_now)
        seconds < 3600 -> stringResource(R.string.ingame_libretro_hud_last_save_minutes_ago, seconds / 60)
        else -> stringResource(R.string.ingame_libretro_hud_last_save_hours_ago, seconds / 3600)
    }
}
