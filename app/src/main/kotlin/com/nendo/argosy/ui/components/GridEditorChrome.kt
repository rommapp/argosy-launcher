package com.nendo.argosy.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.ArgosyTrackSlider
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.segmentedInlineWidth
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.backdrop.LocalSurfaceBackdrop
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal val EditorFocusIndicators = FocusIndicators(fill = true, ring = true)

private val EditorCardFocusIndicators = FocusIndicators(fill = true)

/**
 * The editor's zoom levels as a pill. [focused] marks the pill as holding the d-pad; [scrolling] names
 * the page level for a scrolling grid's sections. [folderName] adds the opened folder as the innermost
 * segment, and is null while no folder is open.
 */
@Composable
fun EditorLevelPill(
    level: EditorLevel,
    focused: Boolean,
    scrolling: Boolean,
    folderName: String?,
    onLevel: (EditorLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderFallback = stringResource(R.string.home_editor_level_folder)
    val levels = EditorLevel.entries.filter { it != EditorLevel.FOLDER || folderName != null }
    val labels = levels.map {
        if (it == EditorLevel.FOLDER) {
            folderName?.takeIf { name -> name.isNotBlank() } ?: folderFallback
        } else {
            stringResource(it.labelFor(scrolling))
        }
    }
    SegmentedControl(
        options = labels,
        selectedIndex = levels.indexOf(level).coerceAtLeast(0),
        onSelect = { onLevel(levels[it]) },
        focused = focused,
        trackRole = SurfaceRole.PANEL,
        modifier = modifier.width(segmentedInlineWidth(labels))
    )
}

/**
 * The editor's card strip: one card per setting at the current level. [focusedIndex] is the card the
 * d-pad is on, highlighted only while [focused]. A destructive card commits after a hold, fed by
 * [holdTracker] for the gamepad and by a press for touch. A strip drawn away from the gamepad passes
 * no tracker and shows the focused card's gamepad hold from [mirroredHoldStartedAtMs], the uptime it
 * began; that hold commits where the gamepad is.
 */
@Composable
fun EditorCardStrip(
    cards: List<EditorCard>,
    focusedIndex: Int,
    focused: Boolean,
    solo: EditorSolo?,
    holdTracker: GamepadHoldTracker?,
    onFocusCard: (Int) -> Unit,
    onStepCard: (Int, Int) -> Unit,
    onActivateCard: (Int) -> Unit,
    onSlide: (Int) -> Unit,
    onHoldConfirmed: (EditorCardId) -> Unit,
    modifier: Modifier = Modifier,
    mirroredHoldStartedAtMs: Long? = null
) {
    val reduced = reducedMotion()
    val stripAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else ComponentDefaults.GridEditor.idleStripAlpha,
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
        label = "editor-strip-alpha"
    )
    if (cards.isEmpty()) {
        EditorEmptyStrip(modifier = modifier.alpha(stripAlpha))
        return
    }
    val index = focusedIndex.coerceIn(0, cards.lastIndex)
    val listState = rememberLazyListState()
    val scrollIndex = stripScrollIndex(focused, index, cards.size)
    val cardIds = remember(cards) { cards.map { it.id } }
    LaunchedEffect(scrollIndex, cardIds, solo?.cardId) {
        listState.animateScrollToItemCentered(scrollIndex, reduced)
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterHorizontally),
        contentPadding = PaddingValues(horizontal = Dimens.spacingMd),
        modifier = modifier
            .fillMaxWidth()
            .alpha(stripAlpha)
    ) {
        itemsIndexed(cards, key = { _, card -> card.id }) { position, card ->
            val isFocused = focused && position == index
            EditorCardView(
                card = card,
                focused = isFocused,
                isSolo = solo?.cardId == card.id,
                faded = solo != null && solo.cardId != card.id,
                holdTracker = holdTracker?.takeIf { isFocused },
                mirroredHoldStartedAtMs = mirroredHoldStartedAtMs?.takeIf { isFocused },
                onTap = { if (isFocused) onActivateCard(position) else onFocusCard(position) },
                onStep = { delta -> onStepCard(position, delta) },
                onActivate = { onActivateCard(position) },
                onPress = { onFocusCard(position) },
                onSlide = onSlide,
                onHoldConfirmed = { onHoldConfirmed(card.id) }
            )
        }
    }
}

/**
 * The card the strip scrolls to: the focused card while the strip holds the d-pad, else its first.
 */
fun stripScrollIndex(focused: Boolean, cardIndex: Int, cardCount: Int): Int =
    if (focused && cardCount > 0) cardIndex.coerceIn(0, cardCount - 1) else 0

@Composable
private fun EditorEmptyStrip(modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ComponentDefaults.GridEditor.cardHeightDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.home_editor_strip_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textSecondary
        )
    }
}

@Composable
private fun EditorCardView(
    card: EditorCard,
    focused: Boolean,
    isSolo: Boolean,
    faded: Boolean,
    holdTracker: GamepadHoldTracker?,
    mirroredHoldStartedAtMs: Long?,
    onTap: () -> Unit,
    onStep: (Int) -> Unit,
    onActivate: () -> Unit,
    onPress: () -> Unit,
    onSlide: (Int) -> Unit,
    onHoldConfirmed: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val width by animateDpAsState(
        targetValue = if (isSolo && card is EditorCard.Slider) {
            ComponentDefaults.GridEditor.soloCardWidthDp.dp
        } else {
            ComponentDefaults.GridEditor.cardWidthDp.dp
        },
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
        label = "editor-card-width"
    )
    val inert = card is EditorCard.Slider && card.disabledRes != null
    val alpha by animateFloatAsState(
        targetValue = when {
            faded -> ComponentDefaults.GridEditor.fadedCardAlpha
            inert -> ComponentDefaults.GridEditor.idleStripAlpha
            else -> 1f
        },
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
        label = "editor-card-alpha"
    )
    val destructive = card as? EditorCard.Destructive
    var touchHeld by remember { mutableStateOf(false) }
    val held = destructive != null && (touchHeld || holdTracker?.isHeld == true)
    val holdMs = ComponentDefaults.GridEditor.removeHoldMs.toLong()
    val localProgress = rememberHoldProgress(
        held = held,
        holdMs = holdMs,
        gamepadTracker = holdTracker?.takeIf { destructive != null },
        onHoldStart = {},
        onConfirmed = {
            touchHeld = false
            onHoldConfirmed()
        }
    )
    val mirroredProgress = rememberMirroredHoldProgress(
        startedAtMs = mirroredHoldStartedAtMs?.takeIf { destructive != null },
        holdMs = holdMs
    )
    val progress = maxOf(localProgress, mirroredProgress)
    val ringColor = theme.statusCritical
    val ringStroke = ComponentDefaults.GridEditor.holdRingStrokeDp.dp
    val cornerRadius = Dimens.radiusControl
    val currentOnPress by rememberUpdatedState(onPress)
    val press = if (destructive != null) {
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    currentOnPress()
                    touchHeld = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        touchHeld = false
                    }
                }
            )
        }
    } else {
        Modifier.clickableNoFocus(onClick = onTap)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(width)
            .height(ComponentDefaults.GridEditor.cardHeightDp.dp)
            .alpha(alpha)
            .clip(shape)
            .surfaceMaterial(SurfaceRole.PANEL, shape, theme.surfaceOverlay)
            .argosyFocusIndicators(focused = focused, indicators = EditorCardFocusIndicators, shape = shape)
            .drawWithContent {
                drawContent()
                if (progress <= 0f) return@drawWithContent
                val strokePx = ringStroke.toPx()
                val radius = cornerRadius.toPx()
                val outline = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = strokePx / 2,
                            top = strokePx / 2,
                            right = size.width - strokePx / 2,
                            bottom = size.height - strokePx / 2,
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    )
                }
                val measure = PathMeasure().apply { setPath(outline, false) }
                val filled = Path()
                measure.getSegment(0f, measure.length * progress, filled, true)
                drawPath(filled, color = ringColor, style = Stroke(width = strokePx))
            }
            .then(press)
            .padding(Dimens.spacingSm)
    ) {
        Text(
            text = stringResource(card.labelRes).uppercase(),
            style = LocalArgosyType.current.groupHeader,
            color = if (destructive != null) theme.statusCritical else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        EditorCardValue(card = card, focused = focused, isSolo = isSolo, onStep = onStep, onActivate = onActivate, onSlide = onSlide)
    }
}

@Composable
private fun EditorCardValue(
    card: EditorCard,
    focused: Boolean,
    isSolo: Boolean,
    onStep: (Int) -> Unit,
    onActivate: () -> Unit,
    onSlide: (Int) -> Unit
) {
    val showsAffordances = focused || isSolo
    when (card) {
        is EditorCard.Choice -> {
            val value = card.display?.text()
                ?: stringResource(card.options[card.selected.coerceIn(0, card.options.lastIndex)])
            if (showsAffordances) {
                StepperControl(
                    display = value,
                    focused = focused,
                    onDecrement = { onStep(-1) },
                    onIncrement = { onStep(1) },
                    numericValue = card.selected,
                    modifier = Modifier.clickableNoFocus(onClick = onActivate)
                )
            } else {
                EditorValueText(value, focused)
            }
            card.detail?.let { EditorDetailText(it.text()) }
        }
        is EditorCard.Toggle -> ArgosyToggle(
            checked = card.on,
            onToggle = { on -> onStep(if (on) 1 else -1) },
            focused = focused
        )
        is EditorCard.Stepper -> if (showsAffordances) {
            StepperControl(
                display = card.display.text(),
                focused = focused,
                onDecrement = { onStep(-1) },
                onIncrement = { onStep(1) },
                numericValue = card.value
            )
        } else {
            EditorValueText(card.display.text(), focused)
        }
        is EditorCard.Slider -> {
            val shown = card.disabledRes?.let { EditorValue.Text(it) }
                ?: card.value?.let { EditorValue.Count(it) }
                ?: card.unsetRes?.let { EditorValue.Text(it) }
                ?: EditorValue.Count(card.min)
            if (isSolo && card.disabledRes == null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ArgosyTrackSlider(
                        value = card.position.toFloat(),
                        onValueChange = { onSlide(it.roundToInt()) },
                        minValue = card.lowest.toFloat(),
                        maxValue = card.max.toFloat(),
                        focused = focused,
                        modifier = Modifier.weight(1f)
                    )
                    EditorValueText(shown.text(), focused)
                }
            } else {
                EditorValueText(shown.text(), focused)
            }
        }
        is EditorCard.Picker -> card.display?.let { EditorValueText(it.text(), focused) }
        is EditorCard.Destructive -> Unit
    }
}

@Composable
private fun EditorValueText(text: String, focused: Boolean) {
    val theme = LocalArgosyTheme.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (focused) theme.accentInk else theme.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun EditorDetailText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun rememberMirroredHoldProgress(startedAtMs: Long?, holdMs: Long): Float {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(startedAtMs, holdMs) {
        if (startedAtMs == null) {
            progress = 0f
            return@LaunchedEffect
        }
        val tickMs = ComponentDefaults.HoldButton.tickMs.toLong()
        while (true) {
            progress = ((SystemClock.uptimeMillis() - startedAtMs).toFloat() / holdMs).coerceIn(0f, 1f)
            if (progress >= 1f) return@LaunchedEffect
            delay(tickMs)
        }
    }
    val shown by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = ComponentDefaults.HoldButton.tickMs, easing = LinearEasing),
        label = "editor-mirrored-hold"
    )
    return shown
}

@Composable
private fun EditorValue.text(): String = when (this) {
    is EditorValue.Text -> stringResource(res)
    is EditorValue.Count -> value.toString()
    is EditorValue.Quantity -> androidx.compose.ui.res.pluralStringResource(res, count, count)
    is EditorValue.Named -> name
    is EditorValue.ThemeOrNone -> stringResource(if (LocalSurfaceBackdrop.current.enabled) themeRes else noneRes)
    is EditorValue.Formatted -> stringResource(res, *args.toTypedArray())
}
