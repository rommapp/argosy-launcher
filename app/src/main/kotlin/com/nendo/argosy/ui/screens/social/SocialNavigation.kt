package com.nendo.argosy.ui.screens.social

/**
 * The pages Social opens.
 */
class SocialNavigation(
    val openPost: (String) -> Unit,
    val createPost: () -> Unit,
    val openProfile: (String) -> Unit,
    val openGame: (Int) -> Unit,
    val openSettings: () -> Unit,
    val openAvatarEditor: () -> Unit,
    val openMilestones: () -> Unit
)
