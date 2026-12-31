package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.icons.InputIcons
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.ControllerPosition
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.input.FaceMark
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.positionUnder
import com.nendo.argosy.ui.input.printedMark
import com.nendo.argosy.ui.primitives.InputGlyph
import androidx.compose.ui.graphics.drawscope.inset
import com.nendo.argosy.ui.retro.pixelPlate
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private val Cluster = ComponentDefaults.HintCluster

data class FooterHintItem(
    val button: InputButton,
    val action: String,
    val enabled: Boolean = true
)

enum class InputButton {
    A, B, X, Y,
    DPAD, DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, DPAD_HORIZONTAL, DPAD_VERTICAL,
    LB, RB, LT, RT,
    RIGHT_STICK_VERTICAL, LEFT_STICK_CLICK, RIGHT_STICK_CLICK,
    START, SELECT,
    SYSTEM_BACK
}

enum class HintSide { LEFT, RIGHT }

data class HintClusters<T>(val left: List<T>, val right: List<T>) {
    val isEmpty: Boolean get() = left.isEmpty() && right.isEmpty()
}

/**
 * The single icon-side resolution of swaps, pad lettering and the player's icon style. Call this;
 * never copy the mapping and never encode a swap by choosing a different InputButton.
 */
@Composable
fun InputButton.toPainter(): Painter? {
    val glyphs = LocalButtonGlyphs.current
    positionUnder(glyphs.swaps)?.let { return it.glyph(glyphs) }
    return when (this) {
        InputButton.A, InputButton.B, InputButton.X, InputButton.Y,
        InputButton.START, InputButton.SELECT -> null
        InputButton.DPAD -> InputIcons.Dpad
        InputButton.DPAD_UP -> InputIcons.DpadUp
        InputButton.DPAD_DOWN -> InputIcons.DpadDown
        InputButton.DPAD_LEFT -> InputIcons.DpadLeft
        InputButton.DPAD_RIGHT -> InputIcons.DpadRight
        InputButton.DPAD_HORIZONTAL -> InputIcons.DpadHorizontal
        InputButton.DPAD_VERTICAL -> InputIcons.DpadVertical
        InputButton.LB -> InputIcons.BumperLeft
        InputButton.RB -> InputIcons.BumperRight
        InputButton.LT -> InputIcons.TriggerLeft
        InputButton.RT -> InputIcons.TriggerRight
        InputButton.RIGHT_STICK_VERTICAL -> InputIcons.RightStickVertical
        InputButton.LEFT_STICK_CLICK -> InputIcons.LeftStickPress
        InputButton.RIGHT_STICK_CLICK -> InputIcons.RightStickPress
        InputButton.SYSTEM_BACK -> InputIcons.SystemBack
    }
}

@Composable
private fun ControllerPosition.glyph(glyphs: ButtonGlyphs): Painter {
    val mark = if (glyphs.icons == FaceIcons.POSITION) null else printedMark(glyphs)
    return mark?.glyph() ?: when (this) {
        ControllerPosition.TOP -> InputIcons.FaceTop
        ControllerPosition.LEFT -> InputIcons.FaceLeft
        ControllerPosition.RIGHT -> InputIcons.FaceRight
        ControllerPosition.BOTTOM -> InputIcons.FaceBottom
        ControllerPosition.MENU_LEFT -> InputIcons.Options
        ControllerPosition.MENU_RIGHT -> InputIcons.Menu
    }
}

@Composable
internal fun FaceMark.glyph(): Painter = when (this) {
    FaceMark.A -> InputIcons.LetterA
    FaceMark.B -> InputIcons.LetterB
    FaceMark.X -> InputIcons.LetterX
    FaceMark.Y -> InputIcons.LetterY
    FaceMark.CROSS -> InputIcons.ShapeCross
    FaceMark.CIRCLE -> InputIcons.ShapeCircle
    FaceMark.SQUARE -> InputIcons.ShapeSquare
    FaceMark.TRIANGLE -> InputIcons.ShapeTriangle
}

/**
 * Whether [button] is drawn as no hint. Shoulders and triggers never are. Confirm, back and the
 * d-pad are not while they keep their plain meaning; [remapped] marks a mode that gives them
 * another one.
 */
fun isNeverHinted(button: InputButton, remapped: Boolean = false): Boolean = when (button) {
    InputButton.LB, InputButton.RB, InputButton.LT, InputButton.RT -> true
    InputButton.A, InputButton.B,
    InputButton.DPAD, InputButton.DPAD_HORIZONTAL, InputButton.DPAD_VERTICAL -> !remapped
    else -> false
}

/**
 * The screen side of the hand that presses this button under [swaps].
 */
fun InputButton.hintSide(swaps: ButtonGlyphSwaps): HintSide = when (positionUnder(swaps)) {
    ControllerPosition.MENU_LEFT -> HintSide.LEFT
    ControllerPosition.MENU_RIGHT,
    ControllerPosition.TOP, ControllerPosition.LEFT,
    ControllerPosition.RIGHT, ControllerPosition.BOTTOM -> HintSide.RIGHT
    null -> when (this) {
        InputButton.RIGHT_STICK_VERTICAL, InputButton.RIGHT_STICK_CLICK -> HintSide.RIGHT
        else -> HintSide.LEFT
    }
}

private fun InputButton.keepPriority(): Int = when (this) {
    InputButton.X, InputButton.Y -> 3
    InputButton.RIGHT_STICK_VERTICAL, InputButton.LEFT_STICK_CLICK, InputButton.RIGHT_STICK_CLICK -> 2
    InputButton.START, InputButton.SELECT -> 1
    else -> 0
}

fun <T> cappedHints(
    hints: List<T>,
    remapped: Boolean = false,
    max: Int = Cluster.maxHints,
    buttonOf: (T) -> InputButton
): List<T> {
    val shown = hints.filterNot { isNeverHinted(buttonOf(it), remapped) }
    if (shown.size <= max) return shown
    return shown.indices
        .sortedByDescending { buttonOf(shown[it]).keepPriority() }
        .take(max)
        .sorted()
        .map(shown::get)
}

fun <T> clusterHints(
    hints: List<T>,
    swaps: ButtonGlyphSwaps,
    remapped: Boolean = false,
    max: Int = Cluster.maxHints,
    buttonOf: (T) -> InputButton
): HintClusters<T> {
    val (left, right) = hints.partition { buttonOf(it).hintSide(swaps) == HintSide.LEFT }
    return HintClusters(
        left = cappedHints(left, remapped, max, buttonOf),
        right = cappedHints(right, remapped, max, buttonOf)
    )
}

/**
 * The height a bottom corner gives up to a hint cluster, measured from the screen edge.
 */
val hintClusterReserve: Dp
    get() = minimumTouchTarget + Cluster.edgeMargin.dp

/**
 * One cluster of hints, joined in a single pill. Buttons that never get a hint are dropped and the rest capped at three.
 * Draws nothing when no hint is left.
 */
@Composable
fun HintCluster(
    hints: List<Pair<InputButton, String>>,
    modifier: Modifier = Modifier,
    onHintClick: ((InputButton) -> Unit)? = null
) {
    val items = remember(hints) { hints.map { FooterHintItem(it.first, it.second) } }
    HintPills(hints = cappedHints(items) { it.button }, modifier = modifier, onHintClick = onHintClick)
}

/**
 * The bottom-left and bottom-right clusters for [hints] across the full width, each on the side
 * of the hand that presses its buttons. Takes no space when both are empty.
 */
@Composable
fun HintClusterRow(
    hints: List<Pair<InputButton, String>>,
    modifier: Modifier = Modifier,
    onHintClick: ((InputButton) -> Unit)? = null,
    remapped: Boolean = false
) {
    HintClusterRowWithState(
        hints = remember(hints) { hints.map { FooterHintItem(it.first, it.second) } },
        modifier = modifier,
        onHintClick = onHintClick,
        remapped = remapped
    )
}

/**
 * [HintClusterRow] carrying per-hint enabled state, with [leadingContent] ahead of the left
 * cluster and [trailingContent] after the right one. [remapped] is [isNeverHinted]'s, and
 * [onWidestCluster] reports the wider side.
 */
@Composable
fun HintClusterRowWithState(
    hints: List<FooterHintItem>,
    modifier: Modifier = Modifier,
    onHintClick: ((InputButton) -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    remapped: Boolean = false,
    onWidestCluster: (Dp) -> Unit = {}
) {
    val density = LocalDensity.current
    val sideWidths = remember { IntArray(2) }
    val measured: (Int, Int) -> Unit = { side, width ->
        sideWidths[side] = width
        onWidestCluster(with(density) { sideWidths.max().toDp() })
    }
    val swaps = LocalButtonGlyphs.current.swaps
    val clusters = remember(hints, swaps, remapped) { clusterHints(hints, swaps, remapped) { it.button } }
    if (clusters.isEmpty && leadingContent == null && trailingContent == null) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Cluster.edgeMargin.dp,
                end = Cluster.edgeMargin.dp,
                bottom = Cluster.edgeMargin.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.onSizeChanged { measured(0, it.width) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Cluster.hintGap.dp)
        ) {
            leadingContent?.invoke()
            HintPills(hints = clusters.left, onHintClick = onHintClick)
        }
        Spacer(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier.onSizeChanged { measured(1, it.width) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Cluster.hintGap.dp)
        ) {
            HintPills(hints = clusters.right, onHintClick = onHintClick)
            trailingContent?.invoke()
        }
    }
}

@Composable
private fun HintPills(
    hints: List<FooterHintItem>,
    modifier: Modifier = Modifier,
    onHintClick: ((InputButton) -> Unit)?
) {
    if (hints.isEmpty()) return
    val fill = LocalArgosyTheme.current.surfaceOverlay.copy(alpha = Cluster.pillFillAlpha)
    val edge = LocalArgosyTheme.current.hairlineHigh
    Row(
        modifier = modifier
            .heightIn(min = Cluster.pillHeight.dp)
            .drawBehind {
                val pillHeight = Cluster.pillHeight.dp.toPx()
                if (PixelLook.isOn) {
                    inset(0f, (size.height - pillHeight) / 2) { pixelPlate(fill.copy(alpha = 1f), edge) }
                    return@drawBehind
                }
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(0f, (size.height - pillHeight) / 2),
                    size = Size(size.width, pillHeight),
                    cornerRadius = CornerRadius(pillHeight / 2)
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        hints.forEachIndexed { index, hint ->
            PillHint(
                hint = hint,
                padding = PaddingValues(
                    start = if (index == 0) Cluster.pillPaddingH.dp else Cluster.joinedGap.dp / 2,
                    end = if (index == hints.lastIndex) Cluster.pillPaddingH.dp else Cluster.joinedGap.dp / 2
                ),
                onHintClick = onHintClick
            )
        }
    }
}

@Composable
private fun PillHint(
    hint: FooterHintItem,
    padding: PaddingValues,
    onHintClick: ((InputButton) -> Unit)?
) {
    val theme = LocalArgosyTheme.current
    val tappable = onHintClick != null && hint.enabled
    val tracker = LocalFooterHintTracker.current
    val trackKey = remember { Any() }
    DisposableEffect(tracker, tappable) {
        onDispose { tracker?.untrackTappableHint(trackKey) }
    }
    val touchTarget = if (tappable) {
        Modifier
            .onGloballyPositioned { tracker?.trackTappableHint(trackKey, it) }
            .clickableNoFocus { onHintClick?.invoke(hint.button) }
            .sizeIn(minWidth = minimumTouchTarget, minHeight = minimumTouchTarget)
    } else {
        Modifier
    }
    val content = if (hint.enabled) {
        theme.textSecondary
    } else {
        theme.textSecondary.copy(alpha = Cluster.disabledContentAlpha)
    }
    Box(modifier = touchTarget, contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.padding(padding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InputGlyph(button = hint.button, size = Cluster.glyphSize.dp, tint = content)
            Spacer(modifier = Modifier.width(Cluster.glyphGap.dp))
            Text(
                text = hint.action,
                style = LocalArgosyType.current.caption,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
