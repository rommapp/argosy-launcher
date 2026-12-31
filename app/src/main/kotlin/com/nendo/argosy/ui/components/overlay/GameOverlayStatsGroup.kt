package com.nendo.argosy.ui.components.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.ui.common.OverlayReadout
import com.nendo.argosy.ui.common.icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.domain.model.BatteryThresholds
import com.nendo.argosy.ui.components.BatteryIcon
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal sealed interface StatsReadout {
    data class Battery(val level: Int, val charging: Boolean) : StatsReadout
    data class Label(
        val key: String,
        val text: String,
        val monospace: Boolean,
        val highlighted: Boolean,
        val wallIcon: ImageVector? = null
    ) : StatsReadout
}

@Composable
internal fun statsReadouts(layout: GameOverlayLayout, readings: GameOverlayReadings): List<StatsReadout> {
    val now = readings.nowMs
    return buildList {
        if (layout.showBattery) readings.batteryLevel?.takeIf { it >= 0 }?.let {
            add(StatsReadout.Battery(it, readings.batteryCharging))
        }
        if (layout.showClock) add(StatsReadout.Label("clock", clockText(now), monospace = false, highlighted = false))
        if (layout.showSessionTime) readings.sessionStartMs?.let {
            add(StatsReadout.Label("session", sessionText(it, now), monospace = true, highlighted = false))
        }
        if (layout.showFps) readings.fps?.let {
            add(
                StatsReadout.Label(
                    "fps",
                    fpsText(it),
                    monospace = true,
                    highlighted = false,
                    wallIcon = OverlayReadout.FPS.icon
                )
            )
        }
        if (layout.showLastSave) readings.lastSaveAtMs?.let {
            val fresh = now - it < ComponentDefaults.GameOverlay.newReadoutHighlightMs
            add(StatsReadout.Label("lastSave", lastSaveText(it, now), monospace = false, highlighted = fresh))
        }
    }
}

@Composable
internal fun overlayFill(): Color =
    LocalArgosyTheme.current.surfaceOverlay.copy(alpha = ComponentDefaults.GameOverlay.fillAlpha)

internal fun Modifier.overlaySurface(fill: Color, shape: Shape, outlined: Boolean, outline: Color): Modifier {
    val filled = background(fill, shape)
    return if (outlined) filled.border(ComponentDefaults.GameOverlay.dragOutlineDp.dp, outline, shape) else filled
}

internal fun wallShape(onStartWall: Boolean): Shape = if (onStartWall) {
    RoundedCornerShape(topEnd = Dimens.radiusControl, bottomEnd = Dimens.radiusControl)
} else {
    RoundedCornerShape(topStart = Dimens.radiusControl, bottomStart = Dimens.radiusControl)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatsGroup(
    readouts: List<StatsReadout>,
    style: OverlayStyle,
    onStartSide: Boolean,
    snapped: Boolean,
    outlined: Boolean,
    modifier: Modifier = Modifier
) {
    if (readouts.isEmpty()) return
    val fill = overlayFill()
    val outline = LocalArgosyTheme.current.hairlineHigh
    val ordered = remember(readouts, onStartSide, snapped) {
        if (onStartSide || snapped) readouts else readouts.reversed()
    }
    when {
        snapped -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            horizontalAlignment = if (onStartSide) Alignment.Start else Alignment.End
        ) {
            val shape = wallShape(onStartSide)
            ordered.forEach { readout ->
                ReadoutContent(
                    readout,
                    Modifier
                        .overlaySurface(fill, shape, outlined, outline)
                        .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
                    onWall = true
                )
            }
        }
        style == OverlayStyle.CHIPS -> {
            val maxWidth = LocalConfiguration.current.screenWidthDp.dp *
                ComponentDefaults.GameOverlay.chipsWrapWidthRatio
            FlowRow(
                modifier = modifier.widthIn(max = maxWidth),
                horizontalArrangement = Arrangement.spacedBy(
                    Dimens.spacingXs,
                    if (onStartSide) Alignment.Start else Alignment.End
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                val shape = RoundedCornerShape(Dimens.radiusSmall)
                ordered.forEach { readout ->
                    ReadoutContent(
                        readout,
                        Modifier
                            .overlaySurface(fill, shape, outlined, outline)
                            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
                    )
                }
            }
        }
        else -> Row(
            modifier = modifier
                .overlaySurface(fill, RoundedCornerShape(Dimens.radiusPill), outlined, outline)
                .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            ordered.forEach { ReadoutContent(it, Modifier) }
        }
    }
}

@Composable
private fun ReadoutContent(readout: StatsReadout, modifier: Modifier, onWall: Boolean = false) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    when (readout) {
        is StatsReadout.Battery -> {
            val color = when {
                readout.charging -> ColorTokens.Domain.Battery.charging
                readout.level <= BatteryThresholds.LOW_PERCENT -> ColorTokens.Domain.Battery.low
                else -> theme.textPrimary
            }
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                BatteryIcon(
                    level = readout.level,
                    isCharging = readout.charging,
                    color = color,
                    modifier = Modifier.size(width = Dimens.iconSm, height = Dimens.batteryIconHeightSmall)
                )
                Text(
                    text = stringResource(R.string.ui_game_overlay_battery_percent, readout.level),
                    style = type.caption,
                    color = color,
                    maxLines = 1
                )
            }
        }
        is StatsReadout.Label -> {
            val color = if (readout.highlighted) theme.accent else theme.textPrimary
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                readout.wallIcon?.takeIf { onWall }?.let {
                    Icon(imageVector = it, contentDescription = null, tint = color, modifier = Modifier.size(Dimens.iconSm))
                }
                Text(
                    text = readout.text,
                    style = if (readout.monospace) type.caption.copy(fontFamily = type.fact.fontFamily) else type.caption,
                    color = color,
                    maxLines = 1
                )
            }
        }
    }
}
