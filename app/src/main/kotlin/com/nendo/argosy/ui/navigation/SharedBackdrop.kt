package com.nendo.argosy.ui.navigation

private val SHARED_BACKDROP_ROUTES: Set<String> = setOf(
    Screen.FirstRun.route,
    Screen.Library.route,
    Screen.Collections.route,
    Screen.CollectionDetail.route,
    Screen.VirtualCategory.route,
    Screen.Downloads.route,
    Screen.SaveSync.route,
    Screen.SyncMonitor.route,
    Screen.Apps.route,
    Screen.Running.route,
    Screen.Search.ROUTE_WITH_ARGS,
    Screen.Social.route,
    Screen.SocialEventDetail.route,
    Screen.UserProfile.route,
    Screen.QuayPass.route
)

/**
 * Whether the app draws the theme backdrop behind the page at [route]. Home, Settings and the
 * music screens draw their own, and Game Details shows the game's art.
 */
fun drawsSharedBackdrop(route: String?): Boolean = route in SHARED_BACKDROP_ROUTES
