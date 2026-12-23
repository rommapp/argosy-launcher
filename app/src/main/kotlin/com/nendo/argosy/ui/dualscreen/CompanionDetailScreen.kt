package com.nendo.argosy.ui.dualscreen

import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.domain.model.PresentationStyle
import com.nendo.argosy.ui.theme.AspectRatioClass
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The showcase screen while the driven screen is on Library or Media.
 *
 * It describes what the other screen has focused and takes no input of its own, which is the whole
 * point of the role: one screen is being driven and this one is answering "what is that".
 *
 * A game draws as [GameShowcase] in [style]; every other destination keeps the plain layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanionDetailScreen(
    detail: CompanionDetail,
    modifier: Modifier = Modifier,
    style: PresentationStyle = PresentationStyle(),
    bottomInset: Dp = 0.dp,
    backgroundBlur: Int = 0,
    onVideoPlayingChange: (Boolean) -> Unit = {}
) {
    if (detail.isGameTitle) {
        GameShowcase(
            detail = detail,
            style = style,
            bottomInset = bottomInset,
            backgroundBlur = backgroundBlur,
            onVideoPlayingChange = onVideoPlayingChange,
            modifier = modifier
        )
        return
    }
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val isWideDisplay = LocalUiScale.current.aspectRatioClass.let {
        it == AspectRatioClass.WIDE || it == AspectRatioClass.ULTRA_WIDE
    }
    val gutter = if (isWideDisplay) Dimens.spacingXxl else Dimens.spacingLg

    Box(modifier = modifier.fillMaxSize().background(theme.surfaceBase)) {
        detail.backdropUrl?.let { backdrop ->
            val isScreenshot = detail.backdropIsScreenshotOrArt
            val reduced = reducedMotion()
            val backdropImage = rememberShowcaseBackdrop(
                backdrop,
                showcaseMotionDurations(reduced).backdropCrossfadeMs,
                stackedScreenshot = isScreenshot
            )
            AsyncImage(
                model = backdropImage.request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = backdropImage.onSuccess,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                theme.surfaceBase.copy(alpha = SCRIM_TOP_ALPHA),
                                theme.surfaceBase.copy(alpha = SCRIM_BOTTOM_ALPHA)
                            )
                        )
                    )
            )
        }

        Row(
            modifier = Modifier.fillMaxSize().padding(gutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gutter)
        ) {
            detail.artUrl?.let { art ->
                AsyncImage(
                    model = com.nendo.argosy.ui.common.rememberFileImageModel(art),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .weight(ART_WEIGHT)
                        .fillMaxHeight(if (isWideDisplay) WIDE_ART_HEIGHT else NARROW_ART_HEIGHT)
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                )
            }

            Column(
                modifier = Modifier.weight(TEXT_WEIGHT),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                detail.subtitle?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = if (isWideDisplay) type.row else type.body,
                        color = theme.accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = detail.title,
                    style = type.hero,
                    color = theme.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (detail.facts.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                    ) {
                        detail.facts.forEach { fact ->
                            Column {
                                Text(
                                    text = fact.label,
                                    style = if (isWideDisplay) type.body else type.caption,
                                    color = theme.textFaint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = fact.value,
                                    style = if (isWideDisplay) type.sectionTitle else type.row,
                                    color = theme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                detail.overview?.let { overview ->
                    Text(
                        text = overview,
                        style = if (isWideDisplay) type.row.copy(fontWeight = FontWeight.Normal) else type.body,
                        color = theme.textSecondary,
                        maxLines = if (isWideDisplay) OVERVIEW_LINES_WIDE else OVERVIEW_LINES_NARROW,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private const val ART_WEIGHT = 0.4f
private const val TEXT_WEIGHT = 1f
private const val SCRIM_TOP_ALPHA = 0.55f
private const val SCRIM_BOTTOM_ALPHA = 0.92f
private const val WIDE_ART_HEIGHT = 0.72f
private const val NARROW_ART_HEIGHT = 0.55f
private const val OVERVIEW_LINES_WIDE = 5
private const val OVERVIEW_LINES_NARROW = 3
