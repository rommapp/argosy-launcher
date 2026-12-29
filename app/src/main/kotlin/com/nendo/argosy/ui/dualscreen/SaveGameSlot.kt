package com.nendo.argosy.ui.dualscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.SegmentedMeterBar
import com.nendo.argosy.ui.components.frostedVisualChromeHeight
import com.nendo.argosy.ui.components.playtime.PlayCalendar
import com.nendo.argosy.ui.components.playtime.PlayWaveform
import com.nendo.argosy.ui.components.playtime.playHourLabel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private const val SAVE_GAME_SCRIM = 0.82f
private const val HOURS_IN_DAY = 24
private const val HOUR_LABEL_STEP = 6

@Composable
internal fun SaveGameSlot(slot: PresentationSlot.SaveGame, bottomInset: Dp) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth / maxHeight >= ComponentDefaults.HomeColumns.wideAspectMin
        slot.backgroundPath?.let { backdrop ->
            AsyncImage(
                model = rememberFileImageModel(backdrop),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = SAVE_GAME_SCRIM))
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = Dimens.spacingXl,
                    end = Dimens.spacingXl,
                    top = Dimens.spacingLg + frostedVisualChromeHeight,
                    bottom = bottomInset + Dimens.spacingLg
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            SaveGameHeader(slot)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
            ) {
                SaveGamePanel(
                    title = stringResource(R.string.savesync_presentation_calendar_title),
                    modifier = Modifier.weight(1f)
                ) {
                    val accent = com.nendo.argosy.ui.theme.LocalArgosyTheme.current.accent
                    val daySlots = remember(slot.days) { List(slot.days.size) { 0 } }
                    PlayCalendar(
                        days = slot.days,
                        daySlots = daySlots,
                        seriesColors = listOf(accent),
                        othersColor = accent,
                        selectedIndex = null,
                        showSelection = false,
                        onCellTap = {},
                        markedIndices = slot.saveDayIndices
                    )
                    SaveMarkerLegend()
                }
                SaveGamePanel(
                    title = stringResource(R.string.savesync_presentation_rhythm_title),
                    modifier = Modifier.weight(1f),
                    trailing = slot.peakLabel
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val weekdays = remember { DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) } }
                    val hours = remember(context) {
                        (0 until HOURS_IN_DAY step HOUR_LABEL_STEP).map { playHourLabel(context, it) }
                    }
                    PlayWaveform(
                        weekHourMs = slot.weekHourMs,
                        weekdayLabels = weekdays,
                        hourLabels = hours,
                        selectedWeekday = null,
                        selectedHour = null,
                        onCellTap = { _, _ -> }
                    )
                }
                if (wide) SaveGameDevicesPanel(slot, Modifier.weight(1f))
            }
            if (!wide) SaveGameDevicesPanel(slot, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SaveGameDevicesPanel(slot: PresentationSlot.SaveGame, modifier: Modifier) {
    if (slot.devices.isEmpty()) return
    SaveGamePanel(title = stringResource(R.string.savesync_presentation_devices_title), modifier = modifier) {
        SegmentedMeterBar(
            totalBytes = slot.totalDeviceMs,
            segments = slot.deviceSegments,
            trackColor = LocalArgosyTheme.current.surfaceSunken
        )
        slot.devices.forEach { device -> SaveGameDeviceRow(device) }
    }
}

@Composable
private fun SaveGameHeader(slot: PresentationSlot.SaveGame) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.saveSyncAttentionCover)
                .aspectRatio(COVER_ASPECT)
                .nativeCover(slot.coverPath)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(theme.surfaceBase)
        ) {
            AsyncImage(
                model = rememberFileImageModel(slot.coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(
                text = slot.title,
                style = LocalArgosyType.current.hero,
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = slot.subtitle,
                style = LocalArgosyType.current.body,
                color = theme.textSecondary,
                maxLines = 2
            )
        }
        slot.totalLabel?.let {
            Text(
                text = it,
                style = LocalArgosyType.current.screenTitle,
                color = theme.accentInk
            )
        }
    }
}

@Composable
private fun SaveGamePanel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .background(
                com.nendo.argosy.ui.components.overlayPanelColor()
                    .copy(alpha = com.nendo.argosy.ui.theme.generated.ComponentDefaults.Overlay.panelFillAlpha)
            )
            .padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = title,
                style = LocalArgosyType.current.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            trailing?.let {
                Text(
                    text = it,
                    style = LocalArgosyType.current.caption,
                    color = theme.textPrimary,
                    maxLines = 1
                )
            }
        }
        content()
    }
}

@Composable
private fun SaveMarkerLegend() {
    val theme = LocalArgosyTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.dotSm)
                .clip(CircleShape)
                .background(theme.textPrimary)
        )
        Text(
            text = stringResource(R.string.savesync_presentation_save_marker),
            style = LocalArgosyType.current.caption,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun SaveGameDeviceRow(device: SaveGameDevice, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Box(modifier = Modifier.size(Dimens.dotSm).clip(CircleShape).background(device.color))
        Icon(
            painter = device.kind.icon,
            contentDescription = null,
            tint = theme.textPrimary,
            modifier = Modifier.size(Dimens.iconMd)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                Text(
                    text = device.label,
                    style = LocalArgosyType.current.body,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (device.isThisDevice) {
                    Text(
                        text = stringResource(R.string.savesync_presentation_this_device),
                        style = LocalArgosyType.current.caption,
                        color = theme.textPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Dimens.radiusPill))
                            .background(theme.surfaceBase)
                            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
                    )
                }
            }
            Text(
                text = device.detail,
                style = LocalArgosyType.current.caption,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = device.valueLabel,
            style = LocalArgosyType.current.body,
            color = theme.textPrimary,
            maxLines = 1
        )
        Text(
            text = device.shareLabel,
            style = LocalArgosyType.current.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}
