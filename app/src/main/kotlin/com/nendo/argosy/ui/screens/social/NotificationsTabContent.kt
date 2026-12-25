package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.SocialNotification
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.components.scrollToItemCentered
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatRelativeTime

@Composable
fun NotificationsTabContent(
    notifications: List<SocialNotification>,
    unreadCount: Int,
    focusedIndex: Int,
    listFocused: Boolean,
    headerFocused: Boolean,
    onReadAll: () -> Unit,
    onNotificationTap: (SocialNotification) -> Unit
) {
    if (notifications.isEmpty()) {
        SocialMessage(
            title = stringResource(R.string.social_notifications_empty_title),
            body = stringResource(R.string.social_notifications_empty_body)
        )
        return
    }
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val listState = rememberLazyListState()
    val reduced = reducedMotion()

    LaunchedEffect(focusedIndex) {
        if (focusedIndex in notifications.indices) listState.scrollToItemCentered(focusedIndex, animate = !reduced)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.social_alerts_unread_count, unreadCount),
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (unreadCount > 0) {
                ActionButton(
                    label = stringResource(R.string.social_alerts_read_all),
                    icon = Icons.Default.DoneAll,
                    glyph = InputButton.X,
                    focused = headerFocused,
                    onClick = onReadAll
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).scrollEdgeFade(listState),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            contentPadding = PaddingValues(bottom = Dimens.spacingXl)
        ) {
            itemsIndexed(notifications, key = { _, notification -> notification.id }) { index, notification ->
                AlertRow(
                    notification = notification,
                    focused = listFocused && index == focusedIndex,
                    onClick = { onNotificationTap(notification) }
                )
            }
        }
    }
}

@Composable
private fun AlertRow(notification: SocialNotification, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val actors = notification.resolvedActors
    val lead = actors.firstOrNull()
    SocialPanel(
        modifier = Modifier.fillMaxWidth().height(SocialTokens.alertRowHeightDp.dp),
        focused = focused,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.spacingMd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Box(modifier = Modifier.size(Dimens.dotSm), contentAlignment = Alignment.Center) {
                if (notification.isUnread) StateDot(color = theme.textPrimary)
            }
            SocialAvatar(
                displayName = lead?.displayName ?: stringResource(R.string.social_notifications_unknown_avatar),
                avatarColor = lead?.avatarColor,
                size = SocialTokens.alertAvatarDp.dp,
                avatarUrl = lead?.avatarUrl,
                userId = lead?.id
            )
            if (actors.size > 1) {
                CountBadge(text = stringResource(R.string.social_notifications_avatar_overflow, actors.size - 1))
            }
            Text(
                text = formatNotificationText(notification),
                style = type.body.copy(fontWeight = if (notification.isUnread) FontWeight.SemiBold else FontWeight.Normal),
                color = if (notification.isUnread) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = formatRelativeTime(LocalContext.current, notification.updatedAt),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun formatNotificationText(notification: SocialNotification): String {
    val actors = notification.resolvedActors
    val actorName = actors.firstOrNull()?.displayName ?: stringResource(R.string.social_notifications_default_actor)
    val eventType = notification.eventType ?: stringResource(R.string.social_notifications_event_type_fallback)

    return when (notification.type) {
        "comment" -> {
            when (actors.size) {
                0 -> stringResource(R.string.social_notifications_comment_zero, eventType)
                1 -> stringResource(R.string.social_notifications_comment_one, actorName, eventType)
                2 -> stringResource(R.string.social_notifications_comment_two, actorName, actors[1].displayName, eventType)
                else -> stringResource(
                    R.string.social_notifications_comment_many,
                    actorName,
                    actors[1].displayName,
                    actors.size - 2,
                    eventType
                )
            }
        }
        "like_milestone" -> {
            val likeCount = (notification.metadata?.get("like_count") as? Number)?.toInt()
            val preview = notification.eventPreview ?: stringResource(R.string.social_notifications_like_milestone_default_preview)
            if (likeCount != null) {
                stringResource(R.string.social_notifications_like_milestone_with_count, preview, likeCount)
            } else {
                stringResource(R.string.social_notifications_like_milestone_generic, preview)
            }
        }
        "friend_request" -> stringResource(R.string.social_notifications_friend_request, actorName)
        "friend_accepted" -> stringResource(R.string.social_notifications_friend_accepted, actorName)
        "friend_added" -> stringResource(R.string.social_notifications_friend_added, actorName)
        else -> stringResource(R.string.social_notifications_generic_fallback)
    }
}
