package com.nendo.argosy.ui.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.BatteryThresholds
import com.nendo.argosy.ui.components.BatteryState
import com.nendo.argosy.ui.components.LocalStatusBarItems
import com.nendo.argosy.ui.components.NetworkLink
import com.nendo.argosy.ui.components.NetworkStatus
import com.nendo.argosy.ui.components.rememberBatteryState
import com.nendo.argosy.ui.components.rememberNetworkStatus
import com.nendo.argosy.util.formatClockTime
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val MINUTE_MS = 60_000L
private const val SIDE_PAD = 8
private const val GAP = 7
private const val MARK_HEIGHT = 7
private const val BATTERY_WIDTH = 16
private const val BATTERY_ROOM = 11
private const val NETWORK_WIDTH = 13

@Composable
internal fun RetroClock(modifier: Modifier = Modifier) {
    val items = LocalStatusBarItems.current
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - now.mod(MINUTE_MS))
            now = System.currentTimeMillis()
        }
    }
    Row(
        modifier.padding(horizontal = SIDE_PAD.dp),
        verticalAlignment = pixelCentered()
    ) {
        if (items.network) {
            val network by rememberNetworkStatus()
            NetworkBars(network)
        }
        Spacer(Modifier.weight(1f))
        if (items.clock) PixelText(formatClockTime(context, now), PixelFont.LABEL, RetroColors.white, shadow = true)
        if (items.battery) {
            val battery by rememberBatteryState()
            Spacer(Modifier.width(GAP.dp))
            BatteryMark(battery)
        }
    }
}

@Composable
private fun BatteryMark(battery: BatteryState) {
    val accent = LocalRetroAccent.current
    val color = when {
        battery.isCharging -> accent.block
        battery.level <= BatteryThresholds.LOW_PERCENT -> RetroColors.low
        else -> RetroColors.good
    }
    Canvas(Modifier.size(BATTERY_WIDTH.dp, MARK_HEIGHT.dp)) {
        pixelRect(0, 0, BATTERY_ROOM + 4, MARK_HEIGHT, RetroColors.hint)
        pixelRect(BATTERY_ROOM + 4, 2, 1, 3, RetroColors.hint)
        pixelRect(1, 1, BATTERY_ROOM + 2, MARK_HEIGHT - 2, RetroColors.paperInk)
        pixelRect(2, 2, (battery.level * BATTERY_ROOM / 100f).roundToInt().coerceAtLeast(1), 3, color)
    }
}

@Composable
private fun NetworkBars(network: NetworkStatus) {
    val accent = LocalRetroAccent.current
    val color = if (network.link == NetworkLink.OFFLINE) RetroColors.empty else accent.block
    Canvas(Modifier.size(NETWORK_WIDTH.dp, MARK_HEIGHT.dp)) {
        listOf(2, 4, 7).forEachIndexed { index, tall -> pixelRect(index * 5, MARK_HEIGHT - tall, 3, tall, color) }
    }
}
