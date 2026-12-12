package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * One value of a set the player picks from one at a time, such as a list filter. [selected] is
 * the value in force and is marked without the accent. Only the [focused] chip takes the focus
 * fill.
 */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = if (selected) {
        theme.textPrimary.copy(alpha = ComponentDefaults.ChoiceChip.selectedFillAlpha)
    } else {
        Color.Transparent
    }
    Box(
        modifier = modifier
            .background(restFill, shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Pill, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(
                horizontal = ComponentDefaults.ChoiceChip.paddingHorizontalDp.dp,
                vertical = ComponentDefaults.ChoiceChip.paddingVerticalDp.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold),
            color = if (selected || focused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
