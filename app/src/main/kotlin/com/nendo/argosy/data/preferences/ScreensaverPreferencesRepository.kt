package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.domain.model.ScreensaverGames
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.domain.model.ScreensaverStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScreensaverPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val START_AFTER = intPreferencesKey("screensaver_start_after_minutes")
        val SLEEP_AFTER = intPreferencesKey("screensaver_sleep_after_minutes")
        val STYLE = stringPreferencesKey("screensaver_style")
        val SECONDS_PER_GAME = intPreferencesKey("screensaver_seconds_per_game")
        val GAMES = stringPreferencesKey("screensaver_games")
        val PLATFORMS = stringPreferencesKey("screensaver_platforms")
        val COLLECTION = longPreferencesKey("screensaver_collection")
        val SHOWS_TITLE = booleanPreferencesKey("screensaver_shows_title")
        val SHOWS_CLOCK = booleanPreferencesKey("screensaver_shows_clock")
    }

    val settings: Flow<ScreensaverSettings> = dataStore.data.map(::read).distinctUntilChanged()

    suspend fun update(change: (ScreensaverSettings) -> ScreensaverSettings) {
        dataStore.edit { prefs ->
            val next = change(read(prefs))
            prefs[Keys.START_AFTER] = next.startAfterMinutes
            prefs[Keys.SLEEP_AFTER] = next.sleepAfterMinutes
            prefs[Keys.STYLE] = next.style.name
            prefs[Keys.SECONDS_PER_GAME] = next.secondsPerGame
            prefs[Keys.GAMES] = next.games.name
            prefs[Keys.PLATFORMS] = next.platformSlugs.joinToString(SEPARATOR)
            prefs[Keys.SHOWS_TITLE] = next.showsTitle
            prefs[Keys.SHOWS_CLOCK] = next.showsClock
            next.collectionId?.let { prefs[Keys.COLLECTION] = it } ?: prefs.remove(Keys.COLLECTION)
        }
    }

    private fun read(prefs: Preferences): ScreensaverSettings {
        val base = ScreensaverSettings()
        return ScreensaverSettings(
            startAfterMinutes = prefs[Keys.START_AFTER]?.takeIf { it in ScreensaverSettings.START_AFTER } ?: base.startAfterMinutes,
            sleepAfterMinutes = prefs[Keys.SLEEP_AFTER]?.takeIf { it in ScreensaverSettings.SLEEP_AFTER } ?: base.sleepAfterMinutes,
            style = ScreensaverStyle.entries.firstOrNull { it.name == prefs[Keys.STYLE] } ?: base.style,
            secondsPerGame = prefs[Keys.SECONDS_PER_GAME]?.takeIf { it in ScreensaverSettings.SECONDS_PER_GAME } ?: base.secondsPerGame,
            games = ScreensaverGames.entries.firstOrNull { it.name == prefs[Keys.GAMES] } ?: base.games,
            platformSlugs = prefs[Keys.PLATFORMS].orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }.toSet(),
            collectionId = prefs[Keys.COLLECTION],
            showsTitle = prefs[Keys.SHOWS_TITLE] ?: base.showsTitle,
            showsClock = prefs[Keys.SHOWS_CLOCK] ?: base.showsClock
        )
    }

    private companion object {
        const val SEPARATOR = ","
    }
}
