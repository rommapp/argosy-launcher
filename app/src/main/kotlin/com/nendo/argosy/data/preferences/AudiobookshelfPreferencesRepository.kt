package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The login of one account. [refresh] is null on servers older than 2.26, whose token never expires.
 */
@JsonClass(generateAdapter = true)
data class AudiobookshelfTokens(val access: String, val refresh: String? = null) {
    override fun toString(): String = "AudiobookshelfTokens"
}

@Singleton
class AudiobookshelfPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    moshi: Moshi
) {
    private object Keys {
        val SERVER_TOKENS = stringPreferencesKey("audiobookshelf_server_tokens")
        val DEVICE_ID = stringPreferencesKey("audiobookshelf_device_id")
    }

    private val tokensAdapter = moshi.adapter<Map<String, AudiobookshelfTokens>>(
        Types.newParameterizedType(Map::class.java, String::class.java, AudiobookshelfTokens::class.java)
    )

    val tokens: Flow<Map<String, AudiobookshelfTokens>> =
        dataStore.data.map { it[Keys.SERVER_TOKENS] }.distinctUntilChanged().map(::parseTokens)

    suspend fun setTokens(serverId: String, tokens: AudiobookshelfTokens) {
        dataStore.edit { prefs -> prefs.changeTokens { it + (serverId to tokens) } }
    }

    /**
     * Swaps [refused] for [renewed]. A server signed out or signed in again in the meantime keeps
     * what it has.
     */
    suspend fun renewTokens(serverId: String, refused: AudiobookshelfTokens, renewed: AudiobookshelfTokens) {
        dataStore.edit { prefs ->
            prefs.changeTokens { if (it[serverId] == refused) it + (serverId to renewed) else it }
        }
    }

    suspend fun removeTokens(serverId: String) {
        dataStore.edit { prefs -> prefs.changeTokens { it - serverId } }
    }

    /**
     * Removes [refused] and returns true, or returns false when the server has other tokens by now.
     */
    suspend fun removeRefusedTokens(serverId: String, refused: AudiobookshelfTokens): Boolean {
        var isRemoved = false
        dataStore.edit { prefs ->
            isRemoved = parseTokens(prefs[Keys.SERVER_TOKENS])[serverId] == refused
            if (isRemoved) prefs.changeTokens { it - serverId }
        }
        return isRemoved
    }

    /**
     * The id this device gives every Audiobookshelf server, made on first use.
     */
    suspend fun deviceId(): String {
        dataStore.data.first()[Keys.DEVICE_ID]?.let { return it }
        val made = UUID.randomUUID().toString()
        return dataStore.edit { prefs -> if (prefs[Keys.DEVICE_ID] == null) prefs[Keys.DEVICE_ID] = made }[Keys.DEVICE_ID]
            ?: made
    }

    private fun MutablePreferences.changeTokens(
        change: (Map<String, AudiobookshelfTokens>) -> Map<String, AudiobookshelfTokens>
    ) {
        val stored = parseTokens(this[Keys.SERVER_TOKENS])
        val changed = change(stored)
        when {
            changed == stored -> Unit
            changed.isEmpty() -> remove(Keys.SERVER_TOKENS)
            else -> this[Keys.SERVER_TOKENS] = tokensAdapter.toJson(changed)
        }
    }

    private fun parseTokens(json: String?): Map<String, AudiobookshelfTokens> = try {
        json?.let(tokensAdapter::fromJson).orEmpty()
    } catch (_: JsonDataException) {
        emptyMap()
    } catch (_: IOException) {
        emptyMap()
    }
}
