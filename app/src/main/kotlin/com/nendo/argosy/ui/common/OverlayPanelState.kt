package com.nendo.argosy.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The displays with a quick menu, quick settings panel or Resume overlay open on them, for this
 * process. Each place that opens one claims its display under an owner of its own and releases
 * that owner when it closes; every notice host waits while its own display is in [openDisplays].
 * Displays showing the game overlay's settings page are claimed the same way, in a set of their
 * own.
 */
object OverlayPanelState {
    private val lock = Any()
    private val claims = MutableStateFlow<Map<Any, Int>>(emptyMap())
    private val _openDisplays = MutableStateFlow<Set<Int>>(emptySet())
    val openDisplays: StateFlow<Set<Int>> = _openDisplays.asStateFlow()

    fun open(owner: Any, displayId: Int) {
        synchronized(lock) {
            claims.value = claims.value + (owner to displayId)
            _openDisplays.value = claims.value.values.toSet()
        }
    }

    fun close(owner: Any) {
        synchronized(lock) {
            if (owner !in claims.value) return
            claims.value = claims.value - owner
            _openDisplays.value = claims.value.values.toSet()
        }
    }

    /**
     * Whether a panel is open on [displayId], emitting the current answer to each new collector.
     */
    fun isOpenOn(displayId: Int): Flow<Boolean> =
        openDisplays.map { displayId in it }.distinctUntilChanged()

    private val editClaims = MutableStateFlow<Map<Any, Int>>(emptyMap())
    private val _editingDisplays = MutableStateFlow<Set<Int>>(emptySet())
    val editingDisplays: StateFlow<Set<Int>> = _editingDisplays.asStateFlow()

    /**
     * Marks [displayId] as showing the game overlay's settings page under [owner], so the game
     * overlay stays drawn there while that page is open.
     */
    fun startEditing(owner: Any, displayId: Int) {
        synchronized(lock) {
            editClaims.value = editClaims.value + (owner to displayId)
            _editingDisplays.value = editClaims.value.values.toSet()
        }
    }

    fun stopEditing(owner: Any) {
        synchronized(lock) {
            if (owner !in editClaims.value) return
            editClaims.value = editClaims.value - owner
            _editingDisplays.value = editClaims.value.values.toSet()
        }
    }

    fun isEditingOn(displayId: Int): Flow<Boolean> =
        editingDisplays.map { displayId in it }.distinctUntilChanged()
}

@Composable
fun overlayEditingHere(): Boolean {
    val displayId = hostDisplayId()
    val editing by OverlayPanelState.editingDisplays.collectAsState()
    return displayId in editing
}

/**
 * Claims this composition's display as showing the game overlay's settings page while [open]
 * holds.
 */
@Composable
fun OverlayEditingEffect(open: Boolean) {
    val displayId = hostDisplayId()
    val owner = remember { Any() }
    DisposableEffect(owner, open, displayId) {
        if (open) OverlayPanelState.startEditing(owner, displayId)
        onDispose { OverlayPanelState.stopEditing(owner) }
    }
}

/**
 * Claims this composition's display in [OverlayPanelState] while [open] holds and the host is
 * started.
 */
@Composable
fun OverlayPanelEffect(open: Boolean) {
    val displayId = hostDisplayId()
    val started = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
        .isAtLeast(Lifecycle.State.STARTED)
    val owner = remember { Any() }
    val claiming = open && started
    DisposableEffect(owner, claiming, displayId) {
        if (claiming) OverlayPanelState.open(owner, displayId)
        onDispose { OverlayPanelState.close(owner) }
    }
}

/**
 * Whether a panel is open on this composition's display.
 */
@Composable
fun overlayPanelOpenHere(): Boolean {
    val displayId = hostDisplayId()
    val open by OverlayPanelState.openDisplays.collectAsState()
    return displayId in open
}

@Composable
private fun hostDisplayId(): Int = ContextCompat.getDisplayOrDefault(LocalContext.current).displayId
