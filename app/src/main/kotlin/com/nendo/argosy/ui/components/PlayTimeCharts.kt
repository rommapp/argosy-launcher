package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The share of [maxValue] that [value] fills, from 0 to 1. A row with any time keeps a visible
 * sliver of [minFraction].
 */
fun playBarFraction(value: Long, maxValue: Long, minFraction: Float): Float = when {
    value <= 0L || maxValue <= 0L -> 0f
    else -> (value.toFloat() / maxValue).coerceIn(minFraction, 1f)
}

/**
 * A Play Time list row: [leading] art, the name over its [detail] fact line, the time at the
 * trailing end, and a bar under them filled to [value] of [maxValue].
 */
@Composable
fun PlayBarRow(
    name: String,
    valueLabel: String,
    value: Long,
    maxValue: Long,
    modifier: Modifier = Modifier,
    detail: String? = null,
    isFocused: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val chart = ComponentDefaults.PlayTimeChart
    val fraction = playBarFraction(value, maxValue, chart.listBarMinFillRatio)
    ArgosyRow(
        focused = isFocused,
        modifier = modifier,
        restFill = true,
        minHeight = chart.listRowHeight.dp,
        onClick = onClick,
        below = {
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = chart.listBarInset.dp)
                    .height(chart.listBarHeight.dp)
                    .clip(RoundedCornerShape(Dimens.radiusPill))
                    .background(theme.hairlineLow)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(Dimens.radiusPill))
                        .background(theme.accent)
                )
            }
        }
    ) {
        if (leading != null) leading()
        RowText(
            label = name,
            modifier = Modifier.weight(1f),
            supporting = detail,
            focused = isFocused,
            labelStyle = type.row.copy(fontWeight = FontWeight.SemiBold),
            supportingStyle = type.fact,
            labelMaxLines = 1,
            supportingMaxLines = 1
        )
        Text(
            text = valueLabel,
            style = type.body.copy(
                fontFamily = type.fact.fontFamily,
                fontFeatureSettings = type.fact.fontFeatureSettings
            ),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}
