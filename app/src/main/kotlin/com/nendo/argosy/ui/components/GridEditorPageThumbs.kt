package com.nendo.argosy.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The All pages row of page thumbnails. [focusedIndex] is the thumbnail the d-pad is on, highlighted
 * only while [focused]; the page in view carries an outline whether focused or not.
 */
@Composable
fun EditorPageThumbRow(
    thumbs: List<EditorPageThumb>,
    focusedIndex: Int,
    focused: Boolean,
    currentPage: Int,
    scrollAxis: HomeScrollAxis?,
    onFocusThumb: (Int) -> Unit,
    onActivateThumb: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (thumbs.isEmpty()) return
    val reduced = reducedMotion()
    val index = focusedIndex.coerceIn(0, thumbs.lastIndex)
    val listState = rememberLazyListState()
    LaunchedEffect(index, thumbs.size) {
        listState.animateScrollToItemCentered(index, reduced)
    }
    val size = thumbSize(scrollAxis)
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterHorizontally),
        contentPadding = PaddingValues(horizontal = Dimens.spacingMd),
        modifier = modifier.fillMaxWidth()
    ) {
        itemsIndexed(thumbs, key = { _, thumb -> if (thumb.isNew) -1 else thumb.page }) { position, thumb ->
            val isFocused = focused && position == index
            EditorPageThumbView(
                thumb = thumb,
                size = size,
                focused = isFocused,
                current = !thumb.isNew && thumb.page == currentPage,
                onTap = { if (isFocused) onActivateThumb(position) else onFocusThumb(position) }
            )
        }
    }
}

@Composable
private fun EditorPageThumbView(
    thumb: EditorPageThumb,
    size: DpSize,
    focused: Boolean,
    current: Boolean,
    onTap: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val tileColor = theme.textSecondary.copy(alpha = ComponentDefaults.GridEditor.pageThumbTileAlpha)
    val gap = Dimens.borderThin
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .surfaceMaterial(SurfaceRole.ROW, shape)
            .border(Dimens.borderThin, if (current) theme.accent else Color.Transparent, shape)
            .argosyFocusIndicators(
                focused = focused,
                indicators = EditorFocusIndicators,
                shape = shape,
                alphaSpec = tween(Motion.durationContent)
            )
            .clickableNoFocus(onClick = onTap)
            .padding(Dimens.spacingXs)
    ) {
        if (thumb.isNew) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.home_editor_thumb_new_page),
                tint = theme.textSecondary,
                modifier = Modifier.size(Dimens.iconMd)
            )
        } else {
            PageThumbTiles(thumb = thumb, color = tileColor, gap = gap)
        }
    }
}

@Composable
private fun PageThumbTiles(thumb: EditorPageThumb, color: Color, gap: Dp) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val columns = thumb.columns.coerceAtLeast(1)
        val rows = thumb.rows.coerceAtLeast(1)
        val cellWidth = size.width / columns
        val cellHeight = size.height / rows
        val inset = gap.toPx()
        val corner = CornerRadius(inset, inset)
        thumb.tiles.forEach { rect ->
            val left = rect.columnIndex * cellWidth + inset
            val top = rect.rowIndex * cellHeight + inset
            val width = rect.columnSpan * cellWidth - inset * 2
            val height = rect.rowSpan * cellHeight - inset * 2
            if (width <= 0f || height <= 0f) return@forEach
            drawRoundRect(color = color, topLeft = Offset(left, top), size = Size(width, height), cornerRadius = corner)
        }
    }
}

private fun thumbSize(scrollAxis: HomeScrollAxis?): DpSize {
    val width = ComponentDefaults.GridEditor.pageThumbWidthDp.dp
    val height = ComponentDefaults.GridEditor.pageThumbHeightDp.dp
    val length = ComponentDefaults.GridEditor.scrollThumbLengthDp.dp
    return when (scrollAxis) {
        null -> DpSize(width, height)
        HomeScrollAxis.VERTICAL -> DpSize(height, length)
        HomeScrollAxis.HORIZONTAL -> DpSize(length, height)
    }
}
