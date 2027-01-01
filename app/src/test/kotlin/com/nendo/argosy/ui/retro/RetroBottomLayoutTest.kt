package com.nendo.argosy.ui.retro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroBottomLayoutTest {

    private val widths = listOf(360, 413, 480, 640, 853)

    @Test
    fun `without a dock the buttons keep their size`() {
        widths.forEach { assertEquals(150, RetroBottomLayout(it).pillWidth) }
        assertEquals(listOf(40, 450), RetroBottomLayout(640).pillLefts)
    }

    @Test
    fun `the dock grows to eight apps and the buttons give way`() {
        val layouts = (3..8).map { RetroBottomLayout(413, dockApps = it) }

        assertEquals((3..8).map(RetroDockSize::width), layouts.map { it.dockWidth })
        layouts.zipWithNext { fewer, more ->
            assertTrue(more.dockWidth > fewer.dockWidth)
            assertTrue(more.pillWidth < fewer.pillWidth)
        }
        assertEquals(layouts.last(), RetroBottomLayout(413, dockApps = 20).copy(dockApps = 8))
        assertEquals(layouts.last().dockWidth, RetroBottomLayout(413, dockApps = 20).dockWidth)
        assertEquals(layouts.last().pillWidth, RetroBottomLayout(413, dockApps = 20).pillWidth)
    }

    @Test
    fun `a wide bar holds eight apps without touching its buttons`() {
        assertEquals(150, RetroBottomLayout(853, dockApps = 8).pillWidth)
    }

    @Test
    fun `the buttons stay clear of the dock and inside the bar`() {
        widths.forEach { width ->
            listOf(0, 3, 6, 8, 20).forEach { apps ->
                val layout = RetroBottomLayout(width, apps)
                val dockLeft = (width - layout.dockWidth) / 2

                assertTrue(layout.pillLefts.first() >= 0)
                assertTrue(layout.pillLefts.first() + layout.pillWidth < dockLeft)
                assertTrue(dockLeft + layout.dockWidth < layout.pillLefts.last())
                assertTrue(layout.pillLefts.last() + layout.pillWidth <= width)
            }
        }
    }
}
