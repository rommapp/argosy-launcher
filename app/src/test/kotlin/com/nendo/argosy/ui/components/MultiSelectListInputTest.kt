package com.nendo.argosy.ui.components

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiSelectListInputTest {

    private val toggled = mutableListOf<Int>()
    private var dismissals = 0

    private fun list(options: Int = 3) = MultiSelectListInput(
        optionCount = { options },
        onToggle = { toggled += it },
        onDismiss = { dismissals++ }
    )

    @Test
    fun `A flips the focused option and leaves the list open`() {
        val input = list()
        input.onDown()

        assertEquals(InputResult.handled(SoundType.TOGGLE), input.onConfirm())
        assertEquals(InputResult.handled(SoundType.TOGGLE), input.onConfirm())

        assertEquals(listOf(1, 1), toggled)
        assertEquals(1, input.focusedIndex)
        assertEquals(0, dismissals)
    }

    @Test
    fun `Back closes the list and flips nothing`() {
        assertEquals(InputResult.handled(SoundType.CLOSE_MODAL), list().onBack())

        assertEquals(1, dismissals)
        assertEquals(emptyList<Int>(), toggled)
    }

    @Test
    fun `a tap flips the option it lands on, focuses it and leaves the list open`() {
        val input = list()
        input.tap(2)

        assertEquals(listOf(2), toggled)
        assertEquals(2, input.focusedIndex)
        assertEquals(0, dismissals)
    }

    @Test
    fun `Up and Down wrap at both ends`() {
        val input = list()

        input.onUp()
        assertEquals(2, input.focusedIndex)
        input.onDown()
        assertEquals(0, input.focusedIndex)
    }

    @Test
    fun `an empty list has nothing to flip and still closes`() {
        val input = list(options = 0)
        input.onDown()

        assertEquals(InputResult.handled(SoundType.BOUNDARY), input.onConfirm())
        assertEquals(emptyList<Int>(), toggled)
        input.onBack()
        assertEquals(1, dismissals)
    }

    @Test
    fun `no other button reaches the page behind the list`() {
        val input = list()

        listOf(
            input.onLeft(), input.onRight(), input.onMenu(), input.onSecondaryAction(), input.onContextMenu(),
            input.onPrevSection(), input.onNextSection(), input.onPrevTrigger(), input.onNextTrigger(),
            input.onSelect(), input.onLeftStickClick(), input.onRightStickClick(), input.onLongConfirm()
        ).forEach { assertEquals(InputResult.HANDLED, it) }
        assertEquals(emptyList<Int>(), toggled)
    }
}
