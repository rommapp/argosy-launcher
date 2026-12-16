package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.repository.MIN_DISPLAY_MS
import com.nendo.argosy.ui.screens.settings.PlayTimeEntryUi
import com.nendo.argosy.ui.screens.settings.PlayTimeSessionUi
import com.nendo.argosy.ui.screens.settings.PlayTimeTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlayTimeTabsTest {

    private fun session(id: Long, activeMs: Long) = PlayTimeSessionUi(
        id = id,
        gameId = 1L,
        gameTitle = "Game",
        platformSlug = "snes",
        platformName = "SNES",
        startTime = Instant.EPOCH,
        activeMs = activeMs,
        deviceName = "Device",
        isThisDevice = true
    )

    private fun device(key: String, name: String) = PlayTimeEntryUi(
        key = key,
        name = name,
        activeMs = 1L,
        sessionCount = 1,
        lastPlayed = Instant.EPOCH
    )

    @Test
    fun `a session under the floor is a false start and is not counted`() {
        val counted = playTimeCountedSessions(
            listOf(session(1, MIN_DISPLAY_MS - 1), session(2, MIN_DISPLAY_MS), session(3, MIN_DISPLAY_MS * 5))
        )

        assertEquals(listOf(MIN_DISPLAY_MS, MIN_DISPLAY_MS * 5), counted)
    }

    @Test
    fun `the typical session is the middle length`() {
        assertEquals(30L, playTimeMedian(listOf(90L, 10L, 30L)))
        assertEquals(20L, playTimeMedian(listOf(10L, 30L)))
        assertEquals(7L, playTimeMedian(listOf(7L)))
        assertEquals(0L, playTimeMedian(emptyList()))
    }

    @Test
    fun `one marathon session does not move the typical session`() {
        assertEquals(30L, playTimeMedian(listOf(20L, 30L, 40L)))
        assertEquals(30L, playTimeMedian(listOf(20L, 30L, 40_000L)))
    }

    @Test
    fun `left and right on the strip stop at either end`() {
        assertEquals(PlayTimeTab.HOURS, playTimeSteppedTab(PlayTimeTab.CALENDAR, 1, wrap = false))
        assertEquals(PlayTimeTab.DEVICES, playTimeSteppedTab(PlayTimeTab.GAMES, -1, wrap = false))
        assertNull(playTimeSteppedTab(PlayTimeTab.CALENDAR, -1, wrap = false))
        assertNull(playTimeSteppedTab(PlayTimeTab.GAMES, 1, wrap = false))
    }

    @Test
    fun `the shoulders wrap the strip`() {
        assertEquals(PlayTimeTab.GAMES, playTimeSteppedTab(PlayTimeTab.CALENDAR, -1, wrap = true))
        assertEquals(PlayTimeTab.CALENDAR, playTimeSteppedTab(PlayTimeTab.GAMES, 1, wrap = true))
    }

    @Test
    fun `only the current tab's figure is laid out`() {
        val state = PlayTimeLayoutState(isLoading = false, isEmpty = false, tab = PlayTimeTab.DEVICES)
        val visible = playTimeLayout.visibleItems(state)

        assertTrue(visible.contains(PlayTimeItem.DevicesCard))
        assertFalse(visible.contains(PlayTimeItem.CalendarCard))
        assertFalse(visible.contains(PlayTimeItem.WaveformCard))
        assertFalse(visible.contains(PlayTimeItem.PlatformsCard))
        assertFalse(visible.contains(PlayTimeItem.MosaicCard))
    }

    @Test
    fun `every tab's figure is one focus stop that A acts on`() {
        PlayTimeTab.entries.forEach { tab ->
            val state = PlayTimeLayoutState(isLoading = false, isEmpty = false, tab = tab)
            val figure = playTimeLayout.focusableItems(state)[1]

            assertTrue(playTimeConfirmActionOf(figure) != null)
        }
    }

    @Test
    fun `the platform, device and game figures open their full lists`() {
        assertEquals(PlayTimeConfirmAction.OPEN, playTimeConfirmActionOf(PlayTimeItem.PlatformsCard))
        assertEquals(PlayTimeConfirmAction.OPEN, playTimeConfirmActionOf(PlayTimeItem.DevicesCard))
        assertEquals(PlayTimeConfirmAction.OPEN, playTimeConfirmActionOf(PlayTimeItem.MosaicCard))
    }

    @Test
    fun `the figure fills the height under the tabs less the foot and never collapses`() {
        assertEquals(450f, playTimeFigureHeight(viewport = 494f, foot = 44f, min = 300f), 0f)
        assertEquals(300f, playTimeFigureHeight(viewport = 320f, foot = 44f, min = 300f), 0f)
    }

    @Test
    fun `the tab row is the focus stop above the figure`() {
        val state = PlayTimeLayoutState(isLoading = false, isEmpty = false, tab = PlayTimeTab.CALENDAR)
        val focusable = playTimeLayout.focusableItems(state)

        assertEquals(PlayTimeItem.TabRow, focusable[0])
        assertEquals(PlayTimeItem.CalendarCard, focusable[1])
    }

    @Test
    fun `a player with no history keeps the sync rows and has no tabs`() {
        val state = PlayTimeLayoutState(isLoading = false, isEmpty = true)
        val visible = playTimeLayout.visibleItems(state)

        assertTrue(visible.contains(PlayTimeItem.EmptyState))
        assertTrue(visible.contains(PlayTimeItem.RefreshFromRomm))
        assertFalse(visible.contains(PlayTimeItem.TabRow))
        assertFalse(visible.contains(PlayTimeItem.MosaicCard))
    }

    @Test
    fun `devices that share a name are told apart and unique names are not`() {
        val names = playTimeDuplicateNames(
            listOf(device("a", "AYN Thor"), device("b", "AYN Thor"), device("c", "Odin 3"))
        )

        assertEquals(setOf("AYN Thor"), names)
    }
}
