package com.nendo.argosy.ui.screens.social

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.social.milestones.ProfileMilestones

@Composable
internal fun OwnProfileTab(
    uiState: SocialUiState,
    sideWidth: Dp,
    hasPane: Boolean,
    navigation: SocialNavigation,
    viewModel: SocialViewModel
) {
    val user = uiState.connectedUser ?: uiState.userProfile?.user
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
            ProfileAction(stringResource(R.string.social_profile_edit_avatar), Icons.Default.Brush, viewModel::showAvatarModal),
            ProfileAction(stringResource(R.string.social_profile_friend_code), Icons.Default.QrCode2, viewModel::showFriendCode),
            ProfileAction(stringResource(R.string.social_profile_settings), Icons.Default.Settings, navigation.openSettings)
        ),
        sideWidth = sideWidth,
        hasPane = hasPane,
        onFocus = viewModel::setProfileFocus,
        onOpenGame = { viewModel.openMostPlayed(it, navigation.openGame) },
        onOpenPost = navigation.openPost,
        avatar = ProfileAvatar(doodle = uiState.activeAvatarDoodle),
        milestones = uiState.milestones?.let { own ->
            ProfileMilestones(
                list = own.list,
                isOwn = true,
                offlineSinceMillis = own.updatedAtMillis.takeIf { uiState.showsOfflineProfile },
                onOpen = navigation.openMilestones
            )
        }
    )
}
