package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPageSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val INTERVAL_MS = 3000L

@OptIn(ExperimentalCoroutinesApi::class)
class SectionMusicFollowerTest {

    private val trackA = GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/a.ogg")
    private val trackB = GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/b.ogg")
    private val trackC = GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/c.ogg")

    private var state = CustomGridState(
        columns = 3,
        rows = 3,
        scrollAxis = HomeScrollAxis.VERTICAL,
        sectionSettings = mapOf(0 to trackA, 4 to trackB, 8 to trackC, 12 to trackC)
    )

    private val heardChanges = mutableListOf<Int?>()

    private fun TestScope.follower() = SectionMusicFollower(
        scope = this,
        clock = { testScheduler.currentTime },
        intervalMs = INTERVAL_MS,
        read = { state },
        setHeard = { start ->
            state = state.copy(heardSectionStart = start)
            heardChanges += start
        },
        onHeardChanged = {}
    )

    private fun cursorAt(line: Int) {
        state = state.copy(cell = GridCell(0, line))
    }

    @Test
    fun `the delay is zero before any pickup and once the interval has passed`() {
        assertEquals(0L, sectionMusicDelay(nowMs = 500L, lastPickupMs = null, intervalMs = INTERVAL_MS))
        assertEquals(0L, sectionMusicDelay(nowMs = 4000L, lastPickupMs = 1000L, intervalMs = INTERVAL_MS))
        assertEquals(0L, sectionMusicDelay(nowMs = 9000L, lastPickupMs = 1000L, intervalMs = INTERVAL_MS))
    }

    @Test
    fun `the delay is what is left of the interval since the last pickup`() {
        assertEquals(2000L, sectionMusicDelay(nowMs = 2000L, lastPickupMs = 1000L, intervalMs = INTERVAL_MS))
        assertEquals(INTERVAL_MS, sectionMusicDelay(nowMs = 1000L, lastPickupMs = 1000L, intervalMs = INTERVAL_MS))
    }

    @Test
    fun `music changes with the kind, and with the track only for a theme`() {
        val global = GridPageSettings()
        val tile = GridPageSettings(audioKind = PageAudioKind.TILE, audioPath = "/x")

        assertTrue(sectionMusicChanges(trackA, trackB))
        assertTrue(sectionMusicChanges(global, trackA))
        assertFalse(sectionMusicChanges(trackA, trackA.copy(dimPercent = 50)))
        assertFalse(sectionMusicChanges(global, GridPageSettings(audioPath = "/ignored")))
        assertFalse(sectionMusicChanges(tile, tile.copy(audioPath = "/y")))
    }

    @Test
    fun `the first section is picked up at once`() = runTest {
        val follower = follower()
        cursorAt(1)

        follower.follow()

        assertEquals(listOf<Int?>(0), heardChanges)
    }

    @Test
    fun `a run through several sections picks up one track and ends on the last`() = runTest {
        val follower = follower()
        cursorAt(1)
        follower.follow()
        advanceTimeBy(500L)

        cursorAt(5)
        follower.follow()
        cursorAt(9)
        follower.follow()
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(listOf<Int?>(0), heardChanges)

        advanceTimeBy(INTERVAL_MS)
        runCurrent()
        assertEquals(listOf<Int?>(0, 8), heardChanges)
    }

    @Test
    fun `a section with the same track takes over without waiting`() = runTest {
        val follower = follower()
        cursorAt(9)
        follower.follow()

        cursorAt(13)
        follower.follow()

        assertEquals(listOf<Int?>(8, 12), heardChanges)
    }

    @Test
    fun `a paged grid hands nothing over`() = runTest {
        val follower = follower()
        state = state.copy(scrollAxis = null)

        follower.follow()

        assertTrue(heardChanges.isEmpty())
    }
}
