package com.nendo.argosy.libretro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.ui.notification.BarSpan
import com.nendo.argosy.ui.notification.NoBar
import com.nendo.argosy.ui.notification.NoticeBandArt
import com.nendo.argosy.ui.notification.NoticeBandText
import com.nendo.argosy.ui.notification.pixel.PixelBadge
import com.nendo.argosy.ui.notification.pixel.PixelNotice
import com.nendo.argosy.ui.notification.pixel.PixelNoticeArt
import com.nendo.argosy.ui.notification.pixel.PixelNoticePlace
import com.nendo.argosy.ui.notification.pixel.PixelNoticeWords
import com.nendo.argosy.ui.notification.pixel.pixelNoticeEnter
import com.nendo.argosy.ui.notification.pixel.pixelNoticeExit
import com.nendo.argosy.ui.theme.reducedMotion

internal data class RANoticeText(val title: String, val statusWord: String, val fact: String?)

internal data class RANoticePicture(val glyph: ImageVector, val badgeUrl: String? = null)

@Composable
internal fun PixelRANotice(
    visibleState: MutableTransitionState<Boolean>,
    tint: Color,
    text: RANoticeText,
    picture: RANoticePicture,
    countdown: (() -> Float)?
) {
    val reduced = reducedMotion()
    AnimatedVisibility(
        visibleState = visibleState,
        enter = pixelNoticeEnter(PixelNoticePlace.TOP, reduced),
        exit = pixelNoticeExit(PixelNoticePlace.TOP, reduced)
    ) {
        PixelNotice(
            place = PixelNoticePlace.TOP,
            tone = tint,
            bar = if (countdown == null || reduced) NoBar else ({ BarSpan(0f, countdown()) }),
            isRaised = picture.badgeUrl != null,
            art = { colors, size ->
                if (picture.badgeUrl != null) {
                    PixelBadge(picture.badgeUrl, size, colors.tone)
                } else {
                    PixelNoticeArt(NoticeBandArt.Glyph(picture.glyph), colors, size)
                }
            },
            words = { colors ->
                PixelNoticeWords(NoticeBandText(text.title, text.fact), colors, status = text.statusWord)
            }
        )
    }
}
