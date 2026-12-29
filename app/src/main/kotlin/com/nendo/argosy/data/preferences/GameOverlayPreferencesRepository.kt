package com.nendo.argosy.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.data.model.overlayCornerFromStored
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameOverlayPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val ENABLED = booleanPreferencesKey("builtin_hud_enabled")
        val CORNER = stringPreferencesKey("builtin_hud_corner")
        val SHOW_BATTERY = booleanPreferencesKey("builtin_hud_show_battery")
        val SHOW_CLOCK = booleanPreferencesKey("builtin_hud_show_clock")
        val SHOW_PLAYTIME = booleanPreferencesKey("builtin_hud_show_playtime")
        val SHOW_FPS = booleanPreferencesKey("builtin_hud_show_fps")
        val SHOW_LAST_SAVE = booleanPreferencesKey("builtin_hud_show_last_save")
        val DETAIL = stringPreferencesKey("builtin_hud_detail")
        val STYLE = stringPreferencesKey("builtin_hud_style")
        val DRAGGABLE = booleanPreferencesKey("builtin_hud_draggable")
        val SHOW_CPU_GPU = booleanPreferencesKey("builtin_hud_show_cpu_gpu")
        val SHOW_FRAME_PACING = booleanPreferencesKey("builtin_hud_show_frame_pacing")
        val STATS_FLOATING = booleanPreferencesKey("builtin_hud_stats_floating")
        val STATS_OFFSET_X = floatPreferencesKey("builtin_hud_stats_offset_x")
        val STATS_OFFSET_Y = floatPreferencesKey("builtin_hud_stats_offset_y")
        val PERFORMANCE_CORNER = stringPreferencesKey("builtin_hud_performance_corner")
        val PERFORMANCE_FLOATING = booleanPreferencesKey("builtin_hud_performance_floating")
        val PERFORMANCE_OFFSET_X = floatPreferencesKey("builtin_hud_performance_offset_x")
        val PERFORMANCE_OFFSET_Y = floatPreferencesKey("builtin_hud_performance_offset_y")
        val PLAYERS_CORNER = stringPreferencesKey("builtin_hud_players_corner")
        val PLAYERS_FLOATING = booleanPreferencesKey("builtin_hud_players_floating")
    }

    val layout: Flow<GameOverlayLayout> = dataStore.data
        .map { prefs -> prefs.toLayout() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    suspend fun update(transform: (GameOverlayLayout) -> GameOverlayLayout) {
        dataStore.edit { prefs ->
            val next = transform(prefs.toLayout())
            prefs[Keys.ENABLED] = next.enabled
            prefs[Keys.DETAIL] = next.detail.token
            prefs[Keys.STYLE] = next.style.token
            prefs[Keys.DRAGGABLE] = next.draggable
            prefs[Keys.SHOW_BATTERY] = next.showBattery
            prefs[Keys.SHOW_CLOCK] = next.showClock
            prefs[Keys.SHOW_PLAYTIME] = next.showSessionTime
            prefs[Keys.SHOW_FPS] = next.showFps
            prefs[Keys.SHOW_LAST_SAVE] = next.showLastSave
            prefs[Keys.SHOW_CPU_GPU] = next.showCpuGpu
            prefs[Keys.SHOW_FRAME_PACING] = next.showFramePacing
            prefs[Keys.CORNER] = next.stats.corner.token
            prefs[Keys.STATS_FLOATING] = next.stats.floating
            prefs[Keys.STATS_OFFSET_X] = next.stats.offsetX
            prefs[Keys.STATS_OFFSET_Y] = next.stats.offsetY
            prefs[Keys.PERFORMANCE_CORNER] = next.performance.corner.token
            prefs[Keys.PERFORMANCE_FLOATING] = next.performance.floating
            prefs[Keys.PERFORMANCE_OFFSET_X] = next.performance.offsetX
            prefs[Keys.PERFORMANCE_OFFSET_Y] = next.performance.offsetY
            prefs[Keys.PLAYERS_CORNER] = next.players.corner.token
            prefs[Keys.PLAYERS_FLOATING] = next.players.floating
        }
    }

    private fun Preferences.toLayout(): GameOverlayLayout {
        val defaults = GameOverlayLayout()
        val statsCorner = overlayCornerFromStored(this[Keys.CORNER])
        return GameOverlayLayout(
            enabled = this[Keys.ENABLED] ?: defaults.enabled,
            detail = OverlayDetail.fromToken(this[Keys.DETAIL]),
            style = OverlayStyle.fromToken(this[Keys.STYLE]),
            draggable = this[Keys.DRAGGABLE] ?: defaults.draggable,
            showBattery = this[Keys.SHOW_BATTERY] ?: defaults.showBattery,
            showClock = this[Keys.SHOW_CLOCK] ?: defaults.showClock,
            showSessionTime = this[Keys.SHOW_PLAYTIME] ?: defaults.showSessionTime,
            showFps = this[Keys.SHOW_FPS] ?: defaults.showFps,
            showLastSave = this[Keys.SHOW_LAST_SAVE] ?: defaults.showLastSave,
            showCpuGpu = this[Keys.SHOW_CPU_GPU] ?: defaults.showCpuGpu,
            showFramePacing = this[Keys.SHOW_FRAME_PACING] ?: defaults.showFramePacing,
            stats = OverlayGroupPlacement(
                corner = statsCorner,
                floating = this[Keys.STATS_FLOATING] ?: defaults.stats.floating,
                offsetX = this[Keys.STATS_OFFSET_X] ?: 0f,
                offsetY = this[Keys.STATS_OFFSET_Y] ?: 0f
            ),
            performance = OverlayGroupPlacement(
                corner = this[Keys.PERFORMANCE_CORNER]?.let(::overlayCornerFromStored) ?: defaults.performance.corner,
                floating = this[Keys.PERFORMANCE_FLOATING] ?: defaults.performance.floating,
                offsetX = this[Keys.PERFORMANCE_OFFSET_X] ?: 0f,
                offsetY = this[Keys.PERFORMANCE_OFFSET_Y] ?: 0f
            ),
            players = OverlayGroupPlacement(
                corner = overlayCornerFromStored(this[Keys.PLAYERS_CORNER]),
                floating = this[Keys.PLAYERS_FLOATING] ?: defaults.players.floating
            )
        )
    }
}
