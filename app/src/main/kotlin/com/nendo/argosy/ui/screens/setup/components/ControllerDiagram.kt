package com.nendo.argosy.ui.screens.setup.components

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.glyph
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.ControllerPosition
import com.nendo.argosy.ui.input.FaceMark
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.intentButton
import com.nendo.argosy.ui.input.printedMark
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class ControllerDiagramSize { FULL, MINI }

/**
 * Face-button diamond with Select and Start pills below. Each button carries what is printed on it
 * under [glyphs], or under [LocalButtonGlyphs] when [glyphs] is null; a swap never moves a label.
 * [reading] lights held buttons and rings the one counting toward the end of a test; [swapped]
 * outlines buttons whose action a user swap moved. [MINI][ControllerDiagramSize.MINI] draws the
 * diamond alone.
 */
@Composable
fun ControllerDiagram(
    modifier: Modifier = Modifier,
    reading: PadReading = PadReading(),
    glyphs: ButtonGlyphs? = null,
    swapped: Set<InputButton> = emptySet(),
    variant: ControllerDiagramSize = ControllerDiagramSize.FULL,
) {
    val resolved = glyphs ?: LocalButtonGlyphs.current
    val mini = variant == ControllerDiagramSize.MINI
    val holdProgress = rememberHoldProgress(reading.holding)
    Column(
        modifier = modifier.padding(
            horizontal = if (mini) 0.dp else Dimens.spacingLg,
            vertical = if (mini) 0.dp else Dimens.spacingMd,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
    ) {
        FaceDiamond(
            reading = reading,
            glyphs = resolved,
            swapped = swapped,
            holdProgress = holdProgress,
            faceSize = (if (mini) ComponentDefaults.Setup.miniFaceButtonDp else ComponentDefaults.Setup.faceButtonDp).dp,
            gap = if (mini) Dimens.spacingXs else Dimens.spacingSm,
            style = if (mini) setupLabelStyle() else LocalArgosyType.current.sectionTitle,
        )
        if (!mini) {
            MenuPills(reading = reading, swaps = resolved.swaps, swapped = swapped, holdProgress = holdProgress)
        }
    }
}

@Composable
internal fun rememberHoldProgress(holding: InputButton?): () -> Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(holding) {
        progress.snapTo(0f)
        if (holding != null) {
            progress.animateTo(1f, tween(ComponentDefaults.Setup.checkExitHoldMs, easing = LinearEasing))
        }
    }
    return remember(progress) { { progress.value } }
}

@Composable
internal fun FaceDiamond(
    reading: PadReading,
    glyphs: ButtonGlyphs,
    swapped: Set<InputButton>,
    holdProgress: () -> Float,
    faceSize: Dp,
    gap: Dp,
    style: TextStyle,
    taught: Set<InputButton> = emptySet(),
) {
    val step = faceSize + gap
    Box(modifier = Modifier.size(step * 2 + faceSize)) {
        FacePositions.forEach { (position, column, row) ->
            val intent = position.intentButton(glyphs.swaps)
            val mark = position.printedMark(glyphs) ?: return@forEach
            DiagramButton(
                label = mark,
                lit = reading.isLit(intent),
                taught = intent in taught,
                swapped = intent in swapped,
                holding = reading.holding == intent,
                holdProgress = holdProgress,
                width = faceSize,
                height = faceSize,
                shape = CircleShape,
                description = stringResource(position.descriptionRes(), mark.spokenName()),
                modifier = Modifier.offset(x = step * column, y = step * row),
            ) { shown, color ->
                if (shown.shapeNameRes() == null) {
                    Text(text = shown.name, style = style, color = color, maxLines = 1)
                } else {
                    Icon(
                        painter = shown.glyph(),
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(faceSize * SHAPE_SIZE_RATIO),
                    )
                }
            }
        }
    }
}

@Composable
internal fun MenuPills(
    reading: PadReading,
    swaps: ButtonGlyphSwaps,
    swapped: Set<InputButton>,
    holdProgress: () -> Float,
    iconKey: Dp? = null,
    taught: Set<InputButton> = emptySet(),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        MenuPositions.forEach { position ->
            val intent = position.intentButton(swaps)
            val label = position.menuLabelRes()
            DiagramButton(
                label = label,
                lit = reading.isLit(intent),
                taught = intent in taught,
                swapped = intent in swapped,
                holding = reading.holding == intent,
                holdProgress = holdProgress,
                width = iconKey ?: ComponentDefaults.Setup.menuPillWidthDp.dp,
                height = iconKey ?: ComponentDefaults.Setup.menuPillHeightDp.dp,
                shape = RoundedCornerShape(Dimens.radiusPill),
                description = stringResource(position.descriptionRes(), stringResource(label)),
            ) { shown, color ->
                if (iconKey == null) {
                    Text(text = stringResource(shown), style = setupLabelStyle(), color = color, maxLines = 1)
                } else {
                    InputGlyph(button = intent, size = iconKey * MENU_ICON_RATIO, tint = color)
                }
            }
        }
    }
}

private data class FaceSlot(val position: ControllerPosition, val column: Int, val row: Int)

private val FacePositions = listOf(
    FaceSlot(ControllerPosition.TOP, column = 1, row = 0),
    FaceSlot(ControllerPosition.LEFT, column = 0, row = 1),
    FaceSlot(ControllerPosition.RIGHT, column = 2, row = 1),
    FaceSlot(ControllerPosition.BOTTOM, column = 1, row = 2),
)

private val MenuPositions = listOf(ControllerPosition.MENU_LEFT, ControllerPosition.MENU_RIGHT)

private const val FLIP_EDGE_DEGREES = 90f
private const val SHAPE_SIZE_RATIO = 0.5f
private const val MENU_ICON_RATIO = 0.7f

private fun ControllerPosition.descriptionRes(): Int = when (this) {
    ControllerPosition.TOP -> R.string.setup_diagram_position_top_desc
    ControllerPosition.LEFT -> R.string.setup_diagram_position_left_desc
    ControllerPosition.RIGHT -> R.string.setup_diagram_position_right_desc
    ControllerPosition.BOTTOM -> R.string.setup_diagram_position_bottom_desc
    ControllerPosition.MENU_LEFT -> R.string.setup_diagram_position_menu_left_desc
    ControllerPosition.MENU_RIGHT -> R.string.setup_diagram_position_menu_right_desc
}

@StringRes
private fun ControllerPosition.menuLabelRes(): Int =
    if (this == ControllerPosition.MENU_RIGHT) R.string.setup_diagram_start else R.string.setup_diagram_select

@StringRes
private fun FaceMark.shapeNameRes(): Int? = when (this) {
    FaceMark.CROSS -> R.string.setup_diagram_shape_cross
    FaceMark.CIRCLE -> R.string.setup_diagram_shape_circle
    FaceMark.SQUARE -> R.string.setup_diagram_shape_square
    FaceMark.TRIANGLE -> R.string.setup_diagram_shape_triangle
    FaceMark.A, FaceMark.B, FaceMark.X, FaceMark.Y -> null
}

@Composable
private fun FaceMark.spokenName(): String = shapeNameRes()?.let { stringResource(it) } ?: name

@Composable
private fun <T : Any> DiagramButton(
    label: T,
    lit: Boolean,
    taught: Boolean,
    swapped: Boolean,
    holding: Boolean,
    holdProgress: () -> Float,
    width: Dp,
    height: Dp,
    shape: Shape,
    description: String,
    modifier: Modifier = Modifier,
    drawLabel: @Composable (label: T, color: Color) -> Unit,
) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val flip = remember { Animatable(0f) }
    var shownLabel by remember { mutableStateOf(label) }
    LaunchedEffect(label) {
        if (label == shownLabel) return@LaunchedEffect
        if (reduced) {
            shownLabel = label
            return@LaunchedEffect
        }
        val half = tween<Float>(Motion.durationSlide / 2, easing = Motion.argosyEase)
        flip.animateTo(FLIP_EDGE_DEGREES, half)
        shownLabel = label
        flip.snapTo(-FLIP_EDGE_DEGREES)
        flip.animateTo(0f, half)
    }
    val labelColor by animateColorAsState(
        targetValue = if (lit) Color.White else theme.textPrimary,
        animationSpec = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase),
        label = "diagram-label",
    )
    PadSurface(
        lit = lit,
        taught = taught,
        swapped = swapped,
        holding = holding,
        holdProgress = holdProgress,
        width = width,
        height = height,
        shape = shape,
        description = description,
        modifier = modifier.graphicsLayer { rotationY = flip.value },
    ) {
        drawLabel(shownLabel, labelColor)
    }
}

@Composable
internal fun PadSurface(
    lit: Boolean,
    swapped: Boolean,
    holding: Boolean,
    holdProgress: () -> Float,
    width: Dp,
    height: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
    description: String? = null,
    taught: Boolean = false,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val colorSpec: AnimationSpec<Color> = if (reduced) snap() else tween(Motion.durationMicro, easing = Motion.argosyEase)
    val fill by animateColorAsState(
        targetValue = when {
            lit -> theme.accent
            taught -> taughtFill(theme)
            else -> theme.surfaceOverlay
        },
        animationSpec = colorSpec,
        label = "diagram-fill",
    )
    val edge = when {
        lit || swapped -> theme.accent
        taught -> taughtEdge(theme)
        else -> theme.hairlineHigh
    }
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .holdRing(holding, holdProgress, shape, theme.textPrimary, Dimens.borderThick)
            .clip(shape)
            .background(fill)
            .border(
                width = if (swapped) Dimens.borderMedium else Dimens.borderThin,
                color = edge,
                shape = shape,
            )
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

internal fun taughtFill(theme: ArgosyThemeTokens): Color =
    lerp(theme.surfaceOverlay, theme.accent, ComponentDefaults.Setup.padTaughtFillRatio)

internal fun taughtEdge(theme: ArgosyThemeTokens): Color =
    theme.accent.copy(alpha = ComponentDefaults.Setup.padTaughtEdgeAlpha)

internal fun Modifier.holdRing(
    active: Boolean,
    progress: () -> Float,
    shape: Shape,
    color: Color,
    width: Dp,
    mirrored: Boolean = false,
): Modifier = if (!active) {
    this
} else {
    drawWithCache {
        val outline = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
            if (mirrored) transform(mirrorAcross(size.width))
        }
        val measure = PathMeasure().apply { setPath(outline, false) }
        val segment = Path()
        val stroke = Stroke(width = width.toPx(), cap = StrokeCap.Round)
        onDrawWithContent {
            drawContent()
            segment.reset()
            measure.getSegment(0f, measure.length * progress(), segment, true)
            drawPath(segment, color = color, style = stroke)
        }
    }
}

internal fun mirrorAcross(width: Float): androidx.compose.ui.graphics.Matrix =
    androidx.compose.ui.graphics.Matrix().apply {
        translate(x = width)
        scale(x = -1f)
    }
