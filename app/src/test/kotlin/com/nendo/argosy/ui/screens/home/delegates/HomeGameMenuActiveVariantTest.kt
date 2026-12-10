package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.gameoptions.GameOptionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeGameMenuActiveVariantTest {

    private val game = homeGame()

    private fun ids(hasSiblingGroup: Boolean, layoutKind: HomeLayoutKind = HomeLayoutKind.CAROUSEL) = homeOptionRows(
        homeMenuState(game).copy(gameMenuHasSiblingGroup = hasSiblingGroup, layoutKind = layoutKind),
        game
    ).map { it.id }

    @Test
    fun `the active variant row is hidden for a single-member group`() {
        assertFalse(ids(hasSiblingGroup = false).contains(GameOptionId.ACTIVE_VARIANT))
    }

    @Test
    fun `the active variant row follows add to collection and precedes refresh`() {
        val rows = ids(hasSiblingGroup = true)
        val index = rows.indexOf(GameOptionId.ACTIVE_VARIANT)

        assertEquals(GameOptionId.ADD_TO_COLLECTION, rows[index - 1])
        assertEquals(GameOptionId.REFRESH_DATA, rows[index + 1])
    }

    @Test
    fun `details, favorite and add to collection are on every home layout`() {
        for (kind in HomeLayoutKind.entries) {
            val rows = ids(hasSiblingGroup = false, layoutKind = kind)

            assertEquals(
                listOf(GameOptionId.DETAILS, GameOptionId.FAVORITE, GameOptionId.ADD_TO_COLLECTION),
                rows.filter {
                    it == GameOptionId.DETAILS || it == GameOptionId.FAVORITE || it == GameOptionId.ADD_TO_COLLECTION
                }
            )
        }
    }

    @Test
    fun `edit home is the last row on the custom grid and absent elsewhere`() {
        assertEquals(GameOptionId.EDIT_HOME, ids(hasSiblingGroup = false, layoutKind = HomeLayoutKind.CUSTOM_GRID).last())
        for (kind in HomeLayoutKind.entries - HomeLayoutKind.CUSTOM_GRID) {
            assertFalse(ids(hasSiblingGroup = false, layoutKind = kind).contains(GameOptionId.EDIT_HOME))
        }
    }
}
