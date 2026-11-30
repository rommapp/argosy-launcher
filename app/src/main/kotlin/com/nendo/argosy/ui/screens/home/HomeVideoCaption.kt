package com.nendo.argosy.ui.screens.home

import android.graphics.Bitmap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.VideoOverlayPart
import com.nendo.argosy.domain.model.VideoOverlayStyle
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.StatBadge
import com.nendo.argosy.ui.components.StatBadgeItem
import com.nendo.argosy.ui.components.friends.FriendsActivityBadge
import com.nendo.argosy.ui.components.gameStatBadges
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.verticalEdgeFade
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatTimeToBeat
import kotlinx.coroutines.delay

internal fun videoCaptionDetails(
    style: VideoOverlayStyle,
    rowName: String?,
    platform: String?,
    rowFact: String?,
    releaseYear: Int?,
    genre: String?,
    developer: String?
): List<String> {
    val shownRowName = rowName?.trim()?.takeIf { style.shows(VideoOverlayPart.ROW_NAME) }
    return listOfNotNull(
        platform.takeIf { style.shows(VideoOverlayPart.PLATFORM) },
        rowFact.takeIf { style.shows(VideoOverlayPart.ROW_NAME) },
        releaseYear?.toString().takeIf { style.shows(PresentationStat.RELEASE_YEAR) },
        genre?.split(",")?.firstOrNull().takeIf { style.shows(PresentationStat.GENRE) },
        developer.takeIf { style.shows(PresentationStat.DEVELOPER) }
    ).map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals(shownRowName, ignoreCase = true) }
        .distinct()
}

internal fun videoCaptionBadges(
    style: VideoOverlayStyle,
    game: HomeGameUi,
    timeToBeat: String?,
    playTime: String?,
    textColor: Color,
    ratingColor: Color
): List<StatBadge> = gameStatBadges(
    rating = game.rating.takeIf { style.shows(PresentationStat.COMMUNITY_RATING) },
    userRating = game.userRating.takeIf { style.shows(PresentationStat.USER_RATING) } ?: 0,
    userDifficulty = game.userDifficulty.takeIf { style.shows(PresentationStat.DIFFICULTY) } ?: 0,
    achievementCount = game.achievementCount.takeIf { style.shows(PresentationStat.ACHIEVEMENTS) } ?: 0,
    earnedAchievementCount = game.earnedAchievementCount,
    timeToBeat = timeToBeat.takeIf { style.shows(PresentationStat.TIME_TO_BEAT) },
    textColor = textColor,
    ratingColor = ratingColor
) + listOfNotNull(
    playTime?.takeIf { game.playTimeMinutes > 0 && style.shows(PresentationStat.PLAY_TIME) }
        ?.let { StatBadge(Icons.Default.SportsEsports, textColor, it) },
    game.players?.trim()?.takeIf { it.isNotEmpty() && style.shows(PresentationStat.PLAYERS) }
        ?.let { StatBadge(Icons.Default.People, textColor, it) }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.HomeVideoCaption(
    item: HomeRowItem,
    game: HomeGameUi,
    rowName: String?,
    rowFact: String?,
    friends: List<FriendActivity>,
    style: VideoOverlayStyle,
    shown: () -> Float,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit
) {
    val context = LocalContext.current
    val secondary = Color.White.copy(alpha = ComponentDefaults.HomeColumns.secondaryTextAlpha)
    val kicker = rowName?.takeIf { it.isNotBlank() && style.shows(VideoOverlayPart.ROW_NAME) }
    val details = remember(style, rowName, game.platformDisplayName, rowFact, game.releaseYear, game.genre, game.developer) {
        videoCaptionDetails(
            style, rowName, game.platformDisplayName, rowFact, game.releaseYear, game.genre, game.developer
        )
    }
    val timeToBeat = remember(context, game.timeToBeatMainSec) { formatTimeToBeat(context, game.timeToBeatMainSec) }
    val playDuration = remember(context, game.playTimeMinutes) { formatPlayTime(context, game.playTimeMinutes) }
    val playTime = stringResource(R.string.home_video_caption_played, playDuration)
    val ratingColor = MaterialTheme.colorScheme.primary
    val badges = remember(style, game, timeToBeat, playTime, ratingColor) {
        videoCaptionBadges(
            style = style,
            game = game,
            timeToBeat = timeToBeat,
            playTime = playTime,
            textColor = Color.White,
            ratingColor = ratingColor
        )
    }
    val shownFriends = friends.takeIf { style.shows(PresentationStat.FRIENDS) }.orEmpty()
    val description = game.description?.trim()?.takeIf { it.isNotEmpty() && style.shows(VideoOverlayPart.DESCRIPTION) }
    val showCover = style.shows(VideoOverlayPart.COVER)
    val showName = style.shows(VideoOverlayPart.NAME)
    val empty = !showCover && !showName && kicker == null && details.isEmpty() && badges.isEmpty() &&
        shownFriends.isEmpty() && description == null
    if (empty) return
    val slide = Dimens.spacingXxl
    BoxWithConstraints(Modifier.matchParentSize()) {
        val surfaceWidth = maxWidth
        val surfaceHeight = maxHeight
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(ComponentDefaults.HomeVideoCaption.scrimHeightRatio)
                .graphicsLayer { alpha = shown() }
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        ComponentDefaults.HomeVideoCaption.scrimMidStopRatio to
                            Color.Black.copy(alpha = ComponentDefaults.HomeVideoCaption.scrimMidAlpha),
                        1f to Color.Black.copy(alpha = ComponentDefaults.HomeColumns.bottomScrimAlpha)
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(Dimens.spacingXxl)
                .graphicsLayer {
                    alpha = shown()
                    translationX = -(1f - shown()) * slide.toPx()
                },
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
        ) {
            if (showCover) {
                ColumnCover(
                    item = item,
                    onCoverLoadFailed = onCoverLoadFailed,
                    onCoverLoaded = onCoverLoaded,
                    modifier = Modifier.width(surfaceWidth * ComponentDefaults.HomeVideoCaption.coverWidthRatio)
                )
            }
            Column(
                modifier = Modifier.widthIn(max = surfaceWidth * ComponentDefaults.HomeVideoCaption.textWidthRatio),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                kicker?.let {
                    val shadowBlur = with(LocalDensity.current) {
                        ComponentDefaults.HomeVideoCaption.kickerShadowBlurDp.dp.toPx()
                    }
                    Text(
                        text = it.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = ComponentDefaults.HomeColumns.kickerTrackingRatio.em,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = ComponentDefaults.HomeVideoCaption.kickerShadowAlpha),
                                offset = Offset.Zero,
                                blurRadius = shadowBlur
                            )
                        ),
                        color = LocalArgosyTheme.current.focusAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showName) {
                    CaptionName(game, style.showsLogo(), surfaceWidth, surfaceHeight)
                }
                if (details.isNotEmpty()) {
                    Text(
                        text = details.joinToString(BAND_FACT_SEPARATOR),
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (badges.isNotEmpty() || shownFriends.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                    ) {
                        badges.forEach { StatBadgeItem(it, it.tint, Color.White) }
                        FriendsActivityBadge(friends = shownFriends, textColor = Color.White)
                    }
                }
                description?.let { CaptionDescription(it, secondary) }
            }
        }
    }
}

internal fun nextDescriptionOffset(value: Int, max: Int, page: Int): Int =
    if (value >= max) 0 else (value + page).coerceAtMost(max)

@Composable
private fun CaptionDescription(text: String, color: Color) {
    val style = MaterialTheme.typography.bodySmall.copy(
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.None)
    )
    val lines = ComponentDefaults.HomeVideoCaption.descriptionMaxLines
    if (reducedMotion()) {
        Text(text = text, style = style, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
        return
    }
    val measurer = rememberTextMeasurer()
    val pagePx = remember(style, lines, measurer) {
        measurer.measure(List(lines) { "A" }.joinToString("\n"), style).size.height
    }
    val scroll = rememberScrollState()
    LaunchedEffect(text, pagePx) {
        scroll.scrollTo(0)
        val slide = tween<Float>(ComponentDefaults.HomeVideoCaption.descriptionSlideMs, easing = Motion.argosyEase)
        while (true) {
            delay(ComponentDefaults.HomeVideoCaption.descriptionHoldMs.toLong())
            scroll.animateScrollTo(nextDescriptionOffset(scroll.value, scroll.maxValue, pagePx), slide)
        }
    }
    Text(
        text = text,
        style = style,
        color = color,
        modifier = Modifier
            .heightIn(max = with(LocalDensity.current) { pagePx.toDp() })
            .verticalEdgeFade(
                scroll,
                ComponentDefaults.HomeVideoCaption.descriptionFadeDp.dp,
                top = scroll.isScrollInProgress,
                bottom = scroll.isScrollInProgress
            )
            .verticalScroll(scroll, enabled = false)
    )
}

@Composable
private fun CaptionName(game: HomeGameUi, useLogo: Boolean, surfaceWidth: Dp, surfaceHeight: Dp) {
    var logoFailed by remember(game.logoPath) { mutableStateOf(false) }
    val logo = game.logoPath?.takeIf { useLogo && !logoFailed }
    if (logo != null) {
        AsyncImage(
            model = rememberFileImageModel(logo),
            contentDescription = game.title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomStart,
            onError = { logoFailed = true },
            modifier = Modifier
                .width(surfaceWidth * ComponentDefaults.HomeVideoCaption.logoWidthRatio)
                .heightIn(max = surfaceHeight * ComponentDefaults.HomeVideoCaption.logoMaxHeightRatio)
        )
    } else {
        GameTitle(
            title = game.title,
            titleStyle = MaterialTheme.typography.headlineSmall,
            titleColor = Color.White,
            seriesScale = HOME_TITLE_SERIES_SCALE,
            adaptiveSize = true
        )
    }
}
