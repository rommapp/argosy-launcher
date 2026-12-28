package com.nendo.argosy.ui.notification.milestones

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.social.milestones.ReachedMilestone
import com.nendo.argosy.ui.components.milestones.DRAWING_GRID
import com.nendo.argosy.ui.components.milestones.MilestoneColors
import com.nendo.argosy.ui.components.milestones.drawInRing
import com.nendo.argosy.ui.components.milestones.drawMilestone
import com.nendo.argosy.ui.components.milestones.drawStepRing
import com.nendo.argosy.ui.components.milestones.drawStepSegment
import com.nendo.argosy.ui.components.milestones.noticeGround
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.notification.NoticeHoldFrame
import com.nendo.argosy.ui.notification.bandEnter
import com.nendo.argosy.ui.notification.bandExit
import com.nendo.argosy.ui.notification.edgeSign
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

private val Tokens = ComponentDefaults.Milestone
private val Band = ComponentDefaults.NoticeBand

private const val LIGHT_DELAY_MS = 200
private const val LIGHT_MS = 260
private const val PULSE_DELAY_MS = 420
private const val PULSE_MS = 620
private const val PULSE_GROWTH = 0.42f
private const val PULSE_ALPHA = 0.9f
private const val RING_GRID = 72f

@Composable
internal fun MilestoneBand(
    notice: MilestoneNotice,
    frame: NoticeHoldFrame,
    corner: NoticeCorner,
    inGame: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val isNarrow = isNarrowForMilestones()
    val timeline = remember(notice, inGame, isNarrow) { notice.timeline(inGame, isNarrow) }
    val clock = rememberMilestoneClock(notice.id, timeline.totalMs, frame)
    val visibleState = remember(notice.id) { MutableTransitionState(false) }
    visibleState.targetState = frame.visible
    val isStill = reducedMotion()
    val edgeSign = corner.edgeSign(LocalLayoutDirection.current)
    val density = LocalDensity.current
    val shape = if (corner.isStart) {
        RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    } else {
        RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
    }

    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = bandEnter(isStill, edgeSign, density),
        exit = bandExit(isStill, edgeSign, density)
    ) {
        val isPile = notice.mode == MilestoneNoticeMode.COMPACT && !notice.isIntroduction
        val layout = rememberBandLayout(notice, timeline, BandForm(isPile, inGame, isNarrow))
        val motion = remember(layout, isStill) {
            if (isPile) NamedPile(timeline, isStill) else DealtRow(timeline, layout.fit.behind, layout.pitch, isStill)
        }
        Row(
            modifier = Modifier
                .height(Band.imageSizeDp.dp + Band.pillPaddingDp.dp * 2)
                .surfaceMaterial(SurfaceRole.PANEL, shape)
                .then(if (onClick != null) Modifier.clip(shape).clickableNoFocus(onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icons: @Composable () -> Unit = {
                MedalSlot(notice.items.take(timeline.icons), motion, clock, edgeSign, isQuiet = notice.isIntroduction)
            }
            val words: @Composable () -> Unit = {
                MilestoneWords(layout, clock, isStill, edgeSign) { motion.barLeft(clock.value) }
            }
            if (corner.isStart) {
                Spacer(Modifier.width(Band.trailingPaddingDp.dp))
                words()
                Spacer(Modifier.width(Band.imageGapDp.dp))
                icons()
                Spacer(Modifier.width(Band.pillArtPaddingDp.dp))
            } else {
                Spacer(Modifier.width(Band.pillArtPaddingDp.dp))
                icons()
                Spacer(Modifier.width(Band.imageGapDp.dp))
                words()
                Spacer(Modifier.width(Band.trailingPaddingDp.dp))
            }
        }
    }
}

internal data class BandForm(val isPile: Boolean, val inGame: Boolean, val isNarrow: Boolean)

@Composable
internal fun milestoneBandRoom(): Float =
    maxOf(LocalConfiguration.current.screenWidthDp * Band.maxWidthRatio, Tokens.noticeMinWidthDp.toFloat()) -
        Band.imageGapDp - Band.trailingPaddingDp

@Composable
private fun MedalSlot(
    items: List<ReachedMilestone>,
    motion: MilestoneMotion,
    clock: State<Float>,
    edgeSign: Float,
    isQuiet: Boolean
) {
    val colors = rememberMilestoneColors()
    val ground = noticeGround(LocalArgosyTheme.current)
    val width by remember(motion, clock) { derivedStateOf { motion.slotWidth(clock.value) } }
    val side = Tokens.noticeMedalDp.dp
    Layout(
        content = {
            items.forEachIndexed { index, item ->
                Box(
                    modifier = Modifier
                        .zIndex(motion.drawOrder(index))
                        .graphicsLayer {
                            val now = clock.value
                            alpha = motion.alpha(index, now)
                            translationX = -edgeSign * motion.shift(index, now).dp.toPx()
                            val scale = motion.scale(index, now)
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawLandedMedal(
                            item = item,
                            colors = colors,
                            ground = ground.takeIf { items.size > 1 },
                            litForMs = motion.litForMs(index, clock.value).takeUnless { isQuiet },
                            drawingAlpha = motion.drawingAlpha(index, clock.value)
                        )
                    }
                }
            }
        }
    ) { measurables, _ ->
        val sidePx = side.roundToPx()
        val medals = measurables.map { it.measure(Constraints.fixed(sidePx, sidePx)) }
        val widthPx = width.dp.roundToPx()
        layout(widthPx, sidePx) {
            val x = if (edgeSign > 0f) widthPx - sidePx else 0
            medals.forEach { it.place(x, 0) }
        }
    }
}

private fun DrawScope.drawLandedMedal(
    item: ReachedMilestone,
    colors: MilestoneColors,
    ground: Color?,
    litForMs: Float?,
    drawingAlpha: Float
) {
    val side = size.minDimension
    val total = item.totalSteps.coerceAtLeast(1)
    val reached = item.step.coerceIn(1, total)
    if (ground != null) drawCircle(ground, radius = side / 2 + Tokens.noticeMedalGapDp.dp.toPx())
    drawStepRing(total, reached - 1, side, colors)
    val lit = litForMs?.let { progress(it, LIGHT_DELAY_MS, LIGHT_MS) } ?: 1f
    drawStepSegment(total, reached - 1, side, colors.accent, lit)
    drawInRing(side) { drawMilestone(item.key, side * DRAWING_GRID / RING_GRID, colors, drawingAlpha) }
    if (litForMs == null || reached != total || litForMs < PULSE_DELAY_MS) return
    val spread = Motion.emphasizedDecelerate.transform(progress(litForMs, PULSE_DELAY_MS, PULSE_MS))
    drawCircle(
        color = colors.accent,
        radius = side / 2 * (1f + PULSE_GROWTH * spread),
        center = Offset(side / 2, side / 2),
        alpha = PULSE_ALPHA * (1f - spread),
        style = Stroke(Tokens.noticePulseDp.dp.toPx())
    )
}
