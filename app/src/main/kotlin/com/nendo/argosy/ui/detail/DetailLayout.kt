package com.nendo.argosy.ui.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.components.hintClusterReserve
import com.nendo.argosy.ui.primitives.NavRow
import com.nendo.argosy.ui.retro.pixelPane
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.util.clickableNoFocus

private const val SCRIM_BOTTOM_SHARE = 0.6f

/**
 * One row of a detail page's section rail.
 */
data class DetailRailEntry(val icon: ImageVector, val label: String)

/**
 * The frame every detail page draws in: a touch back arrow, the section rail on the leading side
 * and one section at full size beside it. [content] receives whether the page is at its narrow
 * layout.
 */
@Composable
fun DetailFrame(
    entries: List<DetailRailEntry>,
    currentIndex: Int,
    railFocused: Boolean,
    onSelectEntry: (Int) -> Unit,
    onBackTap: () -> Unit,
    backDescription: String,
    modifier: Modifier = Modifier,
    onNarrowChanged: (Boolean) -> Unit = {},
    content: @Composable ColumnScope.(narrow: Boolean) -> Unit
) {
    val tokens = ComponentDefaults.GameDetail
    val reportNarrow by rememberUpdatedState(onNarrowChanged)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val narrow = maxWidth / maxHeight <= tokens.narrowMaxAspectRatio
        LaunchedEffect(narrow) { reportNarrow(narrow) }
        val railLabelled = maxWidth >= tokens.railLabelMinWidthDp.dp
        val short = isShortScreen()
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = backDescription,
            tint = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier
                .padding(start = tokens.railStartDp.dp, top = Dimens.spacingMd)
                .clickableNoFocus(onClick = onBackTap)
                .padding(Dimens.spacingXs)
                .size(Dimens.iconMd)
        )
        val railWidth = if (railLabelled) tokens.railWidthDp.dp else tokens.railIconWidthDp.dp
        val framed = PixelLook.isOn
        Row(modifier = Modifier.fillMaxSize()) {
            DetailRail(
                entries = entries,
                currentIndex = currentIndex,
                railFocused = railFocused,
                onSelect = onSelectEntry,
                labelled = railLabelled,
                modifier = Modifier
                    .padding(
                        start = if (framed) Dimens.spacingMd else tokens.railStartDp.dp,
                        top = if (short) tokens.railTopShortDp.dp else tokens.railTopDp.dp
                    )
                    .width(if (framed) railWidth + Dimens.spacingLg else railWidth)
                    .pixelPane()
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        when {
                            framed -> PaddingValues(
                                start = Dimens.spacingSm,
                                top = Dimens.spacingMd,
                                end = Dimens.spacingMd,
                                bottom = Dimens.spacingMd + hintClusterReserve
                            )
                            else -> PaddingValues(
                                start = if (railLabelled) tokens.contentGapDp.dp else Dimens.spacingMd,
                                end = if (railLabelled) tokens.contentEndDp.dp else Dimens.spacingLg,
                                top = if (short) tokens.contentTopShortDp.dp else tokens.contentTopDp.dp
                            )
                        }
                    )
                    .then(if (framed) Modifier.fillMaxHeight().pixelPane().padding(Dimens.spacingSm) else Modifier)
            ) {
                content(narrow)
            }
        }
    }
}

@Composable
fun DetailRail(
    entries: List<DetailRailEntry>,
    currentIndex: Int,
    railFocused: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labelled: Boolean = true
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.GameDetail.railRowGapDp.dp)
    ) {
        entries.forEachIndexed { index, entry ->
            NavRow(
                icon = entry.icon,
                label = entry.label,
                focused = railFocused && index == currentIndex,
                current = index == currentIndex,
                onClick = { onSelect(index) },
                labelVisible = labelled,
                minHeight = ComponentDefaults.GameDetail.railRowHeightDp.dp
            )
        }
    }
}

/**
 * The scrim a detail page lays over its backdrop art: strongest on the rail side and along the
 * bottom edge.
 */
@Composable
fun DetailScrim(modifier: Modifier = Modifier, dense: Boolean = false) {
    val tokens = ComponentDefaults.GameDetail
    val scrim = LocalArgosyTheme.current.surfaceBase
    val endAlpha by animateFloatAsState(
        targetValue = if (dense) tokens.scrimEndAlphaDense else tokens.scrimEndAlpha,
        animationSpec = tween(Motion.durationContent, easing = Motion.argosyEase),
        label = "detailScrimEnd"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(scrim.copy(alpha = tokens.scrimStartAlpha), scrim.copy(alpha = endAlpha))
                )
            )
            .background(
                Brush.verticalGradient(
                    SCRIM_BOTTOM_SHARE to Color.Transparent,
                    1f to scrim.copy(alpha = tokens.scrimBottomAlpha)
                )
            )
    )
}

/**
 * A detail page's cover: [model] cropped to the tile, or [title] on a plain tile when there is no
 * art and [titleOnTile] holds. [overlay] draws over the art.
 */
@Composable
fun DetailCoverTile(
    model: Any?,
    title: String,
    modifier: Modifier = Modifier,
    titleOnTile: Boolean = true,
    onError: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.BottomStart
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { onError() }
            )
        } else if (titleOnTile) {
            Text(
                text = title,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Dimens.spacingMd)
            )
        }
        overlay()
    }
}

/**
 * The small cover and title that head every section of a detail page but Overview.
 */
@Composable
fun DetailSectionHeader(
    title: String,
    cover: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(ComponentDefaults.GameDetail.miniHeaderHeightDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        cover()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = LocalArgosyType.current.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FactLine(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    text: String? = null,
    strong: String? = null,
    iconTint: Color? = null
) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint ?: theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm)
        )
        if (isShortScreen()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm), maxLines = 1) {
                FactTexts(strong, text, strongMaxLines = 2)
            }
        } else {
            FactTexts(strong, text, strongMaxLines = 1)
        }
    }
}

@Composable
private fun FactTexts(strong: String?, text: String?, strongMaxLines: Int) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    if (strong != null) {
        Text(
            text = strong,
            style = type.body.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = strongMaxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (!text.isNullOrEmpty()) {
        Text(
            text = text,
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

suspend fun LazyGridState.centerOn(index: Int, reduced: Boolean) {
    val info = layoutInfo
    val itemHeight = (info.visibleItemsInfo.firstOrNull { it.index == index } ?: info.visibleItemsInfo.firstOrNull())
        ?.size?.height ?: 0
    val viewport = info.viewportEndOffset - info.viewportStartOffset
    val offset = -((viewport - itemHeight) / 2).coerceAtLeast(0)
    if (reduced) scrollToItem(index, offset) else animateScrollToItem(index, offset)
}
