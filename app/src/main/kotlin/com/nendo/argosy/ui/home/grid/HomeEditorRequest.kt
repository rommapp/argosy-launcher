package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.EditorLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.mapNotNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A request from outside Home, such as the drawer or Settings, to open the custom grid's edit mode at
 * a level. It waits in [pending] until a Home takes it through [claims], which hands it out once.
 */
@Singleton
class HomeEditorRequest @Inject constructor() {
    private val _pending = MutableStateFlow<EditorLevel?>(null)
    val pending: StateFlow<EditorLevel?> = _pending.asStateFlow()

    fun request(level: EditorLevel) {
        _pending.value = level
    }

    fun consume(): EditorLevel? = _pending.getAndUpdate { null }

    /**
     * The levels one Home takes, each at most once and only while [showing] and [customGrid] both
     * hold. A pending request waits for a Home that meets both.
     */
    fun claims(showing: Flow<Boolean>, customGrid: Flow<Boolean>): Flow<EditorLevel> =
        combine(pending, showing, customGrid) { level, shown, grid -> level != null && shown && grid }
            .distinctUntilChanged()
            .mapNotNull { ready -> if (ready) consume() else null }
}
