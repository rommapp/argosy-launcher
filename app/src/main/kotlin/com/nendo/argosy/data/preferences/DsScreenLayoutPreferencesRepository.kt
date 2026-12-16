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

enum class DsScreenLayout(val token: String) {
    TOP_BOTTOM("top_bottom"),
    BOTTOM_TOP("bottom_top"),
    SIDE_BY_SIDE("side_by_side"),
    SIDE_BY_SIDE_SWAPPED("side_by_side_swapped"),
    TOP_ONLY("top_only"),
    BOTTOM_ONLY("bottom_only"),
    HYBRID_TOP("hybrid_top"),
    HYBRID_BOTTOM("hybrid_bottom");

    companion object {
        fun fromToken(token: String?): DsScreenLayout? = entries.firstOrNull { it.token == token }
    }
}

fun DsScreenLayout.step(direction: Int = 1): DsScreenLayout {
    val layouts = DsScreenLayout.entries
    return layouts[(ordinal + direction).mod(layouts.size)]
}

enum class DsScreenOrientation { UPRIGHT, SIDEWAYS }

data class DsScreenLayouts(
    val upright: DsScreenLayout = DsScreenLayout.TOP_BOTTOM,
    val sideways: DsScreenLayout = DsScreenLayout.SIDE_BY_SIDE
) {
    fun layoutFor(orientation: DsScreenOrientation): DsScreenLayout = when (orientation) {
        DsScreenOrientation.UPRIGHT -> upright
        DsScreenOrientation.SIDEWAYS -> sideways
    }

    fun with(orientation: DsScreenOrientation, layout: DsScreenLayout): DsScreenLayouts = when (orientation) {
        DsScreenOrientation.UPRIGHT -> copy(upright = layout)
        DsScreenOrientation.SIDEWAYS -> copy(sideways = layout)
    }
}

@Singleton
class DsScreenLayoutPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val UPRIGHT = stringPreferencesKey("ds_screen_layout_upright")
        val SIDEWAYS = stringPreferencesKey("ds_screen_layout_sideways")
    }

    private val defaults = DsScreenLayouts()

    val layouts: Flow<DsScreenLayouts> = dataStore.data
        .map { prefs ->
            DsScreenLayouts(
                upright = DsScreenLayout.fromToken(prefs[Keys.UPRIGHT]) ?: defaults.upright,
                sideways = DsScreenLayout.fromToken(prefs[Keys.SIDEWAYS]) ?: defaults.sideways
            )
        }
        .distinctUntilChanged()

    suspend fun setLayout(orientation: DsScreenOrientation, layout: DsScreenLayout) {
        val key = when (orientation) {
            DsScreenOrientation.UPRIGHT -> Keys.UPRIGHT
            DsScreenOrientation.SIDEWAYS -> Keys.SIDEWAYS
        }
        dataStore.edit { it[key] = layout.token }
    }
}
