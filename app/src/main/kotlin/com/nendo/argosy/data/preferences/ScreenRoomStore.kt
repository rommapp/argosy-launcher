package com.nendo.argosy.data.preferences

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a screen has room for, from the largest UI scale it can draw.
 */
data class ScreenRoom(val largestUiScale: UiScaleStep = UiScaleStep.EXTRA_LARGE) {
    /**
     * False on a tiny screen, one without room for every UI scale. It is the same at every scale.
     */
    val fitsEveryHomeLayout: Boolean get() = largestUiScale == UiScaleStep.entries.last()
}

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
