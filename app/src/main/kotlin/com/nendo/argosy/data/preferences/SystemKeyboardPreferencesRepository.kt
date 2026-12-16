package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class SystemKeyboardSize { COMFORT, HALF_SCREEN, FULL_SCREEN }

fun SystemKeyboardSize.step(direction: Int = 1): SystemKeyboardSize {
    val sizes = SystemKeyboardSize.entries
    return sizes[(ordinal + direction).mod(sizes.size)]
}

@Singleton
class SystemKeyboardPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val SIZE = stringPreferencesKey("system_keyboard_size")
    }

    val size: Flow<SystemKeyboardSize> = dataStore.data
        .map { prefs ->
            prefs[Keys.SIZE]?.let { token -> SystemKeyboardSize.entries.firstOrNull { it.name == token } }
                ?: SystemKeyboardSize.COMFORT
        }
        .distinctUntilChanged()

    suspend fun setSize(size: SystemKeyboardSize) {
        dataStore.edit { it[Keys.SIZE] = size.name }
    }
}
