package com.nendo.argosy.domain.model

/**
 * The kinds of row Home has, in the order it shows them until the player changes it. [REPEATING]
 * kinds have one row per platform, pinned collection or media library.
 */
enum class HomeSectionKind {
    OVERVIEW,
    CONTINUE,
    RECOMMENDATIONS,
    FAVORITES,
    ANDROID,
    STEAM,
    PLATFORM,
    PINNED_REGULAR,
    PINNED_VIRTUAL,
    MEDIA_LIBRARY,
    CONTINUE_WATCHING,
    NEXT_UP;

    companion object {
        /**
         * The fixed rows that precede every repeating row, in order.
         */
        val LEADING: List<HomeSectionKind> = listOf(
            OVERVIEW,
            CONTINUE,
            RECOMMENDATIONS,
            FAVORITES,
            ANDROID,
            STEAM
        )

        /**
         * The kinds that appear once per platform, pinned collection or media library, in the order
         * their runs follow one another.
         */
        val REPEATING: List<HomeSectionKind> = listOf(
            PLATFORM,
            PINNED_REGULAR,
            PINNED_VIRTUAL,
            MEDIA_LIBRARY
        )

        /**
         * The fixed rows that close the surface, in order.
         */
        val TRAILING: List<HomeSectionKind> = listOf(
            CONTINUE_WATCHING,
            NEXT_UP
        )

        /**
         * The kinds that come from a media server, whichever run they sit in. Nothing here stands
         * without a signed-in media account.
         */
        val MEDIA: Set<HomeSectionKind> = setOf(MEDIA_LIBRARY, CONTINUE_WATCHING, NEXT_UP)
    }
}
