package com.nendo.argosy.ui.notification

import com.nendo.argosy.core.notification.NotificationText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeHoldTest {

    @Test
    fun `a hold counts down only while it shows`() {
        val hold = NoticeHold(durationMs = 4000L)
        assertEquals(4000L, hold.remainingMs(nowMs = 50_000L))
        val shown = hold.shown(nowMs = 1000L)
        assertEquals(3000L, shown.remainingMs(nowMs = 2000L))
        val hidden = shown.hidden(nowMs = 2000L)
        assertEquals(3000L, hidden.remainingMs(nowMs = 90_000L))
        assertEquals(1000L, hidden.shown(nowMs = 90_000L).remainingMs(nowMs = 92_000L))
    }

    @Test
    fun `showing or hiding twice changes nothing`() {
        val shown = NoticeHold(durationMs = 4000L).shown(nowMs = 0L)
        assertEquals(shown, shown.shown(nowMs = 1500L))
        val hidden = shown.hidden(nowMs = 1000L)
        assertEquals(hidden, hidden.hidden(nowMs = 2500L))
        assertEquals(3000L, hidden.remainingMs(nowMs = 2500L))
    }

    @Test
    fun `a hold never runs below zero`() {
        val shown = NoticeHold(durationMs = 2000L).shown(nowMs = 0L)
        assertEquals(0L, shown.remainingMs(nowMs = 9000L))
        assertEquals(0L, shown.hidden(nowMs = 9000L).remainingMs(nowMs = 9000L))
    }

    @Test
    fun `an untimed hold has no remaining time`() {
        val hold = NoticeHold(durationMs = null).shown(nowMs = 0L)
        assertNull(hold.remainingMs(nowMs = 1_000_000L))
    }

    @Test
    fun `the bar drains from what is left while shown and stands while hidden`() {
        assertEquals(
            NoticeBandBar.Hold(durationMs = 4000L, restartKey = 1, remainingMs = 3000L, running = true),
            NoticeHoldFrame(visible = true, remainingMs = 3000L).holdBar(4000L, 1)
        )
        assertEquals(
            NoticeBandBar.Hold(durationMs = 4000L, restartKey = 1, remainingMs = 3000L, running = false),
            NoticeHoldFrame(visible = false, remainingMs = 3000L).holdBar(4000L, 1)
        )
        assertEquals(
            NoticeBandBar.Hold(durationMs = 4000L, restartKey = 1, remainingMs = 4000L, running = false),
            NoticeHoldFrame.Hidden.holdBar(4000L, 1)
        )
    }

    @Test
    fun `an ungated hold runs its full duration`() = runTest {
        val frames = mutableListOf<NoticeHoldFrame>()
        runNoticeHold(4000L, MutableStateFlow(false), { frames += it }, clock())
        assertEquals(4000L, testScheduler.currentTime)
        assertEquals(listOf(NoticeHoldFrame(visible = true, remainingMs = 4000L)), frames)
    }

    @Test
    fun `a panel opening mid-hold hides the notice and pauses what is left`() = runTest {
        val gate = MutableStateFlow(false)
        val frames = mutableListOf<NoticeHoldFrame>()
        var finishedAt: Long? = null
        launch {
            runNoticeHold(4000L, gate, { frames += it }, clock())
            finishedAt = testScheduler.currentTime
        }
        advanceTimeBy(1000L)
        gate.value = true
        runCurrent()
        advanceTimeBy(10_000L)
        assertNull(finishedAt)
        assertEquals(
            listOf(NoticeHoldFrame(true, 4000L), NoticeHoldFrame(false, 3000L)),
            frames
        )
        gate.value = false
        advanceUntilIdle()
        assertEquals(11_000L + 3000L, finishedAt)
        assertEquals(NoticeHoldFrame(true, 3000L), frames.last())
    }

    @Test
    fun `a notice that arrives under an open panel waits without counting`() = runTest {
        val gate = MutableStateFlow(true)
        val frames = mutableListOf<NoticeHoldFrame>()
        var finishedAt: Long? = null
        launch {
            runNoticeHold(2000L, gate, { frames += it }, clock())
            finishedAt = testScheduler.currentTime
        }
        advanceTimeBy(60_000L)
        assertTrue(frames.isEmpty())
        assertNull(finishedAt)
        gate.value = false
        advanceUntilIdle()
        assertEquals(60_000L + 2000L, finishedAt)
        assertEquals(listOf(NoticeHoldFrame(true, 2000L)), frames)
    }

    @Test
    fun `several pauses add up to exactly the duration on screen`() = runTest {
        val gate = MutableStateFlow(false)
        var finishedAt: Long? = null
        launch {
            runNoticeHold(6000L, gate, {}, clock())
            finishedAt = testScheduler.currentTime
        }
        advanceTimeBy(1000L)
        gate.value = true
        advanceTimeBy(5000L)
        gate.value = false
        advanceTimeBy(2000L)
        gate.value = true
        advanceTimeBy(5000L)
        gate.value = false
        advanceUntilIdle()
        assertEquals(1000L + 5000L + 2000L + 5000L + 3000L, finishedAt)
    }

    @Test
    fun `a panel that opens and closes before the hold ends never shortens it`() = runTest {
        for (openAt in listOf(1L, 1999L, 3999L)) {
            val gate = MutableStateFlow(false)
            val start = testScheduler.currentTime
            var finishedAt: Long? = null
            launch {
                runNoticeHold(4000L, gate, {}, clock())
                finishedAt = testScheduler.currentTime
            }
            advanceTimeBy(openAt)
            gate.value = true
            advanceTimeBy(500L)
            gate.value = false
            advanceUntilIdle()
            assertEquals("open at $openAt", start + 4000L + 500L, finishedAt)
        }
    }

    @Test
    fun `an untimed hold shows and hides with the panel and never ends`() = runTest {
        val gate = MutableStateFlow(false)
        val frames = mutableListOf<NoticeHoldFrame>()
        val job = launch { runNoticeHold(null, gate, { frames += it }, clock()) }
        advanceTimeBy(100_000L)
        gate.value = true
        runCurrent()
        gate.value = false
        runCurrent()
        advanceTimeBy(100_000L)
        assertTrue(job.isActive)
        assertEquals(
            listOf(NoticeHoldFrame(true, null), NoticeHoldFrame(false, null), NoticeHoldFrame(true, null)),
            frames
        )
        job.cancel()
    }

    @Test
    fun `a paused notice keeps its place ahead of notices queued under the panel`() = runTest {
        val gate = MutableStateFlow(false)
        val host = InGameNoticeHost()
        val finished = mutableListOf<Pair<String, Long>>()
        fun notice(key: String) = InGameNotice(
            severity = NotificationSeverity.INFO,
            title = NotificationText.Raw(key),
            durationMs = 2000L,
            key = key
        )
        host.show(notice("first"))
        val driver = launch {
            while (true) {
                val entry = host.current ?: break
                runNoticeHold(entry.notice.durationMs, gate, {}, clock())
                finished += entry.notice.key.orEmpty() to testScheduler.currentTime
                host.finish(entry.id)
            }
        }
        advanceTimeBy(500L)
        gate.value = true
        runCurrent()
        host.show(notice("second"))
        host.show(notice("third"))
        advanceTimeBy(10_000L)
        assertTrue(finished.isEmpty())
        assertEquals("first", host.current?.notice?.key)
        gate.value = false
        advanceUntilIdle()
        assertEquals(
            listOf("first" to 10_500L + 1500L, "second" to 12_000L + 2000L, "third" to 14_000L + 2000L),
            finished
        )
        assertFalse(driver.isActive)
    }

    private fun TestScope.clock(): () -> Long = { testScheduler.currentTime }
}
