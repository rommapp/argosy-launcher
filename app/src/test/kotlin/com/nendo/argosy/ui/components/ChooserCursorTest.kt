package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ChooserCursorTest {

    private data class Row(val name: String, val header: Boolean = false)

    private val rows = listOf(
        Row("group", header = true),
        Row("a"),
        Row("b"),
        Row("c")
    )

    private fun cursor(current: String?) = initialChoiceIndex(
        rows,
        isCurrent = { it.name == current },
        isChoosable = { !it.header }
    )

    @Test
    fun `the cursor opens on the choice in effect`() {
        assertEquals(1, cursor("a"))
        assertEquals(2, cursor("b"))
        assertEquals(3, cursor("c"))
    }

    @Test
    fun `with no choice in effect the cursor opens on the first choosable row`() {
        assertEquals(1, cursor(null))
    }

    @Test
    fun `a header that matches is never where the cursor opens`() {
        assertEquals(1, cursor("group"))
    }

    @Test
    fun `an empty list opens at zero`() {
        assertEquals(0, initialChoiceIndex(emptyList<Row>(), isCurrent = { true }))
    }

    @Test
    fun `the first current row wins when several match`() {
        assertEquals(2, initialChoiceIndex(rows, isCurrent = { it.name == "b" || it.name == "c" }))
    }
}
