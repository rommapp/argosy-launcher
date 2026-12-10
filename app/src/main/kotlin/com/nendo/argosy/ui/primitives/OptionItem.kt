package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

/**
 * The menu row: bare at rest, filled on focus. [value] trails the label and drops under it when
 * the two do not fit one line. [isSelected] marks the chosen row with the accent and a check,
 * which replaces [trailingIcon]; [isCurrent] marks the open route with the accent alone.
 * [iconOnly] draws [icon] by itself, for a collapsed rail, with [badge] on its corner.
 */
@Composable
fun OptionItem(
    label: String,
    series: String? = null,
    subtext: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    value: String? = null,
    badge: String? = null,
    trailingIcon: ImageVector? = null,
    trailingTint: Color? = null,
    statusIcon: ImageVector? = null,
    statusDescription: String? = null,
    isFocused: Boolean = false,
    isDangerous: Boolean = false,
    isSelected: Boolean = false,
    isCurrent: Boolean = false,
    isEnabled: Boolean = true,
    iconOnly: Boolean = false,
    labelMaxLines: Int = Int.MAX_VALUE,
    leading: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val focused = isFocused && isEnabled
    val currentTint = if (isCurrent && !focused && !isDangerous) LocalArgosyTheme.current.accentInk else null
    ArgosyRow(
        focused = focused,
        enabled = isEnabled,
        critical = isDangerous,
        onClick = onClick,
        onLongClick = onLongClick
    ) {
        if (iconOnly && icon != null) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box {
                    RowIcon(
                        icon = icon,
                        focused = focused,
                        critical = isDangerous,
                        tint = iconTint ?: currentTint,
                        size = Dimens.iconSm,
                        contentDescription = label
                    )
                    if (badge != null) RowBadge(text = badge, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
            return@ArgosyRow
        }
        if (leading != null) leading()
        if (icon != null) {
            RowIcon(
                icon = icon,
                focused = focused,
                critical = isDangerous,
                tint = iconTint ?: currentTint,
                size = Dimens.iconSm
            )
        }
        val labelBlock: @Composable () -> Unit = {
            RowText(
                label = label,
                overline = series,
                supporting = subtext,
                supportingStyle = LocalArgosyType.current.caption,
                labelMaxLines = labelMaxLines,
                focused = focused,
                critical = isDangerous,
                chosen = isSelected || isCurrent,
                labelTrailing = if (badge != null) {
                    { RowBadge(text = badge) }
                } else {
                    null
                }
            )
        }
        if (value != null && !isSelected && trailingIcon == null) {
            LabelWithValue(
                modifier = Modifier.weight(1f),
                gap = rowGap,
                label = labelBlock,
                value = {
                    Text(
                        text = stringResource(R.string.gamedetail_option_item_value, value),
                        style = LocalArgosyType.current.body,
                        color = rowSupportingColor(),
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
            RowIcon(
                icon = statusIcon,
                focused = focused,
                size = Dimens.iconXs,
                contentDescription = statusDescription
            )
        }
        if (isSelected) {
            RowChosenMark(
                contentDescription = stringResource(R.string.gamedetail_option_item_current_description)
            )
        } else if (trailingIcon != null) {
            RowIcon(
                icon = trailingIcon,
                focused = focused,
                critical = isDangerous,
                tint = trailingTint ?: currentTint ?: rowIconTint(focused, isDangerous),
                size = Dimens.iconSm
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
