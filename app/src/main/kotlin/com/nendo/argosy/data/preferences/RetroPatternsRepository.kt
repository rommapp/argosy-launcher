package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.domain.model.retroPatternsFromJson
import com.nendo.argosy.domain.model.retroPatternsToJson
import com.nendo.argosy.domain.model.with
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The patterns the player drew for the 16-bit look, and what each one is for.
 */
@Singleton
class RetroPatternsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val PATTERNS = stringPreferencesKey("retro_patterns")
        val USES_READY_MADE = booleanPreferencesKey("retro_ready_made_patterns")
    }

    /**
     * Whether a game without a pattern of the player's gets the ready-made one for its franchise.
     */
    val usesReadyMade: Flow<Boolean> = dataStore.data.map { it[Keys.USES_READY_MADE] ?: true }.distinctUntilChanged()

    suspend fun setUsesReadyMade(isOn: Boolean) {
        dataStore.edit { it[Keys.USES_READY_MADE] = isOn }
    }

    val patterns: Flow<List<RetroPattern>> = dataStore.data
        .map { it[Keys.PATTERNS] }
        .distinctUntilChanged()
        .map(::retroPatternsFromJson)

    suspend fun save(pattern: RetroPattern) = change { it.with(pattern) }

    suspend fun delete(id: String) = change { patterns -> patterns.filterNot { it.id == id } }

    private suspend fun change(change: (List<RetroPattern>) -> List<RetroPattern>) {
        dataStore.edit { it[Keys.PATTERNS] = retroPatternsToJson(change(retroPatternsFromJson(it[Keys.PATTERNS]))) }
    }
}
