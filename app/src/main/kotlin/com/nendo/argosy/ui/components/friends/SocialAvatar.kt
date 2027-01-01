package com.nendo.argosy.ui.components.friends

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import coil.compose.AsyncImage
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import com.nendo.argosy.data.social.PersonAvatars
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.screens.doodle.DecodedDoodle
import com.nendo.argosy.ui.screens.doodle.DoodleColor
import com.nendo.argosy.ui.screens.doodle.DoodlePreview
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.screens.doodle.rememberDecodedDoodle

val LocalPersonAvatars = compositionLocalOf { PersonAvatars() }

/**
 * A person's drawn avatar, or their initial on their color. With a [userId] the player's own
 * drawing and a friend's current picture are found through [LocalPersonAvatars].
 */
@Composable
fun SocialAvatar(
    displayName: String,
    avatarColor: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    showOnlineDot: Boolean = false,
    avatarDoodle: String? = null,
    avatarPngBase64: String? = null,
    avatarUrl: String? = null,
    userId: String? = null
) {
    val avatars = LocalPersonAvatars.current
    val effectiveDoodle = avatarDoodle ?: avatars.doodleOf(userId)
    val picture = avatars.pictureOf(userId, avatarUrl)
    var isUrlGone by remember(picture.url) { mutableStateOf(false) }
    val pictureUrl = picture.url?.takeUnless { isUrlGone }
    val png = avatarPngBase64 ?: picture.pngBase64
    val fallbackColor = MaterialTheme.colorScheme.primary
    val circleColor = try {
        avatarColor?.let { Color(it.toColorInt()) } ?: fallbackColor
    } catch (_: Exception) {
        fallbackColor
    }

    val decodedPng: ImageBitmap? = remember(png) { decodeAvatarPng(png) }
    val decodedDoodle: DecodedDoodle? = rememberDecodedDoodle(effectiveDoodle)

    Box(modifier = modifier, contentAlignment = Alignment.BottomEnd) {
        if (decodedPng != null) {
            Image(
                bitmap = decodedPng,
                contentDescription = null,
                filterQuality = FilterQuality.None,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(DoodleColor.WHITE.color)
            )
        } else if (decodedDoodle != null) {
            DoodlePreview(
                canvasSize = decodedDoodle.size,
                pixels = decodedDoodle.pixels,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else if (!pictureUrl.isNullOrBlank()) {
            AsyncImage(
                model = pictureUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                onError = { isUrlGone = true },
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(DoodleColor.WHITE.color)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(circleColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = com.nendo.argosy.ui.retro.sharpTextSize((size.value * 0.4f).sp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .size(Dimens.dotLg)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.dotSm)
                        .clip(CircleShape)
                        .background(presenceOnlineColor())
                )
            }
        }
    }
}

@Composable
fun UserAvatar(user: SocialUser, size: Dp, modifier: Modifier = Modifier) = SocialAvatar(
    displayName = user.displayName,
    avatarColor = user.avatarColor,
    size = size,
    modifier = modifier,
    avatarUrl = user.avatarUrl,
    userId = user.id
)

@Composable
fun presenceOnlineColor(): Color =
    if (LocalArgosyTheme.current.isDark) ColorTokens.Domain.Presence.Online.dark else ColorTokens.Domain.Presence.Online.light

internal fun decodeAvatarPng(base64: String?): ImageBitmap? {
    if (base64.isNullOrEmpty()) return null
    return runCatching {
        val bytes = android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
