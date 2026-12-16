package com.nendo.argosy.ui.components.playtime

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

/**
 * One labelled number of a figure: the label in title case above its value in the fact face.
 */
@Composable
fun SummaryFact(
    label: String,
    value: String,
    detail: String?,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = type.caption,
            color = theme.textSecondary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(Dimens.spacingXs))
        Text(
            text = value,
            style = playFigureValueStyle(),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (detail != null) {
            Text(
                text = detail,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
