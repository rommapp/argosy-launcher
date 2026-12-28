package com.nendo.argosy.data.preferences

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a screen has room for: every Home layout or the grids alone, and UI scale steps up to
 * [largestUiScale].
 */
data class ScreenRoom(
    val fitsEveryHomeLayout: Boolean = true,
    val largestUiScale: UiScaleStep = UiScaleStep.EXTRA_LARGE
)

/**
 * The room on the screen that draws Home and its settings, as that screen last reported it.
 */
@Singleton
class ScreenRoomStore @Inject constructor() {
    private val _room = MutableStateFlow(ScreenRoom())
    val room: StateFlow<ScreenRoom> = _room.asStateFlow()

    fun report(room: ScreenRoom) {
        _room.value = room
    }
}
