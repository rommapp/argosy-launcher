package com.nendo.argosy.data.model

enum class GameSource {
    LOCAL_ONLY,
    ROMM_REMOTE,
    ROMM_SYNCED,
    STEAM,
    ANDROID_APP,
    GAMENATIVE,
    DROIDDECK;

    /**
     * Whether games of this source are the user's own library. Argosy never moves their files,
     * never rewrites their recorded path, and never deletes their files in a bulk removal; only
     * an explicit delete of the game itself removes them.
     */
    val isUserLibrary: Boolean get() = this == LOCAL_ONLY
}
