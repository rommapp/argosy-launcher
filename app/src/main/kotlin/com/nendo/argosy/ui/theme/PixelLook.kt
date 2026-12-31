package com.nendo.argosy.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.ScreenRoomStore
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the whole app draws in the 16-bit look. It is one value for the process, readable outside
 * composition, and a composable that reads it is drawn again when it changes.
 */
object PixelLook {
    var isOn: Boolean by mutableStateOf(false)
        internal set
}

/**
 * Whether [layout] brings the 16-bit look on a screen with [room].
 */
fun wearsPixelLook(layout: HomeLayoutSettings, room: ScreenRoom): Boolean =
    room.fit(layout).selected == HomeLayoutKind.RETRO

/**
 * Keeps [PixelLook] in step with the chosen Home layout.
 */
@Singleton
class PixelLookWatcher @Inject constructor(
    private val displayPreferences: DisplayPreferencesRepository,
    private val screenRoom: ScreenRoomStore
) {
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(displayPreferences.preferences, screenRoom.room) { display, room ->
                wearsPixelLook(display.homeLayout, room)
            }.distinctUntilChanged().collect { PixelLook.isOn = it }
        }
    }
}
