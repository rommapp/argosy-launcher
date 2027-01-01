package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AudiobookshelfPreferences(
    val serverUrl: String? = null,
    val username: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null
) {
    val isSignedIn: Boolean
        get() = !serverUrl.isNullOrBlank() && !accessToken.isNullOrBlank()

    override fun toString(): String = "AudiobookshelfPreferences(isSignedIn=$isSignedIn)"
}

@Singleton
class AudiobookshelfPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("audiobookshelf_server_url")
        val USERNAME = stringPreferencesKey("audiobookshelf_username")
        val ACCESS_TOKEN = stringPreferencesKey("audiobookshelf_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("audiobookshelf_refresh_token")
    }

    val preferences: Flow<AudiobookshelfPreferences> = dataStore.data.map { prefs ->
        AudiobookshelfPreferences(
            serverUrl = prefs[Keys.SERVER_URL],
            username = prefs[Keys.USERNAME],
            accessToken = prefs[Keys.ACCESS_TOKEN],
            refreshToken = prefs[Keys.REFRESH_TOKEN]
        )
    }

    /**
     * Stores [url]. An account signed in to another address is signed out in the same write.
     */
    suspend fun setServerUrl(url: String) {
        dataStore.edit { prefs ->
            if (prefs[Keys.SERVER_URL] == url) return@edit
            prefs[Keys.SERVER_URL] = url
            prefs.removeAccount()
        }
    }

    suspend fun setAccount(username: String, accessToken: String, refreshToken: String?) {
        dataStore.edit { prefs ->
            prefs[Keys.USERNAME] = username
            prefs[Keys.ACCESS_TOKEN] = accessToken
            if (refreshToken == null) prefs.remove(Keys.REFRESH_TOKEN) else prefs[Keys.REFRESH_TOKEN] = refreshToken
        }
    }

    suspend fun clearAccount() {
        dataStore.edit { it.removeAccount() }
    }

    private fun MutablePreferences.removeAccount() {
        remove(Keys.USERNAME)
        remove(Keys.ACCESS_TOKEN)
        remove(Keys.REFRESH_TOKEN)
    }
}
