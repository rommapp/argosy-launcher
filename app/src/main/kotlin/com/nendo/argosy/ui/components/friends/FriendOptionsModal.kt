package com.nendo.argosy.ui.components.friends

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.components.QuickOption
import com.nendo.argosy.ui.components.QuickOptionsModal

@Composable
fun FriendOptionsModal(
    friend: Friend,
    onJoin: ((Friend) -> Unit)?,
    onViewProfile: ((Friend) -> Unit)?,
    onToggleFavorite: (Friend) -> Unit,
    onDismiss: () -> Unit
) {
    val session = friend.joinableSession.takeIf { onJoin != null }
    val joinOption = session?.takeIf { !it.isOnlyToSpectate }?.let {
        QuickOption(
            stringResource(R.string.ui_quick_friends_options_join),
            Icons.Default.SportsEsports,
            { onJoin?.invoke(friend) }
        )
    }
    val spectateOption = session?.takeIf { it.entry?.canSpectate == true }?.let {
        QuickOption(
            stringResource(R.string.ui_quick_friends_options_spectate),
            Icons.Default.Visibility,
            { onJoin?.invoke(friend.toSpectate()) }
        )
    }
    QuickOptionsModal(
        title = friend.displayName,
        options = listOfNotNull(
            joinOption,
            spectateOption,
            QuickOption(
                stringResource(R.string.ui_quick_friends_options_profile),
                Icons.Default.Person,
                onViewProfile?.let { view -> { view(friend) } }
            ),
            QuickOption(
                stringResource(
                    if (friend.isFavorite) R.string.ui_quick_friends_options_unfavorite
                    else R.string.ui_quick_friends_options_favorite
                ),
                if (friend.isFavorite) Icons.Outlined.StarOutline else Icons.Default.Star,
                { onToggleFavorite(friend) }
            )
        ),
        onDismiss = onDismiss
    )
}

@Composable
fun ProfileOptionsModal(
    user: SocialUser,
    onViewProfile: (() -> Unit)?,
    onEditAvatar: (() -> Unit)?,
    onShowFriendCode: () -> Unit,
    onDismiss: () -> Unit
) {
    QuickOptionsModal(
        title = user.displayName,
        options = listOf(
            QuickOption(stringResource(R.string.ui_quick_friends_options_profile), Icons.Default.Person, onViewProfile),
            QuickOption(stringResource(R.string.ui_quick_friends_options_edit_avatar), Icons.Default.Brush, onEditAvatar),
            QuickOption(stringResource(R.string.ui_quick_friends_my_code), Icons.Default.QrCode, onShowFriendCode)
        ),
        onDismiss = onDismiss
    )
}
