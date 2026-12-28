package com.nendo.argosy.ui.inputtour

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType

@Composable
internal fun ShortTourHeader(card: TourCard) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        Text(
            text = stringResource(card.titleRes),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        card.pageNumber?.let { page ->
            Text(
                text = stringResource(R.string.input_tour_counter, page, TOUR_PAGES.size),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun FaceButtonsPairs(
    content: TourCardContent,
    labelPulse: TourPulse?,
    onPress: (InputButton) -> Unit,
    modifier: Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        content.keys.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                pair.forEach { key ->
                    TourKeyLabel(
                        key = key.copy(alternates = emptyList()),
                        pulse = labelPulse,
                        onPress = onPress,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
