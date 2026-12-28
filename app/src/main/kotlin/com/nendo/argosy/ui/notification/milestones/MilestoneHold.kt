package com.nendo.argosy.ui.notification.milestones

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalConfiguration
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.ui.notification.NoticeHoldFrame
import com.nendo.argosy.ui.notification.runNoticeHold
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.flow.Flow

internal fun MilestoneNotice.timeline(inGame: Boolean, isNarrow: Boolean): MilestoneTimeline =
    if (isIntroduction) {
        MilestoneTimeline.introduction(items.size, isNarrow)
    } else {
        MilestoneTimeline.of(items.size, mode, inGame, isNarrow)
    }

@Composable
internal fun isNarrowForMilestones(): Boolean =
    LocalConfiguration.current.screenWidthDp < ComponentDefaults.Milestone.noticeNarrowCanvasDp

/**
 * [runNoticeHold] for a milestone notice. However it ends, [MilestoneNoticeReports] hears once how
 * many milestones were named by then.
 */
suspend fun runMilestoneHold(
    notice: MilestoneNotice,
    timeline: MilestoneTimeline,
    gated: Flow<Boolean>,
    onFrame: (NoticeHoldFrame) -> Unit,
    nowMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    var shownForMs = 0L
    var shownSinceMs: Long? = null
    var wasShown = false
    try {
        runNoticeHold(
            durationMs = timeline.totalMs.toLong(),
            gated = gated,
            onFrame = { frame ->
                shownSinceMs?.let { shownForMs += nowMs() - it }
                shownSinceMs = nowMs().takeIf { frame.visible }
                wasShown = wasShown || frame.visible
                onFrame(frame)
            },
            nowMs = nowMs
        )
    } finally {
        val elapsedMs = shownForMs + (shownSinceMs?.let { nowMs() - it } ?: 0L)
        val named = when {
            !wasShown -> 0
            notice.isIntroduction -> notice.items.size
            else -> timeline.namedBy(elapsedMs.toFloat())
        }
        MilestoneNoticeReports.ended(notice.id, named)
    }
}

@Composable
internal fun rememberMilestoneClock(noticeId: String, totalMs: Int, frame: NoticeHoldFrame): State<Float> {
    val clock = remember(noticeId) { mutableFloatStateOf(0f) }
    LaunchedEffect(noticeId, frame) {
        val before = totalMs - (frame.remainingMs ?: totalMs.toLong()).toFloat()
        clock.floatValue = before
        if (!frame.visible) return@LaunchedEffect
        val startedAt = withFrameMillis { it }
        while (clock.floatValue < totalMs) {
            withFrameMillis { now -> clock.floatValue = (before + (now - startedAt)).coerceAtMost(totalMs.toFloat()) }
        }
    }
    return clock
}
