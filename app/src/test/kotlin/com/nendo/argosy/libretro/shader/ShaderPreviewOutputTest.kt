package com.nendo.argosy.libretro.shader

import org.junit.Assert.assertEquals
import org.junit.Test

class ShaderPreviewOutputTest {

    @Test
    fun `read pixels keep their colour and become opaque`() {
        val transparentRed = 0x000000FF
        val halfGreen = 0x8000FF00.toInt()

        assertEquals(0xFFFF0000.toInt(), ShaderPreviewRenderer.opaqueArgb(transparentRed))
        assertEquals(0xFF00FF00.toInt(), ShaderPreviewRenderer.opaqueArgb(halfGreen))
        assertEquals(0xFF0000FF.toInt(), ShaderPreviewRenderer.opaqueArgb(0x00FF0000))
    }

    @Test
    fun `a game frame keeps its resolution at any size`() {
        assertEquals(240 to 160, ShaderChainManager.previewInputSize(240, 160, isGameFrame = true))
        assertEquals(1920 to 1584, ShaderChainManager.previewInputSize(1920, 1584, isGameFrame = true))
        assertEquals(1 to 1, ShaderChainManager.previewInputSize(0, 0, isGameFrame = true))
    }

    @Test
    fun `a stored picture above 480 lines scales to 224 lines`() {
        assertEquals(640 to 480, ShaderChainManager.previewInputSize(640, 480, isGameFrame = false))
        assertEquals(398 to 224, ShaderChainManager.previewInputSize(1920, 1080, isGameFrame = false))
    }

    @Test
    fun `the output is three times the input up to 1440 lines`() {
        assertEquals(768 to 672, ShaderChainManager.previewOutputSize(256, 224))
        assertEquals(1920 to 1440, ShaderChainManager.previewOutputSize(640, 480))
        assertEquals(1745 to 1440, ShaderChainManager.previewOutputSize(1920, 1584))
    }
}
