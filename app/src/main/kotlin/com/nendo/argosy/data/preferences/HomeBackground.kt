package com.nendo.argosy.data.preferences

/**
 * What the Carousel and Auto Grid layouts of Home draw on top of the backdrop. [storedMode] is the
 * value of the `home_background_mode` key. [usesGameArt] is the value of `use_game_background`,
 * null when the choice leaves that key alone.
 */
enum class HomeBackground(val storedMode: String, val usesGameArt: Boolean?) {
    BACKDROP("BACKDROP", null),
    GAME_ART("GAME_ART", true),
    CUSTOM_IMAGE("GAME_ART", false);

    companion object {
        private const val LEGACY_PATTERN = "PATTERN"

        /**
         * The choice two stored values stand for. The older mode `PATTERN` hid the art only while
         * the Theme backdrop was on, so it reads as an art choice when [backdropEnabled] is false.
         */
        fun fromStored(mode: String?, usesGameArt: Boolean?, backdropEnabled: Boolean): HomeBackground = when {
            mode == BACKDROP.storedMode -> BACKDROP
            mode == LEGACY_PATTERN && backdropEnabled -> BACKDROP
            usesGameArt == false -> CUSTOM_IMAGE
            else -> GAME_ART
        }
    }
}
