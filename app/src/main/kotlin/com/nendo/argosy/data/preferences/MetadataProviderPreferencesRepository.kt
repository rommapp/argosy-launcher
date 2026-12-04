package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class MetadataProviderPreferences(
    val igdbClientId: String? = null,
    val igdbClientSecret: String? = null,
    val hasheousEnabled: Boolean = true,
    val libretroThumbnailsEnabled: Boolean = true
)

@Singleton
class MetadataProviderPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val IGDB_CLIENT_ID = stringPreferencesKey("igdb_client_id")
        val IGDB_CLIENT_SECRET = stringPreferencesKey("igdb_client_secret")
        val HASHEOUS_ENABLED = booleanPreferencesKey("metadata_hasheous_enabled")
        val LIBRETRO_THUMBNAILS_ENABLED = booleanPreferencesKey("metadata_libretro_thumbnails_enabled")
    }

    val preferences: Flow<MetadataProviderPreferences> = dataStore.data.map { prefs ->
        MetadataProviderPreferences(
            igdbClientId = prefs[Keys.IGDB_CLIENT_ID],
            igdbClientSecret = prefs[Keys.IGDB_CLIENT_SECRET],
            hasheousEnabled = prefs[Keys.HASHEOUS_ENABLED] ?: true,
            libretroThumbnailsEnabled = prefs[Keys.LIBRETRO_THUMBNAILS_ENABLED] ?: true
        )
    }

    /**
     * Stores both IGDB credentials, trimmed. A blank or null value removes that key.
     */
    suspend fun setIgdbCredentials(clientId: String?, secret: String?) {
        dataStore.edit { prefs ->
            val id = clientId?.trim()
            val key = secret?.trim()
            if (id.isNullOrEmpty()) prefs.remove(Keys.IGDB_CLIENT_ID) else prefs[Keys.IGDB_CLIENT_ID] = id
            if (key.isNullOrEmpty()) prefs.remove(Keys.IGDB_CLIENT_SECRET) else prefs[Keys.IGDB_CLIENT_SECRET] = key
        }
    }

    suspend fun setHasheousEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HASHEOUS_ENABLED] = enabled }
    }

    suspend fun setLibretroThumbnailsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LIBRETRO_THUMBNAILS_ENABLED] = enabled }
    }
}
