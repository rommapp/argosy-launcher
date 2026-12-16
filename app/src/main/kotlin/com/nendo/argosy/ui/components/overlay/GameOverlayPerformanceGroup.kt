package com.nendo.argosy.ui.components.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.hardware.overlay.FramePacing
import com.nendo.argosy.hardware.overlay.FramePacingWindow
import com.nendo.argosy.ui.components.HardwareStatsUi
import com.nendo.argosy.ui.components.SegmentedMeterBar
import com.nendo.argosy.ui.components.clockLabel
import com.nendo.argosy.ui.components.fanSpeedLabel
import com.nendo.argosy.ui.components.heatColor
import com.nendo.argosy.ui.components.temperatureLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private const val METER_SCALE = 1000L
private const val NS_PER_MS = 1_000_000.0

internal sealed interface PerformanceMeter {
    data class Clock(val label: Int, val mhz: Int?, val tempC: Float?, val load: Float?) : PerformanceMeter
    data class Fan(val rpm: Int, val load: Float?) : PerformanceMeter
    data class Pacing(val window: FramePacingWindow) : PerformanceMeter
}

internal fun performanceMeters(layout: GameOverlayLayout, readings: GameOverlayReadings): List<PerformanceMeter> {
    if (!layout.showsPerformanceGroup) return emptyList()
    val hardware: HardwareStatsUi? = readings.hardware
    return buildList {
        if (layout.showCpuGpu && hardware != null) {
            if (hardware.hasCpu) {
                add(PerformanceMeter.Clock(R.string.ui_quick_settings_stats_cpu, hardware.cpuMhz, hardware.cpuTempC, hardware.cpuLoad))
            }
            if (hardware.hasGpu) {
                add(PerformanceMeter.Clock(R.string.ui_quick_settings_stats_gpu, hardware.gpuMhz, hardware.gpuTempC, hardware.gpuLoad))
            }
            hardware.fanRpm?.let { add(PerformanceMeter.Fan(it, hardware.fanLoad)) }
        }
        if (layout.showFramePacing) readings.pacing?.takeIf { it.bars.isNotEmpty() }?.let {
            add(PerformanceMeter.Pacing(it))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PerformanceGroup(
    meters: List<PerformanceMeter>,
    style: OverlayStyle,
    onStartSide: Boolean,
    snapped: Boolean,
    outlined: Boolean,
    modifier: Modifier = Modifier
) {
    if (meters.isEmpty()) return
    val fill = overlayFill()
    val outline = LocalArgosyTheme.current.hairlineHigh
    val width = ComponentDefaults.GameOverlay.performanceWidthDp.dp
    val clocks = remember(meters) { meters.filterNot { it is PerformanceMeter.Pacing } }
    val pacing = remember(meters) { meters.firstNotNullOfOrNull { it as? PerformanceMeter.Pacing } }
    val alignment = if (onStartSide) Alignment.Start else Alignment.End
    when {
        snapped -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            horizontalAlignment = alignment
        ) {
            val shape = wallShape(onStartSide)
            meters.forEach { meter ->
                MeterTile(meter, Modifier.width(width / 2).tile(fill, shape, outlined, outline))
            }
        }
        style == OverlayStyle.CHIPS -> FlowRow(
            modifier = modifier.width(width),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs, alignment),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            val shape = RoundedCornerShape(Dimens.radiusSmall)
            val chipWidth = (width - Dimens.spacingXs * (clocks.size - 1).coerceAtLeast(0)) / clocks.size.coerceAtLeast(1)
            clocks.forEach { MeterTile(it, Modifier.width(chipWidth).tile(fill, shape, outlined, outline)) }
            pacing?.let { MeterTile(it, Modifier.width(width).tile(fill, shape, outlined, outline)) }
        }
        else -> Column(
            modifier = modifier
                .width(width)
                .overlaySurface(fill, RoundedCornerShape(Dimens.radiusContainer), outlined, outline)
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            if (clocks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    clocks.forEach { MeterTile(it, Modifier.weight(1f)) }
                }
            }
            pacing?.let { MeterTile(it, Modifier.fillMaxWidth()) }
        }
    }
}

private fun Modifier.tile(fill: Color, shape: Shape, outlined: Boolean, outline: Color): Modifier =
    overlaySurface(fill, shape, outlined, outline).padding(Dimens.spacingSm)

@Composable
private fun MeterTile(meter: PerformanceMeter, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        when (meter) {
            is PerformanceMeter.Clock -> {
                MeterHeader(
                    label = stringResource(meter.label),
                    trailing = meter.tempC?.let { temperatureLabel(it) },
                    trailingColor = heatColor(meter.tempC)
                )
                Text(text = meter.mhz?.let { clockLabel(it) } ?: "", style = type.fact, color = theme.textPrimary, maxLines = 1)
                meter.load?.let { LoadBar(it) }
            }
            is PerformanceMeter.Fan -> {
                MeterHeader(label = stringResource(R.string.ui_quick_settings_stats_fan), trailing = null, trailingColor = theme.textSecondary)
                Text(text = fanSpeedLabel(meter.rpm), style = type.fact, color = theme.textPrimary, maxLines = 1)
                meter.load?.let { LoadBar(it) }
            }
            is PerformanceMeter.Pacing -> {
                MeterHeader(
                    label = stringResource(R.string.ui_game_overlay_pacing_label),
                    trailing = meter.window.targetNs?.let {
                        stringResource(R.string.ui_game_overlay_pacing_target, it / NS_PER_MS)
                    },
                    trailingColor = theme.textSecondary
                )
                PacingBars(meter.window, ComponentDefaults.GameOverlay.pacingGraphHeightDp.dp)
            }
        }
    }
}

@Composable
private fun MeterHeader(label: String, trailing: String?, trailingColor: Color) {
    val type = LocalArgosyType.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = type.caption,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        trailing?.let { Text(text = it, style = type.caption, color = trailingColor, maxLines = 1) }
    }
}

@Composable
private fun LoadBar(load: Float) {
    SegmentedMeterBar(
        totalBytes = METER_SCALE,
        segments = listOf(LocalArgosyTheme.current.accent to (load.coerceIn(0f, 1f) * METER_SCALE).toLong()),
        trackColor = LocalArgosyTheme.current.hairlineLow
    )
}

@Composable
private fun PacingBars(window: FramePacingWindow, height: Dp) {
    val theme = LocalArgosyTheme.current
    val good = theme.statusGood
    val bad = theme.statusCritical
    val targetLine = theme.textSecondary
    val target = window.targetNs ?: return
    Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
        val gap = ComponentDefaults.GameOverlay.pacingBarGapDp.dp.toPx()
        val slot = size.width / FramePacing.WINDOW_FRAMES
        val barWidth = (slot - gap).coerceAtLeast(1f)
        val ceiling = target * ComponentDefaults.GameOverlay.pacingRangeTargets.toFloat()
        val start = size.width - slot * window.bars.size
        window.bars.forEachIndexed { index, bar ->
            val barHeight = (bar.frameNs / ceiling).coerceIn(0f, 1f) * size.height
            drawRect(
                color = if (bar.onTarget) good else bad,
                topLeft = Offset(start + slot * index, size.height - barHeight),
                size = Size(barWidth, barHeight)
            )
        }
        val dash = ComponentDefaults.GameOverlay.pacingTargetDashDp.dp.toPx()
        val y = size.height - (target / ceiling) * size.height
        drawLine(
            color = targetLine,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = ComponentDefaults.GameOverlay.pacingTargetStrokeDp.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))
        )
    }
}
