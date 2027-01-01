package com.nendo.argosy.ui.notification.pixel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.social.milestones.ReachedMilestone
import com.nendo.argosy.ui.components.milestones.DRAWING_GRID
import com.nendo.argosy.ui.components.milestones.MilestoneColors
import com.nendo.argosy.ui.components.milestones.drawInRing
import com.nendo.argosy.ui.components.milestones.drawMilestone
import com.nendo.argosy.ui.components.milestones.drawStepSegment
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.notification.BarSpan
import com.nendo.argosy.ui.notification.NoBar
import com.nendo.argosy.ui.notification.NoticeBandText
import com.nendo.argosy.ui.notification.NoticeHoldFrame
import com.nendo.argosy.ui.notification.milestones.BandForm
import com.nendo.argosy.ui.notification.milestones.DealtRow
import com.nendo.argosy.ui.notification.milestones.MilestoneLine
import com.nendo.argosy.ui.notification.milestones.MilestoneTimeline
import com.nendo.argosy.ui.notification.milestones.NamedPile
import com.nendo.argosy.ui.notification.milestones.RING_GRID
import com.nendo.argosy.ui.notification.milestones.isNarrowForMilestones
import com.nendo.argosy.ui.notification.milestones.rememberBandLayout
import com.nendo.argosy.ui.notification.milestones.rememberMilestoneClock
import com.nendo.argosy.ui.notification.milestones.timeline
import com.nendo.argosy.ui.retro.drawnInPixels
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

private const val MEDAL_GAP = 2
private const val MOST_MEDALS = 3
private const val LIGHTS_AFTER_MS = 320

@Composable
internal fun PixelMilestoneBand(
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
    val place = noticePlaceOf(corner)
    val isPile = notice.mode == MilestoneNoticeMode.COMPACT && !notice.isIntroduction

    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = pixelNoticeEnter(place, isStill),
        exit = pixelNoticeExit(place, isStill)
    ) {
        val layout = rememberBandLayout(notice, timeline, BandForm(isPile, inGame, isNarrow))
        val motion = remember(layout, isStill) {
            if (isPile) NamedPile(timeline, isStill) else DealtRow(timeline, layout.fit.behind, layout.pitch, isStill)
        }
        PixelNotice(
            place = place,
            tone = rememberMilestoneColors().accent,
            bar = if (isStill) NoBar else ({ BarSpan(0f, motion.barLeft(clock.value)) }),
            modifier = if (onClick != null) Modifier.clickableNoFocus(onClick = onClick) else Modifier,
            art = { colors, size ->
                PixelMedals(notice.items, timeline, clock, if (isPile) 1 else MOST_MEDALS, MedalLook(colors, size, notice.isIntroduction))
            },
            words = { colors -> MilestoneLines(layout.lines, clock, colors) }
        )
    }
}

private class MedalLook(val colors: PixelNoticeColors, val size: Int, val isQuiet: Boolean)

@Composable
private fun PixelMedals(
    items: List<ReachedMilestone>,
    timeline: MilestoneTimeline,
    clock: State<Float>,
    most: Int,
    look: MedalLook
) {
    val landed by remember(timeline, clock) {
        derivedStateOf { if (timeline.namesFirst) timeline.namedBy(clock.value).coerceAtLeast(1) else timeline.icons }
    }
    val inks = MilestoneColors(ink = look.colors.theme.textPrimary, accent = look.colors.tone)
    Row(horizontalArrangement = Arrangement.spacedBy(MEDAL_GAP.dp)) {
        items.take(landed).withIndex().toList().takeLast(most).forEach { (index, item) ->
            val isLit by remember(timeline, clock, index) {
                derivedStateOf {
                    look.isQuiet || !timeline.namesFirst || clock.value - timeline.starts[index] >= LIGHTS_AFTER_MS
                }
            }
            PixelMedal(item, isLit, inks, look.colors.off, look.size)
        }
    }
}

@Composable
private fun PixelMedal(item: ReachedMilestone, isLit: Boolean, colors: MilestoneColors, toCome: Color, size: Int) {
    val total = item.totalSteps.coerceAtLeast(1)
    val reached = item.step.coerceIn(1, total) - if (isLit) 0 else 1
    val drawing = remember(item.key, total, reached, colors, toCome) {
        Modifier.drawnInPixels {
            val side = this.size.minDimension
            repeat(total) { step -> drawStepSegment(total, step, side, if (step < reached) colors.accent else toCome) }
            drawInRing(side) { drawMilestone(item.key, side * DRAWING_GRID / RING_GRID, colors, 1f) }
        }
    }
    Box(Modifier.size(size.dp).then(drawing))
}

@Composable
private fun MilestoneLines(lines: List<MilestoneLine>, clock: State<Float>, colors: PixelNoticeColors) {
    val current by remember(lines, clock) {
        derivedStateOf { lines.indexOfLast { clock.value >= it.fromMs }.coerceAtLeast(0) }
    }
    Box {
        lines.forEachIndexed { index, line ->
            PixelNoticeWords(
                text = NoticeBandText(line.title, line.subtitle),
                colors = colors,
                modifier = Modifier.alpha(if (index == current) 1f else 0f),
                status = line.tally
            )
        }
    }
}
