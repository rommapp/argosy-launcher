package com.nendo.argosy.ui.components.playtime

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * A figure's number in the fact face at the size of the title beside it.
 */
@Composable
fun playFigureValueStyle(): TextStyle {
    val type = LocalArgosyType.current
    return type.row.copy(fontFamily = type.fact.fontFamily, fontFeatureSettings = type.fact.fontFeatureSettings)
}

/**
 * The card one Play Time figure sits on. [narrow] takes the 4:3 padding. [isEngaged] deepens
 * the fill while the d-pad scrubs the figure.
 */
@Composable
fun PlayFigureCard(
    isFocused: Boolean,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    isEngaged: Boolean = false,
    narrow: Boolean = false,
    verticalArrangement: Arrangement.Vertical =
        Arrangement.spacedBy(ComponentDefaults.PlayTimeChart.figureGap.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalArgosyTheme.current
    val chart = ComponentDefaults.PlayTimeChart
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val interaction = remember { MutableInteractionSource() }
    val fillAlpha = if (isEngaged) chart.figureEngagedFillAlpha else ComponentDefaults.RowFrame.restFillAlpha
    val horizontal = if (narrow) chart.figurePaddingNarrow.dp else chart.figurePaddingHorizontal.dp
    val vertical = if (narrow) chart.figurePaddingNarrow.dp else chart.figurePaddingVertical.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .argosyFocusIndicators(
                focused = isFocused,
                indicators = FocusIndicators.Ring,
                shape = shape
            )
            .clip(shape)
            .background(theme.textPrimary.copy(alpha = fillAlpha))
            .clickableNoFocus(interactionSource = interaction, onClick = onFocus)
            .padding(horizontal = horizontal, vertical = vertical),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/**
 * The card's head line: [title] at the left, [value] in the fact face at the right. [opens]
 * draws the chevron of a card that leads to a full list.
 */
@Composable
fun PlayFigureHeader(
    title: String,
    value: String?,
    subtitle: String? = null,
    opens: Boolean = false,
    focused: Boolean = false
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Text(
                text = title,
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
        if (value != null) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            Text(
                text = value,
                style = playFigureValueStyle(),
                color = theme.textPrimary,
                maxLines = 1
            )
        }
        if (opens) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            RowChevron(focused = focused)
        }
    }
}
