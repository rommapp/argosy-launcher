package com.nendo.argosy.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderChainFocusTest {

    private val chain = listOf(
        ShaderStackEntry("crt", "CRT"),
        ShaderStackEntry("sharp", "Sharp"),
        ShaderStackEntry("fxaa", "FXAA")
    )

    private val param = ShaderParamDef("p", "P", initial = 0f, min = 0f, max = 1f, step = 0.1f)

    @Test
    fun `the tab row stops at the first shader and at the add tab`() {
        assertEquals(1, shaderTabStep(current = 0, delta = 1, shaderCount = 3))
        assertEquals(3, shaderTabStep(current = 2, delta = 1, shaderCount = 3))
        assertNull(shaderTabStep(current = 3, delta = 1, shaderCount = 3))
        assertNull(shaderTabStep(current = 0, delta = -1, shaderCount = 3))
        assertEquals(2, shaderTabStep(current = 3, delta = -1, shaderCount = 3))
    }

    @Test
    fun `an empty chain has only the add tab`() {
        val state = ShaderStackState()

        assertTrue(state.isAddTabFocused)
        assertEquals(0, state.tabFocusIndex)
        assertNull(shaderTabStep(current = 0, delta = 1, shaderCount = 0))
        assertNull(shaderTabStep(current = 0, delta = -1, shaderCount = 0))
    }

    @Test
    fun `the add tab sits after the last shader`() {
        assertEquals(3, ShaderStackState(entries = chain, selectedIndex = 1, addTabFocused = true).tabFocusIndex)
        assertEquals(1, ShaderStackState(entries = chain, selectedIndex = 1).tabFocusIndex)
    }

    @Test
    fun `values hold focus only for a shader that has them`() {
        val withValues = ShaderStackState(entries = chain, inValues = true, selectedShaderParams = listOf(param))

        assertTrue(withValues.valuesFocused)
        assertFalse(withValues.copy(selectedShaderParams = emptyList()).valuesFocused)
        assertFalse(withValues.copy(addTabFocused = true).valuesFocused)
        assertFalse(withValues.copy(showShaderPicker = true).valuesFocused)
        assertFalse(withValues.copy(inValues = false).valuesFocused)
    }

    @Test
    fun `back closes the catalogue, the options menu and the values before the screen`() {
        val tabs = ShaderStackState(entries = chain)

        assertFalse(tabs.holdsBack)
        assertTrue(tabs.copy(showShaderPicker = true).holdsBack)
        assertTrue(tabs.copy(optionsFocusIndex = 0).holdsBack)
        assertTrue(tabs.copy(inValues = true, selectedShaderParams = listOf(param)).holdsBack)
    }

    @Test
    fun `a move that cannot happen is off at either end of the chain`() {
        assertFalse(shaderTabOptionEnabled(ShaderTabOption.MOVE_LEFT, index = 0, shaderCount = 3))
        assertTrue(shaderTabOptionEnabled(ShaderTabOption.MOVE_RIGHT, index = 0, shaderCount = 3))
        assertTrue(shaderTabOptionEnabled(ShaderTabOption.MOVE_LEFT, index = 2, shaderCount = 3))
        assertFalse(shaderTabOptionEnabled(ShaderTabOption.MOVE_RIGHT, index = 2, shaderCount = 3))
        assertTrue(shaderTabOptionEnabled(ShaderTabOption.MOVE_LEFT, index = 1, shaderCount = 3))
        assertTrue(shaderTabOptionEnabled(ShaderTabOption.MOVE_RIGHT, index = 1, shaderCount = 3))
        assertFalse(shaderTabOptionEnabled(ShaderTabOption.MOVE_LEFT, index = 0, shaderCount = 1))
        assertFalse(shaderTabOptionEnabled(ShaderTabOption.MOVE_RIGHT, index = 0, shaderCount = 1))
        assertTrue(shaderTabOptionEnabled(ShaderTabOption.REMOVE, index = 0, shaderCount = 1))
    }

    @Test
    fun `the options menu opens on the first action that can run`() {
        assertEquals(ShaderTabOption.MOVE_RIGHT.ordinal, shaderTabOptionOpeningFocus(index = 0, shaderCount = 3))
        assertEquals(ShaderTabOption.MOVE_LEFT.ordinal, shaderTabOptionOpeningFocus(index = 1, shaderCount = 3))
        assertEquals(ShaderTabOption.REMOVE.ordinal, shaderTabOptionOpeningFocus(index = 0, shaderCount = 1))
    }

    @Test
    fun `options focus skips an action that cannot run and stops at the ends`() {
        val remove = ShaderTabOption.REMOVE.ordinal
        val moveRight = ShaderTabOption.MOVE_RIGHT.ordinal
        val moveLeft = ShaderTabOption.MOVE_LEFT.ordinal

        assertEquals(remove, shaderTabOptionStep(moveLeft, 1, index = 2, shaderCount = 3))
        assertEquals(moveLeft, shaderTabOptionStep(remove, -1, index = 2, shaderCount = 3))
        assertEquals(moveRight, shaderTabOptionStep(moveRight, -1, index = 0, shaderCount = 3))
        assertEquals(remove, shaderTabOptionStep(remove, 1, index = 1, shaderCount = 3))
    }

    @Test
    fun `swapping exchanges two shaders and refuses a step off the chain`() {
        assertEquals(listOf("sharp", "crt", "fxaa"), chain.swappedOrNull(0, 1)?.map { it.shaderId })
        assertEquals(listOf("crt", "fxaa", "sharp"), chain.swappedOrNull(2, 1)?.map { it.shaderId })
        assertNull(chain.swappedOrNull(0, -1))
        assertNull(chain.swappedOrNull(2, 3))
    }
}
