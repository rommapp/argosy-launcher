package com.nendo.argosy.ui.components.overlay

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.ui.common.OverlayPageNavigation
import com.nendo.argosy.ui.common.OverlayReadout
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.nameRes
import com.nendo.argosy.ui.components.HardwareStatsUi
import com.nendo.argosy.ui.components.clockLabel
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
fun overlayReadoutValue(readout: OverlayReadout, readings: GameOverlayReadings, hardware: HardwareStatsUi?): String {
    val empty = stringResource(R.string.overlay_page_chip_empty)
    val now = readings.nowMs
    return when (readout) {
        OverlayReadout.BATTERY -> readings.batteryLevel?.takeIf { it >= 0 }
            ?.let { stringResource(R.string.overlay_page_chip_percent, it) } ?: empty
        OverlayReadout.CLOCK -> clockText(now)
        OverlayReadout.SESSION_TIME -> readings.sessionStartMs?.let { sessionText(it, now).trim() } ?: empty
        OverlayReadout.FPS -> readings.fps?.let { fpsText(it).trim() } ?: empty
        OverlayReadout.LAST_SAVE -> readings.lastSaveAtMs?.let { lastSaveText(it, now) }
            ?: stringResource(R.string.overlay_page_chip_none_yet)
        OverlayReadout.CPU_GPU -> hardware?.cpuMhz?.let { clockLabel(it) } ?: empty
        OverlayReadout.FRAME_PACING -> stringResource(R.string.overlay_page_chip_pacing)
    }
}

/**
 * The caption over a group's readout grid: the group's name, and on the right the name of
 * [focused], the readout focus is on in this group, or nothing.
 */
@Composable
fun OverlayReadoutCaption(
    group: OverlayGroup,
    focused: OverlayReadout?,
    hasRoot: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(group.nameRes),
            style = type.caption,
            color = theme.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (focused != null) {
            val name = stringResource(focused.labelRes)
            Text(
                text = if (focused.needsRoot(hasRoot)) stringResource(R.string.overlay_page_caption_needs_root, name) else name,
                style = type.caption,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * [readouts] in rows of [OverlayPageNavigation.COLUMNS] chips, each the readout's icon over its
 * live value, lit while [layout] shows it. [focusedChip] is the index focus is on, or -1.
 */
@Composable
fun OverlayReadoutGrid(
    readouts: List<OverlayReadout>,
    layout: GameOverlayLayout,
    readings: GameOverlayReadings,
    hardware: HardwareStatsUi?,
    focusedChip: Int,
    onChipClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(readouts) { readouts.chunked(OverlayPageNavigation.COLUMNS) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        lines.forEachIndexed { line, chips ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                chips.forEachIndexed { column, readout ->
                    val index = line * OverlayPageNavigation.COLUMNS + column
                    OverlayReadoutChip(
                        readout = readout,
                        value = overlayReadoutValue(readout, readings, hardware),
                        on = readout.isOn(layout),
                        focused = index == focusedChip,
                        onClick = { onChipClick(index) },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(OverlayPageNavigation.COLUMNS - chips.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun OverlayReadoutChip(
    readout: OverlayReadout,
    value: String,
    on: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val outline = if (on) Modifier else Modifier.border(Dimens.borderThin, theme.hairlineHigh, shape)
    Row(
        modifier = modifier
            .then(outline)
            .then(rowFrameModifier(focused = focused, restFill = on, minHeight = chipHeight, onClick = onClick))
            .alpha(if (on) 1f else ComponentDefaults.OverlayPage.chipOffAlpha),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(
            icon = readout.icon,
            focused = focused,
            size = Dimens.iconSm,
            contentDescription = stringResource(readout.labelRes)
        )
        Text(
            text = value,
            style = LocalArgosyType.current.caption,
            color = if (focused) theme.focusLabel else theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private val chipHeight: Dp get() = ComponentDefaults.OverlayPage.chipHeightDp.dp
