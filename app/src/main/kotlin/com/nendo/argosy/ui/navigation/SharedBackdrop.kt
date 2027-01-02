package com.nendo.argosy.ui.navigation

private val DRAWS_ITS_OWN_BACKDROP: Set<String> = setOf(
    Screen.Home.route,
    Screen.Settings.route,
    Screen.Music.route,
    Screen.MusicStats.route,
    Screen.NowPlaying.route
)

private val COVERED_BY_ITS_CONTENT: Set<String> = setOf(
    Screen.GameDetail.ROUTE_WITH_ARGS,
    Screen.MediaDetail.route,
    Screen.Audiobook.route,
    Screen.SaveTimeline.route,
    Screen.BuildingLibrary.route
)

/**
 * Whether the app draws the theme backdrop behind the page at [route], the declared route and not a
 * filled-in one. Every page gets it except those that draw it themselves and those whose own art or
 * pattern covers the screen.
 */
fun drawsSharedBackdrop(route: String?): Boolean =
    route != null && route !in DRAWS_ITS_OWN_BACKDROP && route !in COVERED_BY_ITS_CONTENT
