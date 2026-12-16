package com.nendo.argosy.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsQuickNavigationSwapTest {

    private val shoulders = setOf(
        InputMethod.PREV_SECTION, InputMethod.NEXT_SECTION,
        InputMethod.PREV_TRIGGER, InputMethod.NEXT_TRIGGER
    )

    private fun deep(method: InputMethod, quickNavigation: Boolean) =
        pageMethod(method, quickNavigation, railStepsShoulders = false)

    private fun top(method: InputMethod, quickNavigation: Boolean) =
        pageMethod(method, quickNavigation, railStepsShoulders = true)

    @Test
    fun `on a deep page with quick navigation off every press reaches the page unchanged`() {
        InputMethod.entries.forEach { assertEquals(it, deep(it, quickNavigation = false)) }
    }

    @Test
    fun `on a deep page with quick navigation on the triggers reach the page as the bumpers`() {
        assertEquals(InputMethod.PREV_SECTION, deep(InputMethod.PREV_TRIGGER, quickNavigation = true))
        assertEquals(InputMethod.NEXT_SECTION, deep(InputMethod.NEXT_TRIGGER, quickNavigation = true))
    }

    @Test
    fun `on a deep page with quick navigation on the bumpers reach the page as the triggers`() {
        assertEquals(InputMethod.PREV_TRIGGER, deep(InputMethod.PREV_SECTION, quickNavigation = true))
        assertEquals(InputMethod.NEXT_TRIGGER, deep(InputMethod.NEXT_SECTION, quickNavigation = true))
    }

    @Test
    fun `on a top-level page the pair the rail leaves free jumps groups in both modes`() {
        listOf(false, true).forEach { quickNavigation ->
            assertEquals(InputMethod.PREV_SECTION, top(InputMethod.PREV_TRIGGER, quickNavigation))
            assertEquals(InputMethod.NEXT_SECTION, top(InputMethod.NEXT_TRIGGER, quickNavigation))
            assertEquals(InputMethod.PREV_SECTION, top(InputMethod.PREV_SECTION, quickNavigation))
            assertEquals(InputMethod.NEXT_SECTION, top(InputMethod.NEXT_SECTION, quickNavigation))
        }
    }

    @Test
    fun `nothing but the shoulder pairs ever changes`() {
        listOf(false, true).forEach { quickNavigation ->
            InputMethod.entries.filterNot { it in shoulders }.forEach {
                assertEquals(it, deep(it, quickNavigation))
                assertEquals(it, top(it, quickNavigation))
            }
        }
    }
}
