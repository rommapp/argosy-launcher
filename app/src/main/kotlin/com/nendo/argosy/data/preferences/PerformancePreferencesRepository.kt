package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PerformancePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val PERFORMANCE_MODE = stringPreferencesKey("performance_saved_mode")
        val PERFORMANCE_TUNING = booleanPreferencesKey("performance_tuning")
        val TUNING_APPLIED = booleanPreferencesKey("performance_tuning_applied")
        val RESTORE_MODE = stringPreferencesKey("performance_tuning_restore_mode")
        val RESTORE_FAN_MODE = intPreferencesKey("performance_tuning_restore_fan_mode")
        val RESTORE_FAN_DUTY = intPreferencesKey("performance_tuning_restore_fan_duty")
        val RESTORE_REFRESH_HZ = intPreferencesKey("performance_tuning_restore_refresh_hz")
    }

    suspend fun getPerformanceMode(): String? = dataStore.data.first()[Keys.PERFORMANCE_MODE]

    suspend fun setPerformanceMode(token: String) {
        dataStore.edit { it[Keys.PERFORMANCE_MODE] = token }
    }

    val performanceTuning: Flow<Boolean> = dataStore.data.map { it[Keys.PERFORMANCE_TUNING] ?: false }

    suspend fun setPerformanceTuning(enabled: Boolean) {
        dataStore.edit { it[Keys.PERFORMANCE_TUNING] = enabled }
    }

    /**
     * The device state a profile replaced, present from the moment a profile is applied until it
     * is restored, so a process that dies mid-session can still restore it.
     */
    suspend fun getTuningRestorePoint(): TuningRestorePoint? {
        val prefs = dataStore.data.first()
        if (prefs[Keys.TUNING_APPLIED] != true) return null
        return TuningRestorePoint(
            performanceMode = prefs[Keys.RESTORE_MODE],
            fanMode = prefs[Keys.RESTORE_FAN_MODE],
            fanDuty = prefs[Keys.RESTORE_FAN_DUTY],
            refreshRateHz = prefs[Keys.RESTORE_REFRESH_HZ]
        )
    }

    suspend fun setTuningRestorePoint(point: TuningRestorePoint?) {
        dataStore.edit { prefs ->
            prefs.remove(Keys.RESTORE_MODE)
            prefs.remove(Keys.RESTORE_FAN_MODE)
            prefs.remove(Keys.RESTORE_FAN_DUTY)
            prefs.remove(Keys.RESTORE_REFRESH_HZ)
            if (point == null) {
                prefs.remove(Keys.TUNING_APPLIED)
                return@edit
            }
            prefs[Keys.TUNING_APPLIED] = true
            point.performanceMode?.let { prefs[Keys.RESTORE_MODE] = it }
            point.fanMode?.let { prefs[Keys.RESTORE_FAN_MODE] = it }
            point.fanDuty?.let { prefs[Keys.RESTORE_FAN_DUTY] = it }
            point.refreshRateHz?.let { prefs[Keys.RESTORE_REFRESH_HZ] = it }
        }
    }
}

data class TuningRestorePoint(
    val performanceMode: String?,
    val fanMode: Int?,
    val fanDuty: Int?,
    val refreshRateHz: Int?
)
