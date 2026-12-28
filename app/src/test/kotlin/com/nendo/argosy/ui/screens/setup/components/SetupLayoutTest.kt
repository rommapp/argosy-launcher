package com.nendo.argosy.ui.screens.setup.components

import com.nendo.argosy.ui.theme.AspectRatioClass
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupLayoutTest {

    @Test
    fun `a wide screen without room for two columns stacks the page`() {
        assertEquals(SetupLayout.STANDARD, setupLayoutFor(AspectRatioClass.WIDE, widthUnits = 508))
        assertEquals(SetupLayout.STANDARD, setupLayoutFor(AspectRatioClass.ULTRA_WIDE, widthUnits = 639))
    }

    @Test
    fun `a wide screen with room keeps the heading beside the choices`() {
        assertEquals(SetupLayout.WIDE, setupLayoutFor(AspectRatioClass.WIDE, widthUnits = 640))
        assertEquals(SetupLayout.WIDE, setupLayoutFor(AspectRatioClass.WIDE, widthUnits = 1280))
    }

    @Test
    fun `other shapes keep their layout at any width`() {
        listOf(387, 1280).forEach { width ->
            assertEquals(SetupLayout.STANDARD, setupLayoutFor(AspectRatioClass.STANDARD, width))
            assertEquals(SetupLayout.TALL, setupLayoutFor(AspectRatioClass.TALL, width))
        }
    }
}
