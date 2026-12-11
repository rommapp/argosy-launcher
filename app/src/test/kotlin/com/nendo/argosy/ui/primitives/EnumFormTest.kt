package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Test

class EnumFormTest {

    @Test
    fun `an option costs its length plus three`() {
        assertEquals(11, pillOptionCost("Bilinear"))
    }

    @Test
    fun `a short option never costs less than seven`() {
        assertEquals(7, pillOptionCost("5"))
        assertEquals(7, pillOptionCost("CRT"))
        assertEquals(7, pillOptionCost("Grid"))
    }

    @Test
    fun `an option of five characters is the first to cost more than the minimum`() {
        assertEquals(8, pillOptionCost("Large"))
    }

    @Test
    fun `two short words cost fourteen`() {
        assertEquals(14, pillCost(listOf("Grid", "List")))
    }

    @Test
    fun `three density words cost thirty`() {
        assertEquals(30, pillCost(listOf("Compact", "Normal", "Spacious")))
    }

    @Test
    fun `five short counts cost thirty five`() {
        assertEquals(35, pillCost(listOf("5", "10", "20", "30", "40")))
    }

    @Test
    fun `a set at the wide budget is a pill and one over it is a list`() {
        val atBudget = listOf("1234567", "1234567", "1234567", "1234567")
        val overBudget = listOf("1234567", "1234567", "1234567", "12345678")
        assertEquals(40, pillCost(atBudget))
        assertEquals(EnumForm.Pill, enumForm(atBudget, EnumHost.Wide))
        assertEquals(41, pillCost(overBudget))
        assertEquals(EnumForm.List, enumForm(overBudget, EnumHost.Wide))
    }

    @Test
    fun `a set at the narrow budget is a pill and one over it is a list`() {
        val atBudget = listOf("Quiet", "Smart", "Sport", "Custom")
        val overBudget = listOf("Quiet", "Smart", "Sport", "Customs")
        assertEquals(33, pillCost(atBudget))
        assertEquals(EnumForm.Pill, enumForm(atBudget, EnumHost.Narrow))
        assertEquals(EnumForm.List, enumForm(overBudget, EnumHost.Narrow))
    }

    @Test
    fun `five short counts are a pill in a wide host and a list in a narrow one`() {
        val counts = listOf("5", "10", "20", "30", "40")
        assertEquals(EnumForm.Pill, enumForm(counts, EnumHost.Wide))
        assertEquals(EnumForm.List, enumForm(counts, EnumHost.Narrow))
    }

    @Test
    fun `four filter names are a list in both hosts`() {
        val filters = listOf("Nearest", "Bilinear", "Sharp bilinear", "CRT")
        assertEquals(EnumForm.List, enumForm(filters, EnumHost.Wide))
        assertEquals(EnumForm.List, enumForm(filters, EnumHost.Narrow))
    }

    @Test
    fun `width decides, so many short options stay a pill where few long ones do not`() {
        val ratios = listOf("16:9", "4:3", "3:2", "1:1", "21:9")
        val words = listOf("Performance", "Balanced mode", "Battery saver")
        assertEquals(EnumForm.Pill, enumForm(ratios, EnumHost.Wide))
        assertEquals(EnumForm.List, enumForm(words, EnumHost.Wide))
    }

    @Test
    fun `the wide host is the default`() {
        val counts = listOf("5", "10", "20", "30", "40")
        assertEquals(enumForm(counts, EnumHost.Wide), enumForm(counts))
    }

    @Test
    fun `a character outside the basic plane counts once`() {
        assertEquals(pillOptionCost("ABCDEFGH"), pillOptionCost("ABCDEFG🎮"))
    }

    @Test
    fun `an empty set is a pill`() {
        assertEquals(EnumForm.Pill, enumForm(emptyList(), EnumHost.Narrow))
    }
}
