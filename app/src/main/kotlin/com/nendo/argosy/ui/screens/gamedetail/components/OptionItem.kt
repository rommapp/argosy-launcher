package com.nendo.argosy.ui.screens.gamedetail.components

import androidx.compose.foundation.background
import com.nendo.argosy.ui.util.clickableNoFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.focusLabelFor
import com.nendo.argosy.ui.theme.generated.ColorTokens

@Composable
fun OptionItem(
    label: String,
    series: String? = null,
    subtext: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    value: String? = null,
    trailingIcon: ImageVector? = null,
    trailingTint: Color? = null,
    statusIcon: ImageVector? = null,
    statusDescription: String? = null,
    isFocused: Boolean = false,
    isDangerous: Boolean = false,
    isSelected: Boolean = false,
    isEnabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val disabledAlpha = 0.38f
    val theme = LocalArgosyTheme.current
    val backgroundColor = when {
        !isEnabled -> Color.Transparent
        isDangerous && isFocused -> theme.statusCritical.copy(alpha = 0.15f)
        isFocused -> theme.accent.copy(alpha = 0.15f)
        else -> Color.Transparent
    }
    val contentColor = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = disabledAlpha)
        isDangerous && isFocused ->
            theme.focusLabelFor(theme.statusCritical, backgroundColor.compositeOver(theme.surfaceOverlay))
        isDangerous -> theme.statusCritical
        isFocused -> theme.focusLabel
        isSelected -> theme.accentInk
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(backgroundColor, RoundedCornerShape(Dimens.radiusControl))
            .then(if (onClick != null && isEnabled) Modifier.clickableNoFocus(onClick = onClick) else Modifier)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.radiusContainer)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: contentColor,
                modifier = Modifier.width(Dimens.iconSm)
            )
        }
        val labelBlock: @Composable () -> Unit = {
            Column {
                series?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
                subtext?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalArgosyTheme.current.accentInk
                    )
                }
            }
        }
        if (value != null && !isSelected && trailingIcon == null) {
            LabelWithValue(
                modifier = Modifier.weight(1f),
                gap = Dimens.radiusContainer,
                label = labelBlock,
                value = {
                    Text(
                        text = stringResource(R.string.gamedetail_option_item_value, value),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        } else {
            Box(modifier = Modifier.weight(1f)) {
                labelBlock()
            }
        }
        if (statusIcon != null) {
            Icon(
                imageVector = statusIcon,
                contentDescription = statusDescription,
                tint = if (isFocused) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.iconXs)
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription =
                    stringResource(R.string.gamedetail_option_item_current_description),
                tint = theme.accentInk,
                modifier = Modifier.width(Dimens.iconSm)
            )
        } else if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = trailingTint ?: contentColor,
                modifier = Modifier.width(Dimens.iconSm)
            )
        }
    }
}

internal fun valueFitsBesideLabel(labelWidth: Int, valueWidth: Int, rowWidth: Int, gap: Int): Boolean =
    labelWidth + gap + valueWidth <= rowWidth || valueWidth <= (rowWidth - gap) / 2

@Composable
private fun LabelWithValue(
    modifier: Modifier,
    gap: Dp,
    label: @Composable () -> Unit,
    value: @Composable () -> Unit
) {
    Layout(
        content = {
            label()
            value()
        },
        modifier = modifier
    ) { measurables, constraints ->
        val labelMeasurable = measurables[0]
        val valueMeasurable = measurables[1]
        val gapPx = gap.roundToPx()
        val labelNatural = labelMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val valueNatural = valueMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            labelNatural + gapPx + valueNatural
        }
        val sideBySide = valueFitsBesideLabel(labelNatural, valueNatural, width, gapPx)
        val loose = Constraints(maxWidth = width)
        if (sideBySide) {
            val valuePlaceable = valueMeasurable.measure(Constraints(maxWidth = valueNatural.coerceAtMost(width)))
            val labelPlaceable = labelMeasurable.measure(
                Constraints(maxWidth = (width - gapPx - valuePlaceable.width).coerceAtLeast(0))
            )
            val height = maxOf(labelPlaceable.height, valuePlaceable.height)
            layout(width, height) {
                labelPlaceable.placeRelative(0, (height - labelPlaceable.height) / 2)
                valuePlaceable.placeRelative(width - valuePlaceable.width, (height - valuePlaceable.height) / 2)
            }
        } else {
            val labelPlaceable = labelMeasurable.measure(loose)
            val valuePlaceable = valueMeasurable.measure(loose)
            layout(width, labelPlaceable.height + valuePlaceable.height) {
                labelPlaceable.placeRelative(0, 0)
                valuePlaceable.placeRelative(0, labelPlaceable.height)
            }
        }
    }
}
