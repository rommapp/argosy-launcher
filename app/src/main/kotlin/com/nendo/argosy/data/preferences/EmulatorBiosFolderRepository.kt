package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "EmulatorBiosFolderRepository"

/**
 * The BIOS folder the player chose for an emulator, keyed by canonical emulator id. An emulator
 * with no entry uses the folder its own settings or the BIOS registry name.
 */
@Singleton
class EmulatorBiosFolderRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val FOLDERS = stringPreferencesKey("emulator_bios_folders")
    }

    val folders: Flow<Map<String, String>> = dataStore.data
        .map { prefs -> parse(prefs[Keys.FOLDERS]) }
        .distinctUntilChanged()

    suspend fun setFolder(emulatorId: String, path: String?) {
        dataStore.edit { prefs ->
            val current = parse(prefs[Keys.FOLDERS]).toMutableMap()
            if (path.isNullOrBlank()) current.remove(emulatorId) else current[emulatorId] = path
            if (current.isEmpty()) {
                prefs.remove(Keys.FOLDERS)
            } else {
                prefs[Keys.FOLDERS] = JSONObject().apply { current.forEach { (id, folder) -> put(id, folder) } }.toString()
            }
        }
    }

    private fun parse(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            json.keys().asSequence()
                .mapNotNull { id -> json.optString(id).takeIf { it.isNotBlank() }?.let { id to it } }
                .toMap()
        } catch (e: JSONException) {
            Logger.warn(TAG, "Unreadable emulator BIOS folders, ignoring them: ${e.message}")
            emptyMap()
        }
    }
}
