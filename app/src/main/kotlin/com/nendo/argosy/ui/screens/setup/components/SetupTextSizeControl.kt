package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.setupShortLabelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun SetupTextSizeControl(
    current: UiScaleStep,
    largest: UiScaleStep,
    onPick: (UiScaleStep) -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val description = stringResource(R.string.setup_text_size_desc) + ", " + stringResource(current.labelRes)
    Row(
        modifier = modifier.semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        InputGlyph(button = InputButton.LT)
        Text(
            text = stringResource(R.string.setup_text_size_mark),
            style = type.row,
            color = theme.textPrimary,
            maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            UiScaleStep.upTo(largest).forEach { step ->
                val selected = step == current
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                        .background(if (selected) theme.accent else theme.surfaceRaised)
                        .clickableNoFocus { onPick(step) }
                        .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(step.setupShortLabelRes),
                        style = type.caption,
                        color = if (selected) theme.onAccent else theme.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        InputGlyph(button = InputButton.RT)
    }
}
