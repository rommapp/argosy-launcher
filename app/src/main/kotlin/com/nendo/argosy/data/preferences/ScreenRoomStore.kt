package com.nendo.argosy.data.preferences

import com.nendo.argosy.domain.model.HomeLayoutSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What a screen has room for, from the largest UI scale it can draw and whether it is wider than
 * it is tall.
 */
data class ScreenRoom(
    val largestUiScale: UiScaleStep = UiScaleStep.EXTRA_LARGE,
    val isLandscape: Boolean = true
) {
    /**
     * False on a tiny screen, one without room for every UI scale. It is the same at every scale.
     */
    val fitsEveryHomeLayout: Boolean get() = largestUiScale == UiScaleStep.entries.last()

    fun fit(settings: HomeLayoutSettings): HomeLayoutSettings = settings.onScreen(fitsEveryHomeLayout, isLandscape)
}

/**
 * The room on the screen that draws Home and its settings. Two screens report for a moment while
 * Home moves between them, and the room is the newest report from a screen still drawing it.
 */
@Singleton
class ScreenRoomStore @Inject constructor() {
    private val reports = LinkedHashMap<Any, ScreenRoom>()
    private val _room = MutableStateFlow(ScreenRoom())
    val room: StateFlow<ScreenRoom> = _room.asStateFlow()

    @Synchronized
    fun report(reporter: Any, room: ScreenRoom) {
        reports.remove(reporter)
        reports[reporter] = room
        _room.value = room
    }

    @Synchronized
    fun withdraw(reporter: Any) {
        reports.remove(reporter)
        reports.values.lastOrNull()?.let { _room.value = it }
    }
}
