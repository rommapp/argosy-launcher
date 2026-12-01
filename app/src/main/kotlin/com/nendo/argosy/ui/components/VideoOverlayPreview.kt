package com.nendo.argosy.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.VideoOverlayPart
import com.nendo.argosy.domain.model.VideoOverlayStyle
import com.nendo.argosy.ui.theme.ALauncherColors
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionSpec

private val PREVIEW_DETAIL_STATS = listOf(
    PresentationStat.RELEASE_YEAR,
    PresentationStat.GENRE,
    PresentationStat.DEVELOPER
)

private val PREVIEW_BADGE_STATS = listOf(
    PresentationStat.COMMUNITY_RATING,
    PresentationStat.USER_RATING,
    PresentationStat.DIFFICULTY,
    PresentationStat.ACHIEVEMENTS,
    PresentationStat.TIME_TO_BEAT,
    PresentationStat.PLAY_TIME,
    PresentationStat.PLAYERS,
    PresentationStat.FRIENDS
)

internal enum class OverlayBlockState { RESTING, FOCUSED, GHOST }

internal fun overlayBlockState(shown: Boolean, focused: Boolean): OverlayBlockState? = when {
    focused && shown -> OverlayBlockState.FOCUSED
    focused -> OverlayBlockState.GHOST
    shown -> OverlayBlockState.RESTING
    else -> null
}

private data class PreviewPalette(val resting: Color, val focus: Color, val ghost: Color)

/**
 * Schematic of the caption over a full-screen home video. The focused part or stat is drawn in the
 * accent colour, or as an outline where it would appear when [style] hides it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoOverlayPreview(
    style: VideoOverlayStyle,
    focusedPart: VideoOverlayPart?,
    focusedStat: PresentationStat?,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val configuration = LocalConfiguration.current
    val frameShape = RoundedCornerShape(Dimens.radiusLg)
    val tokens = ComponentDefaults.VideoOverlayPreview
    val palette = PreviewPalette(
        resting = Color.White.copy(alpha = tokens.restingBlockAlpha),
        focus = theme.focusAccent,
        ghost = theme.focusAccent.copy(alpha = tokens.ghostAlpha)
    )
    BoxWithConstraints(
        modifier
            .aspectRatio(configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.coerceAtLeast(1))
            .clip(frameShape)
            .background(Color.Black)
            .background(
                Brush.linearGradient(listOf(theme.focusAccent.copy(alpha = tokens.videoTintAlpha), Color.Transparent))
            )
            .border(Dimens.borderThin, theme.hairlineHigh, frameShape)
    ) {
        val w = maxWidth
        val h = maxHeight
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White.copy(alpha = tokens.playIconAlpha),
            modifier = Modifier.align(Alignment.Center).size(h * tokens.playIconRatio)
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(tokens.scrimHeightRatio)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = tokens.scrimAlpha)))
                )
        )
        val barHeight = h * tokens.barHeightRatio
        val pill = RoundedCornerShape(barHeight)
        val blockShape = RoundedCornerShape(Dimens.radiusSm)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(w * tokens.insetRatio)
                .animateContentSize(motionSpec(tween(Motion.durationMicro, easing = Motion.argosyEase))),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(w * tokens.gapRatio)
        ) {
            overlayBlockState(style.shows(VideoOverlayPart.COVER), focusedPart == VideoOverlayPart.COVER)?.let {
                PreviewBlock(
                    state = it,
                    palette = palette,
                    shape = blockShape,
                    modifier = Modifier
                        .width(w * tokens.coverWidthRatio)
                        .aspectRatio(LocalBoxArtStyle.current.aspectRatio)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(h * tokens.lineGapRatio)) {
                overlayBlockState(style.shows(VideoOverlayPart.ROW_NAME), focusedPart == VideoOverlayPart.ROW_NAME)
                    ?.let { PreviewBar(it, palette, w * tokens.kickerBarWidthRatio, barHeight, pill) }
                PreviewName(style, focusedPart, palette, w, h, blockShape, pill)
                PreviewDetails(style, focusedPart, focusedStat, palette, w * tokens.segmentWidthRatio, barHeight, pill)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(w * tokens.gapRatio),
                    verticalArrangement = Arrangement.spacedBy(h * tokens.lineGapRatio)
                ) {
                    PREVIEW_BADGE_STATS.forEach { stat ->
                        overlayBlockState(style.shows(stat), focusedStat == stat)?.let { state ->
                            PreviewStat(stat, state, palette, h * tokens.statIconRatio, w * tokens.statBarWidthRatio, barHeight, pill)
                        }
                    }
                }
                overlayBlockState(style.shows(VideoOverlayPart.DESCRIPTION), focusedPart == VideoOverlayPart.DESCRIPTION)
                    ?.let { state ->
                        val lineWidth = w * tokens.descriptionBarWidthRatio
                        PreviewBar(state, palette, lineWidth, barHeight, pill)
                        PreviewBar(state, palette, lineWidth * tokens.descriptionTailRatio, barHeight, pill)
                    }
            }
        }
    }
}

@Composable
private fun PreviewName(
    style: VideoOverlayStyle,
    focusedPart: VideoOverlayPart?,
    palette: PreviewPalette,
    width: Dp,
    height: Dp,
    blockShape: Shape,
    pill: Shape
) {
    val tokens = ComponentDefaults.VideoOverlayPreview
    val nameShown = style.shows(VideoOverlayPart.NAME)
    val logoFocused = focusedPart == VideoOverlayPart.LOGO
    val state = when {
        !nameShown -> overlayBlockState(shown = false, focused = focusedPart == VideoOverlayPart.NAME)
        logoFocused -> overlayBlockState(style.showsLogo(), focused = true)
        else -> overlayBlockState(shown = true, focused = focusedPart == VideoOverlayPart.NAME)
    } ?: return
    if (style.showsLogo() || logoFocused) {
        PreviewBlock(
            state = state,
            palette = palette,
            shape = blockShape,
            modifier = Modifier.size(width * tokens.logoWidthRatio, height * tokens.logoHeightRatio)
        )
    } else {
        PreviewBar(state, palette, width * tokens.titleBarWidthRatio, height * tokens.titleBarHeightRatio, pill)
    }
}

@Composable
private fun PreviewDetails(
    style: VideoOverlayStyle,
    focusedPart: VideoOverlayPart?,
    focusedStat: PresentationStat?,
    palette: PreviewPalette,
    segmentWidth: Dp,
    barHeight: Dp,
    pill: Shape
) {
    val states = remember(style, focusedPart, focusedStat) {
        listOfNotNull(
            overlayBlockState(style.shows(VideoOverlayPart.PLATFORM), focusedPart == VideoOverlayPart.PLATFORM)
        ) + PREVIEW_DETAIL_STATS.mapNotNull { overlayBlockState(style.shows(it), focusedStat == it) }
    }
    if (states.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(segmentWidth / 2)) {
        states.forEach { PreviewBar(it, palette, segmentWidth, barHeight, pill) }
    }
}

@Composable
private fun PreviewStat(
    stat: PresentationStat,
    state: OverlayBlockState,
    palette: PreviewPalette,
    iconSize: Dp,
    barWidth: Dp,
    barHeight: Dp,
    pill: Shape
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(barHeight / 2)
    ) {
        if (stat == PresentationStat.FRIENDS) {
            PreviewAvatars(state, palette, iconSize)
        } else {
            val (icon, tint) = previewStatGlyph(stat)
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when (state) {
                    OverlayBlockState.RESTING -> tint
                    OverlayBlockState.FOCUSED -> palette.focus
                    OverlayBlockState.GHOST -> palette.ghost
                },
                modifier = Modifier.size(iconSize)
            )
        }
        PreviewBar(state, palette, barWidth, barHeight, pill)
    }
}

@Composable
private fun PreviewAvatars(state: OverlayBlockState, palette: PreviewPalette, size: Dp) {
    val count = ComponentDefaults.VideoOverlayPreview.avatarCount
    val step = size * ComponentDefaults.VideoOverlayPreview.avatarStepRatio
    Box(Modifier.size(width = size + step * (count - 1), height = size)) {
        repeat(count) { index ->
            PreviewBlock(state, palette, CircleShape, Modifier.offset(x = step * index).size(size))
        }
    }
}

@Composable
private fun previewStatGlyph(stat: PresentationStat): Pair<ImageVector, Color> = when (stat) {
    PresentationStat.COMMUNITY_RATING -> Icons.Default.Public to MaterialTheme.colorScheme.primary
    PresentationStat.USER_RATING -> Icons.Default.Star to ALauncherColors.StarGold
    PresentationStat.DIFFICULTY -> Icons.Default.Whatshot to ALauncherColors.DifficultyRed
    PresentationStat.ACHIEVEMENTS -> Icons.Filled.EmojiEvents to ALauncherColors.TrophyAmber
    PresentationStat.TIME_TO_BEAT -> Icons.Default.Schedule to Color.White
    PresentationStat.PLAY_TIME -> Icons.Default.SportsEsports to Color.White
    PresentationStat.PLAYERS -> Icons.Default.People to Color.White
    PresentationStat.DEVELOPER, PresentationStat.RELEASE_YEAR, PresentationStat.GENRE, PresentationStat.FRIENDS ->
        Icons.Default.Public to Color.White
}

@Composable
private fun PreviewBar(state: OverlayBlockState, palette: PreviewPalette, width: Dp, height: Dp, shape: Shape) {
    PreviewBlock(state, palette, shape, Modifier.size(width, height))
}

@Composable
private fun PreviewBlock(state: OverlayBlockState, palette: PreviewPalette, shape: Shape, modifier: Modifier) {
    val styled = when (state) {
        OverlayBlockState.RESTING -> modifier.clip(shape).background(palette.resting)
        OverlayBlockState.FOCUSED -> modifier.clip(shape).background(palette.focus)
        OverlayBlockState.GHOST -> modifier.border(Dimens.borderThin, palette.ghost, shape)
    }
    Box(styled)
}
