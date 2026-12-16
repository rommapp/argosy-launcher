package com.nendo.argosy.ui.primitives

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.motionEnter
import com.nendo.argosy.ui.theme.motionExit

/**
 * A destination row: icon, label, then [trailing]. Focus draws the row fill and lifts the icon
 * and label. [current] marks the destination the player is on with weight and full-strength
 * text, never the accent. With [labelVisible] off the row narrows to its icon.
 */
@Composable
fun NavRow(
    icon: ImageVector,
    label: String,
    focused: Boolean,
    current: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    labelVisible: Boolean = true,
    minHeight: Dp = Dimens.menuRowHeight,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val theme = LocalArgosyTheme.current
    val labelColor = when {
        focused -> theme.focusLabel
        current -> theme.textPrimary
        else -> theme.textSecondary
    }
    val labelStyle = LocalArgosyType.current.row.copy(
        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal
    )
    ArgosyRow(
        focused = focused,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        onClick = onClick,
    ) {
        RowIcon(
            icon = icon,
            focused = focused,
            tint = theme.textPrimary.takeIf { current && !focused },
            contentDescription = label.takeIf { !labelVisible },
        )
        AnimatedVisibility(
            visible = labelVisible,
            modifier = Modifier.weight(1f),
            enter = motionEnter(
                expandHorizontally(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeIn(tween(Motion.durationContent))
            ),
            exit = motionExit(
                shrinkHorizontally(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeOut(tween(Motion.durationContent))
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(rowGap),
            ) {
                Text(
                    text = label,
                    style = labelStyle,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                trailing()
            }
        }
    }
}
