package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
internal fun gamesViewJumpListWidth(labels: List<String>): Dp {
    val tokens = ComponentDefaults.GamesView
    val style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val inset = Dimens.spacingXs * 2
    return remember(measurer, style, labels, density, inset) {
        if (labels.none { it.length > 1 }) {
            tokens.jumpListLetterWidthDp.dp
        } else {
            val widestPx = labels.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
            (with(density) { widestPx.toDp() } + inset).coerceIn(
                tokens.jumpListWordWidthDp.dp,
                tokens.jumpListWordMaxWidthDp.dp
            )
        }
    }
}

@Composable
internal fun GamesViewJumpList(
    labels: List<String>,
    currentLabel: String,
    focusedIndex: Int?,
    onLabelClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.GamesView
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val currentIndex = labels.indexOf(currentLabel)
    val anchorIndex = focusedIndex ?: currentIndex
    LaunchedEffect(anchorIndex, labels.size) {
        if (anchorIndex in labels.indices) listState.animateScrollToItemCentered(anchorIndex, reduced)
    }
    val wordLabels = labels.any { it.length > 1 }
    val gap = if (wordLabels) tokens.jumpListGapDp.dp else tokens.jumpListLetterGapDp.dp
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    LazyColumn(
        state = listState,
        modifier = modifier.scrollEdgeFade(listState),
        verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(labels, key = { _, label -> label }) { index, label ->
            val isFocused = index == focusedIndex
            val isCurrent = index == currentIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .then(
                        if (isFocused) {
                            Modifier.background(theme.accent.copy(alpha = tokens.jumpListFocusFillAlpha))
                        } else {
                            Modifier
                        }
                    )
                    .clickableNoFocus { onLabelClick(label) }
                    .padding(vertical = Dimens.borderMedium),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = LocalArgosyType.current.caption.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isCurrent || isFocused) theme.textPrimary else theme.textSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
