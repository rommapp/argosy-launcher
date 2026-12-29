package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CardArtRepository"
private const val JSON_PATH = "path"
private const val JSON_SHOW_NAME = "showName"

/**
 * The player's own picture on a card, at [path] on this device. The card's name and count stay off
 * it unless [showName].
 */
data class CardArt(val path: String, val showName: Boolean = false)

/**
 * The pictures players put on the cards of Home's Overview and of the Library. A platform's card
 * has the same picture in both.
 */
@Singleton
class CardArtRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val CARD_ART = stringPreferencesKey("section_card_art")
    }

    val arts: Flow<Map<HomeSectionKey, CardArt>> = dataStore.data
        .map { prefs -> parse(prefs[Keys.CARD_ART]) }
        .distinctUntilChanged()

    /**
     * Changes the picture of [key]'s card. A null result takes it off.
     */
    suspend fun update(key: HomeSectionKey, change: (CardArt?) -> CardArt?) {
        dataStore.edit { prefs ->
            val current = parse(prefs[Keys.CARD_ART])
            val art = change(current[key])
            val next = if (art == null) current - key else current + (key to art)
            if (next.isEmpty()) prefs.remove(Keys.CARD_ART) else prefs[Keys.CARD_ART] = encode(next)
        }
    }

    private fun encode(arts: Map<HomeSectionKey, CardArt>): String = JSONObject().apply {
        arts.forEach { (key, art) ->
            put(key.value, JSONObject().put(JSON_PATH, art.path).put(JSON_SHOW_NAME, art.showName))
        }
    }.toString()

    private fun parse(raw: String?): Map<HomeSectionKey, CardArt> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            json.keys().asSequence().mapNotNull { key ->
                val art = json.optJSONObject(key) ?: return@mapNotNull null
                val path = art.optString(JSON_PATH).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                HomeSectionKey(key) to CardArt(path, art.optBoolean(JSON_SHOW_NAME, false))
            }.toMap()
        } catch (e: JSONException) {
            Logger.warn(TAG, "Unreadable card pictures, ignoring them: ${e.message}")
            emptyMap()
        }
    }
}
