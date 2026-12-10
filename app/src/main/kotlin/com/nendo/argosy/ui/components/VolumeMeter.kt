package com.nendo.argosy.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.storage.StorageVolumeType
import com.nendo.argosy.data.storage.StorageVolumeInfo
import com.nendo.argosy.data.storage.UNKNOWN_LOCATION_KEY
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatBytes
import com.nendo.argosy.util.formatRelativeTimeShort
import java.time.Instant

data class VolumeMeterCategory(
    val label: String,
    val color: Color,
    val bytes: Long,
    val perVolume: Map<String, Long>
)

/**
 * The chart slot each storage category keeps on every storage screen, as an index into
 * `ChartPalette.series`. A category that is hidden leaves its slot unused.
 */
enum class StorageChartSlot { GAMES, STEAM, APPS, CACHES, MUSIC, MEDIA }

fun storageChartColor(series: List<Color>, slot: StorageChartSlot): Color =
    series[slot.ordinal.mod(series.size)]

/**
 * Volume colours for the storage bars, keyed by [StorageVolumeInfo.key]: internal volumes take
 * [neutral] and each external volume takes the next chart colour of [series].
 */
fun storageVolumeColors(
    volumes: List<StorageVolumeInfo>,
    neutral: Color,
    series: List<Color>
): Map<String, Color> {
    var externalIndex = 0
    return volumes.associate { volume ->
        volume.key to if (volume.type == StorageVolumeType.INTERNAL || series.isEmpty()) {
            neutral
        } else {
            series[(externalIndex++).mod(series.size)]
        }
    }
}

@Composable
fun storageTrackColor(): Color = LocalArgosyTheme.current.surfaceOverlay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VolumeMeterHero(
    volumes: List<StorageVolumeInfo>,
    categories: List<VolumeMeterCategory>,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val trackColor = storageTrackColor()
    val otherColor = theme.textPrimary
        .copy(alpha = ComponentDefaults.VolumeMeter.otherFillAlpha)
        .compositeOver(trackColor)
    val otherBytes = volumes.sumOf { volume ->
        val used = volume.totalBytes - volume.availableBytes
        val argosy = categories.sumOf { it.perVolume[volume.key] ?: 0L }
        (used - argosy).coerceAtLeast(0L)
    }
    val swatchRadius = ComponentDefaults.VolumeMeter.radius.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        volumes.forEach { volume ->
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = volume.displayName,
                        style = type.row,
                        color = theme.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(
                            R.string.ui_volume_meter_free,
                            formatBytes(volume.availableBytes)
                        ),
                        style = type.fact,
                        color = theme.textSecondary
                    )
                }
                val segments = buildList {
                    categories.forEach { category ->
                        add(category.color to (category.perVolume[volume.key] ?: 0L))
                    }
                    val argosyBytes = categories.sumOf { it.perVolume[volume.key] ?: 0L }
                    val usedBytes = volume.totalBytes - volume.availableBytes
                    add(otherColor to (usedBytes - argosyBytes).coerceAtLeast(0L))
                }
                SegmentedMeterBar(
                    totalBytes = volume.totalBytes,
                    segments = segments,
                    trackColor = trackColor
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.StorageLegend.gap.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            categories.forEach { category ->
                LegendEntry(
                    swatchColor = category.color,
                    swatchRadius = swatchRadius,
                    label = category.label,
                    bytes = category.bytes
                )
            }
            if (otherBytes > 0L) {
                LegendEntry(
                    swatchColor = otherColor,
                    swatchRadius = swatchRadius,
                    label = stringResource(R.string.ui_volume_meter_other),
                    bytes = otherBytes
                )
            }
        }
        val unknownBytes = categories.sumOf { it.perVolume[UNKNOWN_LOCATION_KEY] ?: 0L }
        if (unknownBytes > 0L) {
            Text(
                text = stringResource(R.string.ui_volume_meter_unknown_location, formatBytes(unknownBytes)),
                style = type.fact,
                color = theme.statusWarning
            )
        }
    }
}

@Composable
fun storageComputedLabel(computedAtMillis: Long?, isRefreshing: Boolean): String = when {
    isRefreshing -> stringResource(R.string.storage_computed_label_computing)
    computedAtMillis != null && computedAtMillis > 0L -> stringResource(
        R.string.storage_computed_label_computed,
        formatRelativeTimeShort(LocalContext.current, Instant.ofEpochMilli(computedAtMillis))
    )
    else -> stringResource(R.string.storage_computed_label_never)
}

@Composable
private fun LegendEntry(
    swatchColor: Color,
    swatchRadius: Dp,
    label: String,
    bytes: Long
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Box(
            modifier = Modifier
                .size(ComponentDefaults.StorageLegend.swatchSize.dp)
                .background(swatchColor, RoundedCornerShape(swatchRadius))
        )
        Text(text = label, style = type.fact, color = theme.textSecondary)
        Text(text = formatBytes(bytes), style = type.fact, color = theme.textPrimary)
    }
}

/**
 * A segmented meter. Each segment fills its share of [totalBytes], drawn left to right.
 */
@Composable
fun SegmentedMeterBar(
    totalBytes: Long,
    segments: List<Pair<Color, Long>>,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    MeterCanvas(
        fillFraction = if (totalBytes > 0L) {
            (segments.sumOf { it.second.coerceAtLeast(0L) }.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        },
        segments = segments,
        tickFractions = emptyList(),
        trackColor = trackColor,
        modifier = modifier
    )
}

/**
 * A meter on the stepped size scale. The fill ends where [scale] places [bytes] and is split
 * between [segments] by their share; a tick marks each break point of the scale.
 */
@Composable
fun StepMeterBar(
    scale: StorageSizeScale,
    bytes: Long,
    segments: List<Pair<Color, Long>>,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    MeterCanvas(
        fillFraction = scale.fractionOf(bytes, ComponentDefaults.StorageScale.minFillRatio),
        segments = segments,
        tickFractions = scale.tickFractions(),
        trackColor = trackColor,
        modifier = modifier
    )
}

@Composable
private fun MeterCanvas(
    fillFraction: Float,
    segments: List<Pair<Color, Long>>,
    tickFractions: List<Float>,
    trackColor: Color,
    modifier: Modifier
) {
    val height = ComponentDefaults.VolumeMeter.height.dp
    val radius = ComponentDefaults.VolumeMeter.radius.dp
    val gap = ComponentDefaults.VolumeMeter.segmentGap.dp
    val tickWidth = Dimens.borderThin
    val tickColor = LocalArgosyTheme.current.textPrimary.copy(alpha = ComponentDefaults.StorageScale.tickAlpha)
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val corner = CornerRadius(radius.toPx(), radius.toPx())
        drawRoundRect(color = trackColor, cornerRadius = corner)
        val clip = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner))
        }
        clipPath(clip) {
            val drawn = segments.filter { it.second > 0L }
            val segmentTotal = drawn.sumOf { it.second }
            if (fillFraction > 0f && segmentTotal > 0L) {
                val gapPx = gap.toPx()
                val fillWidth = size.width * fillFraction
                val usable = (fillWidth - gapPx * (drawn.size - 1)).coerceAtLeast(0f)
                var x = 0f
                drawn.forEach { (color, segmentBytes) ->
                    val width = (segmentBytes.toDouble() / segmentTotal * usable).toFloat()
                    if (width > 0f && x < size.width) {
                        drawRect(
                            color = color,
                            topLeft = Offset(x, 0f),
                            size = Size(width.coerceAtMost(size.width - x), size.height)
                        )
                    }
                    x += width + gapPx
                }
            }
            val tickPx = tickWidth.toPx()
            tickFractions.forEach { fraction ->
                drawRect(
                    color = tickColor,
                    topLeft = Offset(size.width * fraction - tickPx / 2f, 0f),
                    size = Size(tickPx, size.height)
                )
            }
        }
    }
}
