package com.nendo.argosy.ui.notification.pixel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.domain.model.RetroNotices
import com.nendo.argosy.ui.retro.PixelBevel
import com.nendo.argosy.ui.retro.PixelWindowColors
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.hueOf
import com.nendo.argosy.ui.retro.isGrey
import com.nendo.argosy.ui.retro.menuSkin
import com.nendo.argosy.ui.retro.pageSkin
import com.nendo.argosy.ui.retro.pixelBevel
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelThemeTokens
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.pixelWindow
import com.nendo.argosy.ui.retro.rememberPixelWindowColors
import com.nendo.argosy.ui.retro.shadeAt
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook

internal const val CARD_BAR_INSET = 4
internal const val CARD_BAR_ROOM = 10

private const val CARD_TOP = 12
private const val CARD_SHADOW = 3
private const val PLATE_CORNER = 4
private const val PLATE_PAST_EDGE = 8
private const val GRIP_ROOM = 18
private const val GRIP_LINES = 3
private const val GRIP_TOP = 17
private const val GRIP_HEIGHT = 16
private const val SCREEN_MARGIN = 5

private const val LIT_SATURATION = 0.85f
private const val LIT_LUMINANCE = 0.4f
private const val PLATE_OFF = 0.2f

internal data class PixelNoticeShape(
    val height: Int,
    val start: Int,
    val end: Int,
    val gap: Int,
    val art: Int,
    val artTop: Int,
    val raisedArt: Int,
    val raisedTop: Int,
    val wordsTop: Int,
    val barTop: Int,
    val barHeight: Int,
    val edgeGap: Int,
    val hasWideBar: Boolean = false
)

private val window = PixelNoticeShape(
    height = 50, start = 12, end = 13, gap = 9, art = 30, artTop = 10, raisedArt = 30, raisedTop = 10,
    wordsTop = 7, barTop = 37, barHeight = 4, edgeGap = 8
)

private val card = PixelNoticeShape(
    height = 54, start = 8, end = 14, gap = 10, art = 26, artTop = 15, raisedArt = 34, raisedTop = 5,
    wordsTop = 14, barTop = 45, barHeight = 4, edgeGap = 8, hasWideBar = true
)

private val plate = PixelNoticeShape(
    height = 52, start = GRIP_ROOM + 6, end = SCREEN_MARGIN + 6, gap = 7, art = 26, artTop = 12, raisedArt = 26,
    raisedTop = 12, wordsTop = 8, barTop = 37, barHeight = 3, edgeGap = 0
)

internal fun noticeShape(style: RetroNotices, place: PixelNoticePlace): PixelNoticeShape = when (style) {
    RetroNotices.WINDOW -> window
    RetroNotices.CARD -> card
    RetroNotices.PLATE -> if (place == PixelNoticePlace.LEFT) plate.copy(start = plate.end, end = plate.start) else plate
}

internal data class PixelNoticeColors(
    val theme: ArgosyThemeTokens,
    val tone: Color,
    val off: Color,
    val tile: Color,
    val hasShadow: Boolean,
    val window: PixelWindowColors,
    val skin: RetroSkin
)

@Composable
internal fun rememberNoticeColors(style: RetroNotices, tone: Color): PixelNoticeColors {
    val theme = LocalArgosyTheme.current
    val config = PixelLook.config
    val console by PixelLook.console.collectAsState()
    val window = rememberPixelWindowColors()
    return remember(style, tone, theme, config, console, window) {
        val skin = console?.let { pageSkin(it.platformSlug, config.shell, theme.isDark) } ?: menuSkin(config.shell, theme.isDark)
        if (style == RetroNotices.PLATE) {
            PixelNoticeColors(
                theme = pixelThemeTokens(theme.accent, config, isDark = true),
                tone = if (theme.isDark) tone else litUp(tone),
                off = lerp(RetroColors.ink, RetroColors.white, PLATE_OFF),
                tile = RetroColors.ink,
                hasShadow = true,
                window = window,
                skin = skin
            )
        } else {
            PixelNoticeColors(
                theme = theme,
                tone = tone,
                off = theme.surfaceOverlay,
                tile = if (theme.isDark) RetroColors.ink else theme.surfaceRaised,
                hasShadow = theme.isDark,
                window = window,
                skin = skin
            )
        }
    }
}

private fun litUp(tone: Color): Color =
    if (isGrey(tone)) RetroColors.white else shadeAt(hueOf(tone), LIT_SATURATION, LIT_LUMINANCE)

internal fun DrawScope.noticeGround(style: RetroNotices, colors: PixelNoticeColors, place: PixelNoticePlace) = when (style) {
    RetroNotices.WINDOW -> pixelWindow(colors.window)
    RetroNotices.CARD -> cardGround(colors)
    RetroNotices.PLATE -> plateGround(colors.skin, place)
}

private fun DrawScope.cardGround(colors: PixelNoticeColors) {
    val wide = pixelWidth - CARD_SHADOW
    val tall = pixelHeight - CARD_TOP - CARD_SHADOW
    val isDark = colors.theme.isDark
    pixelRound(CARD_SHADOW, CARD_TOP + CARD_SHADOW, wide, tall, 3, RetroColors.ink)
    pixelRound(0, CARD_TOP, wide, tall, 3, if (isDark) colors.theme.textSecondary else RetroColors.ink)
    pixelRound(1, CARD_TOP + 1, wide - 2, tall - 2, 3, if (isDark) colors.theme.surfaceBase else RetroColors.white)
}

private fun DrawScope.plateGround(skin: RetroSkin, place: PixelNoticePlace) {
    val past = if (place == PixelNoticePlace.TOP) 0 else PLATE_PAST_EDGE
    val isLeft = place == PixelNoticePlace.LEFT
    val bevel = PixelBevel(high = skin.bright, face = skin.shell, low = skin.low, edge = skin.ink, corner = PLATE_CORNER)
    pixelBevel(if (isLeft) -past else 0, 0, pixelWidth + past, pixelHeight, bevel)
    val grip = if (isLeft) pixelWidth - GRIP_ROOM + SCREEN_MARGIN else SCREEN_MARGIN + 1
    repeat(GRIP_LINES) { line ->
        pixelRect(grip + line * 3, GRIP_TOP, 1, GRIP_HEIGHT, skin.low)
        pixelRect(grip + line * 3 + 1, GRIP_TOP, 1, GRIP_HEIGHT, skin.bright)
    }
    val x = if (isLeft) SCREEN_MARGIN else GRIP_ROOM
    val wide = pixelWidth - GRIP_ROOM - SCREEN_MARGIN
    val tall = pixelHeight - 2 * SCREEN_MARGIN - 1
    pixelRound(x, SCREEN_MARGIN, wide, tall, 3, skin.ink)
    pixelRound(x + 1, SCREEN_MARGIN + 1, wide - 2, tall - 2, 3, RetroColors.ink)
}
