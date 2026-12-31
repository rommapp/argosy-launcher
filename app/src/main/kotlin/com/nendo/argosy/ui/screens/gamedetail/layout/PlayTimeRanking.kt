package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.FriendPlayTime
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.components.friends.LocalPersonAvatars
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.components.friends.UserAvatar
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatTimeToBeat

private const val SECONDS_PER_MINUTE = 60
private val Tokens = ComponentDefaults.GameDetail

internal sealed interface RankedTime {
    val seconds: Int

    data class Own(override val seconds: Int) : RankedTime
    data class Of(val user: SocialUser, override val seconds: Int) : RankedTime
    data class ToFinish(val labelRes: Int, override val seconds: Int) : RankedTime
}

internal fun rankedTimes(
    ownMinutes: Int,
    friends: List<FriendPlayTime>,
    finishTimes: List<FinishTime>,
    maxFriends: Int
): List<RankedTime> {
    if (friends.isEmpty()) return emptyList()
    val people = friends.sortedByDescending { it.totalMinutes }.take(maxFriends)
        .map { RankedTime.Of(it.user, it.totalMinutes * SECONDS_PER_MINUTE) }
    val finish = finishTimes.map { RankedTime.ToFinish(it.labelRes, it.seconds) }
    return (people + RankedTime.Own(ownMinutes * SECONDS_PER_MINUTE) + finish).sortedByDescending { it.seconds }
}

@Composable
internal fun PlayTimeRanking(ownMinutes: Int, friends: List<FriendPlayTime>, finishTimes: List<FinishTime>) {
    val rows = remember(ownMinutes, friends, finishTimes) {
        rankedTimes(ownMinutes, friends, finishTimes, Tokens.maxRankedFriends)
    }
    if (rows.isEmpty()) return
    val longest = rows.first().seconds.coerceAtLeast(1).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        GroupHeader(title = stringResource(R.string.gamedetail_play_friends_heading), inset = false)
        rows.forEach { row -> RankedRow(row = row, share = row.seconds / longest) }
    }
}

@Composable
private fun RankedRow(row: RankedTime, share: Float) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val size = Tokens.friendAvatarDp.dp
    val isPerson = row !is RankedTime.ToFinish
    val name = when (row) {
        is RankedTime.Own -> stringResource(R.string.gamedetail_play_friends_you)
        is RankedTime.Of -> row.user.displayName
        is RankedTime.ToFinish -> stringResource(row.labelRes)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        RankedMark(row = row, name = name, size = size)
        Text(
            text = name,
            style = type.body.copy(fontWeight = if (isPerson) FontWeight.SemiBold else FontWeight.Normal),
            color = if (isPerson) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(Tokens.rankedNameWidthDp.dp)
        )
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val barWidth = ((maxWidth - Tokens.rankedValueWidthDp.dp) * share).coerceAtLeast(Tokens.finishBarMinWidthDp.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                Box(
                    modifier = Modifier
                        .width(barWidth)
                        .height(Tokens.finishBarHeightDp.dp)
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                        .background(
                            when (row) {
                                is RankedTime.Own -> theme.accent
                                is RankedTime.Of -> theme.textSecondary
                                is RankedTime.ToFinish -> theme.textPrimary.copy(alpha = Tokens.playTrackAlpha)
                            }
                        )
                )
                Text(
                    text = if (row is RankedTime.ToFinish) {
                        formatTimeToBeat(context, row.seconds).orEmpty()
                    } else {
                        formatPlayTime(context, row.seconds / SECONDS_PER_MINUTE)
                    },
                    style = type.body,
                    color = if (isPerson) theme.textPrimary else theme.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RankedMark(row: RankedTime, name: String, size: Dp) {
    val avatars = LocalPersonAvatars.current
    when (row) {
        is RankedTime.Own -> SocialAvatar(
            displayName = avatars.ownName ?: name,
            avatarColor = avatars.ownColor,
            size = size,
            userId = avatars.ownId
        )
        is RankedTime.Of -> UserAvatar(user = row.user, size = size)
        is RankedTime.ToFinish -> Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = LocalArgosyTheme.current.textSecondary,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
    }
}
