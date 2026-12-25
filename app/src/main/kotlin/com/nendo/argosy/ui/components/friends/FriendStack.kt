package com.nendo.argosy.ui.components.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * Overlapping avatars of [friends], whoever is playing now in front, with at most [limit] drawn.
 * [showsRest] adds how many were left out.
 */
@Composable
fun FriendStack(
    friends: List<FriendActivity>,
    avatarSize: Dp,
    limit: Int,
    modifier: Modifier = Modifier,
    showsRest: Boolean = false
) {
    if (friends.isEmpty()) return
    val shown = remember(friends, limit) { friends.sortedByDescending { it.playingNow }.take(limit) }
    val step = avatarSize * (1f - ComponentDefaults.GameListRow.friendOverlapRatio)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Box(modifier = Modifier.width(avatarSize + step * (shown.size - 1))) {
            shown.forEachIndexed { index, friend ->
                SocialAvatar(
                    displayName = friend.displayName,
                    avatarColor = friend.avatarColor,
                    avatarPngBase64 = friend.quayPassAvatar,
                    userId = friend.friendId,
                    size = avatarSize,
                    showOnlineDot = friend.playingNow,
                    modifier = Modifier
                        .offset(x = step * index)
                        .zIndex((shown.size - index).toFloat())
                )
            }
        }
        if (showsRest && friends.size > shown.size) {
            Text(
                text = "+${friends.size - shown.size}",
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1
            )
        }
    }
}
