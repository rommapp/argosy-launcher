package com.nendo.argosy.ui.screens.social

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.MostPlayedGame

@Composable
fun ProfileTabContent(
    uiState: SocialUiState,
    sideWidth: Dp,
    hasPane: Boolean,
    onEditAvatar: () -> Unit,
    onFriendCode: () -> Unit,
    onSettings: () -> Unit,
    onFocus: (ProfileFocus) -> Unit,
    onOpenGame: (MostPlayedGame) -> Unit,
    onOpenPost: (String) -> Unit
) {
    val user = uiState.connectedUser
    if (user == null) {
        SocialMessage(title = stringResource(R.string.social_profiletab_not_connected))
        return
    }
    if (uiState.isLoadingProfile && uiState.userProfile == null) {
        SocialMessage(title = stringResource(R.string.social_profile_loading), busy = true)
        return
    }
    ProfileLayout(
        user = user,
        profile = uiState.userProfile,
        posts = uiState.ownPosts,
        focus = uiState.profileFocus,
        focused = uiState.focusZone == SocialFocusZone.CONTENT,
        actions = listOf(
            ProfileAction(stringResource(R.string.social_profile_edit_avatar), Icons.Default.Brush, onEditAvatar),
            ProfileAction(stringResource(R.string.social_profile_friend_code), Icons.Default.QrCode2, onFriendCode),
            ProfileAction(stringResource(R.string.social_profile_settings), Icons.Default.Settings, onSettings)
        ),
        sideWidth = sideWidth,
        hasPane = hasPane,
        onFocus = onFocus,
        onOpenGame = onOpenGame,
        onOpenPost = onOpenPost,
        avatarDoodle = uiState.activeAvatarDoodle
    )
}
