package com.nendo.argosy.ui.notification.milestones

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.ui.notification.NoticeHoldFrame

internal class MilestoneRun(
    val timeline: MilestoneTimeline,
    val clock: State<Float>,
    val visibleState: MutableTransitionState<Boolean>,
    val form: BandForm
)

@Composable
internal fun rememberMilestoneRun(notice: MilestoneNotice, frame: NoticeHoldFrame, inGame: Boolean): MilestoneRun {
    val isNarrow = isNarrowForMilestones()
    val timeline = remember(notice, inGame, isNarrow) { notice.timeline(inGame, isNarrow) }
    val clock = rememberMilestoneClock(notice.id, timeline.totalMs, frame)
    val visibleState = remember(notice.id) { MutableTransitionState(false) }
    visibleState.targetState = frame.visible
    val isPile = notice.mode == MilestoneNoticeMode.COMPACT && !notice.isIntroduction
    return MilestoneRun(timeline, clock, visibleState, BandForm(isPile, inGame, isNarrow))
}

@Composable
internal fun MilestoneRun.rememberMotion(layout: BandLayout, isStill: Boolean): MilestoneMotion =
    remember(layout, isStill) {
        if (form.isPile) NamedPile(timeline, isStill) else DealtRow(timeline, layout.fit.behind, layout.pitch, isStill)
    }
