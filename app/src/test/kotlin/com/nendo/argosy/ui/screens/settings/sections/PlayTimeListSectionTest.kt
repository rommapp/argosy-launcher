package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.components.playBarFraction
import com.nendo.argosy.ui.screens.settings.PlayTimeEntryUi
import com.nendo.argosy.ui.screens.settings.PlayTimeState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlayTimeListSectionTest {

    private fun game(id: Long, activeMs: Long) = PlayTimeEntryUi(
        key = id.toString(),
        name = "Game $id",
        activeMs = activeMs,
        sessionCount = 1,
        lastPlayed = Instant.EPOCH
    )

    private fun gamesState(focusedIndex: Int, deleteFocusIndex: Int?) = SettingsUiState(
        currentSection = SettingsSection.PLAY_TIME_GAMES,
        focusedIndex = focusedIndex,
        playTime = PlayTimeState(
            games = listOf(game(1, 300L), game(2, 200L)),
            deleteRecordsFocusIndex = deleteFocusIndex
        )
    )

    @Test
    fun `the head of a games list is the sort stop and the rows follow it`() {
        val items = PlayTimeListItem.buildItems(listOf(game(1, 300L)), sortable = true)

        assertTrue((items[0] as PlayTimeListItem.Head).sortable)
        assertTrue(items[0].isFocusable)
        assertTrue(items[1] is PlayTimeListItem.Row)
    }

    @Test
    fun `an empty list has a head that takes no focus and one empty state`() {
        val items = PlayTimeListItem.buildItems(emptyList(), sortable = true)

        assertFalse(items[0].isFocusable)
        assertEquals(listOf<PlayTimeListItem>(PlayTimeListItem.EmptyState), items.drop(1))
    }

    @Test
    fun `delete records holds focus only beside the row it was reached from`() {
        assertTrue(playTimeDeleteRecordsFocused(gamesState(focusedIndex = 1, deleteFocusIndex = 1)))
        assertFalse(playTimeDeleteRecordsFocused(gamesState(focusedIndex = 2, deleteFocusIndex = 1)))
        assertFalse(playTimeDeleteRecordsFocused(gamesState(focusedIndex = 1, deleteFocusIndex = null)))
    }

    @Test
    fun `delete records takes no focus from the sort stop`() {
        assertFalse(playTimeDeleteRecordsFocused(gamesState(focusedIndex = 0, deleteFocusIndex = 0)))
    }

    @Test
    fun `the bar is the share of the longest row and a played row keeps a sliver`() {
        assertEquals(1f, playBarFraction(value = 300L, maxValue = 300L, minFraction = 0.02f), 0f)
        assertEquals(0.5f, playBarFraction(value = 150L, maxValue = 300L, minFraction = 0.02f), 0f)
        assertEquals(0.02f, playBarFraction(value = 1L, maxValue = 300L, minFraction = 0.02f), 0f)
        assertEquals(0f, playBarFraction(value = 0L, maxValue = 300L, minFraction = 0.02f), 0f)
        assertEquals(0f, playBarFraction(value = 10L, maxValue = 0L, minFraction = 0.02f), 0f)
    }
}
