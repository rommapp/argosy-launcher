package com.nendo.argosy.ui.components.playtime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * One segment of a proportional band and its row beneath it. [detail] is a fact after the name,
 * such as the last-played date that tells two devices of one name apart.
 */
data class ShareSegment(
    val label: String,
    val valueMs: Long,
    val color: Color,
    val valueLabel: String,
    val shareLabel: String,
    val detail: String? = null
)

/**
 * A proportional band with a gap between segments and one row per segment beneath it. Row text
 * stays in text ink; the dot beside it carries the identity.
 */
@Composable
fun PlayShareBand(
    segments: List<ShareSegment>,
    modifier: Modifier = Modifier
) {
    val chart = ComponentDefaults.PlayTimeChart
    val drawn = remember(segments) { segments.filter { it.valueMs > 0L } }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(chart.figureGap.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chart.shareBandHeight.dp)
                .clip(RoundedCornerShape(Dimens.radiusSmall)),
            horizontalArrangement = Arrangement.spacedBy(chart.shareBandGap.dp)
        ) {
            drawn.forEach { segment ->
                Box(
                    modifier = Modifier
                        .weight(segment.valueMs.toFloat())
                        .fillMaxHeight()
                        .background(segment.color)
                )
            }
        }
        Column {
            segments.forEach { segment -> ShareRow(segment) }
        }
    }
}

@Composable
private fun ShareRow(segment: ShareSegment) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val chart = ComponentDefaults.PlayTimeChart
    Row(
        modifier = Modifier.fillMaxWidth().height(chart.shareRowHeight.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(chart.shareRowGap.dp)
    ) {
        Box(modifier = Modifier.size(chart.legendSwatch.dp).clip(CircleShape).background(segment.color))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(chart.shareRowGap.dp)
        ) {
            Text(
                text = segment.label,
                style = type.body,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (segment.detail != null) {
                Text(
                    text = segment.detail,
                    style = type.fact,
                    color = theme.textFaint,
                    maxLines = 1
                )
            }
        }
        Text(
            text = segment.valueLabel,
            style = type.body.copy(
                fontFamily = type.fact.fontFamily,
                fontFeatureSettings = type.fact.fontFeatureSettings
            ),
            color = theme.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(chart.shareValueWidth.dp)
        )
        Text(
            text = segment.shareLabel,
            style = type.fact,
            color = theme.textFaint,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(chart.legendShareWidth.dp)
        )
    }
}
