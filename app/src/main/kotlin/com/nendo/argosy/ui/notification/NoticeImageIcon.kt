package com.nendo.argosy.ui.notification

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal fun NoticeImage?.isRound(): Boolean = this is NoticeImage.Avatar

@Composable
internal fun noticeImageSize(image: NoticeImage?): DpSize {
    val round = ComponentDefaults.NoticeBand.imageSizeDp.dp
    if (image !is NoticeImage.Cover) return DpSize(round, round)
    val style = LocalBoxArtStyle.current
    val aspect = if (style.nativeAspectRatio) {
        rememberCoverAspectRatio(image.path, style.aspectRatio)
    } else {
        style.aspectRatio
    }
    val height = round * ComponentDefaults.NoticeBand.coverHeightRatio
    return DpSize(height * aspect, height)
}

@Composable
internal fun noticeCoverCorner(width: Dp): Dp =
    LocalBoxArtStyle.current.cornerRadiusDp * (width / ComponentDefaults.NoticeBand.coverReferenceWidthDp.dp)

@Composable
internal fun noticeCoverShape(width: Dp): Shape = RoundedCornerShape(noticeCoverCorner(width))

@Composable
internal fun NoticeImageIcon(image: NoticeImage) {
    val size = noticeImageSize(image)
    when (image) {
        is NoticeImage.Cover -> AsyncImage(
            model = rememberFileImageModel(image.path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(noticeCoverShape(size.width))
        )
        is NoticeImage.Avatar -> SocialAvatar(
            displayName = image.avatar.displayName,
            avatarColor = image.avatar.avatarColor,
            size = size.width,
            avatarPngBase64 = image.avatar.pngBase64
        )
    }
}
