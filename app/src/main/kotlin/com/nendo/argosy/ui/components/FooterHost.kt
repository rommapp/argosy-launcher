package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen

private val Cluster = ComponentDefaults.HintCluster

data class FooterEntry(
    val hints: List<FooterHintItem>,
    val onHintClick: ((InputButton) -> Unit)?,
    val trailingContent: (@Composable () -> Unit)? = null,
    val leadingContent: (@Composable () -> Unit)? = null,
    val forced: Boolean = false
)

data class MomentaryAction(val hint: FooterHintItem, val onHold: () -> Unit)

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

    /**
     * What a held button does for the moment, whatever screen is open.
     */
    var momentary: MomentaryAction? by mutableStateOf(null)
        internal set

    val top: FooterEntry?
        get() {
            val entry = stack.lastOrNull()?.second
            val extra = momentary ?: return entry
            val base = entry ?: FooterEntry(emptyList(), onHintClick = null)
            return base.copy(
                hints = base.hints.filterNot { it.button == extra.hint.button } + extra.hint,
                onHintClick = { button -> if (button == extra.hint.button) extra.onHold() else base.onHintClick?.invoke(button) }
            )
        }

    /**
     * Whether the top entry puts anything in a bottom corner.
     */
    val showsClusters: Boolean
        get() = top?.let { entry ->
            entry.leadingContent != null ||
                entry.trailingContent != null ||
                entry.hints.any { !isNeverHinted(it.button, entry.forced) }
        } == true

    /**
     * The dock centred on the bottom edge the clusters share, or null where there is none. Its
     * height counts from the edge.
     */
    var dock: DpSize? by mutableStateOf(null)
        internal set

    internal var rowWidth: Dp by mutableStateOf(0.dp)
    internal var widestCluster: Dp by mutableStateOf(0.dp)

    /**
     * How far above the bottom edge the clusters sit.
     */
    val lift: Dp get() = hintClusterLift(rowWidth, widestCluster, dock)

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

internal fun hintClusterLift(rowWidth: Dp, widestCluster: Dp, dock: DpSize?): Dp {
    if (dock == null || rowWidth <= 0.dp || widestCluster <= 0.dp) return 0.dp
    val besideDock = (rowWidth - dock.width) / 2
    val needed = widestCluster + Cluster.edgeMargin.dp + Cluster.hintGap.dp
    return if (needed > besideDock) dock.height else 0.dp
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
 * Adds a hint for holding [button] beside the open screen's own, for as long as [onHold] is there.
 */
@Composable
fun MomentaryHint(button: InputButton, label: String, onHold: (() -> Unit)?) {
    val controller = LocalFooterHost.current
    val isOffered = onHold != null
    val hold = rememberUpdatedState(onHold)
    DisposableEffect(controller, button, label, isOffered) {
        val action = MomentaryAction(FooterHintItem(button, label)) { hold.value?.invoke() }.takeIf { isOffered }
        if (action != null) controller.momentary = action
        onDispose { if (action != null && controller.momentary === action) controller.momentary = null }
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
    val density = LocalDensity.current
    CompositionLocalProvider(LocalFooterHintTracker provides controller) {
        HintClusterRowWithState(
            hints = entry.hints,
            modifier = modifier
                .onSizeChanged { controller.rowWidth = with(density) { it.width.toDp() } }
                .padding(bottom = controller.lift),
            onHintClick = entry.onHintClick,
            leadingContent = entry.leadingContent,
            trailingContent = entry.trailingContent,
            remapped = entry.forced,
            onWidestCluster = { controller.widestCluster = it }
        )
    }
}

/**
 * The bottom space content keeps clear of the corner hints on a short screen, and none on a taller
 * one or while no hint shows.
 */
@Composable
fun shortScreenHintClearance(): Dp = if (isShortScreen() && LocalFooterHost.current.showsClusters) {
    (Cluster.edgeMargin + Cluster.pillHeight + Cluster.hintGap).dp
} else {
    0.dp
}

@Composable
fun withNavBarClearance(bottom: Dp): Dp = bottom + LocalNavBarClearance.current

@Composable
fun NavBarClearanceSpacer() {
    Spacer(Modifier.height(LocalNavBarClearance.current))
}
