package com.nendo.argosy.ui.notification.milestones

import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.core.notification.MilestoneNoticeReports
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.preferences.MilestoneNoticeMode.COMPACT
import com.nendo.argosy.data.preferences.MilestoneNoticeMode.FULL
import com.nendo.argosy.data.social.milestones.ReachedMilestone
import com.nendo.argosy.ui.notification.NoticeHoldFrame
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MilestoneTimelineTest {

    private fun total(count: Int, mode: MilestoneNoticeMode, inGame: Boolean, isNarrow: Boolean = false) =
        MilestoneTimeline.of(count, mode, inGame, isNarrow).totalMs

    @Test
    fun `every length is the drawn one`() {
        val counts = listOf(1, 2, 3, 5, 8, 12)
        assertEquals(listOf(4000, 4000, 4900, 4900, 4900, 4900), counts.map { total(it, FULL, inGame = true) })
        assertEquals(listOf(4000, 4000, 4800, 5000, 5000, 5000), counts.map { total(it, COMPACT, inGame = true) })
        assertEquals(listOf(4000, 4400, 5400, 7400, 10400, 14400), counts.map { total(it, FULL, inGame = false) })
        assertEquals(listOf(4000, 4000, 6000, 10000, 12000, 18000), counts.map { total(it, COMPACT, inGame = false) })
    }

    @Test
    fun `a game names three at most and the launcher names all`() {
        assertEquals(3, MilestoneTimeline.of(8, FULL, inGame = true, isNarrow = false).namedBy(10_000f))
        assertEquals(3, MilestoneTimeline.of(8, COMPACT, inGame = true, isNarrow = false).namedBy(10_000f))
        assertEquals(8, MilestoneTimeline.of(8, FULL, inGame = false, isNarrow = false).namedBy(20_000f))
        assertEquals(8, MilestoneTimeline.of(8, COMPACT, inGame = false, isNarrow = true).namedBy(20_000f))
    }

    @Test
    fun `names arrive one at a time`() {
        val timeline = MilestoneTimeline.of(3, FULL, inGame = false, isNarrow = false)

        assertEquals(listOf(1, 1, 2, 2, 3), listOf(0f, 1199f, 1200f, 2199f, 2200f).map(timeline::namedBy))
        assertEquals(3200, timeline.closingAt)
    }

    @Test
    fun `a tiny screen in a game shows one icon and the count, and names nothing`() {
        val timeline = MilestoneTimeline.of(5, FULL, inGame = true, isNarrow = true)

        assertEquals(1, timeline.icons)
        assertEquals(0, timeline.closingAt)
        assertEquals(0, timeline.namedBy(4000f))
        assertEquals(1, MilestoneTimeline.of(1, FULL, inGame = true, isNarrow = true).namedBy(0f))
    }

    @Test
    fun `the first notice is quiet and names nothing`() {
        val timeline = MilestoneTimeline.introduction(9, isNarrow = false)

        assertEquals(3, timeline.icons)
        assertEquals(6000, timeline.totalMs)
        assertEquals(0, timeline.namedBy(6000f))
        assertEquals(2, MilestoneTimeline.introduction(9, isNarrow = true).icons)
    }

    @Test
    fun `dealt icons push the earlier ones along and the oldest leave`() {
        val timeline = MilestoneTimeline.of(5, FULL, inGame = false, isNarrow = false)
        val row = DealtRow(timeline, behind = 2, pitch = 40, isStill = true)

        assertEquals(0f, row.shift(0, 0f), 0f)
        assertEquals(40f, row.shift(0, timeline.starts[1].toFloat()), 0f)
        assertEquals(1f, row.alpha(0, timeline.starts[2].toFloat()), 0f)
        assertEquals(0f, row.alpha(0, timeline.starts[3].toFloat()), 0f)
        assertEquals(1f, row.alpha(4, timeline.totalMs.toFloat()), 0f)
        assertEquals(ComponentDefaults.Milestone.noticeMedalDp + 80f, row.slotWidth(timeline.totalMs.toFloat()), 0f)
        assertEquals(0f, row.barLeft(timeline.totalMs.toFloat()), 0f)
    }

    @Test
    fun `the pile shows one at a time and each gets its own bar`() {
        val timeline = MilestoneTimeline.of(3, COMPACT, inGame = false, isNarrow = false)
        val pile = NamedPile(timeline, isStill = true)
        val second = timeline.starts[1].toFloat()

        assertEquals(1f, pile.alpha(0, second - 1), 0f)
        assertEquals(0f, pile.alpha(0, second), 0f)
        assertEquals(1f, pile.drawingAlpha(1, second), 0f)
        assertEquals(1f, pile.barLeft(second), 0f)
        assertEquals(0.5f, pile.barLeft(second + 1000f), 0.001f)
    }

    @Test
    fun `icons go before the count does`() {
        val room = { behind: Int -> 200f - behind * 40f }

        assertEquals(MilestoneRowFit(behind = 4, showsTally = true), fitMilestoneRow(4, 1, 40f, 20f, room))
        assertEquals(MilestoneRowFit(behind = 1, showsTally = true), fitMilestoneRow(4, 1, 150f, 120f, room))
        assertEquals(MilestoneRowFit(behind = 2, showsTally = false), fitMilestoneRow(4, 1, 170f, 120f, room))
        assertEquals(MilestoneRowFit(behind = 0, showsTally = false), fitMilestoneRow(4, 1, 900f, 900f, room))
    }

    private val notice = MilestoneNotice(
        id = "n",
        items = List(3) { ReachedMilestone("k$it", "K", 1, 1, 3) }
    )

    private fun TestScope.reports(): List<Int> {
        val named = mutableListOf<Int>()
        MilestoneNoticeReports.listen { id, count -> if (id == "n") named += count }
        return named
    }

    private suspend fun TestScope.hold(gate: MutableStateFlow<Boolean>, onFrame: (NoticeHoldFrame) -> Unit = {}) =
        runMilestoneHold(notice, notice.timeline(inGame = false, isNarrow = false), gate, onFrame, nowMs = { currentTime })

    @Test
    fun `a notice that ran to its end named everything`() = runTest {
        val named = reports()

        hold(MutableStateFlow(false))

        assertEquals(listOf(3), named)
    }

    @Test
    fun `a notice cut short names only what had its turn`() = runTest {
        val named = reports()
        val job = launch { hold(MutableStateFlow(false)) }
        advanceTimeBy(1500)

        job.cancelAndJoin()

        assertEquals(listOf(2), named)
    }

    @Test
    fun `a notice behind an open panel named nothing`() = runTest {
        val named = reports()
        val job = launch { hold(MutableStateFlow(true)) }
        advanceTimeBy(3000)

        job.cancelAndJoin()
        advanceUntilIdle()

        assertEquals(listOf(0), named)
    }

    @Test
    fun `a lone milestone never counts`() {
        assertNull(MilestoneTimeline.of(1, FULL, inGame = false, isNarrow = false).closingAt)
        assertTrue(MilestoneTimeline.of(2, COMPACT, inGame = false, isNarrow = false).closingAt == null)
    }
}
