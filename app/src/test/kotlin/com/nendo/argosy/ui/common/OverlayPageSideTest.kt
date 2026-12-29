package com.nendo.argosy.ui.common

import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OverlayPageSideTest {

    private val leftPlaces = setOf(
        OverlayPlace.TOP_LEFT,
        OverlayPlace.LEFT_WALL_TOP,
        OverlayPlace.LEFT_WALL_BOTTOM,
        OverlayPlace.BOTTOM_LEFT
    )

    private fun pageWith(group: OverlayGroup, place: OverlayPlace): OverlayPageUi {
        val base = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED)
        return OverlayPageUi(layout = base.withPlacement(group, base.placement(group).atPlace(place)))
    }

    private fun focusOn(page: OverlayPageUi, row: OverlayPageRow) = OverlayPageFocus(page.rows.indexOf(row))

    @Test
    fun `a group on a left place stands on the in-game menu side and off the quick panel side`() {
        OverlayGroup.entries.forEach { group ->
            OverlayPlace.entries.forEach { place ->
                val page = pageWith(group, place)
                val rows = listOfNotNull(OverlayPageRow.Position(group), OverlayPageRow.Readouts(group).takeIf { group.hasReadouts })
                assertEquals(rows, page.rows.filter { it.groupOrNull() == group })
                rows.forEach { row ->
                    val focus = focusOn(page, row)
                    val onLeft = place in leftPlaces
                    assertEquals("$group $place $row start", onLeft, page.focusedGroupOnStartSide(focus))
                    assertEquals("$group $place $row sheet", !onLeft, page.focusedGroupOnSheetSide(focus))
                }
            }
        }
    }

    private fun pageWithBoth(stats: OverlayPlace, performance: OverlayPlace): OverlayPageUi {
        val base = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED)
        val placed = base
            .withPlacement(OverlayGroup.STATS, base.stats.atPlace(stats))
            .withPlacement(OverlayGroup.PERFORMANCE, base.performance.atPlace(performance))
        return OverlayPageUi(layout = placed)
    }

    @Test
    fun `focus off a group row follows the side every group stands on, and neither side when they split`() {
        OverlayPlace.entries.forEach { stats ->
            OverlayPlace.entries.forEach { performance ->
                val page = pageWithBoth(stats, performance)
                val bothLeft = stats in leftPlaces && performance in leftPlaces
                val bothRight = stats !in leftPlaces && performance !in leftPlaces
                listOf(OverlayPageRow.Detail, OverlayPageRow.Style, OverlayPageRow.Drag).forEach { row ->
                    val focus = focusOn(page, row)
                    assertEquals("$stats $performance $row start", bothLeft, page.focusedGroupOnStartSide(focus))
                    assertEquals("$stats $performance $row sheet", bothRight, page.focusedGroupOnSheetSide(focus))
                }
            }
        }
    }

    @Test
    fun `focus on a group row follows that group even when the other group stands opposite`() {
        val page = pageWithBoth(OverlayPlace.TOP_LEFT, OverlayPlace.TOP_RIGHT)
        val statsFocus = focusOn(page, OverlayPageRow.Position(OverlayGroup.STATS))
        val performanceFocus = focusOn(page, OverlayPageRow.Position(OverlayGroup.PERFORMANCE))
        assertEquals(true, page.focusedGroupOnStartSide(statsFocus))
        assertFalse(page.focusedGroupOnSheetSide(statsFocus))
        assertEquals(true, page.focusedGroupOnSheetSide(performanceFocus))
        assertFalse(page.focusedGroupOnStartSide(performanceFocus))
    }
}
