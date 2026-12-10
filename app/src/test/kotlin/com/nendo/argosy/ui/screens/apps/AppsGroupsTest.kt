package com.nendo.argosy.ui.screens.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsGroupsTest {

    private fun app(name: String, declaresGame: Boolean = false) =
        AppUi(packageName = name, label = name, declaresGame = declaresGame)

    @Test
    fun `an app starts in Games when it declares itself a game`() {
        assertTrue(isInGamesGroup("a", declaresGame = true, gameApps = emptySet(), nonGameApps = emptySet()))
        assertFalse(isInGamesGroup("a", declaresGame = false, gameApps = emptySet(), nonGameApps = emptySet()))
    }

    @Test
    fun `the player's move wins over what the app declares`() {
        assertFalse(isInGamesGroup("a", declaresGame = true, gameApps = emptySet(), nonGameApps = setOf("a")))
        assertTrue(isInGamesGroup("a", declaresGame = false, gameApps = setOf("a"), nonGameApps = emptySet()))
    }

    @Test
    fun `only apps that differ from their declaration are stored`() {
        val apps = listOf(app("game", true), app("moved-in"), app("moved-out", true), app("plain"))
        val overrides = groupOverrides(apps, gameCount = 2)
        assertEquals(setOf("moved-in"), overrides.gameApps)
        assertEquals(setOf("moved-out"), overrides.nonGameApps)
    }

    @Test
    fun `focus steps inside a group`() {
        assertEquals(1, appsGridStep(0, FocusDirection.RIGHT, gameCount = 5, total = 12, columns = 3))
        assertEquals(3, appsGridStep(0, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
        assertEquals(0, appsGridStep(3, FocusDirection.UP, gameCount = 5, total = 12, columns = 3))
        assertNull(appsGridStep(3, FocusDirection.LEFT, gameCount = 5, total = 12, columns = 3))
        assertNull(appsGridStep(2, FocusDirection.RIGHT, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `right stops at the end of a short last row`() {
        assertNull(appsGridStep(4, FocusDirection.RIGHT, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `down from the last Games row lands in Apps on the same column`() {
        assertEquals(6, appsGridStep(4, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
        assertEquals(5, appsGridStep(3, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `down toward a short last row lands on its last cell`() {
        assertEquals(4, appsGridStep(2, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `up from the first Apps row lands in the last Games row`() {
        assertEquals(3, appsGridStep(5, FocusDirection.UP, gameCount = 5, total = 12, columns = 3))
        assertEquals(4, appsGridStep(7, FocusDirection.UP, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `up from the top row and down from the bottom row leave the grid`() {
        assertNull(appsGridStep(1, FocusDirection.UP, gameCount = 5, total = 12, columns = 3))
        assertNull(appsGridStep(11, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
        assertNull(appsGridStep(0, FocusDirection.UP, gameCount = 0, total = 4, columns = 3))
    }

    @Test
    fun `a lifted app steps inside its group`() {
        assertEquals(
            AppsReorderMove(toIndex = 1, gameCount = 5),
            appsReorderStep(2, FocusDirection.LEFT, gameCount = 5, total = 12, columns = 3)
        )
        assertEquals(
            AppsReorderMove(toIndex = 9, gameCount = 5),
            appsReorderStep(6, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3)
        )
    }

    @Test
    fun `left over the line moves the first app into Games`() {
        assertEquals(
            AppsReorderMove(toIndex = 5, gameCount = 6),
            appsReorderStep(5, FocusDirection.LEFT, gameCount = 5, total = 12, columns = 3)
        )
    }

    @Test
    fun `right over the line moves the last game into Apps`() {
        assertEquals(
            AppsReorderMove(toIndex = 4, gameCount = 4),
            appsReorderStep(4, FocusDirection.RIGHT, gameCount = 5, total = 12, columns = 3)
        )
    }

    @Test
    fun `up over the line appends the app to Games`() {
        assertEquals(
            AppsReorderMove(toIndex = 5, gameCount = 6),
            appsReorderStep(7, FocusDirection.UP, gameCount = 5, total = 12, columns = 3)
        )
        assertEquals(
            AppsReorderMove(toIndex = 0, gameCount = 1),
            appsReorderStep(2, FocusDirection.UP, gameCount = 0, total = 4, columns = 3)
        )
    }

    @Test
    fun `down over the line puts the game first in Apps`() {
        assertEquals(
            AppsReorderMove(toIndex = 4, gameCount = 4),
            appsReorderStep(3, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3)
        )
    }

    @Test
    fun `a lifted app stops at the outer edges`() {
        assertNull(appsReorderStep(0, FocusDirection.LEFT, gameCount = 5, total = 12, columns = 3))
        assertNull(appsReorderStep(1, FocusDirection.UP, gameCount = 5, total = 12, columns = 3))
        assertNull(appsReorderStep(11, FocusDirection.RIGHT, gameCount = 5, total = 12, columns = 3))
        assertNull(appsReorderStep(11, FocusDirection.DOWN, gameCount = 5, total = 12, columns = 3))
    }

    @Test
    fun `grid items count the headers above them`() {
        assertEquals(1, appsGridItemIndex(0, gameCount = 5, showsGamesHeader = true, showsAppsHeader = true))
        assertEquals(7, appsGridItemIndex(5, gameCount = 5, showsGamesHeader = true, showsAppsHeader = true))
        assertEquals(1, appsGridItemIndex(0, gameCount = 0, showsGamesHeader = false, showsAppsHeader = true))
        assertEquals(3, appsGridItemIndex(3, gameCount = 5, showsGamesHeader = false, showsAppsHeader = false))
    }
}
