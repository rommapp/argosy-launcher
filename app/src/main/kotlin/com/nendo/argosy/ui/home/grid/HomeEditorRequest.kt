package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.ui.components.EditorLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A request from outside Home, such as the drawer or Settings, to open the custom grid's edit mode at
 * a level. It waits in [pending] until Home takes it with [consume], which hands it out once.
 */
@Singleton
class HomeEditorRequest @Inject constructor() {
    private val _pending = MutableStateFlow<EditorLevel?>(null)
    val pending: StateFlow<EditorLevel?> = _pending.asStateFlow()

    fun request(level: EditorLevel) {
        _pending.value = level
    }

    fun consume(): EditorLevel? = _pending.getAndUpdate { null }
}
