package com.nendo.argosy.ui.notification

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal fun NoticeImage?.isRound(): Boolean = this is NoticeImage.Avatar

internal fun noticeCardShape(round: Boolean, size: Dp): Shape =
    if (round) CircleShape else RoundedCornerShape(size * ComponentDefaults.NoticeBand.coverCornerRatio)

@Composable
internal fun NoticeImageIcon(image: NoticeImage, size: Dp) {
    when (image) {
        is NoticeImage.Cover -> AsyncImage(
            model = image.path,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(noticeCardShape(round = false, size = size))
        )
        is NoticeImage.Avatar -> SocialAvatar(
            displayName = image.avatar.displayName,
            avatarColor = image.avatar.avatarColor,
            size = size,
            avatarPngBase64 = image.avatar.pngBase64
        )
    }
}
