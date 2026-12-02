package com.nendo.argosy.data.launcher

import android.content.Intent

/**
 * Launches through DroidDeck's FrontEndActivity, which DroidDeck never disables. `.MainActivity`
 * is a launcher-icon alias DroidDeck turns off when the user picks the other icon, so it is never
 * a launch target. `app_id` always travels as a String.
 */
object DroidDeckLauncher : SteamLauncher {
    override val packageName = "com.droiddeck.launcher"
    override val displayName = "DroidDeck"

    const val LAUNCH_ACTIVITY = "com.droiddeck.launcher.FrontEndActivity"
    const val LAUNCH_ACTION = "com.droiddeck.launcher.LAUNCH_GAME"
    const val EXTRA_APP_ID = "app_id"
    const val EXTRA_GAME_SOURCE = "game_source"
    const val STEAM_SOURCE = "STEAM"

    override fun createLaunchIntent(steamAppId: Long): Intent =
        createSourcedLaunchIntent(steamAppId.toString(), STEAM_SOURCE)

    /**
     * [storeId] is DroidDeck's unsigned 64-bit id held in a Long's two's complement bits, as
     * [FrontendSyncMarkers.parseUnsignedId] stores it.
     */
    fun createStoreLaunchIntent(storeId: Long, store: StorePlatform): Intent =
        createSourcedLaunchIntent(storeId.toULong().toString(), store.launchSource)

    private fun createSourcedLaunchIntent(appId: String, gameSource: String): Intent = Intent().apply {
        setClassName(packageName, LAUNCH_ACTIVITY)
        action = LAUNCH_ACTION
        putExtra(EXTRA_APP_ID, appId)
        putExtra(EXTRA_GAME_SOURCE, gameSource)
    }
}
