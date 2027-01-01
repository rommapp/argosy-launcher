package com.nendo.argosy.domain.model

import com.nendo.argosy.data.local.entity.GameListItem

private const val MS_PER_MINUTE = 60_000L
private const val RECENT_LIMIT = 30

enum class ScreensaverStyle { FAN_ART, BOX_ART }

enum class ScreensaverGames { ALL, DOWNLOADED, FAVORITES, RECENT }

/**
 * What the player chose for the screensaver. [startAfterMinutes] is [OFF] while it never starts, and
 * [sleepAfterMinutes] is how long it holds the screen on, or [NEVER]. Empty [platformSlugs] stand for
 * every platform.
 */
data class ScreensaverSettings(
    val startAfterMinutes: Int = OFF,
    val sleepAfterMinutes: Int = 10,
    val style: ScreensaverStyle = ScreensaverStyle.FAN_ART,
    val secondsPerGame: Int = 15,
    val games: ScreensaverGames = ScreensaverGames.ALL,
    val platformSlugs: Set<String> = emptySet(),
    val collectionId: Long? = null,
    val showsTitle: Boolean = true,
    val showsClock: Boolean = true
) {
    val isOn: Boolean get() = startAfterMinutes != OFF

    val startAfterMs: Long get() = startAfterMinutes * MS_PER_MINUTE

    /**
     * How long without input the screen stays on for, the wait for the screensaver included.
     */
    val heldForMs: Long get() = startAfterMs + sleepAfterMinutes * MS_PER_MINUTE

    /**
     * Whether the screen stays on for the screensaver after [idleMs] without input.
     */
    fun holdsScreen(idleMs: Long): Boolean = isOn && (sleepAfterMinutes == NEVER || idleMs < heldForMs)

    companion object {
        const val OFF = 0
        const val NEVER = 0
        val START_AFTER: List<Int> = listOf(OFF, 1, 2, 5, 10, 30)
        val SLEEP_AFTER: List<Int> = listOf(5, 10, 30, 60, NEVER)
        val SECONDS_PER_GAME: List<Int> = listOf(10, 15, 30, 60, 300)
    }
}

/**
 * The games [settings] lets the screensaver show. [collection] holds the ids of the chosen collection,
 * or null without one.
 */
fun List<GameListItem>.forScreensaver(settings: ScreensaverSettings, collection: Set<Long>?): List<GameListItem> {
    val allowed = filter { game ->
        !game.isHidden &&
            (settings.platformSlugs.isEmpty() || game.platformSlug in settings.platformSlugs) &&
            (collection == null || game.id in collection)
    }
    return when (settings.games) {
        ScreensaverGames.ALL -> allowed
        ScreensaverGames.DOWNLOADED -> allowed.filter { it.isDownloaded || it.packageName != null }
        ScreensaverGames.FAVORITES -> allowed.filter { it.isFavorite }
        ScreensaverGames.RECENT -> allowed.filter { it.lastPlayed != null }.sortedByDescending { it.lastPlayed }.take(RECENT_LIMIT)
    }
}
