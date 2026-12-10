package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class FooterEntry(
    val hints: List<FooterHintItem>,
    val onHintClick: ((InputButton) -> Unit)?,
    val trailingContent: (@Composable () -> Unit)? = null,
    val leadingContent: (@Composable () -> Unit)? = null,
    val forced: Boolean = false
)

/**
 * The hint stack behind a surface's corner clusters; the most recently registered entry wins.
 */
class FooterHostController {
    private var nextId = 0L
    private val stack = mutableStateListOf<Pair<Long, FooterEntry>>()

    internal fun allocateId(): Long = nextId++

    internal fun set(id: Long, entry: FooterEntry) {
        val index = stack.indexOfFirst { it.first == id }
        if (index >= 0) stack[index] = id to entry else stack.add(id to entry)
    }

    internal fun remove(id: Long) {
        stack.removeAll { it.first == id }
    }

    val top: FooterEntry? get() = stack.lastOrNull()?.second

    /**
     * Whether the top entry puts anything in a bottom corner.
     */
    val showsClusters: Boolean
        get() = top?.let { entry ->
            entry.leadingContent != null ||
                entry.trailingContent != null ||
                entry.hints.any { !isNeverHinted(it.button, entry.forced) }
        } == true

    private val tappableHints = mutableMapOf<Any, LayoutCoordinates>()

    internal fun trackTappableHint(key: Any, coordinates: LayoutCoordinates) {
        tappableHints[key] = coordinates
    }

    internal fun untrackTappableHint(key: Any) {
        tappableHints.remove(key)
    }

    fun hasTappableHintAt(windowPosition: Offset): Boolean =
        tappableHints.values.any { coordinates ->
            coordinates.isAttached && coordinates.boundsInWindow().contains(windowPosition)
        }
}

val LocalFooterHost = staticCompositionLocalOf { FooterHostController() }
internal val LocalFooterHintTracker = staticCompositionLocalOf<FooterHostController?> { null }

/**
 * Bottom space held by an always-visible floating nav bar.
 */
val LocalNavBarClearance = compositionLocalOf { 0.dp }

/**
 * Bottom space an auto-hiding floating nav bar covers when it rises over content without holding
 * space. The settings section shell pads its list end and its focus band by it.
 */
val LocalNavBarOverlayInset = compositionLocalOf { 0.dp }

/**
 * Registers gamepad hints with the surface's corner clusters for the lifetime of the calling
 * composable. [forced] marks a mode that gives confirm, back or the d-pad a meaning other than
 * their plain one, so their hints are drawn too.
 */
@Composable
fun FooterHints(
    hints: List<Pair<InputButton, String>>,
    onHintClick: ((InputButton) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    forced: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null
) {
    FooterHintsWithState(
        hints = remember(hints) { hints.map { FooterHintItem(it.first, it.second) } },
        onHintClick = onHintClick,
        trailingContent = trailingContent,
        forced = forced,
        leadingContent = leadingContent
    )
}

@Composable
fun FooterHintsWithState(
    hints: List<FooterHintItem>,
    onHintClick: ((InputButton) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    forced: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val controller = LocalFooterHost.current
    val id = remember(controller) { controller.allocateId() }
    val entry = FooterEntry(hints, onHintClick, trailingContent, leadingContent, forced)
    SideEffect { controller.set(id, entry) }
    DisposableEffect(controller, id) {
        onDispose { controller.remove(id) }
    }
}

/**
 * Draws the corner clusters for the top of [controller]'s stack over the content; composed once
 * per surface and aligned to its bottom edge.
 */
@Composable
fun FooterHost(
    controller: FooterHostController,
    modifier: Modifier = Modifier
) {
    val entry = controller.top ?: return
    CompositionLocalProvider(LocalFooterHintTracker provides controller) {
        HintClusterRowWithState(
            hints = entry.hints,
            modifier = modifier,
            onHintClick = entry.onHintClick,
            leadingContent = entry.leadingContent,
            trailingContent = entry.trailingContent,
            remapped = entry.forced
        )
    }
}

@Composable
fun withNavBarClearance(bottom: Dp): Dp = bottom + LocalNavBarClearance.current

@Composable
fun NavBarClearanceSpacer() {
    Spacer(Modifier.height(LocalNavBarClearance.current))
}
