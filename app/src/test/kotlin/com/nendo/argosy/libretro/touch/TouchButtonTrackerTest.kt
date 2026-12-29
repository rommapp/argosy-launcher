package com.nendo.argosy.libretro.touch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class TouchButtonTrackerTest {

    private val events = mutableListOf<String>()
    private val tracker = TouchButtonTracker(
        buttonAt = { point ->
            listOf("a" to Rect(0f, 0f, 10f, 10f), "b" to Rect(20f, 0f, 30f, 10f)).find { it.second.contains(point) }?.first
        },
        onPress = { events += "+$it" },
        onRelease = { events += "-$it" }
    )

    @Test
    fun `sliding from one button to the next releases the first and presses the second`() {
        tracker.update(1, Offset(5f, 5f), pressed = true)
        tracker.update(1, Offset(15f, 5f), pressed = true)
        tracker.update(1, Offset(25f, 5f), pressed = true)
        tracker.update(1, Offset(25f, 5f), pressed = false)
        assertEquals(listOf("+a", "-a", "+b", "-b"), events)
    }

    @Test
    fun `a button held by two fingers is released with the last one`() {
        tracker.update(1, Offset(5f, 5f), pressed = true)
        tracker.update(2, Offset(6f, 5f), pressed = true)
        tracker.update(1, Offset(5f, 5f), pressed = false)
        assertEquals(listOf("+a"), events)
        tracker.update(2, Offset(6f, 5f), pressed = false)
        assertEquals(listOf("+a", "-a"), events)
    }

    @Test
    fun `everything held is released when the controls go away`() {
        tracker.update(1, Offset(5f, 5f), pressed = true)
        tracker.update(2, Offset(25f, 5f), pressed = true)
        tracker.releaseAll()
        tracker.releaseAll()
        assertEquals(listOf("+a", "+b", "-a", "-b"), events)
    }
}
