package com.nendo.argosy.ui.notification.pixel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NoticeAvatar
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NoticeStackLayer
import com.nendo.argosy.core.notification.noticeStackLayers
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.friends.decodeAvatarPng
import com.nendo.argosy.ui.notification.NoticeBandArt
import com.nendo.argosy.ui.notification.NoticeBandBar
import com.nendo.argosy.ui.notification.NoticeBandText
import com.nendo.argosy.ui.notification.edgeSign
import com.nendo.argosy.ui.notification.rememberBarSpan
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.pixelated
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.reducedMotion

private const val PICTURE_GAP = 3
private const val GLYPH_ROOM = 8
private const val ASSET_ROOM = 6
private const val BADGE_PADDING = 2

/**
 * What a notice shows, whichever look draws it.
 */
data class NoticeBandContent(
    val text: NoticeBandText,
    val art: NoticeBandArt,
    val bar: NoticeBandBar,
    val badge: String?
)

@Composable
internal fun noticePlaceOf(corner: NoticeCorner): PixelNoticePlace =
    if (corner.edgeSign(LocalLayoutDirection.current) < 0f) PixelNoticePlace.LEFT else PixelNoticePlace.RIGHT

/**
 * The notice band in the 16-bit look.
 */
@Composable
fun PixelNoticeBand(
    visible: Boolean,
    corner: NoticeCorner,
    content: NoticeBandContent,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = visible
    val reduced = reducedMotion()
    val place = noticePlaceOf(corner)
    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = pixelNoticeEnter(place, reduced),
        exit = pixelNoticeExit(place, reduced)
    ) {
        PixelNotice(
            place = place,
            tone = accent,
            bar = rememberBarSpan(content.bar, reduced),
            isRaised = content.art is NoticeBandArt.Images,
            art = { colors, size ->
                Box {
                    PixelNoticeArt(content.art, colors, size)
                    content.badge?.let { PixelNoticeBadge(it, colors, Modifier.align(Alignment.BottomEnd)) }
                }
            },
            words = { colors -> PixelNoticeWords(content.text, colors) }
        )
    }
}

@Composable
internal fun PixelNoticeArt(art: NoticeBandArt, colors: PixelNoticeColors, size: Int) {
    when (art) {
        is NoticeBandArt.Images -> PixelPictures(art, colors, size)
        is NoticeBandArt.Glyph -> PixelTile(colors, size) { PixelGlyph(art.vector, colors.tone, size - GLYPH_ROOM) }
        is NoticeBandArt.Asset -> PixelTile(colors, size) {
            AsyncImage(
                model = art.model,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size((size - ASSET_ROOM).dp)
            )
        }
    }
}

@Composable
private fun PixelGlyph(vector: ImageVector, tint: Color, size: Int) {
    Box(Modifier.size(size.dp).pixelated(rememberVectorPainter(vector), tint, onGrid = true))
}

@Composable
private fun PixelTile(colors: PixelNoticeColors, size: Int, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.size(size.dp).drawBehind {
            pixelRound(0, 0, pixelWidth, pixelHeight, 2, RetroColors.ink)
            pixelRound(1, 1, pixelWidth - 2, pixelHeight - 2, 2, colors.tone)
            pixelRound(2, 2, pixelWidth - 4, pixelHeight - 4, 2, colors.tile)
        },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private fun Modifier.pictureFrame(line: Color): Modifier = drawBehind {
    pixelRect(-2, -2, pixelWidth + 4, pixelHeight + 4, RetroColors.ink)
    pixelRect(-1, -1, pixelWidth + 2, pixelHeight + 2, line)
}

@Composable
private fun PixelPictures(art: NoticeBandArt.Images, colors: PixelNoticeColors, size: Int) {
    val (more, pictures) = noticeStackLayers(art.images, art.total).partition { it is NoticeStackLayer.More }
    Row(horizontalArrangement = Arrangement.spacedBy(PICTURE_GAP.dp), verticalAlignment = Alignment.Bottom) {
        (pictures + more).forEachIndexed { index, layer ->
            val frame = Modifier.pictureFrame(if (index == 0) colors.tone else RetroColors.white)
            when (layer) {
                is NoticeStackLayer.Picture -> when (val image = layer.image) {
                    is NoticeImage.Cover -> PixelPicture(rememberFileImageModel(image.path), coverSize(image.path, size), frame)
                    is NoticeImage.Avatar -> PixelAvatar(image.avatar, size, frame)
                }
                is NoticeStackLayer.More -> Box(
                    modifier = frame.size(size.dp).background(colors.tile),
                    contentAlignment = Alignment.Center
                ) {
                    PixelText(stringResource(R.string.notif_band_stack_more, layer.count), PixelFont.BODY, colors.theme.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun coverSize(path: String, height: Int): DpSize {
    val style = LocalBoxArtStyle.current
    val aspect = if (style.nativeAspectRatio) rememberCoverAspectRatio(path, style.aspectRatio) else style.aspectRatio
    val width = (height * aspect).toInt()
    return if (width <= height) DpSize(width.dp, height.dp) else DpSize(height.dp, (height / aspect).toInt().dp)
}

@Composable
internal fun PixelBadge(model: Any?, size: Int, line: Color) =
    PixelPicture(model, DpSize(size.dp, size.dp), Modifier.pictureFrame(line))

@Composable
private fun PixelPicture(model: Any?, size: DpSize, modifier: Modifier) {
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.None,
        modifier = modifier.size(size)
    )
}

@Composable
private fun PixelAvatar(avatar: NoticeAvatar, size: Int, modifier: Modifier) {
    val drawing = remember(avatar.pngBase64) { decodeAvatarPng(avatar.pngBase64) }
    if (drawing != null) {
        Image(
            bitmap = drawing,
            contentDescription = null,
            filterQuality = FilterQuality.None,
            modifier = modifier.size(size.dp).background(RetroColors.white)
        )
        return
    }
    val own = RetroColors.ink.toArgb()
    val ground = remember(avatar.avatarColor) { Color(runCatching { avatar.avatarColor?.toColorInt() }.getOrNull() ?: own) }
    Box(modifier.size(size.dp).background(ground), contentAlignment = Alignment.Center) {
        PixelText(avatar.displayName.take(1).uppercase(), PixelFont.BODY, RetroColors.white, shadow = true)
    }
}

@Composable
private fun PixelNoticeBadge(text: String, colors: PixelNoticeColors, modifier: Modifier) {
    PixelText(
        text = text,
        font = PixelFont.LABEL,
        color = RetroColors.ink,
        modifier = modifier.background(colors.tone).padding(horizontal = BADGE_PADDING.dp)
    )
}
