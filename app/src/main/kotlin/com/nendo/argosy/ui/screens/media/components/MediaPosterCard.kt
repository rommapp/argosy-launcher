package com.nendo.argosy.ui.screens.media.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.alwaysCrossfade
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.components.boxart.UnbadgedBoxArtBorder
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * One movie or series in the browse grid. Long press mirrors the gamepad's hold-confirm, so the
 * resume prompt is reachable without a controller.
 */
@Composable
fun MediaPosterCard(
    item: MediaItemUi,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    scaleOverride: Float? = null,
    onPosterLoaded: ((itemId: String, bitmap: Bitmap) -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = modifier
            .width(Dimens.mediaPosterWidth)
            .clickableNoFocus(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(Dimens.mediaPosterWidth)
                .height(Dimens.mediaPosterHeight)
                .boxArtFrame(
                    isFocused = isFocused,
                    scaleOverride = scaleOverride,
                    artworkGradient = item.gradientColors,
                    background = SolidColor(theme.surfaceRaised)
                )
        ) {
            val context = LocalContext.current
            val crossfade = alwaysCrossfade(ComponentDefaults.MediaCover.crossfadeMs)
            val posterRequest = remember(context, item.posterUrl, crossfade) {
                ImageRequest.Builder(context)
                    .data(item.posterUrl)
                    .transitionFactory(crossfade)
                    .build()
            }
            AsyncImage(
                model = posterRequest,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    val bitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                    if (bitmap != null) onPosterLoaded?.invoke(item.itemId, bitmap)
                }
            )
            if (item.posterUrl.isBlank()) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = theme.textFaint,
                    modifier = Modifier.size(Dimens.iconLg).align(Alignment.Center)
                )
            }
            UnbadgedBoxArtBorder(
                imageModel = item.posterUrl.takeIf { it.isNotBlank() },
                gradientColors = item.gradientColors,
                isFocused = isFocused
            )
            MediaTileBadges(
                item = item,
                modifier = Modifier.align(Alignment.TopEnd).padding(Dimens.spacingXs)
            )
            if (item.progressFraction > 0f) {
                MediaProgressBar(
                    fraction = item.progressFraction,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        val type = LocalArgosyType.current
        Text(
            text = item.title,
            style = type.body.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = item.year?.toString().orEmpty(),
            style = type.fact,
            color = if (isFocused) theme.textSecondary else theme.textFaint,
            minLines = 1,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun MediaTileBadges(item: MediaItemUi, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        if (item.played) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = stringResource(R.string.media_poster_card_watched),
                tint = theme.accent,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
        MediaDownloadBadge(availability = item.availability, size = Dimens.iconSm)
    }
}

@Composable
fun MediaProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .padding(Dimens.spacingSm)
            .fillMaxWidth()
            .height(ComponentDefaults.GameDetail.progressHeightDp.dp)
            .clip(CircleShape)
            .background(theme.surfaceOverlay)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(theme.accent, CircleShape)
        )
    }
}
