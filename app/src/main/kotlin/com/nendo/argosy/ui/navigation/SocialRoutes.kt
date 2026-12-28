package com.nendo.argosy.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.nendo.argosy.ui.screens.social.SocialNavigation
import com.nendo.argosy.ui.screens.social.milestones.MilestonesScreen

internal fun NavController.socialNavigation(): SocialNavigation = SocialNavigation(
    openPost = { eventId -> navigate(Screen.SocialEventDetail.createRoute(eventId)) },
    createPost = { navigate(Screen.PostEditor.route) },
    openProfile = { userId -> navigate(Screen.UserProfile.createRoute(userId)) },
    openGame = { gameId -> navigate(Screen.GameDetail.createRoute(gameId.toLong())) },
    openSettings = { navigate(Screen.Settings.createRoute(section = "social")) },
    openAvatarEditor = { navigate(Screen.AvatarDoodle.route) },
    openMilestones = { openOwnMilestones() }
)

internal val NavBackStackEntry?.isOwnMilestones: Boolean
    get() = this?.destination?.route == Screen.Milestones.route && arguments?.getString(Screen.Milestones.ARG_USER_ID) == null

internal fun NavController.openOwnMilestones() {
    if (!currentBackStackEntry.isOwnMilestones) navigate(Screen.Milestones.createRoute())
}

internal fun NavGraphBuilder.milestonesPage(navController: NavController) {
    composable(
        route = Screen.Milestones.route,
        arguments = listOf(
            navArgument(Screen.Milestones.ARG_USER_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }
        )
    ) {
        MilestonesScreen(onBack = { navController.popBackStack() })
    }
}
