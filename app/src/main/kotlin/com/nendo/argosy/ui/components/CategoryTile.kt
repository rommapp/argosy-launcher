package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * A category row that opens a breakdown: icon and title with [secondaryStat] as its fact line,
 * [primaryStat] at the trailing end, then a chevron, or the busy mark while [isWorking].
 */
@Composable
fun CategoryTile(
    title: String,
    icon: ImageVector,
    primaryStat: String,
    secondaryStat: String,
    isFocused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isWorking: Boolean = false,
    swatch: Color? = null
) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(
        focused = isFocused,
        modifier = modifier,
        restFill = true,
        minHeight = ComponentDefaults.CategoryTile.minHeight.dp,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(ComponentDefaults.CategoryTile.chipSize.dp)
                .background(theme.surfaceOverlay, RoundedCornerShape(Dimens.radiusControl)),
            contentAlignment = Alignment.Center
        ) {
            if (swatch != null) {
                Box(
                    modifier = Modifier
                        .size(ComponentDefaults.CategoryTile.swatchSize.dp)
                        .background(swatch, RoundedCornerShape(ComponentDefaults.VolumeMeter.radius.dp))
                )
            } else {
                RowIcon(icon = icon, focused = isFocused, size = Dimens.iconSm)
            }
        }
        RowText(
            label = title,
            supporting = secondaryStat,
            focused = isFocused,
            supportingStyle = LocalArgosyType.current.fact,
            labelMaxLines = 1,
            supportingMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        RowValue(text = primaryStat, focused = isFocused)
        if (isWorking) {
            BusyIndicator(
                modifier = Modifier.size(Dimens.iconSm),
                tint = theme.textFaint
            )
        } else {
            RowChevron(focused = isFocused)
        }
    }
}
