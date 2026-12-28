package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.FeedEventType
import com.nendo.argosy.data.social.milestones.PostedMilestone
import com.nendo.argosy.data.social.milestones.postedMilestones
import com.nendo.argosy.data.social.milestones.sharedMilestone
import com.nendo.argosy.ui.common.milestoneFact
import com.nendo.argosy.ui.common.milestoneNameRes
import com.nendo.argosy.ui.components.milestones.MilestoneMedal
import com.nendo.argosy.ui.components.milestones.MilestoneTile
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.Milestone

private const val MOST_MEDALS = 3
private const val COVER_WIDTH_RATIO = 3f / 4f
private const val BADGE_BELOW_RATIO = 1f / 8f
private const val TILE_CORNER_PERCENT = 28

internal data class PostMilestoneBadge(val key: String, val step: Int?, val total: Int)

internal val FeedEventDto.milestones: List<PostedMilestone>
    get() = if (eventType == FeedEventType.ACHIEVEMENTS_REACHED) postedMilestones(payload) else emptyList()

internal val FeedEventDto.coverBadge: PostMilestoneBadge?
    get() {
        eventType?.sharedMilestone?.let { return PostMilestoneBadge(it, step = null, total = 0) }
        val named = milestones.firstOrNull { it.known?.namesGame == true } ?: return null
        return PostMilestoneBadge(named.key, named.step, named.known?.stepCount ?: 0)
    }

@Composable
internal fun milestonePostLines(event: FeedEventDto, label: String, game: String?, caption: String?): PostLines {
    val reached = remember(event.payload) { event.milestones }
    val names = reached.mapNotNull { milestoneNameRes(it.key) }.map { stringResource(it) }
    if (reached.isEmpty() || names.size < reached.size) {
        val main = game ?: stringResource(R.string.social_post_other_desc).takeIf { caption == null }
        return PostLines(label, main, fact = null, body = caption, rating = null)
    }
    val only = reached.singleOrNull()
    if (only == null) {
        return PostLines(
            label = label,
            main = pluralStringResource(R.plurals.milestone_notice_count, reached.size, reached.size),
            fact = null,
            body = names.joinToString(", "),
            rating = null
        )
    }
    val fact = milestoneFact(only.amount, only.known?.unit, only.step, only.known?.stepCount ?: only.step)
    return if (game != null) PostLines(names.first(), game, fact, null, null) else PostLines(label, names.first(), fact, null, null)
}

@Composable
internal fun PostMedals(milestones: List<PostedMilestone>, modifier: Modifier = Modifier) {
    val shown = milestones.take(MOST_MEDALS)
    val size = if (shown.size == 1) Tokens.postMedalDp.dp else Tokens.postMedalsDp.dp
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(-(size / 2)), verticalAlignment = Alignment.CenterVertically) {
        shown.forEach { milestone ->
            val total = milestone.known?.stepCount ?: 0
            Box(
                modifier = if (shown.size > 1) {
                    Modifier.background(LocalArgosyTheme.current.surfaceRaised, CircleShape)
                } else {
                    Modifier
                }
            ) {
                MilestoneMedal(key = milestone.key, total = total, reached = milestone.step.coerceAtMost(total), size = size)
            }
        }
    }
}

@Composable
internal fun MilestoneCoverBadge(badge: PostMilestoneBadge, coverHeight: Dp, modifier: Modifier = Modifier) {
    val ground = LocalArgosyTheme.current.surfaceRaised
    val coverWidth = coverHeight * COVER_WIDTH_RATIO
    val isSmall = coverWidth < Tokens.coverBadgeMinCoverDp.dp
    val size = if (isSmall) Tokens.coverBadgeSmallDp.dp else coverWidth / 2
    val plate = Tokens.coverPlateDp.dp
    val shape = if (badge.step == null && !isSmall) RoundedCornerShape(TILE_CORNER_PERCENT) else CircleShape
    Box(
        modifier = modifier
            .offset(x = size / 2 + plate, y = coverWidth * BADGE_BELOW_RATIO)
            .background(ground, shape)
            .padding(plate)
    ) {
        if (badge.step == null) {
            MilestoneTile(key = badge.key, size = size, ground = ground)
        } else {
            MilestoneMedal(key = badge.key, total = badge.total, reached = badge.step.coerceAtMost(badge.total), size = size)
        }
    }
}
