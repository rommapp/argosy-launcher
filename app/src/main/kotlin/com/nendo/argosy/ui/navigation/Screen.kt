package com.nendo.argosy.ui.navigation

sealed class Screen(val route: String) {
    data object FirstRun : Screen("first_run")
    data object Home : Screen("home")
    data object Library : Screen("library?platformId={platformId}&source={source}&filters={filters}") {
        fun createRoute(
            platformId: Long? = null,
            source: String? = null,
            filters: String? = null
        ): String {
            val params = mutableListOf<String>()
            if (platformId != null) params.add("platformId=$platformId")
            if (source != null) params.add("source=$source")
            if (filters != null) {
                params.add("filters=${java.net.URLEncoder.encode(filters, "UTF-8")}")
            }
            return if (params.isEmpty()) "library" else "library?${params.joinToString("&")}"
        }
    }
    data object Collections : Screen("collections")
    data object CollectionDetail : Screen("collection/{collectionId}") {
        fun createRoute(collectionId: Long) = "collection/$collectionId"
    }
    data object VirtualBrowser : Screen("virtual/{type}") {
        fun createRoute(type: String) = "virtual/$type"
    }
    data object VirtualCategory : Screen("virtual/{type}/{category}") {
        fun createRoute(type: String, category: String) = "virtual/$type/${java.net.URLEncoder.encode(category, "UTF-8")}"
    }
    data object Downloads : Screen("downloads")
    data object SaveSync : Screen("save_sync")
    data object SyncMonitor : Screen("sync_monitor")
    data object BuildingLibrary : Screen("building_library")
    data object Apps : Screen("apps")
    data object Running : Screen("running")
    data object Settings : Screen("settings?section={section}&action={action}&platformId={platformId}") {
        fun createRoute(section: String? = null, action: String? = null, platformId: Long? = null): String {
            val params = mutableListOf<String>()
            if (section != null) params.add("section=$section")
            if (action != null) params.add("action=$action")
            if (platformId != null) params.add("platformId=$platformId")
            return if (params.isEmpty()) "settings" else "settings?${params.joinToString("&")}"
        }
    }
    /**
     * A game's details. [route] is the bare path that transitions and input subscriptions compare
     * by; [ROUTE_WITH_ARGS] is what the graph declares. Its optional achievement argument opens the
     * achievement list on arrival, focused on that achievement, or on the first row for
     * [ACHIEVEMENTS_FIRST_ROW].
     */
    data object GameDetail : Screen("game/{gameId}") {
        const val ROUTE_WITH_ARGS = "game/{gameId}?achievement={achievement}"
        const val ARG_ACHIEVEMENT = "achievement"
        const val ACHIEVEMENTS_FIRST_ROW = 0L
        fun createRoute(gameId: Long) = "game/$gameId"
        fun achievementsRoute(gameId: Long, achievementRaId: Long?) =
            "game/$gameId?achievement=${achievementRaId ?: ACHIEVEMENTS_FIRST_ROW}"
    }
    data object SaveTimeline : Screen("save_timeline/{gameId}") {
        fun createRoute(gameId: Long) = "save_timeline/$gameId"
    }
    /**
     * The media grid. [route] stays the bare path so the drawer keeps navigating and identifying by
     * it; [ROUTE_WITH_ARGS] is what the graph declares, and its library argument is optional so a
     * plain "media_library" still resolves to the same destination.
     */
    data object MediaLibrary : Screen("media_library") {
        const val ROUTE_WITH_ARGS = "media_library?libraryId={libraryId}"
        const val ARG_LIBRARY_ID = "libraryId"
        fun createRoute(libraryId: String) = "media_library?libraryId=$libraryId"
    }
    data object MediaDetail : Screen("media_item/{itemId}") {
        fun createRoute(itemId: String) = "media_item/$itemId"
    }
    data object Music : Screen("music")
    data object MusicStats : Screen("music_stats")
    data object Audiobooks : Screen("audiobooks")
    data object Audiobook : Screen("audiobook/{serverId}/{itemId}") {
        const val ARG_SERVER_ID = "serverId"
        const val ARG_ITEM_ID = "itemId"
        fun createRoute(serverId: String, itemId: String): String =
            "$ROUTE_AUDIOBOOK/${android.net.Uri.encode(serverId)}/${android.net.Uri.encode(itemId)}"
    }
    /**
     * The search screen. [route] stays the bare path so routes compare by it; [ROUTE_WITH_ARGS] is
     * what the graph declares, with an optional query to open on.
     */
    data object Search : Screen("search") {
        const val ROUTE_WITH_ARGS = "search?query={query}"
        const val ARG_QUERY = "query"
        fun createRoute(query: String?): String =
            if (query.isNullOrEmpty()) route else "search?query=${android.net.Uri.encode(query)}"
    }
    data object Social : Screen("social")
    data object SocialEventDetail : Screen("social/event/{eventId}") {
        fun createRoute(eventId: String) = "social/event/$eventId"
    }
    data object UserProfile : Screen("social/profile/{userId}") {
        fun createRoute(userId: String) = "social/profile/$userId"
    }

    /**
     * Somebody's milestones, or the player's own when no user is named.
     */
    data object Milestones : Screen("social/milestones?userId={userId}") {
        const val ARG_USER_ID = "userId"
        fun createRoute(userId: String? = null): String =
            if (userId == null) ROUTE_MILESTONES else "$ROUTE_MILESTONES?$ARG_USER_ID=${android.net.Uri.encode(userId)}"
    }
    data object Doodle : Screen("doodle")
    data object AvatarDoodle : Screen("doodle/avatar")
    data object PatternEditor : Screen("pattern_editor") {
        const val ROUTE_WITH_ARGS = "pattern_editor?patternId={patternId}&copy={copy}&gameId={gameId}&platform={platform}"
        val ARGS = listOf("patternId", "copy", "gameId", "platform")

        /**
         * The editor on [patternId], on a [copy] of it, or on a new pattern for a game or a platform.
         */
        fun createRoute(
            patternId: String? = null,
            copy: Boolean = false,
            gameId: Long? = null,
            platform: String? = null
        ): String {
            val params = listOfNotNull(
                patternId?.let { "patternId=$it" },
                "copy=true".takeIf { copy },
                gameId?.let { "gameId=$it" },
                platform?.let { "platform=$it" }
            )
            return if (params.isEmpty()) route else "$route?${params.joinToString("&")}"
        }
    }
    data object PostEditor : Screen("post_editor")
    data object QuayPass : Screen("quaypass")
    data object NowPlaying : Screen("now_playing")

    companion object {
        const val ROUTE_HOME = "home"
        const val ROUTE_LIBRARY = "library"
        const val ROUTE_COLLECTIONS = "collections"
        const val ROUTE_COLLECTION_DETAIL = "collection"
        const val ROUTE_VIRTUAL_BROWSER = "virtual"
        const val ROUTE_GAME_DETAIL = "game"
        const val ROUTE_SETTINGS = "settings"
        const val ROUTE_DOWNLOADS = "downloads"
        const val ROUTE_SAVE_SYNC = "save_sync"
        const val ROUTE_SAVE_TIMELINE = "save_timeline"
        const val ROUTE_SYNC_MONITOR = "sync_monitor"
        const val ROUTE_BUILDING_LIBRARY = "building_library"
        const val ROUTE_APPS = "apps"
        const val ROUTE_RUNNING = "running"
        const val ROUTE_MEDIA_LIBRARY = "media_library"
        const val ROUTE_MEDIA_DETAIL = "media_item"
        const val ROUTE_MUSIC = "music"
        const val ROUTE_MUSIC_STATS = "music_stats"
        const val ROUTE_AUDIOBOOK = "audiobook"
        const val ROUTE_SEARCH = "search"
        const val ROUTE_SOCIAL = "social"
        const val ROUTE_SOCIAL_EVENT_DETAIL = "social/event"
        const val ROUTE_USER_PROFILE = "social/profile"
        const val ROUTE_MILESTONES = "social/milestones"
        const val ROUTE_DOODLE = "doodle"
        const val ROUTE_POST_EDITOR = "post_editor"
        const val ROUTE_QUAYPASS = "quaypass"
        const val ROUTE_NOW_PLAYING = "now_playing"
    }
}
