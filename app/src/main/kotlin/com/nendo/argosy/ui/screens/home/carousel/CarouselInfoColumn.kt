package com.nendo.argosy.ui.screens.home.carousel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.WholeGameTitle
import com.nendo.argosy.ui.components.gameStatBadges
import com.nendo.argosy.ui.screens.home.BAND_FACT_SEPARATOR
import com.nendo.argosy.ui.screens.home.columns.DROP_FIRST
import com.nendo.argosy.ui.screens.home.columns.DROP_SECOND
import com.nendo.argosy.ui.screens.home.columns.DROP_THIRD
import com.nendo.argosy.ui.screens.home.columns.DropColumn
import com.nendo.argosy.ui.screens.home.columns.dropRank
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalMotionTier
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.MotionTier
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTimeVerbose
import java.time.Instant

private val Tokens = ComponentDefaults.HomeCarousel

private const val STAGGER_FACTS = 0
private const val STAGGER_TITLE = 1
private const val STAGGER_DETAIL = 2

@Composable
internal fun CarouselInfoColumn(
    info: CarouselInfo?,
    travel: CarouselTravel,
    titleRoom: Dp?,
    modifier: Modifier = Modifier
) {
    val tier = LocalMotionTier.current
    val swapOut = ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = fadeOut(tween(Tokens.textSwapOutMs, easing = LinearEasing)),
        sizeTransform = SizeTransform(clip = false)
    )
    AnimatedContent(
        targetState = info,
        contentKey = { it?.key },
        transitionSpec = { Motion.tierContent(tier, swapOut) },
        contentAlignment = Alignment.TopStart,
        modifier = modifier,
        label = "carousel-info"
    ) { shown ->
        if (shown != null) InfoBody(shown, travel, tier, titleRoom) else Spacer(Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun AnimatedVisibilityScope.InfoBody(
    info: CarouselInfo,
    travel: CarouselTravel,
    tier: MotionTier,
    titleRoom: Dp?
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val density = LocalDensity.current
    val heading = if (travel.x == 0 && travel.y == 0) CarouselTravel(y = 1) else travel
    val startOffset = with(density) {
        IntOffset(
            x = heading.x * Tokens.textSwapTravelXDp.dp.roundToPx(),
            y = heading.y * Tokens.textSwapTravelYDp.dp.roundToPx()
        )
    }
    fun arriving(order: Int): Modifier {
        val delay = order * Tokens.textSwapStaggerMs
        val enter = fadeIn(tween(Tokens.textSwapMs, delayMillis = delay, easing = LinearEasing)) +
            slideIn(tween(Tokens.textSwapMs, delayMillis = delay, easing = Motion.argosyEase)) { startOffset }
        return Modifier.animateEnterExit(enter = Motion.tierEnter(tier, enter), exit = ExitTransition.None)
    }
    if (titleRoom != null) {
        DropColumn(gap = Tokens.titleTopGapDp.dp, modifier = Modifier.fillMaxWidth()) {
            if (info.facts.isNotEmpty()) FactsLine(info.facts, arriving(STAGGER_FACTS).dropRank(DROP_THIRD))
            WholeGameTitle(
                title = info.title,
                styles = listOf(type.hero, type.screenTitle, type.sectionTitle),
                color = theme.textPrimary,
                maxHeight = titleRoom,
                modifier = arriving(STAGGER_TITLE).fillMaxWidth(),
                seriesScale = Tokens.titleSeriesScale
            )
            if (info.hasStats) StatRows(info, arriving(STAGGER_DETAIL).dropRank(DROP_SECOND))
            info.summary?.let { SummaryText(it, arriving(STAGGER_DETAIL).dropRank(DROP_FIRST)) }
        }
        return
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (info.facts.isNotEmpty()) {
            FactsLine(info.facts, arriving(STAGGER_FACTS))
            Spacer(Modifier.height(Tokens.titleTopGapDp.dp))
        }
        GameTitle(
            title = info.title,
            modifier = arriving(STAGGER_TITLE).fillMaxWidth(),
            titleStyle = type.hero,
            titleColor = theme.textPrimary,
            seriesScale = Tokens.titleSeriesScale,
            overflow = TextOverflow.Clip,
            adaptiveSize = true,
            wrapSeriesEntry = true
        )
        if (!info.hasStats && info.summary == null) return@Column
        Column(
            modifier = arriving(STAGGER_DETAIL).padding(top = Tokens.blockGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(Tokens.blockGapDp.dp)
        ) {
            if (info.hasStats) StatRows(info)
            info.summary?.let { SummaryText(it) }
        }
    }
}

private val CarouselInfo.hasStats: Boolean get() = !ratings.isEmpty || play != null

@Composable
private fun FactsLine(facts: List<String>, modifier: Modifier) {
    Text(
        text = facts.joinToString(BAND_FACT_SEPARATOR),
        style = LocalArgosyType.current.fact,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun StatRows(info: CarouselInfo, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Tokens.statRowGapDp.dp)) {
        if (!info.ratings.isEmpty) RatingsRow(info.ratings)
        info.play?.let { PlayRow(it) }
    }
}

@Composable
private fun SummaryText(summary: String, modifier: Modifier = Modifier) {
    Text(
        text = summary,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = Tokens.summaryMaxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatingsRow(ratings: CarouselRatings) {
    val theme = LocalArgosyTheme.current
    val scores = gameStatBadges(
        rating = ratings.communityPercent?.toFloat(),
        userRating = ratings.ownOutOfTen ?: 0,
        userDifficulty = 0,
        achievementCount = 0,
        earnedAchievementCount = 0,
        timeToBeat = null,
        textColor = theme.textPrimary,
        ratingColor = theme.accentInk
    )
    val achievements = gameStatBadges(
        rating = null,
        userRating = 0,
        userDifficulty = 0,
        achievementCount = ratings.achievementsTotal,
        earnedAchievementCount = ratings.achievementsEarned,
        timeToBeat = null,
        textColor = theme.textPrimary,
        ratingColor = theme.accentInk
    ).firstOrNull()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Tokens.statItemGapDp.dp),
        verticalArrangement = Arrangement.spacedBy(Tokens.statRowGapDp.dp)
    ) {
        scores.forEach { badge -> Stat(icon = badge.icon, tint = badge.tint, label = badge.label) }
        if (achievements != null) {
            Stat(icon = achievements.icon, tint = achievements.tint, label = achievements.label) {
                AchievementBar(fraction = ratings.achievementFraction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayRow(play: CarouselPlay) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Tokens.statItemGapDp.dp),
        verticalArrangement = Arrangement.spacedBy(Tokens.statRowGapDp.dp)
    ) {
        if (play.minutes > 0) {
            Stat(icon = Icons.Default.Schedule, tint = theme.textSecondary, label = formatPlayTime(context, play.minutes))
        }
        if (play.playCount > 0) {
            Stat(label = pluralStringResource(R.plurals.home_carousel_play_count, play.playCount, play.playCount))
        }
        play.lastPlayedAt?.let { at ->
            val ago = formatRelativeTimeVerbose(context, Instant.ofEpochMilli(at))
            Stat(label = stringResource(R.string.home_carousel_last_played, ago))
        }
        play.completion?.let { Stat(label = stringResource(it.labelRes)) }
    }
}

@Composable
private fun Stat(
    label: String,
    icon: ImageVector? = null,
    tint: Color = Color.Unspecified,
    between: @Composable () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.statIconGapDp.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(Tokens.statIconDp.dp)
            )
        }
        between()
        Text(
            text = label,
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun AchievementBar(fraction: Float) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusPill)
    Box(
        modifier = Modifier
            .width(Tokens.achievementBarWidthDp.dp)
            .height(Tokens.achievementBarHeightDp.dp)
            .clip(shape)
            .background(theme.textPrimary.copy(alpha = Tokens.achievementTrackAlpha))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(ColorTokens.Domain.trophyAmber)
        )
    }
}
